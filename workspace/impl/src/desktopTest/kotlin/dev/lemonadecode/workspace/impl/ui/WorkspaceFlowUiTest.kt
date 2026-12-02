package dev.lemonadecode.workspace.impl.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onParent
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.tripleClick
import androidx.compose.ui.test.withKeyDown
import dev.lemonadecode.domain.mobile.LogPackages
import dev.lemonadecode.domain.review.CommentStatus
import dev.lemonadecode.domain.review.DiffState
import dev.lemonadecode.domain.review.Review
import dev.lemonadecode.domain.session.LinkedWorktree
import dev.lemonadecode.domain.session.SessionId
import dev.lemonadecode.domain.session.SessionPlacement
import dev.lemonadecode.domain.session.SessionStatus
import dev.lemonadecode.domain.session.SubSessionLocation
import dev.lemonadecode.domain.settings.ThemePreference
import dev.lemonadecode.imports.fake.FakeSessionImportService
import dev.lemonadecode.mobile.fake.FakeMobileService
import dev.lemonadecode.platform.designsystem.LemonadeCodeTheme
import dev.lemonadecode.platform.process.HomeDirectory
import dev.lemonadecode.platform.sound.Chime
import dev.lemonadecode.platform.sound.testing.FakeSoundPlayer
import dev.lemonadecode.platform.terminal.TerminalClipboard
import dev.lemonadecode.platform.terminal.TerminalLaunch
import dev.lemonadecode.platform.terminal.TerminalSession
import dev.lemonadecode.review.fake.FakeReviewService
import dev.lemonadecode.sessions.api.SessionTerminals
import dev.lemonadecode.sessions.fake.FakeSessionService
import dev.lemonadecode.settings.fake.FakeSettingsService
import dev.lemonadecode.updates.fake.FakeUpdateService
import dev.lemonadecode.workspace.impl.FakeFolderOpener
import dev.lemonadecode.workspace.impl.WorkspacePresenter
import dev.lemonadecode.workspace.impl.WorkspaceScreen
import dev.lemonadecode.workspace.impl.showcase.ShowcaseDevices
import dev.lemonadecode.workspace.impl.showcase.ShowcaseFixtures
import dev.lemonadecode.workspace.ui.WorkspaceContent
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The real presenter driving the real UI, with fakes behind the services: what a person does,
 * click by click, and what Lemonade Code asks of its services in return.
 */
@OptIn(ExperimentalTestApi::class)
class WorkspaceFlowUiTest {
  private val sessions = FakeSessionService().apply { homeFolder = ShowcaseFixtures.Home }
  private val reviews = FakeReviewService()
  private val settings = FakeSettingsService()
  private val updates = FakeUpdateService()
  private val mobile = FakeMobileService()
  private val sounds = FakeSoundPlayer()
  private val folders = FakeFolderOpener()
  private val presenter = WorkspacePresenter(
    sessionService = sessions,
    reviewService = reviews,
    settingsService = settings,
    homeDirectory = object : HomeDirectory {
      override val path: String = ShowcaseFixtures.Home
    },
    updateService = updates,
    mobileService = mobile,
    soundPlayer = sounds,
    sessionImports = FakeSessionImportService(),
    folderOpener = folders,
    clock = { 0L },
  )
  private val ar = SessionId("ar")

  private fun withRepository() {
    sessions.setSessions(listOf(ShowcaseFixtures.session("ar", "api-ratelimit")))
    reviews.setReview(ar, Review(DiffState.Ready(ShowcaseFixtures.snapshot), emptyList()))
  }

  private fun flow(block: DesktopComposeUiTest.() -> Unit) = runDesktopComposeUiTest(width = 1440, height = 900) {
    setContent {
      LemonadeCodeTheme {
        WorkspaceContent(
          model = presenter.present(),
          terminal = { id, modifier -> Box(modifier.testTag("terminal:$id")) },
        )
      }
    }
    waitForIdle()
    block()
  }

