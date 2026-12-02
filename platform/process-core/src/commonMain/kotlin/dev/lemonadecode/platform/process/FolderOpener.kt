package dev.lemonadecode.platform.process

/** Shows folders in the system's file manager: Finder, Explorer, or the Linux desktop's own. */
public interface FolderOpener {
  /**
   * Opens the folder at [path], an absolute path, as a folder. On macOS a folder that would open in
   * an app instead, like an application or an Xcode project, is shown in its parent folder, never
   * run. False when there's no folder there, and then nothing opens.
   */
  public suspend fun open(path: String): Boolean
}
