// SPDX-License-Identifier: GPL-3.0-only
#include <jni.h>
#include <rime/candidate.h>
#include <rime/composition.h>
#include <rime/context.h>
#include <rime/menu.h>
#include <rime/service.h>
#include <rime_api.h>

#include <cstdint>
#include <mutex>
#include <string>
#include <unordered_map>
#include <vector>

namespace {

constexpr int kXkBackSpace = 0xff08;
constexpr int kXkEscape = 0xff1b;

struct CandidateTuple {
  std::string text;
  std::string comment;
  bool is_user_phrase = false;
};

std::mutex g_mutex;
bool g_setup_called = false;
bool g_initialized = false;
bool g_traditional_mode = false;
std::string g_shared_dir;
std::string g_user_dir;
std::string g_prebuilt_dir;
std::string g_staging_dir;
std::unordered_map<std::string, RimeSessionId> g_sessions;

bool IsCleanSchemaId(const std::string& schema_id) {
  return schema_id.size() >= 6 &&
         schema_id.compare(schema_id.size() - 6, 6, "_clean") == 0;
}

bool IsUserPhraseCandidateLocked(RimeSessionId sid, size_t index) {
  if (sid == 0) return false;
  rime::an<rime::Session> session(rime::Service::instance().GetSession(sid));
  if (!session) return false;
  rime::Context* ctx = session->context();
  if (!ctx || !ctx->HasMenu() || ctx->composition().empty()) return false;
  const auto& menu = ctx->composition().back().menu;
  if (!menu) return false;
  auto cand = menu->GetCandidateAt(index);
  if (!cand) return false;
  auto genuine = rime::Candidate::GetGenuineCandidate(cand);
  if (!genuine) return false;
  const std::string& t = genuine->type();
  return t == "user_phrase" || t == "user_table";
}

std::string JStringToUtf8(JNIEnv* env, jstring jstr) {
  if (!jstr) return {};
  const jsize len = env->GetStringLength(jstr);
  if (len <= 0) return {};
  const jchar* chars = env->GetStringChars(jstr, nullptr);
  if (!chars) return {};
  std::string out;
  out.reserve(static_cast<size_t>(len) * 3);
  for (jsize i = 0; i < len; ++i) {
    uint32_t cp = chars[i];
    if (cp >= 0xD800 && cp <= 0xDBFF && (i + 1) < len) {
      uint32_t low = chars[i + 1];
      if (low >= 0xDC00 && low <= 0xDFFF) {
        cp = 0x10000 + (((cp - 0xD800) << 10) | (low - 0xDC00));
        ++i;
      }
    }
    if (cp <= 0x7F) {
      out.push_back(static_cast<char>(cp));
    } else if (cp <= 0x7FF) {
      out.push_back(static_cast<char>(0xC0 | (cp >> 6)));
      out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    } else if (cp <= 0xFFFF) {
      out.push_back(static_cast<char>(0xE0 | (cp >> 12)));
      out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
      out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    } else {
      out.push_back(static_cast<char>(0xF0 | (cp >> 18)));
      out.push_back(static_cast<char>(0x80 | ((cp >> 12) & 0x3F)));
      out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
      out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    }
  }
  env->ReleaseStringChars(jstr, chars);
  return out;
}

jstring Utf8ToJString(JNIEnv* env, const std::string& utf8) {
  if (utf8.empty()) {
    const jchar empty = 0;
    return env->NewString(&empty, 0);
  }
  std::vector<jchar> u16;
  u16.reserve(utf8.size());
  size_t i = 0;
  const size_t n = utf8.size();
  while (i < n) {
    uint8_t b0 = static_cast<uint8_t>(utf8[i]);
    uint32_t cp = 0xFFFD;
    if (b0 < 0x80) {
      cp = b0;
      i += 1;
    } else if ((b0 & 0xE0) == 0xC0 && i + 1 < n) {
      cp = ((b0 & 0x1F) << 6) | (static_cast<uint8_t>(utf8[i + 1]) & 0x3F);
      i += 2;
    } else if ((b0 & 0xF0) == 0xE0 && i + 2 < n) {
      cp = ((b0 & 0x0F) << 12) |
           ((static_cast<uint8_t>(utf8[i + 1]) & 0x3F) << 6) |
           (static_cast<uint8_t>(utf8[i + 2]) & 0x3F);
      i += 3;
    } else if ((b0 & 0xF8) == 0xF0 && i + 3 < n) {
      cp = ((b0 & 0x07) << 18) |
           ((static_cast<uint8_t>(utf8[i + 1]) & 0x3F) << 12) |
           ((static_cast<uint8_t>(utf8[i + 2]) & 0x3F) << 6) |
           (static_cast<uint8_t>(utf8[i + 3]) & 0x3F);
      i += 4;
    } else {
      i += 1;
    }
    if (cp <= 0xFFFF) {
      u16.push_back(static_cast<jchar>(cp));
    } else {
      cp -= 0x10000;
      u16.push_back(static_cast<jchar>(0xD800 | (cp >> 10)));
      u16.push_back(static_cast<jchar>(0xDC00 | (cp & 0x3FF)));
    }
  }
  return env->NewString(u16.data(), static_cast<jsize>(u16.size()));
}

void DestroyAllSessionsLocked(RimeApi* api) {
  for (const auto& kv : g_sessions) {
    if (kv.second != 0 && api->find_session(kv.second)) {
      api->destroy_session(kv.second);
    }
  }
  g_sessions.clear();
}

RimeSessionId GetOrCreateSessionLocked(RimeApi* api, const std::string& schema_id) {
  auto it = g_sessions.find(schema_id);
  if (it != g_sessions.end() && it->second != 0 && api->find_session(it->second)) {
    api->set_option(it->second, "traditionalization", g_traditional_mode ? True : False);
    return it->second;
  }
  RimeSessionId sid = api->create_session();
  if (sid == 0) return 0;
  api->select_schema(sid, schema_id.c_str());
  const bool is_clean = IsCleanSchemaId(schema_id);
  api->set_option(sid, "private_mode", is_clean ? True : False);
  api->set_option(sid, "ascii_mode", False);
  api->set_option(sid, "traditionalization", g_traditional_mode ? True : False);
  g_sessions[schema_id] = sid;
  return sid;
}

jobjectArray BuildSnapshotArrayLocked(JNIEnv* env,
                                      RimeApi* api,
                                      RimeSessionId sid,
                                      int max_candidates) {
  std::string raw_input;
  std::string preedit;
  std::string committed;
  std::vector<CandidateTuple> candidates;

  if (sid != 0 && api->find_session(sid)) {
    RIME_STRUCT(RimeCommit, commit);
    if (api->get_commit(sid, &commit)) {
      if (commit.text) committed = commit.text;
      api->free_commit(&commit);
    }

    const char* in_ptr = api->get_input(sid);
    if (in_ptr) raw_input = in_ptr;

    RIME_STRUCT(RimeContext, ctx);
    if (api->get_context(sid, &ctx)) {
      if (ctx.composition.preedit) {
        preedit = ctx.composition.preedit;
      }
      api->free_context(&ctx);
    }

    if (max_candidates > 0 && !raw_input.empty()) {
      RimeCandidateListIterator iter = {};
      if (api->candidate_list_begin(sid, &iter)) {
        int count = 0;
        while (count < max_candidates && api->candidate_list_next(&iter)) {
          CandidateTuple item;
          item.text = iter.candidate.text ? iter.candidate.text : "";
          item.comment = iter.candidate.comment ? iter.candidate.comment : "";
          item.is_user_phrase = IsUserPhraseCandidateLocked(sid, static_cast<size_t>(count));
          candidates.push_back(std::move(item));
          ++count;
        }
        api->candidate_list_end(&iter);
      }
    }
  }

  jclass string_cls = env->FindClass("java/lang/String");
  const jsize total_len = static_cast<jsize>(3 + candidates.size() * 3);
  jobjectArray arr = env->NewObjectArray(total_len, string_cls, nullptr);
  if (!arr) return nullptr;

  auto set_elem = [&](jsize idx, const std::string& val) {
    jstring js = Utf8ToJString(env, val);
    env->SetObjectArrayElement(arr, idx, js);
    env->DeleteLocalRef(js);
  };

  set_elem(0, raw_input);
  set_elem(1, preedit);
  set_elem(2, committed);
  jsize pos = 3;
  for (const auto& cand : candidates) {
    set_elem(pos++, cand.text);
    set_elem(pos++, cand.comment);
    set_elem(pos++, cand.is_user_phrase ? "1" : "0");
  }
  return arr;
}

}  // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeInitialize(JNIEnv* env,
                                                         jclass,
                                                         jstring j_shared_dir,
                                                         jstring j_user_dir) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api) return JNI_FALSE;

  std::string shared_dir = JStringToUtf8(env, j_shared_dir);
  std::string user_dir = JStringToUtf8(env, j_user_dir);
  if (shared_dir.empty() || user_dir.empty()) return JNI_FALSE;

  if (g_initialized) {
    if (g_shared_dir == shared_dir && g_user_dir == user_dir) {
      return JNI_TRUE;
    }
    DestroyAllSessionsLocked(api);
    api->finalize();
    g_initialized = false;
  }

  g_shared_dir = std::move(shared_dir);
  g_user_dir = std::move(user_dir);
  g_prebuilt_dir = g_shared_dir + "/build";
  g_staging_dir = g_user_dir + "/build";

  RIME_STRUCT(RimeTraits, traits);
  traits.shared_data_dir = g_shared_dir.c_str();
  traits.user_data_dir = g_user_dir.c_str();
  traits.prebuilt_data_dir = g_prebuilt_dir.c_str();
  traits.staging_dir = g_staging_dir.c_str();
  traits.distribution_name = "SuKey";
  traits.distribution_code_name = "sukey";
  traits.distribution_version = "0.1.0";
  traits.app_name = "rime.sukey";
  traits.min_log_level = RIME_LOG_FATAL;
  traits.log_dir = "";

  if (!g_setup_called) {
    api->setup(&traits);
    g_setup_called = true;
  }
  api->initialize(&traits);
  g_initialized = true;
  return JNI_TRUE;
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeReplaceInput(JNIEnv* env,
                                                           jclass,
                                                           jstring j_schema_id,
                                                           jstring j_input,
                                                           jint max_candidates) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized) return BuildSnapshotArrayLocked(env, api, 0, 0);

  const std::string schema_id = JStringToUtf8(env, j_schema_id);
  const std::string input = JStringToUtf8(env, j_input);
  RimeSessionId sid = GetOrCreateSessionLocked(api, schema_id);
  if (sid == 0) return BuildSnapshotArrayLocked(env, api, 0, 0);

  RIME_STRUCT(RimeCommit, stale);
  if (api->get_commit(sid, &stale)) {
    api->free_commit(&stale);
  }
  api->clear_composition(sid);
  if (!input.empty()) {
    api->set_input(sid, input.c_str());
  }
  return BuildSnapshotArrayLocked(env, api, sid, static_cast<int>(max_candidates));
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeGetSnapshot(JNIEnv* env,
                                                          jclass,
                                                          jstring j_schema_id,
                                                          jint max_candidates) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized) return BuildSnapshotArrayLocked(env, api, 0, 0);

  const std::string schema_id = JStringToUtf8(env, j_schema_id);
  RimeSessionId sid = GetOrCreateSessionLocked(api, schema_id);
  if (sid == 0) return BuildSnapshotArrayLocked(env, api, 0, 0);
  return BuildSnapshotArrayLocked(env, api, sid, static_cast<int>(max_candidates));
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeSelectCandidate(JNIEnv* env,
                                                              jclass,
                                                              jstring j_schema_id,
                                                              jint index,
                                                              jint max_candidates) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized || index < 0) return BuildSnapshotArrayLocked(env, api, 0, 0);

  const std::string schema_id = JStringToUtf8(env, j_schema_id);
  RimeSessionId sid = GetOrCreateSessionLocked(api, schema_id);
  if (sid == 0) return BuildSnapshotArrayLocked(env, api, 0, 0);

  api->select_candidate(sid, static_cast<size_t>(index));
  return BuildSnapshotArrayLocked(env, api, sid, static_cast<int>(max_candidates));
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeDeleteCandidate(JNIEnv* env,
                                                              jclass,
                                                              jstring j_schema_id,
                                                              jint index) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized || index < 0) return JNI_FALSE;

  const std::string schema_id = JStringToUtf8(env, j_schema_id);
  if (IsCleanSchemaId(schema_id)) {
    return JNI_FALSE;
  }
  auto it = g_sessions.find(schema_id);
  if (it == g_sessions.end() || it->second == 0 || !api->find_session(it->second)) {
    return JNI_FALSE;
  }
  const RimeSessionId sid = it->second;
  if (!IsUserPhraseCandidateLocked(sid, static_cast<size_t>(index))) {
    return JNI_FALSE;
  }
  const Bool deleted = api->delete_candidate(sid, static_cast<size_t>(index));
  return deleted ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeSetTraditional(JNIEnv*,
                                                             jclass,
                                                             jboolean enabled) {
  std::lock_guard<std::mutex> lock(g_mutex);
  g_traditional_mode = (enabled == JNI_TRUE);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized) return;
  for (const auto& kv : g_sessions) {
    if (kv.second != 0 && api->find_session(kv.second)) {
      api->set_option(kv.second, "traditionalization", g_traditional_mode ? True : False);
    }
  }
}

