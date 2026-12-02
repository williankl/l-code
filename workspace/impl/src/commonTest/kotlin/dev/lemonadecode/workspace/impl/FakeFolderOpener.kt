package dev.lemonadecode.workspace.impl

import dev.lemonadecode.platform.process.FolderOpener

/** Opens nothing: keeps every folder it was asked to open, in order. Those in [missing] aren't there. */
internal class FakeFolderOpener : FolderOpener {
  val opened = mutableListOf<String>()
  val missing = mutableSetOf<String>()

  override suspend fun open(path: String): Boolean {
    if (path in missing) return false
    opened += path
    return true
  }
}
