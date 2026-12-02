package dev.lemonadecode.workspace.impl

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import dev.lemonadecode.domain.mobile.CablePairing
import dev.lemonadecode.domain.mobile.DeviceApp
import dev.lemonadecode.domain.mobile.DeviceButton
import dev.lemonadecode.domain.mobile.DeviceId
import dev.lemonadecode.domain.mobile.DeviceKey
import dev.lemonadecode.domain.mobile.DeviceLogLine
import dev.lemonadecode.domain.mobile.DeviceLogs
import dev.lemonadecode.domain.mobile.DeviceScreen
import dev.lemonadecode.domain.mobile.LogLevel
import dev.lemonadecode.domain.mobile.LogPackages
import dev.lemonadecode.domain.mobile.MobileDevice
import dev.lemonadecode.domain.mobile.MobileError
import dev.lemonadecode.domain.mobile.NearbyKind
import dev.lemonadecode.domain.mobile.QrPairing
import dev.lemonadecode.domain.mobile.ScreenPicture
import dev.lemonadecode.domain.mobile.ScreenRecording
import dev.lemonadecode.domain.review.CommentId
import dev.lemonadecode.domain.review.DiffState
import dev.lemonadecode.domain.review.FileContent
import dev.lemonadecode.domain.review.FileDiff
import dev.lemonadecode.domain.review.FileVersion
import dev.lemonadecode.domain.review.NewComment
import dev.lemonadecode.domain.review.Review
import dev.lemonadecode.domain.session.LinkedWorktree
import dev.lemonadecode.domain.session.Session
import dev.lemonadecode.domain.session.SessionId
import dev.lemonadecode.domain.session.SessionOrder
import dev.lemonadecode.domain.session.SessionStatus
import dev.lemonadecode.domain.session.SourceScan
import dev.lemonadecode.domain.session.SubSessionLocation
import dev.lemonadecode.domain.settings.DevicesLayout
import dev.lemonadecode.imports.api.SessionImportService
import dev.lemonadecode.mobile.api.MobileService
import dev.lemonadecode.platform.architecture.WallClock
import dev.lemonadecode.platform.core.LemonadeCodeResult
import dev.lemonadecode.platform.core.getOrNull
import dev.lemonadecode.platform.core.safeSuspendRunCatching
import dev.lemonadecode.platform.localization.LemonadeCodeString
import dev.lemonadecode.platform.localization.asLemonadeCodeString
import dev.lemonadecode.platform.localization.systemLanguageTag
import dev.lemonadecode.platform.presenter.LemonadeCodePresenter
import dev.lemonadecode.platform.process.FolderOpener
import dev.lemonadecode.platform.process.HomeDirectory
import dev.lemonadecode.platform.process.abbreviateHome
import dev.lemonadecode.platform.sound.Chime
import dev.lemonadecode.platform.sound.SoundPlayer
import dev.lemonadecode.review.api.ReviewService
import dev.lemonadecode.sessions.api.SessionError
import dev.lemonadecode.sessions.api.SessionService
import dev.lemonadecode.settings.api.SettingsService
import dev.lemonadecode.updates.api.UpdateService
import dev.lemonadecode.workspace.impl.DevicesMapper.toDomain
import dev.lemonadecode.workspace.impl.SettingsMapper.toDomain
import dev.lemonadecode.workspace.impl.WorkspaceModelMapper.toDomain
import dev.lemonadecode.workspace.impl.WorkspaceModelMapper.toPreference
import dev.lemonadecode.workspace.strings.Res
import dev.lemonadecode.workspace.strings.archived_parent_archived
import dev.lemonadecode.workspace.strings.archived_restored_at_home
import dev.lemonadecode.workspace.strings.archived_restored_at_home_many
import dev.lemonadecode.workspace.strings.archived_some_stayed
import dev.lemonadecode.workspace.strings.devices_disconnected
import dev.lemonadecode.workspace.strings.error_folder_missing
import dev.lemonadecode.workspace.strings.file_path_copied
import dev.lemonadecode.workspace.strings.import_done
import dev.lemonadecode.workspace.strings.import_interrupted
import dev.lemonadecode.workspace.strings.import_some_failed
import dev.lemonadecode.workspace.strings.logs_errors_sent
import dev.lemonadecode.workspace.strings.screenshot_attached
import dev.lemonadecode.workspace.strings.screenshot_failed
import dev.lemonadecode.workspace.strings.session_archived
import dev.lemonadecode.workspace.strings.session_exited_closed
import dev.lemonadecode.workspace.strings.session_path_copied
import dev.lemonadecode.workspace.strings.terminal_selection_copied
import dev.lemonadecode.workspace.strings.worktree_deleted
import dev.lemonadecode.workspace.strings.worktrees_deleted
import dev.lemonadecode.workspace.uimodel.DeviceKeyModel
import dev.lemonadecode.workspace.uimodel.DevicePageEvent
import dev.lemonadecode.workspace.uimodel.DeviceTab
import dev.lemonadecode.workspace.uimodel.DevicesLayoutOption
import dev.lemonadecode.workspace.uimodel.DevicesWindow
import dev.lemonadecode.workspace.uimodel.LogFilter
import dev.lemonadecode.workspace.uimodel.PairingMethod
import dev.lemonadecode.workspace.uimodel.PreviewAssetLoader
import dev.lemonadecode.workspace.uimodel.SettingsPage
import dev.lemonadecode.workspace.uimodel.StatusSound
import dev.lemonadecode.workspace.uimodel.WorkspaceEvent
import dev.lemonadecode.workspace.uimodel.WorkspaceModel
import dev.lemonadecode.workspace.uimodel.WorkspaceView
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * The Lemonade Code workspace: sessions, their terminals and the diff review. Owns only UI state;
 * sessions, reviews and settings live in their services.
 */
