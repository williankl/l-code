package dev.lemonadecode.workspace.impl.showcase

import dev.lemonadecode.domain.mobile.DeviceApp
import dev.lemonadecode.domain.mobile.DeviceId
import dev.lemonadecode.domain.mobile.DeviceLogs
import dev.lemonadecode.domain.mobile.DeviceScreen
import dev.lemonadecode.domain.mobile.MobileDevice
import dev.lemonadecode.domain.mobile.NearbyDevice
import dev.lemonadecode.domain.mobile.RecordingResolution
import dev.lemonadecode.domain.mobile.ScreenRecording
import dev.lemonadecode.domain.review.BranchTip
import dev.lemonadecode.domain.review.CommentStatus
import dev.lemonadecode.domain.review.DiffSnapshot
import dev.lemonadecode.domain.review.DiffState
import dev.lemonadecode.domain.review.FileChange
import dev.lemonadecode.domain.review.FileContent
import dev.lemonadecode.domain.review.FileDiff
import dev.lemonadecode.domain.review.Review
import dev.lemonadecode.domain.review.ReviewComment
import dev.lemonadecode.domain.session.ArchivedSession
import dev.lemonadecode.domain.session.ImportBlock
import dev.lemonadecode.domain.session.ImportSource
import dev.lemonadecode.domain.session.ImportableSession
import dev.lemonadecode.domain.session.LinkedWorktree
import dev.lemonadecode.domain.session.Session
import dev.lemonadecode.domain.session.SessionId
import dev.lemonadecode.domain.session.SessionOrigin
import dev.lemonadecode.domain.session.SessionPlacement
import dev.lemonadecode.domain.session.SessionStatus
import dev.lemonadecode.domain.session.SourceScan
import dev.lemonadecode.domain.session.SubSessionLocation
import dev.lemonadecode.domain.session.SubSessionPlan
import dev.lemonadecode.domain.settings.AppLanguage
import dev.lemonadecode.domain.settings.AppSettings
import dev.lemonadecode.domain.settings.DevicesLayout
import dev.lemonadecode.domain.settings.ThemePreference
import dev.lemonadecode.domain.update.AppInstallation
import dev.lemonadecode.domain.update.AppRelease
import dev.lemonadecode.domain.update.AppVersion
import dev.lemonadecode.domain.update.UpdateChannel
import dev.lemonadecode.domain.update.UpdateChecks
import dev.lemonadecode.domain.update.UpdateState
import dev.lemonadecode.platform.localization.asLemonadeCodeString
import dev.lemonadecode.platform.syntax.SyntaxHighlighter
import dev.lemonadecode.workspace.impl.ClosingSession
import dev.lemonadecode.workspace.impl.Composer
import dev.lemonadecode.workspace.impl.DevicePageState
import dev.lemonadecode.workspace.impl.DeviceWindowState
import dev.lemonadecode.workspace.impl.DevicesMapper
import dev.lemonadecode.workspace.impl.DevicesStep
import dev.lemonadecode.workspace.impl.DevicesViewState
import dev.lemonadecode.workspace.impl.ImportViewState
import dev.lemonadecode.workspace.impl.LineRange
import dev.lemonadecode.workspace.impl.MobileInput
import dev.lemonadecode.workspace.impl.NavigationStyle
import dev.lemonadecode.workspace.impl.PreviewLoad
import dev.lemonadecode.workspace.impl.SessionDrag
import dev.lemonadecode.workspace.impl.WorkspaceInput
import dev.lemonadecode.workspace.impl.WorkspaceModelMapper
import dev.lemonadecode.workspace.impl.WorkspaceViewState
import dev.lemonadecode.workspace.impl.panelPage
import dev.lemonadecode.workspace.impl.showcase.ShowcaseFixtures.Repo
import dev.lemonadecode.workspace.impl.showcase.ShowcaseFixtures.comment
import dev.lemonadecode.workspace.impl.showcase.ShowcaseFixtures.path
import dev.lemonadecode.workspace.impl.showcase.ShowcaseFixtures.rowOf
import dev.lemonadecode.workspace.impl.showcase.ShowcaseFixtures.session
import dev.lemonadecode.workspace.strings.Res
import dev.lemonadecode.workspace.strings.session_archived
import dev.lemonadecode.workspace.uimodel.DeviceTab
import dev.lemonadecode.workspace.uimodel.DevicesWindow
import dev.lemonadecode.workspace.uimodel.SettingsPage
import dev.lemonadecode.workspace.uimodel.TerminalLineModel
import dev.lemonadecode.workspace.uimodel.TerminalTranscriptModel
import dev.lemonadecode.workspace.uimodel.WorkspaceEvent
import dev.lemonadecode.workspace.uimodel.WorkspaceModel
import dev.lemonadecode.workspace.uimodel.WorkspaceView

/**
 * Every screen in the Lemonade Code design (claude.ai/design, `Loupe.dc.html`), built by the real
 * Model mapper from fixed domain data. Drives the IDE previews and the sample app.
 *
 * @property code the frame label in the design canvas.
 * @property widthDp the frame width the design shows it at.
 * @property heightDp the frame height the design shows it at.
 * @property part the whole window, or only the Devices panel, as its own window shows it.
 */
