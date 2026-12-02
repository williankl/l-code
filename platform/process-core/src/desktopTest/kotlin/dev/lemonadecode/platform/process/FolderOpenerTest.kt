package dev.lemonadecode.platform.process

import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What would open a folder, on each system. Nothing here starts a program or the desktop. */
class FolderOpenerTest {
  private val home = Files.createTempDirectory("lemonade-code-folder").toFile().canonicalFile

  @AfterTest
  fun cleanUp() {
    val _ = home.deleteRecursively()
  }

  private fun command(vararg parts: String) = FolderLaunch.Command(parts.toList(), orDesktop = false)

  @Test
  fun `macOS opens a plain folder itself with open, dots in its name and all`() {
    for (folder in listOf("/Users/me/code/storefront", "/Users/me/code/next.js", "/Users/me/v1.2", "/etc/conf.d", "/Users/me/code/storefront.worktrees/sub-2", "/Users/me/my code, v2")) {
      assertEquals(command("open", folder), openFolder("Mac OS X", folder) { false }, folder)
    }
  }

  @Test
  fun `macOS shows a folder that would open in an app in its parent, and one it can't tell about`() {
    assertEquals(command("open", "-R", "/Users/me/code/Storefront.xcodeproj"), openFolder("Mac OS X", "/Users/me/code/Storefront.xcodeproj") { true })
    assertEquals(command("open", "-R", "/Users/me/code/storefront"), openFolder("Mac OS X", "/Users/me/code/storefront") { null })
  }

  @Test
  fun `the package question is asked on macOS only`() {
    var asked = 0
    val _ = openFolder("Linux", "/home/me") { asked++ == 0 }
    val _ = openFolder("Windows 11", "C:\\Users\\me") { asked++ == 0 }
    assertEquals(0, asked)
  }

  @Test
  fun `Linux opens the folder with xdg-open, and asks the desktop where that can't start`() {
    assertEquals(FolderLaunch.Command(listOf("xdg-open", "/home/me/code/storefront"), orDesktop = true), openFolder("Linux", "/home/me/code/storefront") { true })
  }

  @Test
  fun `Windows leaves it to the shell's own Open, so no command line is parsed`() {
    assertEquals(FolderLaunch.Desktop, openFolder("Windows 11", "C:\\Users\\me\\code\\a,b") { null })
    assertEquals(FolderLaunch.Desktop, openFolder("FreeBSD", "/home/me") { null })
  }

  @Test
  fun `a folder is resolved through its links before anything is decided`() = runTest {
    val target = File(home, "Real.app").apply { mkdirs() }
    val link = File(home, "link")
    val _ = Files.createSymbolicLink(link.toPath(), target.toPath())
    val asked = mutableListOf<File>()
    val launched = mutableListOf<Pair<FolderLaunch, File>>()
    val opener = LaunchingFolderOpener(StandardTestDispatcher(testScheduler), "Mac OS X", {
      asked += it
      it.name.endsWith(".app")
    }) { how, folder -> launched += how to folder }
    assertTrue(opener.open(link.path))
    assertEquals(listOf(target), asked, "asked about where the link leads")
    assertEquals(listOf<Pair<FolderLaunch, File>>(command("open", "-R", target.path) to target), launched)
  }

  @Test
  fun `a plain folder is handed over with its command`() = runTest {
    val launched = mutableListOf<Pair<FolderLaunch, File>>()
    val opener = LaunchingFolderOpener(StandardTestDispatcher(testScheduler), "Mac OS X", { false }) { how, folder -> launched += how to folder }
    assertTrue(opener.open(home.path + "/"))
    assertEquals(listOf<Pair<FolderLaunch, File>>(command("open", home.path) to home), launched)
  }

  @Test
  fun `a folder that's gone, a file, or a relative path opens nothing`() = runTest {
    val launched = mutableListOf<FolderLaunch>()
    val opener = LaunchingFolderOpener(StandardTestDispatcher(testScheduler), "Linux", { false }) { how, _ -> launched += how }
    assertFalse(opener.open(File(home, "gone").path))
    val file = File(home, "notes.txt").apply { writeText("hi") }
    assertFalse(opener.open(file.path))
    val dangling = File(home, "dangling")
    val _ = Files.createSymbolicLink(dangling.toPath(), File(home, "nowhere").toPath())
    assertFalse(opener.open(dangling.path))
    // Would be read against the app's own folder, which is no session's.
    assertFalse(opener.open("."))
    assertEquals(emptyList(), launched)
  }

  @Test
  fun `realFolder needs an absolute path to a folder`() {
    assertNull(realFolder("code/storefront"))
    assertEquals(home, realFolder(home.path))
  }
}