@Inject
public class WorkspacePresenter internal constructor(
  private val sessionService: SessionService,
  private val reviewService: ReviewService,
  private val settingsService: SettingsService,
  private val homeDirectory: HomeDirectory,
  private val updateService: UpdateService,
  private val mobileService: MobileService,
  private val soundPlayer: SoundPlayer,
  private val sessionImports: SessionImportService,
  private val folderOpener: FolderOpener,
  private val clock: WallClock,
) : LemonadeCodePresenter<WorkspaceModel>() {
  @Composable
  override fun present(): WorkspaceModel {
    val sessions by sessionService.sessions.collectAsState()
    val archived by sessionService.archived.collectAsState()
    val settings by settingsService.settings.collectAsState()
    val updateState by updateService.state.collectAsState()
    val updateChecks by updateService.checks.collectAsState()
    val mobileTools by mobileService.tools.collectAsState()
    val mobileDevices by mobileService.devices.collectAsState()
    val mobileRecordings by mobileService.recordings.collectAsState()
    var view by remember { mutableStateOf(WorkspaceViewState()) }
    val scope = rememberCoroutineScope()
    val toastTimer = remember { ToastTimer() }
    // Sessions whose worktrees are being looked up before they close: a second ⌘W meanwhile asks nothing twice.
    // Read as state, so a session that exited waits for the lookup to end before it is asked about.
    val lookingUp = remember { mutableStateSetOf<SessionId>() }
    // Exited sessions whose question about their worktree was cancelled: they stay, and aren't asked about again.
    val declined = remember { mutableSetOf<SessionId>() }
    // When each open session was first seen, and first seen exited: one whose shell ended soon after starting stays.
    val firstSeen = remember { mutableMapOf<SessionId, Long>() }
    val exitedAt = remember { mutableMapOf<SessionId, Long>() }

    val selected = WorkspaceModelMapper.selectedSession(sessions, view)
    val selectedId = selected?.id
    val review by remember(selectedId) { selectedId?.let(reviewService::review) ?: flowOf(null) }.collectAsState(initial = null)

    // Bumped whenever the diff is re-read, so open previews re-read their files too: a changed
    // image still diffs as "Binary files differ", so the diff alone can't tell it changed.
    var previewGeneration by remember { mutableIntStateOf(0) }
    val previewLoads = remember(selectedId) { mutableStateMapOf<String, PreviewLoad>() }
    LoadPreviews(selectedId, review, DiffMapper.openPreviews(review, view), previewGeneration, previewLoads)
    // A new reader each time the diff is re-read, so a README's pictures are read again too.
    val previewAssets = remember(selectedId, previewGeneration) {
      selectedId?.let { ReviewPreviewAssets(reviewService, it) } ?: PreviewAssetLoader.None
    }

    RefreshWhenTerminalSettles(selected, onRefresh = { previewGeneration++ })

    val diffRows = remember { DiffRowCache() }
    // The Devices panel reads only what its step shows, and each device's page, in the panel or a
    // window of its own, only what it shows: one stream per device, however many pages show it.
    val devicesView = view.devices?.takeIf { settings.mobilePlugin }
    val pages = if (settings.mobilePlugin) listOfNotNull(view.panelPage) + view.deviceWindows.values.map { it.page } else emptyList()
    val deviceLogs = remember { mutableStateMapOf<DeviceId, DeviceLogs>() }
    val deviceApps = remember { mutableStateMapOf<DeviceId, List<DeviceApp>>() }
    val deviceScreens = remember { mutableStateMapOf<DeviceId, DeviceScreen>() }
    CollectEach(pages.associate { it.deviceId to it.logPackages }, deviceLogs) { id, packages -> mobileService.logs(id, packages) }
    CollectEach(pages.filter { it.logAppsOpen }.associate { it.deviceId to Unit }, deviceApps) { id, _ -> mobileService.apps(id) }
    // A recording is made of the video the screen streams, so a device being recorded streams on while nothing shows it.
    val recorded = if (settings.mobilePlugin) mobileRecordings.filterValues { it is ScreenRecording.Recording }.keys else emptySet()
    CollectEach(
      pages.filter { settings.devicesLayout == DevicesLayout.SideBySide || it.tab == DeviceTab.Screen }.associate { it.deviceId to Unit } + recorded.associateWith { },
      deviceScreens,
    ) { id, _ -> mobileService.screen(id) }
    // While a recording runs, its time counts up: the model is made again as each second passes.
    val recordingSince = mobileRecordings.values.filterIsInstance<ScreenRecording.Recording>().minOfOrNull { it.startedAtMillis }
    val recordingNow by produceState(clock.nowMillis(), recordingSince) {
      value = clock.nowMillis()
      val since = recordingSince ?: return@produceState
      while (true) {
        delay(1_000 - (clock.nowMillis() - since).mod(1_000L))
        value = clock.nowMillis()
      }
    }

    /**
     * Every toast shows here, with [alongside] in the same update. Its timer runs in the presenter's
     * scope, not an effect's, so a toast a recording shows still hides after the effect starts over.
     */
    fun showToast(message: LemonadeCodeString, warning: Boolean = false, alongside: (WorkspaceViewState) -> WorkspaceViewState = { it }) {
      view = alongside(view).copy(toast = message, toastWarning = warning)
      // By value, not identity: a toast equal to the one showing doesn't replace it in the state, and
      // the same toast shown again while it's up must still hide in the end.
      toastTimer.restart(scope) { if (view.toast == message) view = view.copy(toast = null) }
    }

    // A recording that ends, stopped or by itself, says how: saved, or why not. The device may be gone by then.
    val recordingNames = remember { mutableMapOf<DeviceId, String>() }
    val seenRecordings = remember { mutableMapOf<DeviceId, ScreenRecording>() }
    LaunchedEffect(mobileRecordings) {
      for ((id, recording) in mobileRecordings) {
        val before = seenRecordings[id]
        if (recording is ScreenRecording.Recording) {
          mobileService.devices.value.firstOrNull { it.id == id }?.let { recordingNames[id] = it.name }
          // The disk starts running low: a warning toast, which shows wherever you are, even with the
          // Devices panel closed; again only once it has recovered and runs low again.
          val left = recording.spaceLeft
          if (left != null && (before as? ScreenRecording.Recording)?.spaceLeft == null) {
            showToast(DevicesMapper.lowSpaceToast(recordingNames[id] ?: id.value, left), warning = true)
          }
        } else if (before is ScreenRecording.Recording) {
          val (message, failed) = DevicesMapper.recordingEnded(recording, recordingNames[id] ?: id.value, homeDirectory.path) ?: continue
          if (failed) {
            view = view.copy(error = message)
          } else {
            showToast(message)
          }
        }
      }
      seenRecordings.clear()
      seenRecordings.putAll(mobileRecordings)
    }
    // A choice of size left open where it can't be used, as the device records or its screen isn't
    // video, closes on every page of the device, so it doesn't open again by itself later.
    val staleChoices = (listOfNotNull(view.devices?.page) + view.deviceWindows.values.map { it.page })
      .filter { it.recordingChoiceOpen }
      .map { it.deviceId }
      .filter { id -> mobileRecordings[id] is ScreenRecording.Recording || (deviceScreens[id] as? DeviceScreen.Frame)?.picture !is ScreenPicture.Bgra }
      .toSet()
    LaunchedEffect(staleChoices) {
      if (staleChoices.isNotEmpty()) view = view.closingRecordingChoices(staleChoices)
    }
    // A device's window closes when the device goes: unplugged, its emulator closed, or disconnected.
    LaunchedEffect(mobileDevices) {
      val gone = view.deviceWindows.keys.filter { id -> mobileDevices.none { it.id == id } }
      if (gone.isNotEmpty()) view = view.copy(deviceWindows = view.deviceWindows - gone.toSet())
    }
    val nearbyPlatform = devicesView?.takeIf { it.step == DevicesStep.PairMethod || it.step == DevicesStep.PairNearby }?.pairPlatform
    val nearby by remember(nearbyPlatform) { nearbyPlatform?.let(mobileService::nearby) ?: flowOf(emptyList()) }.collectAsState(initial = emptyList())
    val pairingAttempt = devicesView?.attempt ?: 0
    val qrShown = devicesView?.step == DevicesStep.PairQr
    val qrPairing by remember(qrShown, pairingAttempt) { if (qrShown) mobileService.pairWithQr() else flowOf(null) }.collectAsState(initial = null)
    val cableShown = devicesView?.step == DevicesStep.PairCable
    val cablePairing by remember(cableShown, pairingAttempt) { if (cableShown) mobileService.pairOverCable() else flowOf(null) }.collectAsState(initial = null)
    LaunchedEffect(qrPairing, cablePairing) {
      val added = (qrPairing as? QrPairing.Paired)?.device ?: (cablePairing as? CablePairing.Paired)?.device ?: return@LaunchedEffect
      val panel = view.devices ?: return@LaunchedEffect
      if (panel.step == DevicesStep.PairQr || panel.step == DevicesStep.PairCable) {
        view = view.copy(devices = panel.copy(step = DevicesStep.Paired, paired = added.id))
      }
    }

    /** Lets go of what was open on sessions leaving the tree, closed or archived: menus, and a drag. */
    fun closeMenusOf(closing: Set<SessionId>) {
      view = view.copy(
        sessionMenu = view.sessionMenu?.takeUnless { it in closing },
        renaming = view.renaming?.takeUnless { it in closing },
        namingWorktree = view.namingWorktree?.takeUnless { it in closing },
        // An archived one can come back: it mustn't come back still lifted.
        sessionDrag = view.sessionDrag?.takeUnless { it.sessionId in closing },
      )
    }

    /**
     * Closes [id] and its sub-sessions. If the selected session goes with them, a neighbour takes
     * its place, as when archiving: its parent, else the next or previous session at its level.
     */
    fun close(id: SessionId) {
      val all = sessionService.sessions.value
      val closing = SessionsMapper.subtree(all, id)
      val selected = WorkspaceModelMapper.selectedSession(all, view)
      val next = SessionsMapper.neighbour(all, id)
      sessionService.close(id)
      closeMenusOf(closing)
      // With none left, nothing is selected and the main panel says so.
      if (selected != null && selected.id in closing) view = view.selecting(next ?: selected.id).copy(selectedId = next)
    }

    /** Every session kept, open or archived: a worktree any of them is in isn't left unused. */
    fun everySession(): List<Session> = sessionService.sessions.value + sessionService.archived.value.flatMap { it.sessions }

    /**
     * Whether the app may close [id] by itself now, judged by the services as they are rather than
     * as last drawn: the switch is on, its shell has exited after running for at least
     * [ShortLivedShellMillis], no sub-session is under it, and a question about it wasn't cancelled.
     * A shell that dies at once, like every session restored with a broken shell rc, stays to be read.
     */
    fun closesByItself(id: SessionId): Boolean {
      val all = sessionService.sessions.value
      val started = firstSeen[id] ?: return false
      val ended = exitedAt[id] ?: return false
      return settingsService.settings.value.closeExitedSessions &&
        ended - started >= ShortLivedShellMillis &&
        id !in declined &&
        all.any { it.id == id && it.status == SessionStatus.Exited } &&
        all.none { it.parentId == id }
    }

    /**
     * Closes [id] and its sub-sessions, but first asks whether to delete the worktrees that
     * leaves with no session in them, if there are any. Outside git there are none to ask about,
     * unless the session's programs run in git while its agent works outside.
     * An archived session goes for good with those archived with it, the same way.
     *
     * [byItself] is the app closing a session whose shell exited: closed without asking, a toast
     * says so, since nothing else would; when it asks, the answer is all it says. It goes only if
     * it still [closesByItself], before and after asking git: a sub-session started under it
     * meanwhile, or the switch turned off, leaves it be.
     */
    fun requestClose(id: SessionId, byItself: Boolean = false) {
      if (byItself && !closesByItself(id)) return
      val all = sessionService.sessions.value
      val shelved = sessionService.archived.value.firstOrNull { it.id == id }
      val session = all.firstOrNull { it.id == id } ?: shelved?.session ?: return
      val doomed = shelved?.sessions ?: SessionsMapper.subtree(all, id).let { closing -> all.filter { it.id in closing } }
      val closing = doomed.map { it.id }.toSet()
      fun closeNow() {
        close(id)
        // A warning still up outranks it, as with a copied selection: the warning may be all that reaches you.
        if (byItself && (view.toast == null || !view.toastWarning)) showToast(Res.string.session_exited_closed.asLemonadeCodeString(session.displayName))
      }
      if (doomed.none { it.repositoryRoot != null || it.processDirectory != null }) return closeNow()
      if (!lookingUp.add(id)) return
      closeMenusOf(closing)
      scope.launch {
        val found = try {
          doomed.map { async { sessionService.worktreeOf(it.id) } }.awaitAll()
        } finally {
          lookingUp.remove(id)
        }
        // Gone meanwhile, or no longer where it was asked about: archived, or back from the archive.
        val now = everySession()
        val stillThere = if (shelved != null) sessionService.archived.value.any { it.id == id } else sessionService.sessions.value.any { it.id == id }
        if (!stillThere) return@launch
        // Things may have changed while git was asked: the effect looks again when they do.
        if (byItself && !closesByItself(id)) return@launch
        // A question asked by hand meanwhile stays: this one comes again once it's answered.
        if (byItself && view.closing != null) return@launch
        val unused = ClosingSessions.leftUnused(found, staying = now.filterNot { it.id in closing })
        if (unused.isEmpty()) {
          closeNow()
        } else {
          view = view.closingPopovers().copy(closing = ClosingSession(id, session.displayName, closing.size - 1, unused))
        }
      }
    }

    // Settings › Sessions › Close exited sessions: a session whose shell has exited closes the way
    // closing it by hand does, once no sub-session is left under it, and one question at a time:
    // none while the dialog is up or a lookup runs. Those already exited when it's turned on go too.
    // When each session started and exited is noted whether it's on or off.
    val closeExited = settings.closeExitedSessions
    val asking = view.closing != null || lookingUp.isNotEmpty()
    LaunchedEffect(closeExited, sessions, asking) {
      val now = clock.nowMillis()
      sessions.forEach { session ->
        firstSeen.getOrPut(session.id) { now }
        if (session.status == SessionStatus.Exited) exitedAt.getOrPut(session.id) { now }
      }
      // A session that left, closed or archived, starts afresh if it comes back under the same id.
      val open = sessions.map { it.id }.toSet()
      declined.retainAll(open)
      firstSeen.keys.retainAll(open)
      exitedAt.keys.retainAll(open)
      if (!closeExited || asking) return@LaunchedEffect
      sessionService.sessions.value.firstOrNull { closesByItself(it.id) }?.let { requestClose(it.id, byItself = true) }
    }

    val eventSink: (WorkspaceEvent) -> Unit = remember {
      { event ->
        val current = WorkspaceModelMapper.selectedSession(sessionService.sessions.value, view)
        fun update(transform: (WorkspaceViewState) -> WorkspaceViewState) {
          view = transform(view)
        }
        fun fail(message: LemonadeCodeString) = update { it.copy(error = message) }
        fun updateDevices(transform: (DevicesViewState) -> DevicesViewState) = update { state -> state.devices?.let { state.copy(devices = transform(it)) } ?: state }

        /** The page of [window]'s device, or the Devices panel's when [window] is null. */
        fun pageOf(window: DeviceId?): DevicePageState? = if (window == null) view.devices?.page else view.deviceWindows[window]?.page
        fun updatePage(window: DeviceId?, transform: (DevicePageState) -> DevicePageState) = update { state ->
          if (window == null) {
            val panel = state.devices
            val page = panel?.page
            if (panel == null || page == null) state else state.copy(devices = panel.copy(page = transform(page)))
          } else {
            val open = state.deviceWindows[window]
            if (open == null) state else state.copy(deviceWindows = state.deviceWindows + (window to open.copy(page = transform(open.page))))
          }
        }

        /** [event] on a device's page: in [window], the device's own window, or in the Devices panel when null. */
        fun onPage(window: DeviceId?, event: DevicePageEvent) {
          val page = pageOf(window) ?: return
          val device = page.deviceId
          fun send(action: suspend (DeviceId) -> LemonadeCodeResult<Unit, *>) {
            scope.launch { val _ = action(device) }
          }
          when (event) {
            is WorkspaceEvent.SetDeviceTab -> updatePage(window) { it.copy(tab = event.tab) }
            is WorkspaceEvent.TapDevice -> send { mobileService.tap(it, event.x, event.y) }
            is WorkspaceEvent.SwipeDevice -> send { mobileService.swipe(it, event.fromX, event.fromY, event.toX, event.toY, event.durationMillis) }
            WorkspaceEvent.PressDeviceBack -> send { mobileService.press(it, DeviceButton.Back) }
            WorkspaceEvent.PressDeviceHome -> send { mobileService.press(it, DeviceButton.Home) }
            WorkspaceEvent.RotateDevice -> send { mobileService.rotate(it) }
            is WorkspaceEvent.TypeOnDevice -> send { mobileService.type(it, event.text) }
            is WorkspaceEvent.PressDeviceKey -> send { mobileService.key(it, event.key.toDomain()) }
            WorkspaceEvent.ToggleDeviceKeyboard -> updatePage(window) { it.copy(keyboard = !it.keyboard) }
            WorkspaceEvent.ScreenshotToSession -> if (current != null) {
              scope.launch {
                when (val shot = mobileService.screenshot(device)) {
                  is LemonadeCodeResult.Success -> when (val pasted = sessionService.paste(current.id, quotedPath(shot.value) + " ")) {
                    is LemonadeCodeResult.Success -> showToast(Res.string.screenshot_attached.asLemonadeCodeString(current.displayName))
                    is LemonadeCodeResult.Failure -> fail(ErrorMessages.of(pasted.error))
                  }
                  is LemonadeCodeResult.Failure -> fail(Res.string.screenshot_failed.asLemonadeCodeString(DevicesMapper.errorText(shot.error)))
                }
              }
            }
            WorkspaceEvent.ToggleScreenRecording -> if (mobileService.recordings.value[device] is ScreenRecording.Recording) {
              // How it ended shows once it has.
              scope.launch { val _ = mobileService.stopRecording(device) }
            } else {
              // What size to record at is asked each time.
              updatePage(window) { it.copy(recordingChoiceOpen = !it.recordingChoiceOpen) }
            }
            is WorkspaceEvent.StartScreenRecording -> {
              val resolution = event.resolution.toDomain()
              update { it.closingRecordingChoices(setOf(device)).copy(lastRecording = resolution) }
              scope.launch {
                when (val started = mobileService.startRecording(device, resolution)) {
                  is LemonadeCodeResult.Success -> Unit
                  is LemonadeCodeResult.Failure -> fail(DevicesMapper.errorText(started.error))
                }
              }
            }
            WorkspaceEvent.DismissRecordingChoice -> updatePage(window) { it.copy(recordingChoiceOpen = false) }
            WorkspaceEvent.DismissSavedRecording -> mobileService.dismissRecording(device)
            is WorkspaceEvent.SetLogFilter -> updatePage(window) { it.copy(logFilter = event.filter) }
            WorkspaceEvent.ToggleLogSearch -> updatePage(window) { it.copy(logSearch = !it.logSearch, logQuery = if (it.logSearch) "" else it.logQuery) }
            is WorkspaceEvent.SetLogQuery -> updatePage(window) { it.copy(logQuery = event.query) }
            WorkspaceEvent.ClearLogs -> {
              mobileService.clearLogs(device)
              updatePage(window) { it.copy(logsCleared = true, pausedAt = null) }
            }
            WorkspaceEvent.ToggleLogsPaused -> updatePage(window) { shown ->
              if (shown.pausedAt != null) shown.copy(pausedAt = null) else shown.copy(pausedAt = deviceLogs[device]?.lines?.lastOrNull()?.sequence ?: -1L)
            }
            WorkspaceEvent.SendLogErrors -> {
              val logs = deviceLogs[device]
              val named = mobileService.devices.value.firstOrNull { it.id == device }
              val errors = DevicesMapper.shownErrors(logs, page)
              if (named != null && current != null && errors.isNotEmpty()) {
                when (val pasted = sessionService.paste(current.id, errorReport(named.name, logs?.source.orEmpty(), errors))) {
                  is LemonadeCodeResult.Success -> showToast(Res.plurals.logs_errors_sent.asLemonadeCodeString(errors.size, errors.size, current.displayName))
                  is LemonadeCodeResult.Failure -> fail(ErrorMessages.of(pasted.error))
                }
              }
            }
            WorkspaceEvent.ToggleLogApps -> updatePage(window) { it.copy(logAppsOpen = !it.logAppsOpen) }
            WorkspaceEvent.DismissLogApps -> updatePage(window) { it.copy(logAppsOpen = false) }
            WorkspaceEvent.FollowAppInFront -> updatePage(window) { it.showingLogsOf(LogPackages.AppInFront).copy(logAppsOpen = false) }
            WorkspaceEvent.ShowAllApps -> updatePage(window) { it.showingLogsOf(LogPackages.All).copy(logAppsOpen = false) }
            is WorkspaceEvent.ToggleLogApp -> updatePage(window) { shown ->
              val ticked = (shown.logPackages as? LogPackages.Only)?.packages.orEmpty()
              shown.showingLogsOf(LogPackages.Only(if (event.packageName in ticked) ticked - event.packageName else ticked + event.packageName))
            }
          }
        }
        fun fileOf(path: String?): FileDiff? = (review?.diff as? DiffState.Ready)?.snapshot?.files?.firstOrNull { it.path == path }
        fun commented(path: String): Boolean = review?.comments.orEmpty().any { it.filePath == path }
        fun sessionOf(id: String): Session? = sessionService.sessions.value.firstOrNull { it.id.value == id }

        /** Where [id] is among its siblings, from 0. */
        fun siblingIndex(id: SessionId): Int = SessionOrder.siblings(sessionService.sessions.value, id).indexOfFirst { it.id == id }

        /** Moves [id], with its sub-sessions, to [index] among its siblings; nothing past either end or where it is. */
        fun moveSession(id: SessionId, index: Int) {
          val siblings = SessionOrder.siblings(sessionService.sessions.value, id)
          if (index !in siblings.indices || siblings[index].id == id) return
          // With none picked, the first session shows: it stays the one shown, wherever it goes.
          if (view.selectedId == null && current != null) update { it.copy(selectedId = current.id) }
          sessionService.move(id, index)
        }

        /**
         * Puts [session] and its sub-sessions away under Archived. If the selected session goes with
         * them, a neighbour takes its place: its parent, else the next or previous session at its level.
         */
        fun archive(session: Session) {
          val all = sessionService.sessions.value
          val going = SessionsMapper.subtree(all, session.id)
          val selected = WorkspaceModelMapper.selectedSession(all, view)
          val next = SessionsMapper.neighbour(all, session.id)
          sessionService.archive(session.id)
          closeMenusOf(going)
          // With none left, nothing is selected and the main panel says so.
          if (selected != null && selected.id in going) update { it.selecting(next ?: selected.id).copy(selectedId = next) }
          showToast(Res.string.session_archived.asLemonadeCodeString(session.displayName))
        }

        /**
         * Brings [id] back from the archive and selects it, saying so when some of it stayed archived
         * or a folder had gone.
         */
        fun restore(id: SessionId) {
          val archive = sessionService.archived.value.firstOrNull { it.id == id } ?: return
          if (id in view.restoring) return
          // Its rows hide until it's done, so what's left of it part way can't be restored, or deleted, twice.
          val ids = archive.sessions.map { it.id }.toSet()
          update { it.copy(restoring = it.restoring + ids) }
          scope.launch {
            val back = try {
              sessionService.unarchive(id)
            } finally {
              update { it.copy(restoring = it.restoring - ids) }
            }
            when (back) {
              is LemonadeCodeResult.Success -> {
                if (sessionService.sessions.value.any { it.id == back.value.id }) {
                  update { it.selecting(back.value.id).copy(view = WorkspaceView.Terminal) }
                }
                val stayed = back.value.stillArchived.size
                val missing = back.value.missingFolders
                val single = missing.entries.singleOrNull()
                when {
                  // The one that matters more: those sessions are still archived.
                  stayed > 0 -> fail(Res.plurals.archived_some_stayed.asLemonadeCodeString(stayed, stayed))
                  single != null -> {
                    val name = sessionService.sessions.value.firstOrNull { it.id == single.key }?.displayName ?: single.key.value
                    fail(Res.string.archived_restored_at_home.asLemonadeCodeString(name, abbreviateHome(single.value, homeDirectory.path)))
                  }
                  missing.size > 1 -> fail(Res.plurals.archived_restored_at_home_many.asLemonadeCodeString(missing.size, missing.size))
                }
              }
              is LemonadeCodeResult.Failure -> fail(
                if (back.error == SessionError.ParentArchived) {
                  Res.string.archived_parent_archived.asLemonadeCodeString(archive.session.displayName)
                } else {
                  ErrorMessages.of(back.error, homeDirectory.path)
                },
              )
            }
          }
        }

        /**
         * Deletes [worktrees], once the sessions in them have closed. Only those the dialog said had
         * changes are forced; any that changed since stay, and say why.
         */
        fun deleteWorktrees(worktrees: List<LinkedWorktree>) {
          // Again: a session may have moved into one while the dialog was open.
          val unused = ClosingSessions.leftUnused(worktrees, staying = everySession())
          if (unused.isEmpty()) return
          scope.launch {
            val deleted = unused.filter { worktree ->
              when (val removed = sessionService.removeWorktree(worktree, force = worktree.hasChanges)) {
                is LemonadeCodeResult.Success -> true
                is LemonadeCodeResult.Failure -> {
                  fail(ErrorMessages.of(removed.error, homeDirectory.path))
                  false
                }
              }
            }
            when {
              deleted.size == 1 -> showToast(Res.string.worktree_deleted.asLemonadeCodeString(abbreviateHome(deleted.single().path, homeDirectory.path)))
              deleted.size > 1 -> showToast(Res.plurals.worktrees_deleted.asLemonadeCodeString(deleted.size, deleted.size))
            }
          }
        }

        /**
         * Starts a sub-session of [parentId], a new worktree on [branch] when given, and selects it.
         * Nothing happens while another is on its way, or for a branch that can't be used.
         */
        fun startSubSession(parentId: SessionId, location: SubSessionLocation, branch: String?) {
          if (view.startingSubSession || (branch != null && !WorkspaceModelMapper.canUseWorktreeBranch(branch, view.takenBranch))) return
          update { it.copy(startingSubSession = true) }
          scope.launch {
            settingsService.update { it.copy(subSessionLocation = location) }
            val started = sessionService.startSubSession(parentId, location, branch = branch)
            update { it.copy(startingSubSession = false) }
            when (started) {
              is LemonadeCodeResult.Success -> update {
                it.selecting(started.value).copy(subSessionMenu = null, worktreeBranch = null, namingWorktree = null, view = WorkspaceView.Terminal)
              }
              is LemonadeCodeResult.Failure -> when (val error = started.error) {
                // Said under the field, which stays open for another name.
                is SessionError.BranchExists -> update { it.copy(takenBranch = error.branch) }
                else -> fail(ErrorMessages.of(error))
              }
            }
          }
        }

        /** Looks again at what the tools have, keeping what's ticked that can still come over. */
        fun scanImports() {
          val attempt = (view.imports?.attempt ?: 0) + 1
          update { it.copy(imports = ImportViewState(ticked = it.imports?.ticked.orEmpty(), attempt = attempt)) }
          scope.launch {
            val scans = sessionImports.scan()
            update { state ->
              val imports = state.imports?.takeIf { it.attempt == attempt } ?: return@update state
              val found = imports.copy(scans = scans)
              state.copy(imports = found.copy(ticked = found.ticked.intersect(found.importable.map { it.key }.toSet())))
            }
          }
        }

        /** Opens the ticked sessions, then closes settings on the first of them. */
        fun importTicked() {
          val imports = view.imports ?: return
          val picked = imports.picked
          if (imports.importing || picked.isEmpty()) return
          update { it.copy(imports = imports.copy(importing = true)) }
          scope.launch {
            val imported = safeSuspendRunCatching { sessionImports.import(picked) }
            val result = imported.getOrNull()
            val first = result?.opened?.firstOrNull()
            if (first != null) {
              update { it.closingPopovers().copy(imports = null).selecting(first).copy(view = WorkspaceView.Terminal) }
              showToast(Res.plurals.import_done.asLemonadeCodeString(result.opened.size))
            } else {
              // Nothing opened: the page stays, freed, and looks again at what changed since.
              scanImports()
            }
            when {
              result == null -> fail(Res.string.import_interrupted.asLemonadeCodeString())
              result.failed.isNotEmpty() -> fail(Res.plurals.import_some_failed.asLemonadeCodeString(result.failed.size))
            }
          }
        }

        when (event) {
          is WorkspaceEvent.ToggleSessionsPanel -> if (event.narrowLayout) {
            update { it.copy(drawerOpen = !it.drawerOpen) }
          } else {
            scope.launch { settingsService.update { it.copy(sidebarExpanded = !it.sidebarExpanded) } }
          }
          WorkspaceEvent.CloseDrawer -> update { it.copy(drawerOpen = false) }
          is WorkspaceEvent.ResizeSessionsSidebar -> {
            val width = WorkspaceModelMapper.clampSidebarWidth(event.width)
            scope.launch { settingsService.update { it.copy(sidebarWidth = width) } }
          }
          is WorkspaceEvent.ResizeDevicesPanel -> {
            val width = DevicesMapper.clampPanelWidth(event.width)
            val wide = DevicesMapper.isWide(view, mobileDevices, settings.devicesLayout)
            scope.launch { settingsService.update { if (wide) it.copy(devicesPanelWideWidth = width) else it.copy(devicesPanelWidth = width) } }
          }
          is WorkspaceEvent.SelectSession -> update { it.selecting(SessionId(event.sessionId)) }
          is WorkspaceEvent.ToggleSessionFold -> update {
            val id = SessionId(event.sessionId)
            it.copy(folded = if (id in it.folded) it.folded - id else it.folded + id)
          }
          WorkspaceEvent.CloseSelectedSession -> current?.let { requestClose(it.id) }
          is WorkspaceEvent.CloseSession -> requestClose(SessionId(event.sessionId))
          is WorkspaceEvent.ConfirmCloseSession -> view.closing?.let { closing ->
            // The sessions go first, so no shell is left in a folder about to be deleted. They also go
            // before the dialog: where each state write is composed on its own, as in the tests, the
            // other order lets closing exited sessions see this one still exited with no dialog up,
            // and ask again. The app composes both writes in one frame, where the order doesn't matter.
            close(closing.sessionId)
            update { it.copy(closing = null) }
            if (event.deleteWorktrees) deleteWorktrees(closing.worktrees)
          }
          WorkspaceEvent.CancelCloseSession -> {
            // Kept while exited with closing exited sessions on: it leaves this one be from now on.
            // Cancelled with it off, it's a hand close like any other, and turning it on still closes it.
            val keptExited = settingsService.settings.value.closeExitedSessions &&
              sessionService.sessions.value.any { it.id == view.closing?.sessionId && it.status == SessionStatus.Exited }
            if (keptExited) view.closing?.sessionId?.let(declined::add)
            update { it.copy(closing = null) }
          }

          is WorkspaceEvent.OpenSessionMenu -> sessionOf(event.sessionId)?.let { session ->
            update { it.closingPopovers().copy(sessionMenu = session.id) }
          }
          WorkspaceEvent.DismissSessionMenu -> update { it.copy(sessionMenu = null, renaming = null, namingWorktree = null, worktreeBranch = null) }
          is WorkspaceEvent.CreateSubSessionFrom -> sessionOf(event.sessionId)?.let { parent ->
            val location = event.location.toDomain()
            val naming = view.namingWorktree == parent.id && location == SubSessionLocation.NewWorktree
            // The branch field stays open until the worktree exists, to say what was wrong with the name.
            if (!naming) update { it.copy(sessionMenu = null) }
            startSubSession(parent.id, location, branch = view.worktreeBranch.takeIf { naming })
          }
          // The menu stays open around the branch field, where it was.
          is WorkspaceEvent.StartNamingWorktree -> sessionOf(event.sessionId)?.takeIf { it.repositoryRoot != null }?.let { session ->
            update { it.closingPopovers().copy(sessionMenu = session.id, namingWorktree = session.id, worktreeBranch = sessionService.suggestWorktreeBranch()) }
          }
          is WorkspaceEvent.SetWorktreeBranch -> update { if (it.worktreeBranch != null) it.copy(worktreeBranch = event.name) else it }
          // The menu stays open around the name field, where it was.
          is WorkspaceEvent.StartRenamingSession -> sessionOf(event.sessionId)?.let { session ->
            update { it.closingPopovers().copy(sessionMenu = session.id, renaming = session.id) }
          }
          is WorkspaceEvent.RenameSession -> {
            val session = sessionOf(event.sessionId)
            // Only while the field is open: a second Enter, or one after Esc, renames nothing.
            if (session != null && view.renaming == session.id) {
              update { it.copy(renaming = null, sessionMenu = null) }
              // The automatic name, typed back in, means following the folder again.
              val custom = event.name.trim().ifEmpty { null }?.takeUnless { it == session.name }
              if (custom != session.customName) sessionService.rename(session.id, custom)
            }
          }
          WorkspaceEvent.CancelRenamingSession -> update { it.copy(renaming = null, sessionMenu = null) }
          is WorkspaceEvent.CopiedSessionPath -> showToast(Res.string.session_path_copied.asLemonadeCodeString(event.path)) {
            it.copy(sessionMenu = null, renaming = null)
          }
          // No toast: the file manager coming up says it worked.
          is WorkspaceEvent.OpenSessionFolder -> {
            update { it.copy(sessionMenu = null, renaming = null) }
            scope.launch {
              if (!folderOpener.open(event.path)) {
                fail(Res.string.error_folder_missing.asLemonadeCodeString(abbreviateHome(event.path, homeDirectory.path)))
              }
            }
          }
          is WorkspaceEvent.ArchiveSession -> sessionOf(event.sessionId)?.let(::archive)
          WorkspaceEvent.ToggleArchivedSessions -> update { it.copy(archivedOpen = !it.archivedOpen) }
          is WorkspaceEvent.RestoreArchivedSession -> restore(SessionId(event.sessionId))
          is WorkspaceEvent.DeleteArchivedSession -> {
            val id = SessionId(event.sessionId)
            if (id !in view.restoring && sessionService.archived.value.any { it.id == id }) requestClose(id)
          }

          // Found by id: its status or folder may have changed since it was read.
          is WorkspaceEvent.StartSessionDrag -> sessionOf(event.sessionId)?.let { session ->
            update { it.closingPopovers().copy(renaming = null, sessionDrag = SessionDrag(session.id, siblingIndex(session.id))) }
          }
          is WorkspaceEvent.DragSession -> update { state ->
            val drag = state.sessionDrag?.takeIf { it.sessionId.value == event.sessionId }
            if (drag == null) state else state.copy(sessionDrag = drag.copy(index = event.index))
          }
          is WorkspaceEvent.DropSession -> {
            val drag = view.sessionDrag?.takeIf { it.sessionId.value == event.sessionId }
            update { it.copy(sessionDrag = null) }
            if (drag != null) moveSession(drag.sessionId, drag.index)
          }
          WorkspaceEvent.CancelSessionDrag -> update { it.copy(sessionDrag = null) }
          // Declared on the row as accessibility actions; a menu open on it stays open as it moves.
          is WorkspaceEvent.MoveSessionUp -> sessionOf(event.sessionId)?.let { moveSession(it.id, siblingIndex(it.id) - 1) }
          is WorkspaceEvent.MoveSessionDown -> sessionOf(event.sessionId)?.let { moveSession(it.id, siblingIndex(it.id) + 1) }

          WorkspaceEvent.NewSession -> scope.launch {
            when (val opened = sessionService.openTerminal()) {
              is LemonadeCodeResult.Success -> update { it.selecting(opened.value).copy(view = WorkspaceView.Terminal) }
              is LemonadeCodeResult.Failure -> fail(ErrorMessages.of(opened.error))
            }
          }

          WorkspaceEvent.ToggleSettings -> update {
            if (it.settingsOpen) it.copy(settingsOpen = false) else it.closingPopovers().copy(settingsOpen = true, settingsPage = SettingsPage.List)
          }
          WorkspaceEvent.DismissSettings -> update { it.copy(settingsOpen = false) }
          is WorkspaceEvent.OpenSettingsPage -> {
            update { it.copy(settingsOpen = true, settingsPage = event.page) }
            if (event.page == SettingsPage.ImportSessions) scanImports()
          }
          // One step at a time: Language to General, General to the list, the list closes.
          WorkspaceEvent.SettingsBack -> update { state -> state.settingsPage.parent?.let { state.copy(settingsPage = it) } ?: state.copy(settingsOpen = false) }
          is WorkspaceEvent.SetTheme -> scope.launch { settingsService.update { it.copy(theme = event.theme.toPreference()) } }
          is WorkspaceEvent.SetLanguage -> scope.launch { settingsService.update { it.copy(language = event.language.toDomain()) } }
          is WorkspaceEvent.SetKeepAwake -> scope.launch { settingsService.update { it.copy(keepAwake = event.enabled) } }
          is WorkspaceEvent.SetStatusSounds -> scope.launch { settingsService.update { it.copy(statusSounds = event.enabled) } }
          is WorkspaceEvent.PlayStatusSound -> soundPlayer.play(
            when (event.sound) {
              StatusSound.Finished -> Chime.Ding
              StatusSound.NeedsInput -> Chime.DoubleDing
            },
          )
          is WorkspaceEvent.SetAnimations -> scope.launch { settingsService.update { it.copy(animations = event.enabled) } }
          is WorkspaceEvent.SetCopyOnSelect -> scope.launch { settingsService.update { it.copy(copyOnSelect = event.enabled) } }
          is WorkspaceEvent.SetCloseExitedSessions -> scope.launch { settingsService.update { it.copy(closeExitedSessions = event.enabled) } }
          // A warning still up outranks it: every selection sends this, and the warning may be all that reaches you.
          WorkspaceEvent.CopiedTerminalSelection -> if (view.toast == null || !view.toastWarning) showToast(Res.string.terminal_selection_copied.asLemonadeCodeString())
          is WorkspaceEvent.SetMobilePlugin -> {
            if (!event.enabled) update { it.copy(devices = null, deviceWindows = emptyMap()) }
            scope.launch { settingsService.update { it.copy(mobilePlugin = event.enabled) } }
          }

          WorkspaceEvent.CheckForUpdates -> scope.launch { updateService.check() }
          // The Updates page stays open to show the download's progress.
          WorkspaceEvent.InstallUpdate -> updateService.install()
          WorkspaceEvent.RestartToUpdate -> updateService.restart()

          is WorkspaceEvent.ToggleImportSession -> update { state ->
            val imports = state.imports
            when {
              imports == null || imports.importing -> state
              event.key in imports.ticked -> state.copy(imports = imports.copy(ticked = imports.ticked - event.key))
              imports.importable.any { it.key == event.key } -> state.copy(imports = imports.copy(ticked = imports.ticked + event.key))
              else -> state
            }
          }
          is WorkspaceEvent.TickAllImports -> update { state ->
            val imports = state.imports?.takeUnless { it.importing } ?: return@update state
            val keys = imports.scans.orEmpty()
              .filter { it.source.id == event.sourceId }
              .filterIsInstance<SourceScan.Found>()
              .flatMap { it.sessions }
              .filter { it.blocked == null }
              .map { it.key }
              .toSet()
            state.copy(imports = imports.copy(ticked = if (event.ticked) imports.ticked + keys else imports.ticked - keys))
          }
          WorkspaceEvent.ImportSessions -> importTicked()

          WorkspaceEvent.ToggleDevices -> update { state ->
            when {
              state.devices == null -> state.closingPopovers().copy(devices = DevicesViewState())
              state.devicesWindow == DevicesWindow.Separate -> state.copy(devicesFocusRequest = state.devicesFocusRequest + 1)
              else -> state.copy(devices = null)
            }
          }
          WorkspaceEvent.OpenDevices -> update { state ->
            val panel = (state.devices ?: DevicesViewState()).copy(step = DevicesStep.List)
            state.closingPopovers().copy(devices = panel, devicesFocusRequest = state.devicesFocusRequest + 1)
          }
          WorkspaceEvent.CloseDevices -> update { it.copy(devices = null) }
          WorkspaceEvent.DevicesBack -> updateDevices { panel ->
            val back = when (panel.step) {
              DevicesStep.List, DevicesStep.Device, DevicesStep.PairPlatform, DevicesStep.Paired -> DevicesStep.List
              DevicesStep.PairMethod -> DevicesStep.PairPlatform
              DevicesStep.PairQr, DevicesStep.PairCode, DevicesStep.PairNearby, DevicesStep.PairCable -> DevicesStep.PairMethod
            }
            panel.copy(step = back, page = panel.page?.copy(keyboard = false), pairError = null, pairing = false, connecting = null)
          }
          is WorkspaceEvent.MoveDevices -> update { it.copy(devicesWindow = event.window) }
          is WorkspaceEvent.SetDevicesLayout -> scope.launch {
            settingsService.update { it.copy(devicesLayout = if (event.layout == DevicesLayoutOption.Tabs) DevicesLayout.Tabs else DevicesLayout.SideBySide) }
          }
          is WorkspaceEvent.SelectDevice -> {
            val id = DeviceId(event.deviceId)
            val window = view.deviceWindows[id]
            if (window != null) {
              // Already in a window of its own: that window comes forward and the panel stays put.
              update { it.copy(deviceWindows = it.deviceWindows + (id to window.copy(focusRequest = window.focusRequest + 1))) }
            } else {
              // The tab and the level filter carry over from the last device; the rest starts over.
              updateDevices { panel ->
                val last = panel.page
                panel.copy(step = DevicesStep.Device, page = DevicePageState(id, tab = last?.tab ?: DeviceTab.Screen, logFilter = last?.logFilter ?: LogFilter.All))
              }
            }
          }
          is WorkspaceEvent.ToggleDeviceWindow -> update { state ->
            val id = DeviceId(event.deviceId)
            if (id in state.deviceWindows) {
              state.copy(deviceWindows = state.deviceWindows - id)
            } else {
              // The window starts on a page of its own, and a panel showing the device goes back to the list.
              val panel = state.devices?.let { if (it.step == DevicesStep.Device && it.page?.deviceId == id) it.copy(step = DevicesStep.List) else it }
              state.copy(devices = panel, deviceWindows = state.deviceWindows + (id to DeviceWindowState(DevicePageState(id))))
            }
          }
          is WorkspaceEvent.CloseDeviceWindow -> update { it.copy(deviceWindows = it.deviceWindows - DeviceId(event.deviceId)) }
          is WorkspaceEvent.InDeviceWindow -> onPage(DeviceId(event.deviceId), event.event)
          is DevicePageEvent -> onPage(window = null, event = event)
          is WorkspaceEvent.DisconnectDevice -> {
            val device = mobileService.devices.value.firstOrNull { it.id.value == event.deviceId }
            if (device != null) {
              scope.launch {
                when (val dropped = mobileService.disconnect(device.id)) {
                  is LemonadeCodeResult.Success -> {
                    // Only a panel showing this device goes back to the list; it may have been dropped from its own window.
                    update { state -> if (state.panelPage?.deviceId == device.id) state.copy(devices = state.devices?.copy(step = DevicesStep.List)) else state }
                    showToast(Res.string.devices_disconnected.asLemonadeCodeString(device.name))
                  }
                  is LemonadeCodeResult.Failure -> fail(DevicesMapper.errorText(dropped.error))
                }
              }
            }
          }
          WorkspaceEvent.StartPairing -> updateDevices { DevicesViewState(step = DevicesStep.PairPlatform, attempt = it.attempt) }
          is WorkspaceEvent.ChoosePairingPlatform -> updateDevices { it.copy(step = DevicesStep.PairMethod, pairPlatform = event.platform.toDomain(), pairError = null) }
          is WorkspaceEvent.ChoosePairingMethod -> updateDevices { panel ->
            val step = when (event.method) {
              PairingMethod.QrCode -> DevicesStep.PairQr
              PairingMethod.PairingCode -> DevicesStep.PairCode
              PairingMethod.Nearby -> DevicesStep.PairNearby
              PairingMethod.Cable -> DevicesStep.PairCable
            }
            panel.copy(step = step, attempt = panel.attempt + 1, pairError = null, pairing = false, connecting = null)
          }
          is WorkspaceEvent.SetPairingAddress -> updateDevices { it.copy(pairAddress = event.address, pairError = null) }
          is WorkspaceEvent.SetPairingCode -> updateDevices { it.copy(pairCode = event.code.filter(Char::isDigit).take(6), pairError = null) }
          WorkspaceEvent.PairWithCode -> {
            val panel = view.devices
            if (panel != null && !panel.pairing && DevicesMapper.canPairWithCode(panel.pairAddress, panel.pairCode)) {
              updateDevices { it.copy(pairing = true, pairError = null) }
              scope.launch {
                val paired = mobileService.pairWithCode(panel.pairAddress.trim(), panel.pairCode.trim())
                updateDevices { it.afterPairing(paired) }
              }
            }
          }
          is WorkspaceEvent.ConnectNearby -> {
            val found = nearby.firstOrNull { it.address == event.address }
            when {
              found == null -> Unit
              found.kind == NearbyKind.AwaitingCode -> updateDevices { it.copy(step = DevicesStep.PairCode, pairAddress = found.address, pairCode = "", pairError = null) }
              else -> {
                updateDevices { it.copy(connecting = found.address, pairError = null) }
                scope.launch {
                  val connected = mobileService.connect(found)
                  updateDevices { it.afterPairing(connected).copy(connecting = null) }
                }
              }
            }
          }
          WorkspaceEvent.OpenPairedDevice -> update { state ->
            val panel = state.devices ?: return@update state
            val paired = panel.paired
            val window = paired?.let { state.deviceWindows[it] }
            when {
              paired == null -> state.copy(devices = panel.copy(step = DevicesStep.List))
              // Paired again while in a window of its own: that window comes forward, as picking it in the list does.
              window != null -> state.copy(
                devices = panel.copy(step = DevicesStep.List),
                deviceWindows = state.deviceWindows + (paired to window.copy(focusRequest = window.focusRequest + 1)),
              )
              else -> state.copy(devices = panel.copy(step = DevicesStep.Device, page = DevicePageState(paired, logFilter = panel.page?.logFilter ?: LogFilter.All)))
            }
          }

          WorkspaceEvent.OpenParentSession -> current?.parentId?.let { parent -> update { it.selecting(parent) } }
          WorkspaceEvent.ToggleNewSubSessionMenu -> update {
            if (it.subSessionMenu != null) {
              it.copy(subSessionMenu = null, worktreeBranch = null)
            } else {
              val remembered = settingsService.settings.value.subSessionLocation
              val location = if (current?.repositoryRoot == null) SubSessionLocation.SameFolder else remembered
              it.closingPopovers().copy(subSessionMenu = location, worktreeBranch = sessionService.suggestWorktreeBranch())
            }
          }
          WorkspaceEvent.DismissNewSubSessionMenu -> update { it.copy(subSessionMenu = null, worktreeBranch = null) }
          is WorkspaceEvent.SetSubSessionLocation -> update { if (it.subSessionMenu != null) it.copy(subSessionMenu = event.location.toDomain()) else it }
          WorkspaceEvent.CreateSubSession -> {
            val location = view.subSessionMenu
            if (current != null && location != null) {
              startSubSession(current.id, location, branch = view.worktreeBranch.takeIf { location == SubSessionLocation.NewWorktree })
            }
          }
          is WorkspaceEvent.SelectView -> {
            val refresh = event.view == WorkspaceView.Diff && current != null
            // Before the view changes: the other order can read every open preview twice.
            if (refresh) previewGeneration++
            update { it.copy(view = event.view, previewOpen = false, dragging = null) }
            if (refresh && current != null) scope.launch { reviewService.refresh(current.id) }
          }

          WorkspaceEvent.RefreshDiff -> current?.let {
            previewGeneration++
            scope.launch { reviewService.refresh(it.id) }
          }
          WorkspaceEvent.ToggleDiffBasePicker -> update { if (it.basePickerOpen) it.copy(basePickerOpen = false) else it.closingPopovers().copy(basePickerOpen = true) }
          WorkspaceEvent.DismissDiffBasePicker -> update { it.copy(basePickerOpen = false) }
          is WorkspaceEvent.ShowFileList -> update { it.copy(fileList = event.shown) }
          is WorkspaceEvent.RevealFile -> update { it.copy(fileExpansion = it.fileExpansion + (event.fileId to true)) }
          is WorkspaceEvent.CompareWith -> {
            update { it.copy(basePickerOpen = false, dragging = null) }
            current?.let {
              previewGeneration++
              scope.launch { reviewService.compareWith(it.id, event.branch) }
            }
          }
          is WorkspaceEvent.ToggleFileExpanded -> {
            val file = fileOf(event.fileId)
            if (file != null) {
              update { state ->
                val expand = !DiffMapper.isBodyVisible(file, state, commented(file.path))
                // A binary file has nothing to show but its preview, so opening it shows that.
                val choices = if (expand && file.isBinary && file.previewKind != null) state.previewChoices + (file.path to true) else state.previewChoices
                state.copy(fileExpansion = state.fileExpansion + (file.path to expand), previewChoices = choices)
              }
            }
          }
          is WorkspaceEvent.ToggleFilePreview -> {
            val file = fileOf(event.fileId)
            if (file?.previewKind != null) {
              update { state ->
                if (DiffMapper.isShowingPreview(file, state, commented(file.path))) {
                  state.copy(previewChoices = state.previewChoices + (file.path to false))
                } else {
                  val composer = state.composer?.takeUnless { it.range.filePath == file.path }
                  state.copy(
                    previewChoices = state.previewChoices + (file.path to true),
                    fileExpansion = state.fileExpansion + (file.path to true),
                    composer = composer,
                  )
                }
              }
            }
          }
          is WorkspaceEvent.SetPreviewLayout -> update { it.copy(previewLayouts = it.previewLayouts + (event.fileId to event.layout)) }
          is WorkspaceEvent.ToggleFullFile -> update {
            val full = if (event.fileId in it.fullFiles) it.fullFiles - event.fileId else it.fullFiles + event.fileId
            it.copy(fullFiles = full, fileExpansion = it.fileExpansion + (event.fileId to true))
          }
          is WorkspaceEvent.ShowFullFile -> update { it.copy(fullFiles = it.fullFiles + event.fileId) }
          is WorkspaceEvent.CopiedFilePath -> showToast(Res.string.file_path_copied.asLemonadeCodeString(event.path))

          is WorkspaceEvent.StartCommentRange -> update { it.copy(dragging = LineRange(event.fileId, event.lineIndex, event.lineIndex)) }
          is WorkspaceEvent.DragCommentRange -> update { state ->
            state.copy(dragging = state.dragging?.takeIf { it.filePath == event.fileId }?.copy(focusIndex = event.lineIndex) ?: state.dragging)
          }
          WorkspaceEvent.EndCommentRange -> update { state ->
            val range = state.dragging ?: return@update state
            val normalized = LineRange(range.filePath, range.first, range.last)
            val keep = state.composer?.takeIf { it.range == normalized }?.draft.orEmpty()
            state.copy(dragging = null, composer = Composer(normalized, keep))
          }
          is WorkspaceEvent.ExtendCommentRange -> update { state ->
            val composer = state.composer?.takeIf { it.range.filePath == event.fileId }
            if (composer == null) {
              state.copy(composer = Composer(LineRange(event.fileId, event.lineIndex, event.lineIndex), ""))
            } else {
              val range = LineRange(event.fileId, minOf(composer.range.first, event.lineIndex), maxOf(composer.range.last, event.lineIndex))
              state.copy(composer = composer.copy(range = range))
            }
          }
          is WorkspaceEvent.UpdateCommentDraft -> update { state -> state.copy(composer = state.composer?.copy(draft = event.text)) }
          WorkspaceEvent.CancelComment -> update { it.copy(composer = null) }
          WorkspaceEvent.AddComment -> {
            val composer = view.composer
            val file = fileOf(composer?.range?.filePath)
            if (current != null && composer != null && file != null && composer.draft.isNotBlank()) {
              val _ = reviewService.addComment(
                current.id,
                NewComment(
                  filePath = file.path,
                  start = DiffMapper.anchorOf(file.lines[composer.range.first]),
                  end = DiffMapper.anchorOf(file.lines[composer.range.last]),
                  body = composer.draft,
                ),
              )
              update { it.copy(composer = null) }
            }
          }
          is WorkspaceEvent.DeleteComment -> current?.let { reviewService.deleteComment(it.id, CommentId(event.commentId)) }

          WorkspaceEvent.TogglePreview -> update { it.copy(previewOpen = !it.previewOpen) }
          WorkspaceEvent.SendToSession -> current?.let { session ->
            scope.launch {
              when (val sent = reviewService.sendToSession(session.id)) {
                is LemonadeCodeResult.Success -> update { it.copy(view = WorkspaceView.Terminal, previewOpen = false, composer = null) }
                is LemonadeCodeResult.Failure -> ErrorMessages.of(sent.error)?.let(::fail)
              }
            }
          }
          WorkspaceEvent.SendToNewSubSession -> current?.let { session ->
            scope.launch {
              when (val started = reviewService.sendToNewSubSession(session.id)) {
                is LemonadeCodeResult.Success -> update { it.selecting(started.value).copy(view = WorkspaceView.Terminal) }
                is LemonadeCodeResult.Failure -> ErrorMessages.of(started.error)?.let(::fail)
              }
            }
          }
          WorkspaceEvent.DismissError -> update { it.copy(error = null) }
        }
      }
    }

    // Planning looks at the disk for a worktree's folder, so it runs only while the panel or a
    // menu's branch field shows the plan, not on every draw. Closing, the panel shows its last one.
    val subSessionPlan = view.subSessionMenu?.let { location -> selectedId?.let { sessionService.planSubSession(it, location, branch = view.worktreeBranch) } }
    val input = WorkspaceInput(
      sessions = sessions,
      review = review,
      settings = settings,
      view = view,
      subSessionPlan = subSessionPlan,
      menuWorktreePlan = view.namingWorktree?.let { sessionService.planSubSession(it, SubSessionLocation.NewWorktree, branch = view.worktreeBranch) },
      pendingMessage = if (view.previewOpen) selectedId?.let(reviewService::pendingMessage) else null,
      homeDirectory = homeDirectory.path,
      previews = previewLoads,
      previewAssets = previewAssets,
      update = updateState,
      diffRows = diffRows,
      installation = updateService.installation,
      updateChecks = updateChecks,
      mobile = MobileInput(
        enabled = settings.mobilePlugin,
        tools = mobileTools,
        devices = mobileDevices,
        logs = deviceLogs,
        apps = deviceApps,
        screens = deviceScreens,
        nearby = nearby,
        qr = qrPairing,
        cable = cablePairing,
        recordings = mobileRecordings,
        nowMillis = recordingNow,
        home = homeDirectory.path,
        lastRecording = view.lastRecording,
      ),
      nowMillis = clock.nowMillis(),
      systemLanguage = SettingsMapper.languageFor(systemLanguageTag()),
      archived = archived,
      importSources = sessionImports.sources.map { it.name },
    )
    return WorkspaceModelMapper.map(input, eventSink)
  }

  /**
   * Collects [stream] into [into] for each device in [requests], with what it asks for: one collector
   * per device, kept while the device stays in [requests] and started over when what it asks for changes.
   */
  @Composable
  private fun <K, T : Any> CollectEach(requests: Map<DeviceId, K>, into: SnapshotStateMap<DeviceId, T>, stream: (DeviceId, K) -> Flow<T>) {
    LaunchedEffect(requests.keys) { (into.keys - requests.keys).forEach { into.remove(it) } }
    requests.forEach { (id, request) ->
      key(id) {
        LaunchedEffect(request) {
          // What the old request read isn't this one's, e.g. the lines of apps no longer picked.
          into.remove(id)
          stream(id, request).collect { into[id] = it }
        }
      }
    }
  }

  /**
   * Reads both sides of every file whose preview is open, again whenever [generation] moves or
   * the diff's base changes. Content that didn't change keeps its instance, so it isn't redrawn.
   */
  @Composable
  private fun LoadPreviews(
    sessionId: SessionId?,
    review: Review?,
    open: Set<String>,
    generation: Int,
    loads: SnapshotStateMap<String, PreviewLoad>,
  ) {
    val snapshot = (review?.diff as? DiffState.Ready)?.snapshot
    LaunchedEffect(open) { (loads.keys - open).forEach { loads.remove(it) } }
    open.forEach { path ->
      key(path) {
        val file = snapshot?.files?.firstOrNull { it.path == path }
        LaunchedEffect(sessionId, snapshot?.mergeBase, file?.change, file?.previousPath, file != null, generation) {
          if (sessionId == null || file == null) return@LaunchedEffect
          val before = async { reviewService.fileContent(sessionId, path, FileVersion.Base) }
          val after = async { reviewService.fileContent(sessionId, path, FileVersion.WorkingTree) }
          val beforeResult = before.await()
          val afterResult = after.await()
          val previous = loads[path] ?: PreviewLoad()
          loads[path] = if (beforeResult is LemonadeCodeResult.Success && afterResult is LemonadeCodeResult.Success) {
            PreviewLoad(before = keepIfSame(previous.before, beforeResult.value), after = keepIfSame(previous.after, afterResult.value))
          } else {
            val error = (beforeResult as? LemonadeCodeResult.Failure)?.error ?: (afterResult as LemonadeCodeResult.Failure).error
            previous.copy(error = ErrorMessages.of(error))
          }
        }
      }
    }
  }

  private fun keepIfSame(previous: FileContent?, next: FileContent): FileContent = if (previous is FileContent.Bytes && next is FileContent.Bytes && previous.bytes.contentEquals(next.bytes)) previous else next

  /** An agent finishing its work usually means files changed, so the diff is re-read. */
  @Composable
  private fun RefreshWhenTerminalSettles(selected: Session?, onRefresh: () -> Unit) {
    var previous by remember { mutableStateOf<Pair<SessionId, SessionStatus>?>(null) }
    val id = selected?.id
    val status = selected?.status
    LaunchedEffect(id, status) {
      val before = previous
      if (id != null && before?.first == id && before.second == SessionStatus.Working && status != SessionStatus.Working) {
        onRefresh()
        reviewService.refresh(id)
      }
      previous = if (id != null && status != null) id to status else null
    }
  }
}

