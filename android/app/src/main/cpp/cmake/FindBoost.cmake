# SPDX-License-Identifier: GPL-3.0-only
set(Boost_FOUND TRUE)
set(Boost_VERSION "1.92.0")
set(Boost_LIBRARIES "")

file(GLOB _sukey_boost_top_incs LIST_DIRECTORIES true
  "${SUKEY_NATIVE_SRC_DIR}/boost/libs/*/include")
file(GLOB _sukey_boost_num_incs LIST_DIRECTORIES true
  "${SUKEY_NATIVE_SRC_DIR}/boost/libs/numeric/*/include")

set(Boost_INCLUDE_DIRS ${_sukey_boost_top_incs} ${_sukey_boost_num_incs})
