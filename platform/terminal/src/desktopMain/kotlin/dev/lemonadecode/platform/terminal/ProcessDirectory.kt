package dev.lemonadecode.platform.terminal

import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.util.concurrent.TimeUnit

/**
 * Reads a running process's current folder: `/proc` on Linux; on macOS the folder `lsof` names, from
 * the kernel as `lsof` reads it (see [DarwinProcess]), with its name exactly as the kernel gives it:
 * nothing for a process that doesn't exist, nor for a folder whose path isn't UTF-8, and from `lsof`
 * itself whenever the kernel's answer isn't whole.
 *
 * What `lsof` prints is text to read, not a path, so that last read can still be wrong: in a UTF-8
 * locale, which it's given, it writes accents and emoji as they are, but it doubles a backslash and
 * writes control characters out, a tab as `\t` and a bell as `^G`. That can't be undone exactly, since
 * a folder may well be named `^G`, so it isn't tried.
 */
internal object ProcessDirectory {
  private val os = System.getProperty("os.name").orEmpty()

  /** Whether this OS can be asked at all. Elsewhere (Windows) [of] is always null. */
  val isSupported: Boolean = os.startsWith("Linux") || os.startsWith("Mac")

  fun of(pid: Long): String? = runCatching {
    when {
      os.startsWith("Linux") -> Files.readSymbolicLink(Paths.get("/proc/$pid/cwd")).toString()
      os.startsWith("Mac") -> when (val read = DarwinProcess.currentDirectory(pid)) {
        is DarwinProcess.DirectoryRead.Folder -> read.path
        DarwinProcess.DirectoryRead.NoProcess -> null
        // No guess: `lsof` would only write it escaped, which names some other folder.
        DarwinProcess.DirectoryRead.NotUtf8 -> null
        DarwinProcess.DirectoryRead.AskLsof -> fromLsof(pid)
      }
      else -> null
    }
  }.getOrNull()

  /**
   * The folder `lsof` names for process [pid], started with the environment [inherited] (the app's
   * own, unless a test says otherwise) and a UTF-8 locale over it.
   */
  internal fun fromLsof(pid: Long, inherited: Map<String, String> = System.getenv()): String? {
    val builder = ProcessBuilder("lsof", "-a", "-d", "cwd", "-p", pid.toString(), "-Fn")
    builder.environment().run {
      clear()
      putAll(inherited)
      // With no locale, as macOS starts the app, `lsof` writes every byte past ASCII as `\xNN`.
      // LC_ALL wins over LANG and every other LC_*, whatever came with the app. en_US.UTF-8 ships
      // with every macOS; C.UTF-8, which would do as well, isn't on older ones.
      put("LC_ALL", "en_US.UTF-8")
    }
    val process = builder
      .redirectErrorStream(true)
      .redirectInput(ProcessBuilder.Redirect.from(File("/dev/null")))
      .start()
    val output = process.inputStream.bufferedReader(Charsets.UTF_8).readText()
    if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly()
    return output.lineSequence().firstOrNull { it.startsWith("n/") }?.removePrefix("n")
  }
}
