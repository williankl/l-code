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

  private val plain = MacFolderFacts(isPackage = false, opensLikeAFolder = true)

  @Test
  fun `macOS opens a plain folder itself with open, dots in its name and all`() {
    for (folder in listOf("/Users/me/code/storefront", "/Users/me/code/next.js", "/Users/me/v1.2", "/etc/conf.d", "/Users/me/code/storefront.worktrees/sub-2", "/Users/me/my code, v2")) {
      assertEquals(command("open", folder), openFolder("Mac OS X", folder) { plain }, folder)
    }
  }

  @Test
  fun `macOS shows a package in its parent`() {
    val project = "/Users/me/code/Storefront.xcodeproj"
    assertEquals(command("open", "-R", project), openFolder("Mac OS X", project) { MacFolderFacts(isPackage = true, opensLikeAFolder = false) })
    // Even one Finder would open: it would show it as one file.
    assertEquals(command("open", "-R", project), openFolder("Mac OS X", project) { MacFolderFacts(isPackage = true, opensLikeAFolder = true) })
  }

  @Test
  fun `macOS shows a folder another app claims, or none opens, in its parent`() {
    val kit = "/Users/me/code/build/MyKit.xcframework"
    assertEquals(command("open", "-R", kit), openFolder("Mac OS X", kit) { MacFolderFacts(isPackage = false, opensLikeAFolder = false) })
  }

  @Test
  fun `macOS shows a folder it can't tell about in its parent`() {
    val folder = "/Users/me/code/storefront"
    for (facts in listOf(null, MacFolderFacts(null, true), MacFolderFacts(false, null), MacFolderFacts(null, null))) {
      assertEquals(command("open", "-R", folder), openFolder("Mac OS X", folder) { facts }, facts.toString())
    }
  }

  @Test
  fun `the package question is asked on macOS only`() {
    var asked = 0
    val _ = openFolder("Linux", "/home/me") {
      asked++
      plain
    }
    val _ = openFolder("Windows 11", "C:\\Users\\me") {
      asked++
      plain
    }
    assertEquals(0, asked)
  }

  @Test
  fun `Linux opens the folder with xdg-open, and asks the desktop where that can't start`() {
    assertEquals(FolderLaunch.Command(listOf("xdg-open", "/home/me/code/storefront"), orDesktop = true), openFolder("Linux", "/home/me/code/storefront") { null })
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
      MacFolderFacts(isPackage = it.name.endsWith(".app"), opensLikeAFolder = true)
    }) { how, folder -> launched += how to folder }
    assertTrue(opener.open(link.path))
    assertEquals(listOf(target), asked, "asked about where the link leads")
    assertEquals(listOf<Pair<FolderLaunch, File>>(command("open", "-R", target.path) to target), launched)
  }

  @Test
  fun `a plain folder is handed over with its command`() = runTest {
    val launched = mutableListOf<Pair<FolderLaunch, File>>()
    val opener = LaunchingFolderOpener(StandardTestDispatcher(testScheduler), "Mac OS X", { plain }) { how, folder -> launched += how to folder }
    assertTrue(opener.open(home.path + "/"))
    assertEquals(listOf<Pair<FolderLaunch, File>>(command("open", home.path) to home), launched)
  }

  @Test
  fun `a folder that's gone, a file, or a relative path opens nothing`() = runTest {
    val launched = mutableListOf<FolderLaunch>()
    val opener = LaunchingFolderOpener(StandardTestDispatcher(testScheduler), "Linux", { plain }) { how, _ -> launched += how }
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
