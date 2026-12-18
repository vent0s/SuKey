# SPDX-License-Identifier: GPL-3.0-only
cmake_minimum_required(VERSION 3.25)
cmake_policy(SET CMP0091 NEW)

if(WIN32)
  set(CMAKE_MSVC_RUNTIME_LIBRARY "MultiThreaded$<$<CONFIG:Debug>:Debug>")
endif()

project(sukey_native VERSION 0.1.0 LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

if(NOT DEFINED SUKEY_NATIVE_SRC_DIR)
  get_filename_component(SUKEY_NATIVE_SRC_DIR
    "${CMAKE_CURRENT_SOURCE_DIR}/../../../build/native-src/extracted" ABSOLUTE)
endif()

foreach(_dep boost yaml-cpp leveldb marisa-trie opencc librime)
  if(NOT EXISTS "${SUKEY_NATIVE_SRC_DIR}/${_dep}")
    message(FATAL_ERROR "Missing verified native source dependency '${_dep}'. Run tools/fetch-native-deps.mjs first.")
  endif()
endforeach()

list(PREPEND CMAKE_MODULE_PATH "${CMAKE_CURRENT_SOURCE_DIR}/cmake")

if(MSVC)
  add_compile_options(/utf-8 /EHsc /bigobj /wd4244 /wd4267 /wd4996)
  add_compile_definitions(NOMINMAX WIN32_LEAN_AND_MEAN _CRT_SECURE_NO_WARNINGS BOOST_ALL_NO_LIB)
elseif(CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
  add_compile_options("-ffile-prefix-map=${SUKEY_NATIVE_SRC_DIR}=.")
  add_compile_options("-ffile-prefix-map=${CMAKE_CURRENT_SOURCE_DIR}=.")
endif()

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)

# 1. yaml-cpp (MIT)
set(YAML_CPP_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(YAML_CPP_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(YAML_CPP_BUILD_CONTRIB OFF CACHE BOOL "" FORCE)
set(YAML_CPP_INSTALL OFF CACHE BOOL "" FORCE)
add_subdirectory("${SUKEY_NATIVE_SRC_DIR}/yaml-cpp" "${CMAKE_BINARY_DIR}/deps/yaml-cpp" EXCLUDE_FROM_ALL)

# 2. leveldb (BSD-3-Clause)
set(LEVELDB_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LEVELDB_BUILD_BENCHMARKS OFF CACHE BOOL "" FORCE)
set(LEVELDB_INSTALL OFF CACHE BOOL "" FORCE)
add_subdirectory("${SUKEY_NATIVE_SRC_DIR}/leveldb" "${CMAKE_BINARY_DIR}/deps/leveldb" EXCLUDE_FROM_ALL)

# 3. marisa-trie (BSD-2-Clause)
set(BUILD_MARISA_TOOLS OFF CACHE BOOL "" FORCE)
add_subdirectory("${SUKEY_NATIVE_SRC_DIR}/marisa-trie" "${CMAKE_BINARY_DIR}/deps/marisa-trie" EXCLUDE_FROM_ALL)

# 4. opencc core library only (Apache-2.0; exclude dictionary build & CLI tools)
set(BUILD_DOCUMENTATION OFF CACHE BOOL "" FORCE)
set(BUILD_PYTHON OFF CACHE BOOL "" FORCE)
set(ENABLE_GTEST OFF CACHE BOOL "" FORCE)
set(ENABLE_BENCHMARK OFF CACHE BOOL "" FORCE)
set(ENABLE_DARTS OFF CACHE BOOL "" FORCE)
set(USE_SYSTEM_MARISA ON CACHE BOOL "" FORCE)
set(LIBMARISA marisa)
add_subdirectory("${SUKEY_NATIVE_SRC_DIR}/opencc" "${CMAKE_BINARY_DIR}/deps/opencc" EXCLUDE_FROM_ALL)
foreach(_opencc_skip data src/tools)
  if(EXISTS "${CMAKE_BINARY_DIR}/deps/opencc/${_opencc_skip}")
    set_property(DIRECTORY "${CMAKE_BINARY_DIR}/deps/opencc/${_opencc_skip}" PROPERTY EXCLUDE_FROM_ALL TRUE)
  endif()
endforeach()
file(GLOB _opencc_hdrs "${SUKEY_NATIVE_SRC_DIR}/opencc/src/*.hpp" "${SUKEY_NATIVE_SRC_DIR}/opencc/src/*.h")
file(MAKE_DIRECTORY "${CMAKE_BINARY_DIR}/opencc-inc/opencc")
file(COPY ${_opencc_hdrs} DESTINATION "${CMAKE_BINARY_DIR}/opencc-inc/opencc")
if(EXISTS "${CMAKE_BINARY_DIR}/deps/opencc/src/opencc_config.h")
  file(COPY "${CMAKE_BINARY_DIR}/deps/opencc/src/opencc_config.h" DESTINATION "${CMAKE_BINARY_DIR}/opencc-inc/opencc")
endif()

# 5. librime static library (BSD-3-Clause; disable internal file logging and schema timestamps)
set(BUILD_STATIC ON CACHE BOOL "" FORCE)
set(BUILD_TEST OFF CACHE BOOL "" FORCE)
set(BUILD_SAMPLE OFF CACHE BOOL "" FORCE)
set(BUILD_DATA OFF CACHE BOOL "" FORCE)
set(BUILD_SEPARATE_LIBS OFF CACHE BOOL "" FORCE)
set(ENABLE_LOGGING OFF CACHE BOOL "" FORCE)
set(ENABLE_TIMESTAMP OFF CACHE BOOL "" FORCE)
set(ENABLE_EXTERNAL_PLUGINS OFF CACHE BOOL "" FORCE)
set(X11Keysym "${SUKEY_NATIVE_SRC_DIR}/librime/include" CACHE PATH "" FORCE)
add_subdirectory("${SUKEY_NATIVE_SRC_DIR}/librime" "${CMAKE_BINARY_DIR}/deps/librime" EXCLUDE_FROM_ALL)
if(MSVC AND TARGET leveldb)
  get_target_property(_lvl_iface_opts leveldb INTERFACE_COMPILE_OPTIONS)
  if(_lvl_iface_opts)
    list(REMOVE_ITEM _lvl_iface_opts "-Wno-error")
    set_target_properties(leveldb PROPERTIES INTERFACE_COMPILE_OPTIONS "${_lvl_iface_opts}")
  endif()
endif()
if(CMAKE_CXX_COMPILER_ID MATCHES "Clang|GNU")
  target_compile_options(rime-static PRIVATE -Wno-error=deprecated-declarations)
endif()
if(WIN32)
  target_link_libraries(rime-static PUBLIC bcrypt ws2_32)
endif()

# 6. Thin JNI bridge shared library (Android APK & Host JVM unit tests)
find_package(Boost REQUIRED)
add_library(sukey_rime_jni SHARED sukey_rime_jni.cpp)
target_include_directories(sukey_rime_jni PRIVATE
  "${SUKEY_NATIVE_SRC_DIR}/librime/src"
  "${CMAKE_BINARY_DIR}/deps/librime/src"
  ${Boost_INCLUDE_DIRS}
)
target_link_libraries(sukey_rime_jni PRIVATE rime-static)

if(ANDROID)
  target_link_libraries(sukey_rime_jni PRIVATE log)
else()
  find_package(JNI REQUIRED)
  target_include_directories(sukey_rime_jni PRIVATE ${JNI_INCLUDE_DIRS})
endif()

# 7. Host build-time offline dictionary precompiler
option(SUKEY_BUILD_HOST_TOOLS "Build host dictionary precompiler" OFF)
if(SUKEY_BUILD_HOST_TOOLS AND NOT ANDROID)
  add_executable(sukey_dict_compiler sukey_dict_compiler.cpp)
  target_include_directories(sukey_dict_compiler PRIVATE
    "${SUKEY_NATIVE_SRC_DIR}/librime/src"
    "${CMAKE_BINARY_DIR}/opencc-inc"
  )
  target_link_libraries(sukey_dict_compiler PRIVATE rime-static libopencc)
endif()