public enum class WorkspaceShowcase(
  public val code: String,
  public val title: String,
  public val description: String,
  public val widthDp: Int = 1440,
  public val heightDp: Int = 900,
  public val part: ShowcasePart = ShowcasePart.Window,
) {
  AgentFinishes("1", "Agent finishes, open the diff", "Terminal view of the main session after the agent is done."),
  CommentOnDiff("2", "Comment on the diff vs main", "Two unsent comments and the composer open on rateLimit.ts:19. Sessions collapsed to the rail."),
  ReviewFullFile("2b", "Review the full file", "rateLimit.ts folded, app.ts showing the full file with comments on lines 9 and 20."),
  SentToSession("3a", "Comments sent to this session’s agent", "The comments went to claude in api-ratelimit; the agent is working through them."),
  HandedToSubSession("3b", "Comments handed to a clean sub-session", "review-1 starts with only the comments and a pointer to the diff."),
  NarrowDrawer("n1", "Narrow, sessions open as a drawer", "Below 960dp the sessions column becomes a drawer over a scrim.", widthDp = 860),
  NarrowWrap("n2", "Narrow, drawer closed, toolbars wrap", "The info dot on the sessions toggle flags a session that needs input.", widthDp = 860),
  SessionTree("2a", "Tree with lineage rails", "bench-redis, four levels down. The path to it is lit in brand lime."),
  ChoosingWorktree("3a·tree", "Choosing a worktree", "The new sub-session panel suggests a branch to keep or type over, and previews its folder before anything is created."),
  AfterCreatingBoth("3b·tree", "After creating both kinds", "sub-1 shares the folder; generating-bugs runs in its own worktree on its own branch, and takes the worktree’s name."),
  SettingsOpen("4a", "Settings › Sessions, an agent working", "Keep awake is on and holding the machine up while the agent works, and the top bar tag says so."),
  LightKeepAwake("4b", "Light theme, keep awake on", "The same diff review in the light palette."),
  MultiLineComment("5a", "A range comment posted, another range selected", "rateLimit.ts:24–26 has a range comment; 28–32 is selected with the composer open."),
  SessionMenu("6a", "Menu on lua-script", "Right-click a session: the menu names it and its folder, and the row holds a ring."),
  RenamingSession("6b", "Renaming in place", "Rename swaps the menu’s actions for a name field."),
  NamingWorktree("6c", "Naming a new worktree", "New sub-session in new worktree swaps the menu’s actions for a branch field, filled with a suggestion."),
  ClosingWorktree(
    "6d",
    "Closing a session in a worktree",
    "No other session uses the worktree of generating-bugs, so closing it asks whether to delete that too. It has uncommitted changes; its branch stays either way.",
  ),
  SettingsList("8a", "Settings list", "Five groups show their current value; the gear's dot says an update is out. Open one to change it."),
  SettingsLanguage("8b", "General › Language, Deutsch chosen", "Each language in its own name, with its flag. The whole app follows at once."),
  SettingsPlugins("8c", "Plugins › Mobile", "The Mobile plugin mirrors Android and iOS screens, pairs devices and reads their logs."),
  SettingsUpdates("8d", "Updates, 1.9.0 available", "What's new, then Update now. It downloads, then a restart finishes it."),
  DeviceList("8e", "Devices · list", "Connected devices, Android and iOS apart. Pairing starts at the bottom. The Galaxy is in a window of its own.", widthDp = 420, heightDp = 800, part = ShowcasePart.Devices),
  DeviceSideBySide("8f", "Device · side by side", "The screen and its logs side by side, the default.", widthDp = 760, heightDp = 800, part = ShowcasePart.Devices),
  DeviceLandscape("8f·wide", "Device · landscape", "A screen on its side goes above its logs, as wide as the panel.", widthDp = 760, heightDp = 800, part = ShowcasePart.Devices),
  DeviceStacked("8f·narrow", "Device · together, narrow", "Without room beside the logs, a portrait screen goes above them.", widthDp = 420, heightDp = 800, part = ShowcasePart.Devices),
  DeviceLogApps(
    "8f·apps",
    "Device · logs from the apps picked",
    "The log's source opens whose lines it shows: the app in front, every app, or the apps ticked. Two are ticked here.",
    widthDp = 760,
    heightDp = 800,
    part = ShowcasePart.Devices,
  ),
  DeviceRecording(
    "8f·rec",
    "Device · recording the screen",
    "The red dot records the screen as an MP4. While it records it turns into a stop button counting the time.",
    widthDp = 760,
    heightDp = 800,
    part = ShowcasePart.Devices,
  ),
  DeviceRecordingChoice(
    "8f·size",
    "Device · recording, which size",
    "The red dot asks first: the phone's own resolution, or the mirror's smaller size, each with its size in pixels. The last one picked has a tick.",
    widthDp = 760,
    heightDp = 800,
    part = ShowcasePart.Devices,
  ),
  DeviceLowDiskWarning(
    "8f·disk",
    "Device · recording, disk running low",
    "Under 2 GB free on the disk the video goes to, the recording says so and goes on.",
    widthDp = 760,
    heightDp = 800,
    part = ShowcasePart.Devices,
  ),
  RecordingLowDiskList(
    "8f·toast",
    "Recording on, disk running low, panel on the list",
    "The recording goes on off its page: the warning shows as a toast wherever you are, and the device's time in the list turns to the caution colour.",
  ),
  DeviceRecordingSaved(
    "8f·saved",
    "Device · recording saved",
    "Stopped: the video is in Movies › Lemonade Code. Its name shows its full path, and Show in folder finds it.",
    widthDp = 760,
    heightDp = 800,
    part = ShowcasePart.Devices,
  ),
  DeviceTabs("8g", "Device · tabs, Logs selected", "Switched to tabs from the header. iOS logs over USB; errors can go to the agent.", widthDp = 420, heightDp = 800, part = ShowcasePart.Devices),
  PairPlatform("8h", "Pair · 1 platform", "Pairing asks one thing at a time: first, what are you pairing?", widthDp = 420, heightDp = 800, part = ShowcasePart.Devices),
  PairMethod("8i", "Pair · 2 method", "Then how: a QR code, a pairing code or a device found on this network.", widthDp = 420, heightDp = 800, part = ShowcasePart.Devices),
  PairCode("8j", "Pair · 3 code", "Then what the phone shows: its address and the 6-digit code.", widthDp = 420, heightDp = 800, part = ShowcasePart.Devices),
  Paired("8k", "Paired", "The new device is connected, ready to open.", widthDp = 420, heightDp = 800, part = ShowcasePart.Devices),
  DisplayMain("8l", "Display 1 · main window", "After ↗ the main window gets its space back; the phone button gets a ↗ mark and brings the other window forward."),
  DisplayDevices("8m", "Display 2 · Devices window", "The Devices panel in its own window, on another display.", widthDp = 520, heightDp = 900, part = ShowcasePart.Devices),
  DiffFileList("8n", "Changed files beside the diff", "The file list follows the scroll. Picking a file jumps to it and opens it if it was folded."),
  DiffBasePicker("8o", "Picking the base branch", "The base branch is a picker: find a branch by name, or HEAD for only the uncommitted changes."),
  DiffSounds(
    "8p",
    "Comparing sound files",
    "A changed sound before and after, each with a player and its waveform, on one time scale; a new sound has one side.",
  ),
  SettingsSessions(
    "8q",
    "Settings › Sessions",
    "What the app does as sessions work: keep the computer awake, and a ding when an agent finishes, two when it needs input. Play lets you hear each one. Import sessions is a page further in.",
  ),
  DeviceWindow("8r", "Device · a window of its own", "A device's ↗ in the list mirrors it in its own window, screen and logs, beside others. Its frame closes it.", widthDp = 760, heightDp = 880, part = ShowcasePart.DeviceWindow),
  DraggingSession(
    "6e",
    "Dragging a session into place",
    "checkout-flake is lifted out of the tree; its sub-session, which moves with it, fades where it was. The line under scratch is where letting go puts it: a session moves among its siblings.",
  ),
  MovingInMenu(
    "6f",
    "Move up and Move down",
    "The menu moves review-2 one place at a time among its siblings, for the rail, which can't be dragged, and for screen readers. It's the last one, so only Move up is on.",
  ),
  ArchivedSessions(
    "6g",
    "Archived sessions",
    "Archive in a session's menu puts it away with its sub-sessions: its terminal stops, and it waits under Archived to be restored where it was, or deleted for good.",
  ),
  SettingsImport(
    "8s",
    "Settings › Sessions › Import sessions",
    "What herdr has, to tick and bring over: a worktree sits under its repository, Claude Code conversations come along, and one imported before or whose folder is gone can't be ticked.",
  ),
  SettingsGeneral("8t", "Settings › General", "The theme, animations, and a row into Language, which shows the language picked."),
  SettingsTerminal("8u", "Settings › Terminal", "Copy on select copies a selection in the terminal as it's made."),
  ;

  public fun model(eventSink: (WorkspaceEvent) -> Unit = {}): WorkspaceModel = WorkspaceModelMapper.map(scene.input, eventSink)

  /** The terminal transcript drawn for [sessionId] in this screen. */
  public fun transcript(sessionId: String): TerminalTranscriptModel {
    val scene = scene
    val session = scene.input.sessions.firstOrNull { it.id.value == sessionId }
    val lines = scene.transcripts[sessionId].orEmpty()
    val prompt = when {
      session == null || session.status == SessionStatus.Working -> emptyList()
      lines.none { it is TerminalLineModel.Command && it.text in AgentCommands } -> listOf(TerminalLineModel.InputPrompt("$"))
      else -> listOf(TerminalLineModel.InputPrompt("›"))
    }
    return TerminalTranscriptModel(lines + prompt)
  }

  private val scene: Scene get() = scenes.getOrPut(this) { sceneFor(this) }

  private companion object {
    val scenes = mutableMapOf<WorkspaceShowcase, Scene>()
  }
}

