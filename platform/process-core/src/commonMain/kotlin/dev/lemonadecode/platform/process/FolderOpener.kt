package dev.lemonadecode.platform.process

/** Shows folders in the system's file manager: Finder, Explorer, or the Linux desktop's own. */
public interface FolderOpener {
  /**
   * Opens the folder at [path] itself, not its parent with it picked out. False when there's no
   * folder there, and then nothing opens.
   */
  public suspend fun open(path: String): Boolean
}
