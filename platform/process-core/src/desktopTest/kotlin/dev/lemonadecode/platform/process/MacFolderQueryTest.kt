package dev.lemonadecode.platform.process

import com.sun.jna.Platform
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * macOS's own answer about real folders: these only ask Core Foundation and Launch Services, which
 * open nothing. Elsewhere there's nothing to ask, and the answer is null.
 */
class MacFolderQueryTest {
  private val home = Files.createTempDirectory("lemonade-code-packages").toFile().canonicalFile

  @AfterTest
  fun cleanUp() {
    val _ = home.deleteRecursively()
  }

  private fun folder(name: String) = File(home, name).apply { mkdirs() }

  @Test
  fun `plain folders, dots in their names and all, open as folders`() {
    if (!Platform.isMac()) return assertNull(MacFolderQuery.opensInAnApp(home))
    for (name in listOf("plain", "next.js", "v1.2", "conf.d", "storefront.worktrees", "my code, v2")) {
      assertEquals(false, MacFolderQuery.opensInAnApp(folder(name)), name)
    }
  }

  @Test
  fun `packages, and folders nothing would open, are told apart`() {
    if (!Platform.isMac()) return
    // Packages by their names alone, which Finder shows as one file.
    val packages = listOf("Foo.app", "I.pkg", "I.mpkg", "P.prefPane", "S.saver", "D.sparsebundle", "F.download", "L.photoslibrary", "T.rtfd", "S.scptd", "B.bundle", "K.kext", "X.plugin")
    for (name in packages) assertEquals(true, MacFolderQuery.opensInAnApp(folder(name)), name)
    // Xcode declares its own, once it's installed.
    if (File("/Applications/Xcode.app").isDirectory) {
      for (name in listOf("Bar.xcodeproj", "Bar.xcworkspace", "P.playground", "A.xcarchive")) {
        assertEquals(true, MacFolderQuery.opensInAnApp(folder(name)), name)
      }
    }
    // Not a package, but no app opens one, so `open` would do nothing.
    assertEquals(true, MacFolderQuery.opensInAnApp(folder("F.framework")))
    assertEquals(true, MacFolderQuery.opensInAnApp(File("/System/Applications/Calculator.app")))
  }
}
