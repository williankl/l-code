package dev.lemonadecode.platform.process

import com.sun.jna.Platform
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * macOS's own answers about real folders: these only ask Core Foundation and Launch Services, which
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
    if (!Platform.isMac()) return assertNull(MacFolderQuery.facts(home))
    for (name in listOf("plain", "next.js", "v1.2", "conf.d", "storefront.worktrees", "my code, v2", "repo.git", "Foo.lproj")) {
      assertEquals(MacFolderFacts(isPackage = false, opensLikeAFolder = true), MacFolderQuery.facts(folder(name)), name)
    }
  }

  @Test
  fun `packages are told apart by their names alone`() {
    if (!Platform.isMac()) return
    // Finder shows each as one file.
    val packages = listOf("Foo.app", "I.pkg", "I.mpkg", "P.prefPane", "S.saver", "D.sparsebundle", "F.download", "L.photoslibrary", "T.rtfd", "S.scptd", "B.bundle", "K.kext", "X.plugin")
    // A package is never put to Launch Services, which could register it: no app fact.
    val packaged = MacFolderFacts(isPackage = true, opensLikeAFolder = null)
    for (name in packages) assertEquals(packaged, MacFolderQuery.facts(folder(name)), name)
    assertEquals(packaged, MacFolderQuery.facts(File("/System/Applications/Calculator.app")))
  }

  @Test
  fun `a folder no app opens isn't opened as a folder`() {
    if (!Platform.isMac()) return
    // Not a package, but `open` would do nothing with it.
    assertEquals(MacFolderFacts(isPackage = false, opensLikeAFolder = false), MacFolderQuery.facts(folder("F.framework")))
  }

  @Test
  fun `Xcode's own folders go to Xcode, so they aren't opened as folders`() {
    if (!Platform.isMac() || !File("/Applications/Xcode.app").isDirectory) return
    for (name in listOf("Bar.xcodeproj", "Bar.xcworkspace", "P.playground", "A.xcarchive")) {
      assertEquals(MacFolderFacts(isPackage = true, opensLikeAFolder = null), MacFolderQuery.facts(folder(name)), name)
    }
    // Not a package, but Xcode claims it.
    assertEquals(MacFolderFacts(isPackage = false, opensLikeAFolder = false), MacFolderQuery.facts(folder("MyKit.xcframework")))
  }

  @Test
  fun `the facts open a folder only when both say so`() {
    assertTrue(MacFolderFacts(isPackage = false, opensLikeAFolder = true).opensAsFolder())
    assertFalse(MacFolderFacts(isPackage = true, opensLikeAFolder = true).opensAsFolder())
    assertFalse(MacFolderFacts(isPackage = false, opensLikeAFolder = false).opensAsFolder(), "a different app claims it")
    assertFalse(MacFolderFacts(isPackage = null, opensLikeAFolder = true).opensAsFolder())
    assertFalse(MacFolderFacts(isPackage = false, opensLikeAFolder = null).opensAsFolder())
    assertFalse((null as MacFolderFacts?).opensAsFolder())
  }
}