/** Programs whose prompt is `›` in the transcripts; anything else shows a shell's `$`. */
private val AgentCommands = setOf("claude", "codex")

private data class Scene(
  val input: WorkspaceInput,
  val transcripts: Map<String, List<TerminalLineModel>>,
)

/** Whole window, or only the Devices panel. */
public enum class ShowcasePart { Window, Devices, DeviceWindow }

private val firstReview: List<ReviewComment> get() = listOf(comment("rl", 17), comment("rl", 19), comment("app", 20))

private fun List<ReviewComment>.withStatus(status: CommentStatus) = map { it.copy(status = status) }

private val baseSessions = listOf(
  session("ar", "api-ratelimit"),
  session("r1", "review-1", SessionStatus.Working, parent = "ar", origin = SessionOrigin.Review(3)),
  session("cf", "checkout-flake", SessionStatus.NeedsInput, branch = "fix/checkout-flake"),
  session("sc", "scratch", branch = "main"),
)

private val baseTranscripts = mapOf(
  "ar" to ShowcaseTranscripts.main,
  "r1" to ShowcaseTranscripts.subSession("api-ratelimit", firstReview),
  "cf" to listOf(TerminalLineModel.WorkingDirectory("~/code/storefront", "fix/checkout-flake"), TerminalLineModel.Command("codex")),
  "sc" to listOf(TerminalLineModel.WorkingDirectory("~/code/storefront", "main")),
)

