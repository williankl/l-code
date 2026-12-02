package dev.lemonadecode.platform.process

import dev.lemonadecode.platform.architecture.LemonadeCodeCoroutineDispatchers
import dev.lemonadecode.platform.di.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File

/**
 * Opens folders the way the system does: `open` on macOS, `xdg-open` on Linux, and on Windows
 * `java.awt.Desktop`, which is the shell's own Open. The folder is passed as an argument, never
 * through a shell.
 */
@ContributesBinding(AppScope::class)
@Inject
internal class SystemFolderOpener(
  dispatchers: LemonadeCodeCoroutineDispatchers,
) : FolderOpener by LaunchingFolderOpener(dispatchers.io, System.getProperty("os.name").orEmpty(), ::launch)

/**
 * Checks the folder is there, on [io], then hands it to [launch] with the command that opens it on
 * [os] (null where the desktop opens it instead; see [openFolderCommand]).
 */
internal class LaunchingFolderOpener(
  private val io: CoroutineDispatcher,
  private val os: String,
  private val launch: (command: List<String>?, folder: File) -> Unit,
) : FolderOpener {
  override suspend fun open(path: String): Boolean = withContext(io) {
    val folder = File(path)
    if (!folder.isDirectory) return@withContext false
    launch(openFolderCommand(os, folder.path), folder)
    true
  }
}

/**
 * The command that opens [folder] in [os]'s file manager; null where `java.awt.Desktop` opens it
 * instead. On Windows that is the shell's own Open (ShellExecute), which takes the path as it is:
 * Explorer's command line would split a folder's name at a comma. On macOS an application is a
 * folder too, and `open` would start it, so one is shown in its folder rather than run.
 */
internal fun openFolderCommand(os: String, folder: String): List<String>? = when {
  os.startsWith("Mac") && folder.trimEnd('/').endsWith(".app", ignoreCase = true) -> listOf("open", "-R", folder)
  os.startsWith("Mac") -> listOf("open", folder)
  os.startsWith("Linux") -> listOf("xdg-open", folder)
  else -> null
}

/** Runs [command], or where there's none, or it can't start, asks the desktop to open [folder]. */
private fun launch(command: List<String>?, folder: File) {
  val started = command != null &&
    runCatching { ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start() }
      .onFailure { System.err.println("Lemonade Code: couldn't run ${command.first()} to open $folder: ${it.message}") }
      .isSuccess
  if (!started) {
    val _ = runCatching { Desktop.getDesktop().open(folder) }
      .onFailure { System.err.println("Lemonade Code: couldn't open $folder: ${it.message}") }
  }
}