private fun WorkspaceViewState.selecting(id: SessionId): WorkspaceViewState = copy(
  selectedId = id,
  drawerOpen = false,
  composer = null,
  dragging = null,
  previewOpen = false,
  fileExpansion = emptyMap(),
  fullFiles = emptySet(),
  previewChoices = emptyMap(),
  previewLayouts = emptyMap(),
  sessionMenu = null,
  basePickerOpen = false,
)

private fun WorkspaceViewState.closingPopovers(): WorkspaceViewState = copy(
  settingsOpen = false,
  subSessionMenu = null,
  sessionMenu = null,
  basePickerOpen = false,
  namingWorktree = null,
  worktreeBranch = null,
  takenBranch = null,
)

/** The log showing [packages]' lines; a new choice starts it over, so it's live and not cleared by hand. */
private fun DevicePageState.showingLogsOf(packages: LogPackages): DevicePageState = if (packages == logPackages) this else copy(logPackages = packages, pausedAt = null, logsCleared = false)

/** Where a pairing or connection leaves the panel: on the device it added, or back with what went wrong. */
private fun DevicesViewState.afterPairing(result: LemonadeCodeResult<MobileDevice, MobileError>): DevicesViewState = when (result) {
  is LemonadeCodeResult.Success -> copy(step = DevicesStep.Paired, paired = result.value.id, pairing = false, pairError = null, pairAddress = "", pairCode = "")
  is LemonadeCodeResult.Failure -> copy(pairing = false, pairError = result.error)
}