private fun scene(
  sessions: List<Session> = baseSessions,
  selected: String = "ar",
  comments: List<ReviewComment> = emptyList(),
  view: WorkspaceViewState.() -> WorkspaceViewState = { this },
  settings: AppSettings = AppSettings(),
  plan: SubSessionPlan? = null,
  menuPlan: SubSessionPlan? = null,
  transcripts: Map<String, List<TerminalLineModel>> = baseTranscripts,
  mobile: MobileInput = MobileInput(),
  update: UpdateState = UpdateState.None,
  review: Review? = null,
  previews: Map<String, PreviewLoad> = emptyMap(),
): Scene {
  val collapsed = listOf("cfg", "thr", "test", "readme").associate { path(it) to false }
  val state = WorkspaceViewState(
    selectedId = SessionId(selected),
    navigationStyle = NavigationStyle.Flat,
    fileExpansion = collapsed,
  ).view()
  return Scene(
    input = WorkspaceInput(
      sessions = sessions,
      review = review ?: Review(
        DiffState.Ready(ShowcaseFixtures.snapshot),
        comments,
        base = "main",
        bases = listOf("main", ShowcaseFixtures.Branch, "release/2024.11"),
        defaultBranch = "main",
        branchTips = mapOf(
          "main" to BranchTip(Now - 2 * Hour, "Ana Ribeiro"),
          ShowcaseFixtures.Branch to BranchTip(Now - 20 * Minute, "You"),
          "release/2024.11" to BranchTip(Now - 4 * Day, "Release bot"),
        ),
      ),
      settings = settings,
      view = state,
      subSessionPlan = plan,
      pendingMessage = null,
      homeDirectory = ShowcaseFixtures.Home,
      previews = previews,
      menuWorktreePlan = menuPlan,
      update = update,
      installation = AppInstallation(AppVersion(1, 8, 2), UpdateChannel.SelfUpdate),
      updateChecks = UpdateChecks(lastCheckedMillis = Now - 2 * Hour),
      mobile = mobile.copy(enabled = settings.mobilePlugin),
      nowMillis = Now,
      importSources = listOf("herdr"),
    ),
    transcripts = transcripts,
  )
}

private fun diffScene(settings: AppSettings = AppSettings(sidebarExpanded = false)) = scene(
  comments = listOf(comment("rl", 17), comment("app", 20)),
  settings = settings,
  view = {
    val row = rowOf("rl", 19)
    copy(view = WorkspaceView.Diff, composer = Composer(LineRange(path("rl"), row, row), ShowcaseSources.racyComment))
  },
)

private fun sentScene(settings: AppSettings = AppSettings()): Scene {
  val sent = firstReview.withStatus(CommentStatus.Sent("claude"))
  return scene(
    sessions = baseSessions.map { if (it.id.value == "ar") it.copy(status = SessionStatus.Working) else it },
    comments = sent,
    settings = settings,
    transcripts = baseTranscripts + ("ar" to ShowcaseTranscripts.main + ShowcaseTranscripts.sentBlock(sent)),
  )
}

private val treeSessions = listOf(
  baseSessions[0],
  baseSessions[1],
  session("d2", "atomic-refill", SessionStatus.Working, parent = "r1"),
  session("d3", "lua-script", parent = "d2"),
  session("d4", "bench-redis", SessionStatus.NeedsInput, parent = "d3"),
  session("d5", "watch-multi", SessionStatus.Working, parent = "d2"),
  session("r2", "review-2", parent = "ar", origin = SessionOrigin.Review(1)),
  baseSessions[2],
  baseSessions[3],
)

