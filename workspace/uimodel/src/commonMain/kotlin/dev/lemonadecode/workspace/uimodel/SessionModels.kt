package dev.lemonadecode.workspace.uimodel

import androidx.compose.runtime.Immutable
import dev.lemonadecode.platform.localization.LemonadeCodeString

/** A session's status as shown; [Shell] (a plain terminal, no agent reporting) shows nothing. */
public enum class SessionStatus { Shell, Idle, Working, NeedsInput, Exited }

/**
 * The sessions column. On wide windows it is a sidebar ([expanded]) or a rail of tiles; on narrow
 * windows it becomes a drawer ([drawerOpen]). Which one shows is decided by the UI from the width.
 */
@Immutable
public data class SessionsPanelModel(
  val expanded: Boolean,
  /** The sidebar's width in dp, between [MinSidebarWidth] and [MaxSidebarWidth]. */
  val sidebarWidth: Int,
  val drawerOpen: Boolean,
  val navigation: SessionNavigationModel,
  val tiles: List<SessionTileModel>,
  /** The right-click menu, on the row or tile of its session; null when closed. */
  val menu: SessionMenuModel? = null,
  /** The Archived section at the bottom of the sidebar; null while nothing is archived. */
  val archived: ArchivedSessionsModel? = null,
) {
  public companion object {
    /** How far the sidebar can be dragged, in dp. */
    public const val MinSidebarWidth: Int = 180
    public const val MaxSidebarWidth: Int = 480
  }
}

/**
 * A session's right-click menu. It names the session and where it is, so it's clear what the
 * actions apply to; Rename turns the same panel into a name field ([rename]).
 */
@Immutable
public data class SessionMenuModel(
  val sessionId: String,
  /** The session's name, as shown in the list. */
  val title: String,
  /** Its folder with `~` for home, and its branch: `~/code/storefront · feat/rate-limit`. */
  val location: String,
  /** The folder, absolute, for "Copy folder path" and "Open folder". */
  val folderPath: String,
  /** False where sub-sessions can't nest (the flat list): the sub-session items are left out. */
  val canStartSubSession: Boolean,
  /** The branch a same-folder sub-session shares; null outside a git checkout. */
  val branch: String?,
  /** False outside a git checkout, where a sub-session can only share the folder. */
  val worktreeAvailable: Boolean,
  /** Set while the menu shows the rename field instead of its items. */
  val rename: SessionRenameModel? = null,
  /** Set while the menu asks for a new worktree's branch instead of showing its items. */
  val newWorktree: WorktreeBranchModel? = null,
)

/**
 * Sessions put away with Archive, the most recently archived first: folded under its header until
 * [open]. Each can be restored or deleted for good.
 */
@Immutable
public data class ArchivedSessionsModel(
  val open: Boolean,
  val rows: List<ArchivedSessionRowModel>,
)

@Immutable
public data class ArchivedSessionRowModel(
  val id: String,
  val name: String,
  /** What ran in it and where, as a session row says it. */
  val meta: LemonadeCodeString,
  /** The sub-sessions archived with it, which come back with it. */
  val subSessionCount: Int,
)

@Immutable
public data class SessionRenameModel(
  /** What the field starts with: the name shown now. */
  val name: String,
  /** The name the app gives it; saving it goes back to following the folder. */
  val automaticName: String,
)

@Immutable
public sealed interface SessionNavigationModel {
  /** One level of nesting, sub-sessions hang off their parent with an elbow. */
  @Immutable
  public data class Flat(val rows: List<SessionListRowModel>) : SessionNavigationModel

  /**
   * Any depth, drawn as an indented tree with lineage rails. A row can be dragged up or down
   * among its siblings; [drag] is set while one is.
   */
  @Immutable
  public data class Tree(
    val rows: List<SessionTreeRowModel>,
    val drag: SessionDragModel? = null,
  ) : SessionNavigationModel
}

/**
 * A session's row picked up in the tree. It lifts out of the list and follows the pointer, while
 * its rows and those of its sub-sessions, which move with it, fade where they were.
 */
@Immutable
public data class SessionDragModel(
  val sessionId: String,
  /** Where letting go would put it; null where it already is, so letting go changes nothing. */
  val drop: SessionDropModel?,
)

/** The line between two rows that shows where a dragged session would go, indented to its siblings. */
@Immutable
public data class SessionDropModel(
  /** The row the line is drawn against. */
  val rowId: String,
  /** Under that row rather than over it: after the last sibling, it's the last row nested under that one. */
  val below: Boolean,
)

@Immutable
public data class SessionListRowModel(
  val id: String,
  val name: String,
  val meta: LemonadeCodeString,
  val status: SessionStatus,
  val selected: Boolean,
  val isSubSession: Boolean,
  /** A sibling is above it to swap places with: assistive technology is offered Move up. */
  val canMoveUp: Boolean = false,
  /** A sibling is below it to swap places with: Move down. */
  val canMoveDown: Boolean = false,
)

@Immutable
public data class SessionTreeRowModel(
  val id: String,
  val name: String,
  val meta: LemonadeCodeString,
  val status: SessionStatus,
  val selected: Boolean,
  /** 0 for a root session. Roots show the computer icon, nested rows don't. */
  val depth: Int,
  /** One entry per ancestor level between the root and this row's parent. */
  val guides: List<TreeGuideModel>,
  /** The elbow or tee joining this row to its parent; null for roots. */
  val connector: TreeConnectorModel?,
  /** Present when the row has descendants that can be folded away. */
  val fold: TreeFoldModel?,
  /** A sibling is above it to swap places with: assistive technology is offered Move up. */
  val canMoveUp: Boolean = false,
  /** A sibling is below it to swap places with: Move down. */
  val canMoveDown: Boolean = false,
)

/** A vertical rail passing this row on its way to a later sibling of an ancestor. */
@Immutable
public data class TreeGuideModel(
  val visible: Boolean,
  /** Lit in brand lime when it is part of the path to the selected session. */
  val highlighted: Boolean,
)

@Immutable
public data class TreeConnectorModel(
  val isLastChild: Boolean,
  val upperHighlighted: Boolean,
  val lowerHighlighted: Boolean,
  val branchHighlighted: Boolean,
)

@Immutable
public data class TreeFoldModel(
  val folded: Boolean,
  val descendantCount: Int,
)

@Immutable
public data class SessionTileModel(
  val id: String,
  val name: String,
  val initials: String,
  val status: SessionStatus,
  val selected: Boolean,
  val isSubSession: Boolean,
  /** A sibling is above it to swap places with: assistive technology is offered Move up. */
  val canMoveUp: Boolean = false,
  /** A sibling is below it to swap places with: Move down. */
  val canMoveDown: Boolean = false,
)

/**
 * Title row of the main panel. [parentName] adds the "← parent /" back link used when
 * sub-sessions are one level deep.
 */
@Immutable
public data class SessionHeaderModel(
  val name: String,
  val parentName: String?,
  val tags: List<HeaderTagModel>,
  val canStartSubSession: Boolean,
)

@Immutable
public data class HeaderTagModel(
  val label: LemonadeCodeString,
  val icon: HeaderTagIcon = HeaderTagIcon.None,
)

public enum class HeaderTagIcon { None, SubSession, Terminal }
