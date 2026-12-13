# SPDX-License-Identifier: GPL-3.0-only
set(Marisa_FOUND TRUE)
set(Marisa_LIBRARY marisa)
get_target_property(Marisa_INCLUDE_PATH marisa INTERFACE_INCLUDE_DIRECTORIES)
if(NOT Marisa_INCLUDE_PATH)
  set(Marisa_INCLUDE_PATH "${SUKEY_NATIVE_SRC_DIR}/marisa-trie/include")
endif()