private fun treeScene(
  sessions: List<Session> = treeSessions,
  selected: String = "d4",
  menu: SubSessionLocation? = null,
  plan: SubSessionPlan? = null,
  sessionMenu: SessionId? = null,
  renaming: Boolean = false,
  worktreeBranch: String? = null,
  namingWorktree: Boolean = false,
  closing: ClosingSession? = null,
  extraTranscripts: Map<String, List<TerminalLineModel>> = emptyMap(),
) = scene(
  sessions = sessions,
  selected = selected,
  comments = firstReview.withStatus(CommentStatus.InSubSession(SessionId("r1"), "review-1")) +
    comment("app", 9, CommentStatus.InSubSession(SessionId("r2"), "review-2")),
  view = {
    copy(
      navigationStyle = NavigationStyle.Tree,
      subSessionMenu = menu,
      sessionMenu = sessionMenu,
      renaming = sessionMenu?.takeIf { renaming },
      namingWorktree = sessionMenu?.takeIf { namingWorktree },
      worktreeBranch = worktreeBranch,
      closing = closing,
    )
  },
  plan = plan,
  menuPlan = worktreeBranch?.takeIf { namingWorktree }?.let { worktreePlan(it) },
  transcripts = baseTranscripts + mapOf(
    "d2" to ShowcaseTranscripts.blank("review-1"),
    "d3" to ShowcaseTranscripts.blank("atomic-refill"),
    "d4" to ShowcaseTranscripts.blank("lua-script"),
    "d5" to ShowcaseTranscripts.blank("atomic-refill"),
    "r2" to ShowcaseTranscripts.subSession("api-ratelimit", listOf(comment("app", 9))),
  ) + extraTranscripts,
)

/** sub-1 in bench-redis's folder and generating-bugs in a worktree of its own, named after it and selected. */
private fun bothKindsScene(closing: ClosingSession? = null): Scene {
  val sameFolder = session("s1", "sub-1", parent = "d4")
  val worktree = session(
    "s2",
    WorktreeName,
    parent = "d4",
    branch = SuggestedBranch,
    placement = SessionPlacement.Worktree,
    folder = "$Repo.worktrees/$WorktreeName",
    mainCheckout = Repo,
  )
  val sessions = treeSessions.toMutableList().apply { addAll(indexOfFirst { it.id.value == "d4" } + 1, listOf(sameFolder, worktree)) }
  return treeScene(
    sessions = sessions,
    selected = "s2",
    closing = closing,
    extraTranscripts = mapOf(
      "s1" to ShowcaseTranscripts.blank("bench-redis", rule = "same folder"),
      "s2" to ShowcaseTranscripts.worktree("bench-redis", WorktreeName, SuggestedBranch),
    ),
  )
}

private const val SuggestedBranch = "worktree/generating-bugs"

/** The worktree [SuggestedBranch] makes, and the name of its sub-session. */
private const val WorktreeName = "generating-bugs"

/** A new worktree on [branch], in a folder named after its last part, and so is its sub-session. */
private fun worktreePlan(branch: String) = branch.substringAfterLast('/').let { name ->
  SubSessionPlan(name, SubSessionLocation.NewWorktree, "$Repo.worktrees/$name", branch, true, "feat/rate-limit")
}

