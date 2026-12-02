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
) : FolderOpener by LaunchingFolderOpener(
  io = dispatchers.io,
  os = System.getProperty("os.name").orEmpty(),
  macFacts = MacFolderQuery::facts,
  launch = ::launch,
)

/**
 * Resolves the folder to its real, absolute path, checks it's there, on [io], then hands it to
 * [launch] with how to open it on [os]; see [openFolder]. [macFacts] is asked about the resolved
 * folder on macOS only.
 */
internal class LaunchingFolderOpener(
  private val io: CoroutineDispatcher,
  private val os: String,
  private val macFacts: (File) -> MacFolderFacts?,
  private val launch: (FolderLaunch, File) -> Unit,
) : FolderOpener {
  override suspend fun open(path: String): Boolean = withContext(io) {
    val folder = realFolder(path) ?: return@withContext false
    launch(openFolder(os, folder.path) { macFacts(folder) }, folder)
    true
  }
}

/**
 * The folder at [path] with every link in it followed, or null when there's none: a path that isn't
 * absolute (it would be read against the app's own folder), one that can't be resolved, or a file.
 */
internal fun realFolder(path: String): File? {
  val file = File(path)
  if (!file.isAbsolute) return null
  val real = runCatching { file.toPath().toRealPath().toFile() }.getOrNull() ?: return null
  return real.takeIf { it.isDirectory }
}

/** How a folder is opened. */
internal sealed interface FolderLaunch {
  /** Run [command]; if it can't start and [orDesktop], ask `java.awt.Desktop` instead. */
  data class Command(val command: List<String>, val orDesktop: Boolean) : FolderLaunch

  /** Ask `java.awt.Desktop`, the system's own Open. */
  data object Desktop : FolderLaunch
}

/**
 * How to open [folder], a resolved path, in [os]'s file manager.
 *
 * - macOS: `open` when [macFacts] say it would show the folder as a folder ([opensAsFolder]).
 *   Anything else, a package, a folder another app claims or none opens, or one macOS can't tell
 *   about, is shown in its parent (`open -R`), never handed to an app. `java.awt.Desktop` is never
 *   asked, since it would hand it to one too.
 * - Linux: `xdg-open`, or `java.awt.Desktop` where that can't start.
 * - Windows and anything else: `java.awt.Desktop`. On Windows that's the shell's own Open
 *   (ShellExecute), which takes the path as it is: Explorer's command line would split a folder's
 *   name at a comma.
 */
internal fun openFolder(os: String, folder: String, macFacts: () -> MacFolderFacts?): FolderLaunch = when {
  os.startsWith("Mac") -> if (macFacts().opensAsFolder()) {
    FolderLaunch.Command(listOf("open", folder), orDesktop = false)
  } else {
    FolderLaunch.Command(listOf("open", "-R", folder), orDesktop = false)
  }
  os.startsWith("Linux") -> FolderLaunch.Command(listOf("xdg-open", folder), orDesktop = true)
  else -> FolderLaunch.Desktop
}

/** Does what [how] says for [folder]. */
private fun launch(how: FolderLaunch, folder: File) {
  val started = when (how) {
    FolderLaunch.Desktop -> false
    is FolderLaunch.Command ->
      runCatching { ProcessBuilder(how.command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start() }
        .onFailure { System.err.println("Lemonade Code: couldn't run ${how.command.first()} to open $folder: ${it.message}") }
        .isSuccess
  }
  val desktop = how == FolderLaunch.Desktop || (how is FolderLaunch.Command && how.orDesktop)
  if (!started && desktop) {
    val _ = runCatching { Desktop.getDesktop().open(folder) }
      .onFailure { System.err.println("Lemonade Code: couldn't open $folder: ${it.message}") }
  }
}
