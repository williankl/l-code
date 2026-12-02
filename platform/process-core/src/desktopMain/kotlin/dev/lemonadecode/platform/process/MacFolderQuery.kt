package dev.lemonadecode.platform.process

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Platform
import com.sun.jna.Pointer
import java.io.File

/**
 * What macOS says about a folder, which decides whether `open` would show it as a folder; see
 * [opensAsFolder]. Each is null when it couldn't be told.
 */
internal data class MacFolderFacts(
  /** A package, as Finder sees one: an application, an Xcode project, an installer package… */
  val isPackage: Boolean?,
  /**
   * Its default app is the one an ordinary folder has, Finder or whatever replaced it. False when
   * another app claims it, like Xcode an `.xcframework`, or no app would open it at all, like a
   * framework. Null for a package, which is never asked about; see [MacFolderQuery].
   */
  val opensLikeAFolder: Boolean?,
)

/** `open` would show it as a folder: not a package, and opened by the same app as any folder. Anything unknown says no. */
internal fun MacFolderFacts?.opensAsFolder(): Boolean = this != null && isPackage == false && opensLikeAFolder == true

/**
 * Asks macOS about a folder, and only asks; nothing is opened or started.
 *
 * The package answer is Core Foundation's `kCFURLIsPackageKey`, the same as `NSURLIsPackageKey`
 * and `NSWorkspace.isFilePackageAtPath`. The app is Launch Services' default for it
 * (`LSCopyDefaultApplicationURLForURL`), compared with `CFEqual` to its default for an ordinary
 * folder, asked again each time since the user can change it. That's asked only of a folder that
 * isn't a package: asking about a bundle can register it with Launch Services, so a package, or a
 * folder whose package answer is missing, is never put to it and its app fact stays null.
 * Elsewhere than macOS, or where the calls can't be set up, there are no facts: null.
 */
internal object MacFolderQuery {
  private class Calls(
    val createUrl: Function,
    val copyProperty: Function,
    val defaultApp: Function,
    val equal: Function,
    val release: Function,
    val isPackageKey: Pointer,
    val booleanTrue: Pointer,
  )

  /** A folder no app claims for itself, to learn which app opens folders. */
  private const val OrdinaryFolder = "/private/tmp"

  private val calls: Calls? by lazy {
    if (!Platform.isMac()) return@lazy null
    runCatching {
      val foundation = NativeLibrary.getInstance("CoreFoundation")
      val services = NativeLibrary.getInstance("CoreServices")
      Calls(
        createUrl = foundation.getFunction("CFURLCreateFromFileSystemRepresentation"),
        copyProperty = foundation.getFunction("CFURLCopyResourcePropertyForKey"),
        defaultApp = services.getFunction("LSCopyDefaultApplicationURLForURL"),
        equal = foundation.getFunction("CFEqual"),
        release = foundation.getFunction("CFRelease"),
        isPackageKey = foundation.getGlobalVariableAddress("kCFURLIsPackageKey").getPointer(0),
        booleanTrue = foundation.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0),
      )
    }.onFailure {
      System.err.println("Lemonade Code: can't ask macOS about folders, so Open folder shows each in its parent: ${it.message}")
    }.getOrNull()
  }

  /** What macOS says about [folder], an absolute, resolved path; null where it can't be asked. */
  fun facts(folder: File): MacFolderFacts? {
    val calls = calls ?: return null
    return runCatching {
      val url = fileUrl(calls, folder.path) ?: return null
      try {
        val isPackage = isPackage(calls, url)
        MacFolderFacts(isPackage = isPackage, opensLikeAFolder = if (isPackage == false) opensLikeAFolder(calls, url) else null)
      } finally {
        calls.release.invokeVoid(arrayOf(url))
      }
    }.getOrNull()
  }

  /** CFURLCreateFromFileSystemRepresentation(allocator, buffer, length, isDirectory): a URL to release. */
  private fun fileUrl(calls: Calls, path: String): Pointer? {
    val bytes = path.toByteArray(Charsets.UTF_8)
    val buffer = Memory(bytes.size.toLong()).apply { write(0, bytes, 0, bytes.size) }
    return calls.createUrl.invokePointer(arrayOf(Pointer.NULL, buffer, bytes.size.toLong(), true))
  }

  private fun isPackage(calls: Calls, url: Pointer): Boolean? {
    val value = Memory(Native.POINTER_SIZE.toLong()).apply { setPointer(0, Pointer.NULL) }
    // CFURLCopyResourcePropertyForKey(url, key, &value, &error), a Boolean (one byte); value is copied.
    val answered = calls.copyProperty.invokeInt(arrayOf(url, calls.isPackageKey, value, Pointer.NULL)) and 0xFF
    val result = value.getPointer(0)
    if (answered == 0 || result == null) return null
    return try {
      result == calls.booleanTrue
    } finally {
      calls.release.invokeVoid(arrayOf(result))
    }
  }

  /**
   * Whether [url]'s default app is an ordinary folder's: false when it has none, or another; null
   * when an ordinary folder's can't be told.
   */
  private fun opensLikeAFolder(calls: Calls, url: Pointer): Boolean? {
    val ordinary = fileUrl(calls, OrdinaryFolder) ?: return null
    val folderApp = try {
      defaultApp(calls, ordinary) ?: return null
    } finally {
      calls.release.invokeVoid(arrayOf(ordinary))
    }
    try {
      val app = defaultApp(calls, url) ?: return false
      try {
        // CFEqual(a, b), a Boolean (one byte).
        return (calls.equal.invokeInt(arrayOf(app, folderApp)) and 0xFF) != 0
      } finally {
        calls.release.invokeVoid(arrayOf(app))
      }
    } finally {
      calls.release.invokeVoid(arrayOf(folderApp))
    }
  }

  /** LSCopyDefaultApplicationURLForURL(url, kLSRolesAll, &error): the app's URL, to release; null when there's none. */
  private fun defaultApp(calls: Calls, url: Pointer): Pointer? = calls.defaultApp.invokePointer(arrayOf(url, AllRoles, Pointer.NULL))

  /** `kLSRolesAll`. */
  private const val AllRoles = -1
}
