// SPDX-License-Identifier: GPL-3.0-only
// Build-time offline Rime dictionary, schema, and OpenCC s2t asset precompiler for SuKey.
#include <opencc/DictConverter.hpp>
#include <rime_api.h>

#include <filesystem>
#include <fstream>
#include <iostream>
#include <string>
#include <utility>
#include <vector>

namespace fs = std::filesystem;

namespace {

bool CompileOpenCcAssets(const fs::path& opencc_src_dict_dir, const fs::path& opencc_out_dir) {
  fs::create_directories(opencc_out_dir);

  const std::vector<std::string> dict_names = {
      "CJK_Compatibility_Ideographs",
      "STPhrases",
      "STCharacters",
  };

  for (const auto& name : dict_names) {
    const fs::path in_txt = opencc_src_dict_dir / (name + ".txt");
    const fs::path out_ocd2 = opencc_out_dir / (name + ".ocd2");
    if (!fs::is_regular_file(in_txt)) {
      std::cerr << "Missing OpenCC source dictionary: " << name << ".txt\n";
      return false;
    }
    try {
      opencc::ConvertDictionary(in_txt.u8string(), out_ocd2.u8string(), "text", "ocd2");
    } catch (const std::exception& ex) {
      std::cerr << "OpenCC dictionary conversion failed for " << name << ": " << ex.what() << "\n";
      return false;
    }
    if (!fs::is_regular_file(out_ocd2) || fs::file_size(out_ocd2) == 0) {
      std::cerr << "Empty compiled OpenCC dictionary: " << name << ".ocd2\n";
      return false;
    }
  }

  const fs::path cfg_path = opencc_out_dir / "sukey_s2t.json";
  std::ofstream cfg(cfg_path, std::ios::binary | std::ios::trunc);
  if (!cfg) {
    std::cerr << "Failed to write sukey_s2t.json\n";
    return false;
  }
  cfg << "{\n"
      << "  \"name\": \"SuKey Simplified to Traditional Chinese (OpenCC Standard)\",\n"
      << "  \"normalization\": [\n"
      << "    { \"dict\": { \"type\": \"ocd2\", \"file\": \"CJK_Compatibility_Ideographs.ocd2\" } }\n"
      << "  ],\n"
      << "  \"conversion_chain\": [\n"
      << "    {\n"
      << "      \"dict\": {\n"
      << "        \"type\": \"group\",\n"
      << "        \"match_policy\": \"short_circuit\",\n"
      << "        \"dicts\": [\n"
      << "          { \"type\": \"ocd2\", \"file\": \"STPhrases.ocd2\" },\n"
      << "          { \"type\": \"ocd2\", \"file\": \"STCharacters.ocd2\" }\n"
      << "        ]\n"
      << "      }\n"
      << "    }\n"
      << "  ]\n"
      << "}\n";
  cfg.close();
  return fs::is_regular_file(cfg_path) && fs::file_size(cfg_path) > 0;
}

}  // namespace

int main(int argc, char* argv[]) {
  if (argc != 4) {
    std::cerr << "Usage: sukey_dict_compiler <shared_input_dir> <temp_user_dir> <opencc_src_dict_dir>\n";
    return 2;
  }

  const fs::path shared_dir = fs::absolute(fs::path(argv[1]));
  const fs::path user_dir = fs::absolute(fs::path(argv[2]));
  const fs::path opencc_src_dir = fs::absolute(fs::path(argv[3]));
  const fs::path build_out_dir = shared_dir / "build";
  const fs::path opencc_out_dir = shared_dir / "opencc";

  fs::create_directories(build_out_dir);
  fs::create_directories(user_dir);

  if (!CompileOpenCcAssets(opencc_src_dir, opencc_out_dir)) {
    return 1;
  }

  const std::string shared_str = shared_dir.string();
  const std::string user_str = user_dir.string();
  const std::string build_str = build_out_dir.string();

  RimeApi* api = rime_get_api();
  if (!api) {
    std::cerr << "Failed to obtain RimeApi\n";
    return 1;
  }

  RIME_STRUCT(RimeTraits, traits);
  traits.shared_data_dir = shared_str.c_str();
  traits.user_data_dir = user_str.c_str();
  traits.prebuilt_data_dir = build_str.c_str();
  traits.staging_dir = build_str.c_str();
  traits.distribution_name = "SuKey";
  traits.distribution_code_name = "sukey";
  traits.distribution_version = "0.1.0";
  traits.app_name = "rime.sukey.compiler";
  traits.min_log_level = RIME_LOG_ERROR;
  traits.log_dir = "";

  api->setup(&traits);
  api->deployer_initialize(&traits);
  const Bool prebuilt = api->prebuild();
  const Bool deployed = api->deploy();
  api->finalize();

  if (!prebuilt || !deployed) {
    std::cerr << "Rime prebuild/deploy failed (prebuilt=" << prebuilt << ", deployed=" << deployed << ")\n";
    return 1;
  }

  const std::vector<std::string> required_artifacts = {
      "default.yaml",
      "sukey_pinyin.schema.yaml",
      "sukey_pinyin_clean.schema.yaml",
      "sukey_t9_pinyin.schema.yaml",
      "sukey_t9_pinyin_clean.schema.yaml",
      "pinyin_simp.table.bin",
      "pinyin_simp.reverse.bin",
      "sukey_pinyin.prism.bin",
      "sukey_t9_pinyin.prism.bin",
  };

  for (const auto& name : required_artifacts) {
    const fs::path p = build_out_dir / name;
    if (!fs::is_regular_file(p) || fs::file_size(p) == 0) {
      std::cerr << "Missing or empty compiled Rime artifact: " << name << "\n";
      return 1;
    }
  }

  std::cout << "Successfully precompiled SuKey Rime dictionaries, schemas, and OpenCC s2t assets.\n";
  return 0;
}
