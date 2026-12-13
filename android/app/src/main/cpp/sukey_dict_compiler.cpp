// SPDX-License-Identifier: GPL-3.0-only
// Build-time offline dictionary and schema precompiler for SuKey.
#include <rime_api.h>

#include <filesystem>
#include <iostream>
#include <string>
#include <vector>

namespace fs = std::filesystem;

int main(int argc, char* argv[]) {
  if (argc != 3) {
    std::cerr << "Usage: sukey_dict_compiler <shared_input_dir> <temp_user_dir>\n";
    return 2;
  }

  const fs::path shared_dir = fs::absolute(fs::path(argv[1]));
  const fs::path user_dir = fs::absolute(fs::path(argv[2]));
  const fs::path build_out_dir = shared_dir / "build";
  fs::create_directories(build_out_dir);
  fs::create_directories(user_dir);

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

  std::cout << "Successfully precompiled SuKey Rime dictionaries and schemas.\n";
  return 0;
}