extern "C" JNIEXPORT void JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeConfirmCommit(JNIEnv* env,
                                                            jclass,
                                                            jstring j_schema_id) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized) return;
  const std::string schema_id = JStringToUtf8(env, j_schema_id);
  auto it = g_sessions.find(schema_id);
  if (it == g_sessions.end() || it->second == 0 || !api->find_session(it->second)) return;

  const char* in_ptr = api->get_input(it->second);
  if (!in_ptr || in_ptr[0] == '\0') {
    api->process_key(it->second, kXkEscape, 0);
  }
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeRollbackCommit(JNIEnv* env,
                                                             jclass,
                                                             jstring j_schema_id) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized) return JNI_FALSE;
  const std::string schema_id = JStringToUtf8(env, j_schema_id);
  auto it = g_sessions.find(schema_id);
  if (it == g_sessions.end() || it->second == 0 || !api->find_session(it->second)) {
    return JNI_FALSE;
  }

  const char* in_ptr = api->get_input(it->second);
  if (!in_ptr || in_ptr[0] == '\0') {
    api->process_key(it->second, kXkBackSpace, 0);
    return JNI_TRUE;
  }
  api->clear_composition(it->second);
  return JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeResetSession(JNIEnv* env,
                                                           jclass,
                                                           jstring j_schema_id) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized) return;
  const std::string schema_id = JStringToUtf8(env, j_schema_id);
  auto it = g_sessions.find(schema_id);
  if (it == g_sessions.end() || it->second == 0 || !api->find_session(it->second)) return;

  api->clear_composition(it->second);
  RIME_STRUCT(RimeCommit, stale);
  if (api->get_commit(it->second, &stale)) {
    api->free_commit(&stale);
  }
}

extern "C" JNIEXPORT void JNICALL
Java_org_sukey_ime_engine_RimeJniBridge_nativeFinalize(JNIEnv*, jclass) {
  std::lock_guard<std::mutex> lock(g_mutex);
  RimeApi* api = rime_get_api();
  if (!api || !g_initialized) return;
  DestroyAllSessionsLocked(api);
  api->finalize();
  g_initialized = false;
  g_traditional_mode = false;
  g_shared_dir.clear();
  g_user_dir.clear();
}