private fun sceneFor(showcase: WorkspaceShowcase): Scene = when (showcase) {
  WorkspaceShowcase.AgentFinishes -> scene()
  WorkspaceShowcase.CommentOnDiff -> diffScene()
  WorkspaceShowcase.ReviewFullFile -> scene(
    comments = listOf(comment("rl", 17), comment("app", 9), comment("app", 20)),
    settings = AppSettings(sidebarExpanded = false),
    view = { copy(view = WorkspaceView.Diff, fileExpansion = fileExpansion + (path("rl") to false), fullFiles = setOf(path("app"))) },
  )
  WorkspaceShowcase.SentToSession -> sentScene()
  WorkspaceShowcase.HandedToSubSession -> scene(
    selected = "r1",
    comments = firstReview.withStatus(CommentStatus.InSubSession(SessionId("r1"), "review-1")),
  )
  WorkspaceShowcase.NarrowDrawer -> scene(view = { copy(drawerOpen = true) })
  WorkspaceShowcase.NarrowWrap -> diffScene()
  WorkspaceShowcase.SessionTree -> treeScene()
  WorkspaceShowcase.ChoosingWorktree -> treeScene(
    menu = SubSessionLocation.NewWorktree,
    plan = worktreePlan(SuggestedBranch),
    worktreeBranch = SuggestedBranch,
  )
  WorkspaceShowcase.AfterCreatingBoth -> bothKindsScene()
  WorkspaceShowcase.SettingsOpen -> sentScene(AppSettings(keepAwake = true)).let { scene ->
    scene.copy(input = scene.input.copy(view = scene.input.view.copy(settingsOpen = true, settingsPage = SettingsPage.Sessions)))
  }
  WorkspaceShowcase.LightKeepAwake -> diffScene(AppSettings(sidebarExpanded = false, keepAwake = true, theme = ThemePreference.Light))
  WorkspaceShowcase.MultiLineComment -> scene(
    comments = listOf(
      comment("rl", 17),
      comment("rl", 24, endLine = 26, body = ShowcaseSources.rangeComment),
      comment("app", 20),
    ),
    settings = AppSettings(sidebarExpanded = false),
    view = { copy(view = WorkspaceView.Diff, composer = Composer(LineRange(path("rl"), rowOf("rl", 28), rowOf("rl", 32)), "")) },
  )
  WorkspaceShowcase.SessionMenu -> treeScene(sessionMenu = SessionId("d3"))
  WorkspaceShowcase.RenamingSession -> treeScene(sessionMenu = SessionId("d3"), renaming = true)
  WorkspaceShowcase.NamingWorktree -> treeScene(sessionMenu = SessionId("d3"), worktreeBranch = SuggestedBranch, namingWorktree = true)
  WorkspaceShowcase.ClosingWorktree -> bothKindsScene(
    closing = ClosingSession(
      sessionId = SessionId("s2"),
      name = WorktreeName,
      subSessionCount = 0,
      worktrees = listOf(LinkedWorktree("$Repo.worktrees/$WorktreeName", SuggestedBranch, Repo, hasChanges = true)),
    ),
  )
  WorkspaceShowcase.SettingsList -> settingsScene(SettingsPage.List)
  WorkspaceShowcase.SettingsLanguage -> settingsScene(SettingsPage.Language, language = AppLanguage.German, update = UpdateState.None)
  WorkspaceShowcase.SettingsPlugins -> settingsScene(SettingsPage.Plugins, update = UpdateState.None)
  WorkspaceShowcase.SettingsUpdates -> settingsScene(SettingsPage.Updates)
  WorkspaceShowcase.DeviceList -> devicesScene(DevicesViewState(), windows = listOf(ShowcaseDevices.galaxy.id))
  WorkspaceShowcase.DeviceSideBySide -> devicesScene(DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id)))
  WorkspaceShowcase.DeviceLandscape -> devicesScene(DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id)), screen = ShowcaseDevices.screen(2400, 1080))
  WorkspaceShowcase.DeviceStacked -> devicesScene(DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id)))
  WorkspaceShowcase.DeviceLogApps -> devicesScene(
    DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id, logPackages = ShowcaseDevices.pickedApps, logAppsOpen = true)),
    logs = ShowcaseDevices.androidLogs.copy(source = "logcat · 2 apps"),
    apps = ShowcaseDevices.apps,
  )
  WorkspaceShowcase.DeviceTabs -> devicesScene(
    DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.iphone.id, tab = DeviceTab.Logs)),
    layout = DevicesLayout.Tabs,
    logs = ShowcaseDevices.iosLogs,
    screen = ShowcaseDevices.screen(1179, 2556, framesPerSecond = 4f, video = false),
  )
  WorkspaceShowcase.DeviceRecording -> devicesScene(
    DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id)),
    recordings = mapOf(ShowcaseDevices.pixel.id to ScreenRecording.Recording(startedAtMillis = Now - 42_000)),
  )
  WorkspaceShowcase.DeviceRecordingChoice -> devicesScene(
    DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id, recordingChoiceOpen = true)),
    lastRecording = RecordingResolution.Mirror,
  )
  WorkspaceShowcase.DeviceLowDiskWarning -> devicesScene(
    DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id)),
    recordings = mapOf(ShowcaseDevices.pixel.id to ScreenRecording.Recording(startedAtMillis = Now - 754_000, spaceLeft = 1_600_000_000L)),
  )
  WorkspaceShowcase.RecordingLowDiskList -> scene(
    settings = AppSettings(mobilePlugin = true),
    view = {
      copy(
        devices = DevicesViewState(),
        devicesWindow = DevicesWindow.Docked,
        toast = DevicesMapper.lowSpaceToast(ShowcaseDevices.pixel.name, 1_600_000_000L),
        toastWarning = true,
      )
    },
    mobile = MobileInput(
      tools = ShowcaseDevices.tools,
      devices = ShowcaseDevices.connected,
      recordings = mapOf(ShowcaseDevices.pixel.id to ScreenRecording.Recording(startedAtMillis = Now - 754_000, spaceLeft = 1_600_000_000L)),
      nowMillis = Now,
    ),
  )
  WorkspaceShowcase.DeviceRecordingSaved -> devicesScene(
    DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id)),
    recordings = mapOf(ShowcaseDevices.pixel.id to ShowcaseDevices.savedRecording),
  )
  WorkspaceShowcase.PairPlatform -> devicesScene(DevicesViewState(step = DevicesStep.PairPlatform))
  WorkspaceShowcase.PairMethod -> devicesScene(DevicesViewState(step = DevicesStep.PairMethod), nearby = ShowcaseDevices.nearby)
  WorkspaceShowcase.PairCode -> devicesScene(DevicesViewState(step = DevicesStep.PairCode, pairAddress = "192.168.1.57:37099", pairCode = "482913"))
  WorkspaceShowcase.Paired -> devicesScene(
    DevicesViewState(step = DevicesStep.Paired, paired = ShowcaseDevices.pixel7a.id),
    devices = ShowcaseDevices.connected + ShowcaseDevices.pixel7a,
  )
  WorkspaceShowcase.DisplayMain -> scene(
    settings = AppSettings(mobilePlugin = true),
    view = { copy(devices = DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id)), devicesWindow = DevicesWindow.Separate) },
    mobile = MobileInput(tools = ShowcaseDevices.tools, devices = ShowcaseDevices.connected),
  )
  WorkspaceShowcase.DisplayDevices -> devicesScene(
    DevicesViewState(step = DevicesStep.Device, page = DevicePageState(ShowcaseDevices.pixel.id)),
    window = DevicesWindow.Separate,
  )
  WorkspaceShowcase.DeviceWindow -> devicesScene(DevicesViewState(), windows = listOf(ShowcaseDevices.pixel.id, ShowcaseDevices.galaxy.id))
  WorkspaceShowcase.DiffFileList -> diffScene()
  WorkspaceShowcase.DiffBasePicker -> scene(
    comments = listOf(comment("rl", 17), comment("app", 20)),
    settings = AppSettings(sidebarExpanded = false),
    view = { copy(view = WorkspaceView.Diff, basePickerOpen = true) },
    review = Review(
      DiffState.Ready(ShowcaseFixtures.snapshot),
      listOf(comment("rl", 17), comment("app", 20)),
      base = "develop",
      bases = listOf("main", "develop", "release/2.4", "feat/auth-tokens"),
      defaultBranch = "main",
      branchTips = mapOf(
        "main" to BranchTip(Now - 2 * Hour, "Ana Ribeiro"),
        "develop" to BranchTip(Now - 26 * Hour, "Ana Ribeiro"),
        "release/2.4" to BranchTip(Now - 4 * Day, "Release bot"),
        "feat/auth-tokens" to BranchTip(Now - 1 * Hour, "Maria"),
      ),
    ),
  )
  WorkspaceShowcase.DiffSounds -> soundsScene()
  WorkspaceShowcase.SettingsSessions -> settingsScene(SettingsPage.Sessions, update = UpdateState.None)
  WorkspaceShowcase.DraggingSession -> draggingScene()
  WorkspaceShowcase.MovingInMenu -> treeScene(sessionMenu = SessionId("r2"))
  WorkspaceShowcase.ArchivedSessions -> treeScene(sessions = treeSessions.filterNot { it.id.value == "r2" }).let { scene ->
    val view = scene.input.view.copy(archivedOpen = true, toast = Res.string.session_archived.asLemonadeCodeString("review-2"))
    scene.copy(input = scene.input.copy(view = view, archived = archivedSessions))
  }
  WorkspaceShowcase.SettingsImport -> settingsScene(SettingsPage.ImportSessions, update = UpdateState.None).let { scene ->
    val imports = ImportViewState(scans = listOf(ShowcaseImports.herdr), ticked = ShowcaseImports.ticked)
    scene.copy(input = scene.input.copy(view = scene.input.view.copy(imports = imports)))
  }
  WorkspaceShowcase.SettingsGeneral -> settingsScene(SettingsPage.General, update = UpdateState.None)
  WorkspaceShowcase.SettingsTerminal -> settingsScene(SettingsPage.Terminal, update = UpdateState.None)
}

