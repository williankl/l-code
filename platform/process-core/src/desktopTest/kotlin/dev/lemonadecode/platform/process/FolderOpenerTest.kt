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
  private val home = Files.createTempDirectory("lemonade-code-folder").toFile()

  @AfterTest
  fun cleanUp() {
    val _ = home.deleteRecursively()
  }

  @Test
  fun `macOS opens the folder itself with open`() {
    assertEquals(listOf("open", "/Users/me/code/storefront"), openFolderCommand("Mac OS X", "/Users/me/code/storefront"))
    assertEquals(listOf("open", "/Users/me/my code, v2"), openFolderCommand("Mac OS X", "/Users/me/my code, v2"), "one argument, as it is")
  }

  @Test
  fun `macOS shows an application in its folder rather than starting it`() {
    assertEquals(listOf("open", "-R", "/Users/me/build/Storefront.app"), openFolderCommand("Mac OS X", "/Users/me/build/Storefront.app"))
    assertEquals(listOf("open", "-R", "/Applications/Safari.APP/"), openFolderCommand("Mac OS X", "/Applications/Safari.APP/"))
    assertEquals(listOf("open", "/Users/me/build/Storefront.app/Contents"), openFolderCommand("Mac OS X", "/Users/me/build/Storefront.app/Contents"))
  }

  @Test
  fun `Linux opens the folder with xdg-open, whichever desktop it is`() {
    assertEquals(listOf("xdg-open", "/home/me/code/storefront"), openFolderCommand("Linux", "/home/me/code/storefront"))
    assertEquals(listOf("xdg-open", "/home/me/code/Storefront.app"), openFolderCommand("Linux", "/home/me/code/Storefront.app"))
  }

  @Test
  fun `Windows leaves it to the shell's own Open, so no command line is parsed`() {
    assertNull(openFolderCommand("Windows 11", "C:\\Users\\me\\code\\a,b"))
    assertNull(openFolderCommand("FreeBSD", "/home/me"))
  }

  @Test
  fun `a folder that's there is handed over with its command`() = runTest {
    val launched = mutableListOf<Pair<List<String>?, File>>()
    val opener = LaunchingFolderOpener(StandardTestDispatcher(testScheduler), "Mac OS X") { command, folder -> launched += command to folder }
    assertTrue(opener.open(home.path))
    assertEquals(listOf<Pair<List<String>?, File>>(listOf("open", home.path) to home), launched)

    val windows = LaunchingFolderOpener(StandardTestDispatcher(testScheduler), "Windows 11") { command, folder -> launched += command to folder }
    assertTrue(windows.open(home.path))
    assertEquals(null to home, launched.last(), "the desktop opens it")
  }

  @Test
  fun `a folder that's gone, or a file, opens nothing`() = runTest {
    val launched = mutableListOf<List<String>?>()
    val opener = LaunchingFolderOpener(StandardTestDispatcher(testScheduler), "Linux") { command, _ -> launched += command }
    assertFalse(opener.open(File(home, "gone").path))
    val file = File(home, "notes.txt").apply { writeText("hi") }
    assertFalse(opener.open(file.path))
    assertEquals(emptyList(), launched)
  }
}
