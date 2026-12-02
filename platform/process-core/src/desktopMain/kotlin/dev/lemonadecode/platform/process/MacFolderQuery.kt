package dev.lemonadecode.platform.process

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Platform
import com.sun.jna.Pointer
import java.io.File

/**
 * Whether macOS's `open` would hand a folder to an app rather than show it as a folder: it's a
 * package, as Finder sees one (an application, an Xcode project, an installer package, an RTFD…),
 * or nothing at all would open it, as for a framework. Asks only; nothing is opened or started.
 *
 * The package answer is Core Foundation's `kCFURLIsPackageKey`, the same as `NSURLIsPackageKey`
 * and `NSWorkspace.isFilePackageAtPath`. That nothing would open it is Launch Services having no
 * default app for it (`LSCopyDefaultApplicationURLForURL`). Null when either can't be asked, or
 * didn't answer; elsewhere than macOS, always null.
 */
internal object MacFolderQuery {
  private class Calls(
    val createUrl: Function,
    val copyProperty: Function,
    val defaultApp: Function,
    val release: Function,
    val isPackageKey: Pointer,
    val booleanTrue: Pointer,
  )

  private val calls: Calls? by lazy {
    runCatching {
      if (!Platform.isMac()) return@runCatching null
      val foundation = NativeLibrary.getInstance("CoreFoundation")
      val services = NativeLibrary.getInstance("CoreServices")
      Calls(
        createUrl = foundation.getFunction("CFURLCreateFromFileSystemRepresentation"),
        copyProperty = foundation.getFunction("CFURLCopyResourcePropertyForKey"),
        defaultApp = services.getFunction("LSCopyDefaultApplicationURLForURL"),
        release = foundation.getFunction("CFRelease"),
        isPackageKey = foundation.getGlobalVariableAddress("kCFURLIsPackageKey").getPointer(0),
        booleanTrue = foundation.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0),
      )
    }.getOrNull()
  }

  /** True when `open` would hand [folder], an absolute, resolved path, to an app; null when that can't be told. */
  fun opensInAnApp(folder: File): Boolean? {
    val calls = calls ?: return null
    return runCatching {
      val bytes = folder.path.toByteArray(Charsets.UTF_8)
      val path = Memory(bytes.size.toLong()).apply { write(0, bytes, 0, bytes.size) }
      // CFURLCreateFromFileSystemRepresentation(allocator, buffer, length, isDirectory)
      val url = calls.createUrl.invokePointer(arrayOf(Pointer.NULL, path, bytes.size.toLong(), true)) ?: return null
      try {
        when (isPackage(calls, url)) {
          null -> null
          true -> true
          false -> hasNoApp(calls, url)
        }
      } finally {
        calls.release.invokeVoid(arrayOf(url))
      }
    }.getOrNull()
  }

  private fun isPackage(calls: Calls, url: Pointer): Boolean? {
    val value = Memory(Native.POINTER_SIZE.toLong()).apply { setPointer(0, Pointer.NULL) }
    // CFURLCopyResourcePropertyForKey(url, key, &value, &error), a Boolean (one byte).
    val answered = calls.copyProperty.invokeInt(arrayOf(url, calls.isPackageKey, value, Pointer.NULL)) and 0xFF
    val result = value.getPointer(0)
    if (answered == 0 || result == null) return null
    return try {
      result == calls.booleanTrue
    } finally {
      calls.release.invokeVoid(arrayOf(result))
    }
  }

  private fun hasNoApp(calls: Calls, url: Pointer): Boolean {
    // LSCopyDefaultApplicationURLForURL(url, kLSRolesAll, &error): null when no app would open it,
    // or when it couldn't tell, which errs towards showing the folder rather than opening it.
    val app = calls.defaultApp.invokePointer(arrayOf(url, AllRoles, Pointer.NULL)) ?: return true
    calls.release.invokeVoid(arrayOf(app))
    return false
  }

  /** `kLSRolesAll`. */
  private const val AllRoles = -1
}