/** Made-up sessions herdr has, for Settings › Sessions › Import sessions. */
private object ShowcaseImports {
  private val herdrSource = ImportSource(id = "herdr", name = "herdr")
  private val storefront = ImportableSession("herdr:default:w1", "storefront", null, Repo, conversation = "0b6f3c2e-4a51-4f7d-9d8e-1c2b3a4d5e6f")
  private val rateLimit = ImportableSession(
    "herdr:default:w2",
    "rate-limit",
    null,
    "$Repo.worktrees/rate-limit",
    parentKey = storefront.key,
    worktree = true,
    conversation = "7e9d8c7b-6a5f-4e3d-8c2b-1a0f9e8d7c6b",
  )
  private val payments = ImportableSession("herdr:default:w3", "payments-api", null, "${ShowcaseFixtures.Home}/code/payments-api", blocked = ImportBlock.AlreadyImported)
  private val notes = ImportableSession("herdr:default:w4", "design notes", "design notes", "${ShowcaseFixtures.Home}/notes")
  private val spike = ImportableSession("herdr:default:w5", "grpc-spike", null, "${ShowcaseFixtures.Home}/code/grpc-spike", blocked = ImportBlock.FolderMissing)

  val herdr: SourceScan = SourceScan.Found(herdrSource, listOf(storefront, rateLimit, payments, notes, spike))
  val ticked: Set<String> = setOf(storefront.key, rateLimit.key)
}

/**
 * What the Archived section holds, the most recently archived first: review-2 from the tree, a
 * worktree's session with the two sub-sessions archived with it, and a plain shell.
 */
private val archivedSessions: List<ArchivedSession> get() {
  val worktree = "$Repo.worktrees/flaky-login"
  fun archived(session: Session) = session.copy(status = SessionStatus.Shell)
  return listOf(
    ArchivedSession(archived(session("r2", "review-2", parent = "ar", origin = SessionOrigin.Review(1)))),
    ArchivedSession(
      archived(session("fl", "flaky-login", branch = "fix/flaky-login", folder = worktree)),
      subSessions = listOf(
        archived(session("f1", "sub-1", parent = "fl", branch = "fix/flaky-login", folder = worktree)),
        archived(session("f2", "review-1", parent = "fl", branch = "fix/flaky-login", folder = worktree, origin = SessionOrigin.Review(2))),
      ),
    ),
    ArchivedSession(session("df", "dotfiles", SessionStatus.Shell, branch = null, folder = "${ShowcaseFixtures.Home}/dotfiles")),
  )
}