  private fun DesktopComposeUiTest.waitFor(matcher: androidx.compose.ui.test.SemanticsMatcher) = waitUntil(timeoutMillis = 5_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

  /** Waits until nothing matches [matcher]: a page that slid away is gone, not still fading. */
  private fun DesktopComposeUiTest.waitForGone(matcher: androidx.compose.ui.test.SemanticsMatcher) = waitUntil(timeoutMillis = 5_000) { onAllNodes(matcher).fetchSemanticsNodes().isEmpty() }

  @Test
  fun `the empty workspace opens a terminal at home`() = flow {
    onNodeWithText("No sessions yet").assertExists()
    onNodeWithText("New terminal").performClick()
    waitFor(hasTestTag("terminal:terminal-1"))
    assertEquals(listOf<String?>(null), sessions.opened)
    onNodeWithText("~/").assertDoesNotExist()
    onNodeWithText("zsh · ~").assertExists()
    // A plain terminal shows no status; one appears only when an agent in it reports.
    listOf("idle", "working", "needs input").forEach { onNodeWithText(it).assertDoesNotExist() }
    sessions.setStatus(SessionId("terminal-1"), SessionStatus.Working)
    waitFor(hasText("working"))
  }

  @Test
  fun `a line comment goes from the diff into the terminal`() {
    withRepository()
    flow {
      onNodeWithText("Diff").performClick()
      waitFor(hasText("rateLimit.ts", substring = true))
      assertTrue(reviews.refreshed.contains(ar))

      onNodeWithText("Date.now", substring = true).performMouseInput { moveTo(center) }
      waitFor(androidx.compose.ui.test.hasContentDescription("Comment on rateLimit.ts:18"))
      onNodeWithContentDescription("Comment on rateLimit.ts:18").performMouseInput {
        moveTo(center)
        press()
        release()
      }
      waitFor(hasText("Comment on src/middleware/rateLimit.ts:18"))
      onNode(hasSetTextAction()).performTextInput("Read the clock once per request.")
      onNodeWithText("Add comment").performClick()

      waitFor(hasText("Read the clock once per request."))
      onNodeWithText("1 unsent comment").assertExists()
      val comment = reviews.reviewOf(ar).comments.single()
      assertEquals(18 to 18, comment.start.line to comment.end.line)

      onNodeWithText("Paste into terminal").performClick()
      waitFor(hasTestTag("terminal:ar"))
      assertEquals(listOf(ar), reviews.sentToSession)
      assertTrue(reviews.reviewOf(ar).comments.all { it.status is CommentStatus.Sent })
    }
  }

  @Test
  fun `settings change the theme and keep awake, one page at a time`() {
    withRepository()
    flow {
      onNodeWithContentDescription("Settings").performClick()
      waitFor(hasText("General"))
      onNodeWithText("General").performClick()
      waitFor(hasText("Light"))
      onNodeWithText("Light").performClick()
      // Language is a page inside General: Back steps out of it one level at a time.
      onNodeWithText("Language").performClick()
      waitFor(hasText("Deutsch"))
      onNodeWithContentDescription("Back").performClick()
      waitForGone(hasText("Deutsch"))
      onNodeWithText("Animations").assertExists()
      onNodeWithContentDescription("Back").performClick()
      waitForGone(hasText("Animations"))
      onNode(hasText("Sessions") and hasText("1 on")).performClick()
      waitFor(hasText("Keep awake while sessions work"))
      onNode(isToggleable() and hasText("Keep awake while sessions work")).performClick()
      waitUntil(timeoutMillis = 5_000) { settings.settings.value.keepAwake }
      assertEquals(ThemePreference.Light, settings.settings.value.theme)
    }
  }

  @Test
  fun `settings play each status sound, and turn them off`() {
    withRepository()
    flow {
      onNodeWithContentDescription("Settings").performClick()
      waitFor(hasText("Sessions") and hasText("1 on"))
      onNode(hasText("Sessions") and hasText("1 on")).performClick()
      waitFor(hasText("Agent needs input"))
      onAllNodesWithText("Play")[1].performClick()
      waitUntil(timeoutMillis = 5_000) { sounds.played == listOf(Chime.DoubleDing) }

      onNode(isToggleable() and hasText("Sounds")).performClick()
      waitUntil(timeoutMillis = 5_000) { !settings.settings.value.statusSounds }
      onNodeWithContentDescription("Back").performClick()
      waitFor(hasText("Sessions") and hasText("All off"))
    }
  }

  @Test
  fun `a sub-session opens in a new worktree and gets selected`() {
    withRepository()
    flow {
      onNodeWithContentDescription("New sub-session").performClick()
      waitFor(hasText("New worktree"))
      onNodeWithText("New worktree").performClick()
      waitFor(hasSetTextAction() and hasText("worktree/testing-things"))
      onNode(hasSetTextAction()).performTextReplacement("feat/login")
      waitFor(hasText("~/code/storefront.worktrees/login"))
      // The panel names the sub-session as the list will.
      onNodeWithText("login").assertExists()
      onNode(hasSetTextAction()).performKeyInput { pressKey(Key.Enter) }
      waitFor(hasText("sub-session · worktree"))
      val call = sessions.started.single()
      assertEquals(SubSessionLocation.NewWorktree to "feat/login", call.location to call.branch)
      assertEquals(SubSessionLocation.NewWorktree, settings.settings.value.subSessionLocation)
      // The list names it after its worktree too.
      waitFor(hasText("login") and hasAnyAncestor(hasContentDescription("Sessions")))
    }
  }

  @Test
  fun `right click starts a worktree on the suggested branch with just Enter`() {
    sessions.setSessions(listOf(ShowcaseFixtures.session("ar", "api-ratelimit"), ShowcaseFixtures.session("cf", "checkout-flake")))
    sessions.worktreeBranchSuggestion = "worktree/generating-bugs"
    flow {
      onNodeWithText("checkout-flake").performMouseInput { rightClick(center) }
      waitFor(hasText("New sub-session in new worktree"))
      onNodeWithText("New sub-session in new worktree").performClick()
      waitFor(hasSetTextAction() and hasText("worktree/generating-bugs"))
      onNodeWithText("~/code/storefront.worktrees/generating-bugs").assertExists()
      onNode(hasSetTextAction()).performKeyInput { pressKey(Key.Enter) }
      waitFor(hasText("sub-session · worktree"))
      val call = sessions.started.single()
      assertEquals(SessionId("cf") to "worktree/generating-bugs", call.parentId to call.branch)
      // Under checkout-flake, by its worktree's name.
      waitFor(hasText("generating-bugs") and hasAnyAncestor(hasContentDescription("Sessions")))
    }
  }

  @Test
  fun `command W closes the selected session`() {
    withRepository()
    flow {
      onAllNodes(isRoot())[0].performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.W) } }
      waitFor(hasText("No sessions yet"))
      assertEquals(listOf(ar), sessions.closed)
    }
  }

  @Test
  fun `right click renames a session in place, middle click closes one that isn't selected`() {
    sessions.setSessions(listOf(ShowcaseFixtures.session("ar", "api-ratelimit"), ShowcaseFixtures.session("cf", "checkout-flake")))
    flow {
      onNodeWithText("checkout-flake").performMouseInput { rightClick(center) }
      waitFor(hasText("Rename"))
      onNodeWithText("Rename").performClick()
      waitFor(hasSetTextAction())
      // The whole name starts selected, so typing replaces it.
      onNode(hasSetTextAction()).performTextInput("flaky checkout")
      onNode(hasSetTextAction()).performKeyInput { pressKey(Key.Enter) }
      waitFor(hasText("flaky checkout"))
      onNode(hasSetTextAction()).assertDoesNotExist()
      assertEquals(listOf<Pair<SessionId, String?>>(SessionId("cf") to "flaky checkout"), sessions.renamed)

      onNodeWithText("flaky checkout").performMouseInput {
        moveTo(center)
        press(MouseButton.Tertiary)
        release(MouseButton.Tertiary)
      }
      waitFor(hasText("api-ratelimit"))
      waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("flaky checkout")).fetchSemanticsNodes().isEmpty() }
      assertEquals(listOf(SessionId("cf")), sessions.closed)
    }
  }

  @Test
  fun `dragging a session up the tree puts it there with its sub-session, and assistive technology moves it back`() {
    sessions.setSessions(
      listOf(
        ShowcaseFixtures.session("ar", "api-ratelimit"),
        ShowcaseFixtures.session("cf", "checkout-flake"),
        ShowcaseFixtures.session("cf1", "retry-on-timeout", parent = "cf"),
      ),
    )
    fun order() = sessions.sessions.value.map { it.id.value }

    // The rows in the sidebar, not the header's name of the one shown.
    fun DesktopComposeUiTest.row(name: String) = onNode(hasText(name) and hasAnyAncestor(hasContentDescription("Sessions")))
    flow {
      val row = row("checkout-flake")
      val from = row.fetchSemanticsNode().boundsInRoot.center
      val to = row("api-ratelimit").fetchSemanticsNode().boundsInRoot.center
      row.performMouseInput {
        moveTo(center)
        press()
        moveTo(center + Offset(0f, to.y - from.y), delayMillis = 50)
        release()
      }
      waitUntil(timeoutMillis = 5_000) { sessions.moved.isNotEmpty() }
      assertEquals(listOf(SessionId("cf") to 0), sessions.moved)
      assertEquals(listOf("cf", "cf1", "ar"), order())
      // The tree draws the new order once the lifted row has glided into place.
      waitUntil(timeoutMillis = 5_000) {
        row("checkout-flake").fetchSemanticsNode().boundsInRoot.top < row("api-ratelimit").fetchSemanticsNode().boundsInRoot.top
      }
      onAllNodes(hasText("checkout-flake")).assertCountEquals(1)

      // Offered on the row, as a screen reader finds it, not in the menu.
      row("checkout-flake").performCustomAccessibilityActionWithLabel("Move down")
      waitUntil(timeoutMillis = 5_000) { order() == listOf("ar", "cf", "cf1") }
      assertEquals(listOf(SessionId("cf") to 0, SessionId("cf") to 1), sessions.moved)
    }
  }

  @Test
  fun `the menu opens a session's folder in the file manager, or says it's gone`() {
    sessions.setSessions(
      listOf(
        ShowcaseFixtures.session("ar", "api-ratelimit"),
        ShowcaseFixtures.session("cf", "checkout-flake", folder = "${ShowcaseFixtures.Home}/scratch"),
      ),
    )
    folders.missing += "${ShowcaseFixtures.Home}/scratch"
    flow {
      // The row in the sidebar, not the header's name of the one shown.
      onNode(hasText("api-ratelimit") and hasAnyAncestor(hasContentDescription("Sessions"))).performMouseInput { rightClick(center) }
      waitFor(hasText("Open folder"))
      onNodeWithText("Open folder").performClick()
      waitForGone(hasText("Open folder"))
      assertEquals(listOf(ShowcaseFixtures.Repo), folders.opened)

      onNodeWithText("checkout-flake").performMouseInput { rightClick(center) }
      waitFor(hasText("Open folder"))
      onNodeWithText("Open folder").performClick()
      waitFor(hasText("That folder no longer exists: ~/scratch"))
      assertEquals(listOf(ShowcaseFixtures.Repo), folders.opened)
    }
  }

  private val worktree = LinkedWorktree("${ShowcaseFixtures.Repo}.worktrees/sub-2", "feat/rate-limit-sub-2", ShowcaseFixtures.Repo, hasChanges = true)

  /** api-ratelimit in the main checkout, and sub-2, a sub-session of it in a worktree with changes. */
  private fun withWorktree() {
    sessions.setSessions(
      listOf(
        ShowcaseFixtures.session("ar", "api-ratelimit"),
        ShowcaseFixtures.session("s2", "sub-2", parent = "ar", branch = worktree.branch, placement = SessionPlacement.Worktree, folder = worktree.path, mainCheckout = worktree.mainCheckout),
      ),
    )
    sessions.worktrees = listOf(worktree)
  }

  @Test
  fun `closing a session in a worktree from its menu asks first, then closes it and deletes the worktree`() {
    withWorktree()
    flow {
      onNodeWithText("sub-2").performMouseInput { rightClick(center) }
      waitFor(hasText("Close session"))
      onNodeWithText("Close session").performClick()
      waitFor(hasText("Close sub-2?"))
      onNodeWithText("Has uncommitted changes that will be lost").assertExists()
      assertTrue(sessions.closed.isEmpty(), "nothing closes before the answer")

      onNodeWithText("Close and delete worktree").performClick()
      waitFor(hasText("Deleted the worktree ~/code/storefront.worktrees/sub-2"))
      onNode(isDialog()).assertDoesNotExist()
      assertEquals(listOf(SessionId("s2")), sessions.closed)
      assertEquals(listOf(FakeSessionService.RemoveWorktreeCall(worktree, force = true, stillOpen = emptyList())), sessions.removedWorktrees)
    }
  }

  @Test
  fun `command W in a worktree asks, and Escape keeps the session open`() {
    withWorktree()
    flow {
      onNodeWithText("sub-2").performClick()
      waitFor(hasText("sub-session · worktree"))
      onAllNodes(isRoot())[0].performKeyInput { withKeyDown(Key.MetaLeft) { pressKey(Key.W) } }
      waitFor(isDialog())
      onNode(isDialog()).performKeyInput { pressKey(Key.Escape) }
      waitUntil(timeoutMillis = 5_000) { onAllNodes(isDialog()).fetchSemanticsNodes().isEmpty() }
      onNodeWithText("sub-session · worktree").assertExists()
      assertTrue(sessions.closed.isEmpty())
      assertTrue(sessions.removedWorktrees.isEmpty())
    }
  }

  @Test
  fun `a new worktree's sub-session, closed with a middle click, can keep its worktree`() {
    withRepository()
    flow {
      onNodeWithContentDescription("New sub-session").performClick()
      waitFor(hasText("New worktree"))
      onNodeWithText("New worktree").performClick()
      waitFor(hasSetTextAction() and hasText("worktree/testing-things"))
      onNode(hasSetTextAction()).performKeyInput { pressKey(Key.Enter) }
      waitFor(hasText("sub-session · worktree"))

      // The row in the sidebar, named after its worktree, not the header naming the selected session.
      onNode(hasText("testing-things") and hasAnyAncestor(hasContentDescription("Sessions"))).performMouseInput {
        moveTo(center)
        press(MouseButton.Tertiary)
        release(MouseButton.Tertiary)
      }
      waitFor(hasText("Close testing-things?"))
      onNodeWithText("Has uncommitted changes that will be lost").assertDoesNotExist()
      onNodeWithText("Only the folder is deleted. The branch worktree/testing-things stays.").assertExists()
      onNodeWithText("Close, keep worktree").performClick()
      waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("testing-things")).fetchSemanticsNodes().isEmpty() }
      assertEquals(1, sessions.closed.size)
      assertTrue(sessions.removedWorktrees.isEmpty())
      assertEquals(1, sessions.worktrees.size, "the worktree stays")
    }
  }

  @Test
  fun `a session's right-click menu closes it too, and goes with it`() {
    sessions.setSessions(listOf(ShowcaseFixtures.session("ar", "api-ratelimit"), ShowcaseFixtures.session("cf", "checkout-flake")))
    flow {
      onNodeWithText("checkout-flake").performMouseInput { rightClick(center) }
      waitFor(hasText("Close session"))
      onNodeWithText("Close session").performClick()
      // The row and the menu's header, which names it, both go.
      waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("checkout-flake")).fetchSemanticsNodes().isEmpty() }
      onNodeWithText("Close session").assertDoesNotExist()
      waitFor(hasText("api-ratelimit"))
      assertEquals(listOf(SessionId("cf")), sessions.closed)
    }
  }

  @Test
  fun `a session archived from its menu waits under Archived and comes back where it was`() {
    sessions.setSessions(listOf(ShowcaseFixtures.session("ar", "api-ratelimit"), ShowcaseFixtures.session("cf", "checkout-flake")))
    flow {
      onNodeWithText("checkout-flake").performMouseInput { rightClick(center) }
      waitFor(hasText("Archive"))
      onNodeWithText("Archive").performClick()
      waitFor(hasContentDescription("Show archived sessions"))
      // Folded at first: the session isn't listed anywhere, but the toast says where it went.
      onNode(hasText("checkout-flake") and hasAnyAncestor(hasContentDescription("Sessions"))).assertDoesNotExist()
      onNodeWithText("Archived checkout-flake").assertExists()
      assertEquals(listOf(SessionId("cf")), sessions.archivedIds)
      assertTrue(sessions.closed.isEmpty())

      onNodeWithContentDescription("Show archived sessions").performClick()
      waitFor(hasContentDescription("Restore checkout-flake"))
      onNodeWithContentDescription("Restore checkout-flake").performClick()
      waitFor(hasTestTag("terminal:cf"))
      waitUntil(timeoutMillis = 5_000) { onAllNodes(hasContentDescription("Hide archived sessions")).fetchSemanticsNodes().isEmpty() }
      assertEquals(listOf(SessionId("cf")), sessions.unarchivedIds)
    }
  }

  @Test
  fun `a live terminal copies a selection only once copy on select is on, and the toast leaves it focused and selected`() {
    withRepository()
    val copied = mutableListOf<String>()
    val clipboard = object : TerminalClipboard {
      override fun read(): String? = null

      override fun write(text: String) {
        copied += text
      }
    }
    val launch = TerminalLaunch(listOf("/bin/sh", "-c", "printf 'alpha beta\\ngamma delta\\n'; sleep 30"), System.getProperty("java.io.tmpdir"))
    TerminalSession(launch).use { session ->
      val terminals = object : SessionTerminals {
        override fun terminal(id: SessionId): TerminalSession? = session.takeIf { id == ar }
      }
      runDesktopComposeUiTest(width = 1440, height = 900) {
        setContent { WorkspaceScreen({ presenter }, terminals, clipboard).Content(model = presenter.present()) }
        waitFor(hasText("gamma delta", substring = true))
        val first = onNodeWithText("alpha beta", substring = true)
        first.performMouseInput { tripleClick(Offset(4f, centerY)) }
        waitForIdle()
        onNodeWithText("Copied the selection").assertDoesNotExist()
        assertEquals(emptyList(), copied)

        runBlocking { settings.update { it.copy(copyOnSelect = true) } }
        waitForIdle()
        // Two copies, the word and then the line, with the toast already up for the second.
        first.performMouseInput { tripleClick(Offset(4f, centerY)) }
        waitFor(hasText("Copied the selection"))
        assertEquals(listOf("alpha", "alpha beta"), copied)

        // The terminal keeps the focus, and the line its highlight.
        first.onParent().assertIsFocused()
        val row = first.fetchSemanticsNode().boundsInRoot
        val next = onNodeWithText("gamma delta", substring = true).fetchSemanticsNode().boundsInRoot
        val pixels = onRoot().captureToImage().toPixelMap()
        val x = (row.left + 400f).toInt()
        assertNotEquals(pixels[x, next.center.y.toInt()], pixels[x, row.center.y.toInt()])
      }
    }
  }

  @Test
  fun `a device's log narrows to the apps ticked, and goes back to the app in front`() {
    withRepository()
    runBlocking { settings.update { it.copy(mobilePlugin = true) } }
    mobile.setDevices(ShowcaseDevices.connected)
    mobile.logs.value = mapOf(ShowcaseDevices.pixel.id to ShowcaseDevices.androidLogs)
    mobile.apps.value = mapOf(ShowcaseDevices.pixel.id to ShowcaseDevices.apps)
    flow {
      waitFor(hasContentDescription("Devices"))
      onNodeWithContentDescription("Devices").performClick()
      waitFor(hasText("Pixel 8"))
      onNodeWithText("Pixel 8").performClick()
      waitFor(hasContentDescription("Choose whose logs to show"))
      assertEquals(LogPackages.AppInFront, mobile.logPackages.value[ShowcaseDevices.pixel.id])

      onNodeWithContentDescription("Choose whose logs to show").performClick()
      waitFor(hasText("com.teya.pos"))
      onNodeWithText("com.teya.pos").performClick()
      waitUntil(timeoutMillis = 5_000) { mobile.logPackages.value[ShowcaseDevices.pixel.id] == LogPackages.Only(setOf("com.teya.pos")) }
      onNodeWithText("Show logs from").assertExists()

      // Its button closes it again, rather than closing and opening it at once.
      onNodeWithContentDescription("Choose whose logs to show").performClick()
      waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Show logs from")).fetchSemanticsNodes().isEmpty() }

      onNodeWithContentDescription("Choose whose logs to show").performClick()
      waitFor(hasText("App in front"))
      onNodeWithText("App in front").performClick()
      waitUntil(timeoutMillis = 5_000) { mobile.logPackages.value[ShowcaseDevices.pixel.id] == LogPackages.AppInFront }
      waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Show logs from")).fetchSemanticsNodes().isEmpty() }
    }
  }
}
