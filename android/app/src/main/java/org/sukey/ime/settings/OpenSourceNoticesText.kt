// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.settings

data class OpenSourceNoticeEntry(
  val component: String,
  val spdxLicense: String,
  val copyrightHolder: String,
  val summary: String,
)

/**
 * Offline open-source notices displayed inside SuKey Settings without network access,
 * strictly aligned with `THIRD_PARTY_NOTICES.md`.
 */
object OpenSourceNoticesText {
  val ENTRIES: List<OpenSourceNoticeEntry> = listOf(
    OpenSourceNoticeEntry(
      component = "SuKey 素键输入法（自有前端、JNI 桥接与双态方案）",
      spdxLicense = "GPL-3.0-only",
      copyrightHolder = "SuKey Contributors",
      summary = "采用 GNU 通用公共许可证第 3 版（仅第 3 版）。核心输入零联网权限、禁止系统云备份，无广告与遥测组件。",
    ),
    OpenSourceNoticeEntry(
      component = "librime 1.18.0（输入法核心转换引擎）",
      spdxLicense = "BSD-3-Clause",
      copyrightHolder = "Copyright (c) The RIME Developers",
      summary = "以静态链接接入薄 JNI 桥接，编译期已关闭 Glog 文件日志与编译时间戳，驱动全拼、九键与双态用户词库隔离。",
    ),
    OpenSourceNoticeEntry(
      component = "rime-pinyin-simp（袖珍简化字拼音词表）",
      spdxLicense = "Apache-2.0",
      copyrightHolder = "The Android Open Source Project / RIME Developers",
      summary = "源自 AOSP PinyinIME 词表，在构建期预编译为共享二进制词典（pinyin_simp.table.bin）随安装包离线分发。",
    ),
    OpenSourceNoticeEntry(
      component = "OpenCC 1.4.2（开放中文简繁转换库与词表）",
      spdxLicense = "Apache-2.0",
      copyrightHolder = "Copyright 2010-2020 Carbo Kuo and contributors",
      summary = "随包提供由 STPhrases、STCharacters 和 CJK_Compatibility_Ideographs 编译的 .ocd2 词典，用于简繁转换和兼容汉字规范化。",
    ),
    OpenSourceNoticeEntry(
      component = "Boost 1.92.0（C++ 基础头文件组件）",
      spdxLicense = "BSL-1.0",
      copyrightHolder = "Boost Software License 1.0 Authors",
      summary = "供 librime 编译期使用的头文件工具集。",
    ),
    OpenSourceNoticeEntry(
      component = "yaml-cpp（YAML 解析库）",
      spdxLicense = "MIT",
      copyrightHolder = "Copyright (c) 2008-2015 Jesse Beder",
      summary = "供 librime 读取预编译方案配置。",
    ),
    OpenSourceNoticeEntry(
      component = "leveldb（本地键值存储引擎）",
      spdxLicense = "BSD-3-Clause",
      copyrightHolder = "Copyright (c) 2011 The LevelDB Authors",
      summary = "仅在普通输入框且开启本机词频学习时，于应用无备份私有目录维护用户个人词频数据库（userdb）。",
    ),
    OpenSourceNoticeEntry(
      component = "marisa-trie（前缀树压缩索引库）",
      spdxLicense = "BSD-2-Clause OR LGPL-2.1-or-later",
      copyrightHolder = "Copyright (c) 2010-2012 Susumu Yata",
      summary = "按 BSD-2-Clause 条款静态链接，驱动离线音节棱镜与 OpenCC 词典紧凑索引。",
    ),
  )
}