/** checkout-flake, with a sub-session of its own, picked up to go after scratch. */
private fun draggingScene(): Scene {
  val retry = session("cf1", "retry-on-timeout", SessionStatus.Working, parent = "cf", branch = "fix/checkout-flake")
  val sessions = treeSessions.toMutableList().apply { add(indexOfFirst { it.id.value == "cf" } + 1, retry) }
  val scene = treeScene(sessions = sessions, extraTranscripts = mapOf("cf1" to ShowcaseTranscripts.blank("checkout-flake")))
  val view = scene.input.view.copy(sessionDrag = SessionDrag(SessionId("cf"), index = 2))
  return scene.copy(input = scene.input.copy(view = view))
}

/** A notification sound that changed and an error sound that's new, both previewing. */
private fun soundsScene(): Scene {
  // Labelled the way the real diff labels them, from the path.
  fun sound(path: String, change: FileChange) = FileDiff(path, null, change, SyntaxHighlighter.languageOf(path).displayName, emptyList(), isBinary = true)
  val notify = sound("assets/sounds/notify.wav", FileChange.Modified)
  val error = sound("assets/sounds/error.wav", FileChange.Added)
  return scene(
    settings = AppSettings(sidebarExpanded = false),
    view = { copy(view = WorkspaceView.Diff) },
    review = Review(
      DiffState.Ready(DiffSnapshot(baseRef = "main", files = listOf(notify, error), hasUncommittedChanges = true, mergeBase = "4f2a9c1")),
      emptyList(),
      base = "main",
      bases = listOf("main", ShowcaseFixtures.Branch),
      defaultBranch = "main",
    ),
    previews = mapOf(
      notify.path to PreviewLoad(before = FileContent.Bytes(ShowcaseSounds.notifyBefore), after = FileContent.Bytes(ShowcaseSounds.notifyAfter)),
      error.path to PreviewLoad(before = FileContent.Missing, after = FileContent.Bytes(ShowcaseSounds.error)),
    ),
  )
}

/** The newer version the Updates screens offer. */
private val NewRelease = UpdateState.Available(
  current = AppVersion(1, 8, 2),
  release = AppRelease(AppVersion(1, 9, 0), "https://github.com/williankl/loupe/releases/tag/v1.9.0", "Mobile plugin, language settings and faster diffs on large files."),
)

/** Settings open on [page] over the first screen, with the Mobile plugin on and exited sessions closing. */
private fun settingsScene(
  page: SettingsPage,
  language: AppLanguage = AppLanguage.System,
  update: UpdateState = NewRelease,
) = scene(
  settings = AppSettings(mobilePlugin = true, language = language, closeExitedSessions = true),
  view = { copy(settingsOpen = true, settingsPage = page) },
  mobile = MobileInput(tools = ShowcaseDevices.tools, devices = ShowcaseDevices.connected),
  update = update,
)

/** The Devices panel at [panel]'s step, with the design's four devices connected. */
private fun devicesScene(
  panel: DevicesViewState,
  layout: DevicesLayout = DevicesLayout.SideBySide,
  window: DevicesWindow = DevicesWindow.Docked,
  devices: List<MobileDevice> = ShowcaseDevices.connected,
  logs: DeviceLogs = ShowcaseDevices.androidLogs,
  screen: DeviceScreen = ShowcaseDevices.screen(),
  nearby: List<NearbyDevice> = emptyList(),
  apps: List<DeviceApp>? = null,
  /** Devices mirrored in windows of their own; each shows [logs] and [screen] too. */
  windows: List<DeviceId> = emptyList(),
  recordings: Map<DeviceId, ScreenRecording> = emptyMap(),
  lastRecording: RecordingResolution? = null,
) = scene(
  settings = AppSettings(mobilePlugin = true, devicesLayout = layout),
  view = { copy(devices = panel, devicesWindow = window, deviceWindows = windows.associateWith { DeviceWindowState(DevicePageState(it)) }) },
  mobile = MobileInput(
    tools = ShowcaseDevices.tools,
    devices = devices,
    logs = (listOfNotNull(panel.shownDevice) + windows).associateWith { logs },
    apps = listOfNotNull(panel.shownDevice).mapNotNull { id -> apps?.let { id to it } }.toMap(),
    screens = (listOfNotNull(panel.shownDevice) + windows).associateWith { screen },
    nearby = nearby,
    recordings = recordings,
    nowMillis = Now,
    home = ShowcaseFixtures.Home,
    lastRecording = lastRecording,
  ),
)

/** The device whose page the panel shows, if any. */
private val DevicesViewState.shownDevice: DeviceId? get() = WorkspaceViewState(devices = this).panelPage?.deviceId

/** The moment the showcase is set at, so "2 h ago" reads the same in every render. */
private const val Now: Long = 1_793_600_000_000
private const val Minute: Long = 60_000
private const val Hour: Long = 60 * Minute
private const val Day: Long = 24 * Hour

private object ShowcaseSources {
  val racyComment: String = SampleSources.commentTexts.getValue("rl:19")
  const val rangeComment: String =
    "These three lines run on every request, even when the bucket is already full. Return early at the cap and skip the refill math."
}
