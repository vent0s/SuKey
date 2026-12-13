// SPDX-License-Identifier: GPL-3.0-only
import org.gradle.api.tasks.testing.Test
import java.io.File

plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
}

val repoRoot: File = rootDir.parentFile
val generatedRimeAssetsDir = layout.buildDirectory.dir("generated/rimeAssets")
val isWindowsHost = System.getProperty("os.name").lowercase().contains("win")
val isMacHost = System.getProperty("os.name").lowercase().contains("mac")
val hostJniFileName = when {
  isWindowsHost -> "sukey_rime_jni.dll"
  isMacHost -> "libsukey_rime_jni.dylib"
  else -> "libsukey_rime_jni.so"
}

val preparePrecompiledRimeAssets by tasks.registering(Exec::class) {
  group = "build"
  description = "Verifies locked native C++ sources, builds host compiler/JNI, and precompiles Rime dictionaries."
  workingDir = repoRoot
  commandLine("node", File(repoRoot, "tools/build-host-native.mjs").absolutePath)

  inputs.dir(file("src/main/assets/schemas"))
  inputs.dir(file("src/main/cpp"))
  inputs.file(File(repoRoot, "data/dictionaries/pinyin-simp/pinyin_simp.dict.yaml"))
  inputs.file(File(repoRoot, "tools/build-host-native.mjs"))
  inputs.file(File(repoRoot, "tools/fetch-native-deps.mjs"))
  outputs.dir(generatedRimeAssetsDir)
  outputs.file(layout.buildDirectory.file("host-native/$hostJniFileName"))
}

android {
  namespace = "org.sukey.ime"
  compileSdk = 34
  buildToolsVersion = "34.0.0"
  ndkVersion = "27.2.12479018"

  defaultConfig {
    applicationId = "org.sukey.ime"
    minSdk = 26
    targetSdk = 34
    versionCode = 1
    versionName = "0.1.0-prealpha"

    ndk {
      abiFilters += listOf("arm64-v8a", "x86_64")
    }

    externalNativeBuild {
      cmake {
        cppFlags += "-std=c++17"
        arguments += listOf(
          "-DANDROID_STL=c++_static",
          "-DSUKEY_BUILD_HOST_TOOLS=OFF",
        )
      }
    }
  }

  externalNativeBuild {
    cmake {
      path = file("src/main/cpp/CMakeLists.txt")
      version = "3.31.6"
    }
  }

  sourceSets {
    getByName("main") {
      // Bundle only build-time precompiled Rime binary dictionaries and schemas under assets/rime/build/,
      // excluding raw uncompiled schema YAML directories from the final APK.
      assets.setSrcDirs(listOf(generatedRimeAssetsDir))
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  kotlinOptions {
    jvmTarget = "17"
  }

  buildTypes {
    release {
      isMinifyEnabled = false
    }
  }
}

tasks.named("preBuild") {
  dependsOn(preparePrecompiledRimeAssets)
}

tasks.withType<Test>().configureEach {
  dependsOn(preparePrecompiledRimeAssets)
  val hostJniLib = layout.buildDirectory.file("host-native/$hostJniFileName").get().asFile
  val prebuiltRimeDir = layout.buildDirectory.dir("generated/rimeAssets/rime").get().asFile
  systemProperty("sukey.native.lib.path", hostJniLib.absolutePath)
  systemProperty("sukey.prebuilt.rime.dir", prebuiltRimeDir.absolutePath)
}

dependencies {
  testImplementation("junit:junit:4.13.2")
}