/** A path as a terminal pastes a dropped file: spaces and quotes escaped with a backslash. */
internal fun quotedPath(path: String): String = path.replace(Regex("([\\\\ '\"()&;])"), "\\\\$1")

/** The error lines handed to an agent: which device and log they're from, then the lines as shown. */
internal fun errorReport(device: String, source: String, errors: List<DeviceLogLine>): String = buildString {
  append("Errors from ").append(device)
  if (source.isNotEmpty()) append(" (").append(source).append(')')
  append(":\n")
  errors.forEach { line -> append(line.time).append(' ').append(line.level.letter).append(' ').append(line.tag).append(": ").append(line.message).append('\n') }
}

private val LogLevel.letter: String
  get() = when (this) {
    LogLevel.Verbose -> "V"
    LogLevel.Debug -> "D"
    LogLevel.Info -> "I"
    LogLevel.Warning -> "W"
    LogLevel.Error -> "E"
    LogLevel.Fatal -> "F"
  }

private fun DeviceKeyModel.toDomain(): DeviceKey = when (this) {
  DeviceKeyModel.Enter -> DeviceKey.Enter
  DeviceKeyModel.Backspace -> DeviceKey.Backspace
  DeviceKeyModel.ForwardDelete -> DeviceKey.ForwardDelete
  DeviceKeyModel.Tab -> DeviceKey.Tab
  DeviceKeyModel.Escape -> DeviceKey.Escape
  DeviceKeyModel.Up -> DeviceKey.Up
  DeviceKeyModel.Down -> DeviceKey.Down
  DeviceKeyModel.Left -> DeviceKey.Left
  DeviceKeyModel.Right -> DeviceKey.Right
}

/** How long a toast stays up, as in the design. */
internal const val ToastMillis: Long = 2_200

/**
 * A shell that exits sooner than this after its session appears is left exited, not closed by
 * itself: a shell rc that fails would otherwise close every session as it's restored, and the
 * saved sessions with them. A session first seen already exited counts as one of these.
 */
internal const val ShortLivedShellMillis: Long = 5_000

/** Hides the toast after [ToastMillis]; a newer toast starts the wait again. */
private class ToastTimer {
  private var job: Job? = null

  fun restart(scope: CoroutineScope, hide: () -> Unit) {
    job?.cancel()
    job = scope.launch {
      delay(ToastMillis)
      hide()
    }
  }
}
