// SPDX-License-Identifier: GPL-3.0-only
package org.sukey.ime.ime

import android.content.res.AssetManager
import java.io.File

/**
 * Extracts build-time precompiled Rime schemas and binary dictionaries from APK `assets/rime/`
 * into `noBackupFilesDir/rime-shared` so cold offline startup requires zero on-device compilation.
 */
object RimeAssetDeployer {
  private const val ASSET_ROOT = "rime"
  private const val MARKER_FILE = ".deployed-manifest"

  fun ensureDeployed(assets: AssetManager, targetSharedDir: File): Boolean {
    val entries = collectAssetFiles(assets, ASSET_ROOT).sorted()
    if (entries.isEmpty()) return false
    val manifestText = entries.joinToString("\n")
    val marker = File(targetSharedDir, MARKER_FILE)
    if (marker.isFile && marker.readText(Charsets.UTF_8) == manifestText) {
      return true
    }
    targetSharedDir.mkdirs()
    for (assetPath in entries) {
      val relative = assetPath.removePrefix("$ASSET_ROOT/")
      val outFile = File(targetSharedDir, relative)
      outFile.parentFile?.mkdirs()
      assets.open(assetPath).use { input ->
        outFile.outputStream().use { output ->
          input.copyTo(output)
        }
      }
    }
    marker.writeText(manifestText, Charsets.UTF_8)
    return true
  }

  private fun collectAssetFiles(assets: AssetManager, path: String): List<String> {
    val children = assets.list(path) ?: return emptyList()
    if (children.isEmpty()) {
      return listOf(path)
    }
    val result = ArrayList<String>()
    for (child in children) {
      val childPath = "$path/$child"
      val grandChildren = assets.list(childPath)
      if (grandChildren.isNullOrEmpty()) {
        result.add(childPath)
      } else {
        result.addAll(collectAssetFiles(assets, childPath))
      }
    }
    return result
  }
}
