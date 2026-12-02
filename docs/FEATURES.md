# Features

Everything Lemonade Code can do, one screen at a time. New here? The [README](../README.md) has the
short tour.

- [Sessions](#sessions)
- [The terminal](#the-terminal)
- [Reviewing changes](#reviewing-changes)
- [Comments](#comments)
- [Sending comments](#sending-comments)
- [Sub-sessions and worktrees](#sub-sessions-and-worktrees)
- [Archiving sessions](#archiving-sessions)
- [File previews](#file-previews)
- [Devices](#devices)
- [Settings](#settings)
- [Updates](#updates)
- [Sessions come back](#sessions-come-back)
- [Bring sessions from herdr](#bring-sessions-from-herdr)
- [Shortcuts](#shortcuts)

---

## Sessions

A session is a terminal. It runs your own login shell and starts in your home folder, exactly like a
new terminal window. Open as many as you like with **+** or **⌘T**.

<img src="images/terminals.png" width="100%" alt="Four sessions in the sidebar and a terminal where Claude Code finished its work">

As you `cd` around, Lemonade Code follows along. The session's name, the top bar, the diff and your
comments all switch to the folder and branch the shell is in. While a program runs in it, they follow
the program instead. Claude Code is followed to wherever it says it's working once that's another
checkout, so when it moves into a worktree, or `cd`s into another repository with its own shell, the
session moves with it, branch included. Within the checkout it started in, the branch and the diff
stay the same, so the session stays put. Outside git, so does a folder inside the one it started in:
Claude started in your home folder going into `~/Downloads` doesn't rename the session. Once Claude
quits, or you suspend it, the session is wherever your shell is again.

**Status at a glance.** When an agent like Claude Code is running, the session shows what it's doing:

| Status | Meaning |
|---|---|
| 🟡 **working** | The agent (or one of its background agents) is busy. |
| 🔵 **needs input** | Something is waiting for you: a permission, a question or an error. |
| ⚪ **idle** | Done, and waiting for your next message. |
| ◌ **exited** | The shell itself has ended: you typed `exit`, pressed Ctrl-D, or it crashed. Its dot is fainter than idle's. |

A plain shell shows no status, until it exits. Under each name you'll see what's running and where,
for example `claude · feat/rate-limit`, or the folder when you're outside a git repository.

An exited session stays in the list until you close it, and comes back in a fresh shell the next
time the app opens. Turn on [Settings › Sessions › Close exited sessions](#settings) and it closes by
itself instead, with a toast naming it. A session with sub-sessions still open under it stays
exited until they're gone, so typing `exit` in a parent never ends what runs under it, and one that
would leave a worktree unused [asks first](#closing-a-worktrees-session).

**Hear it, too.** When an agent finishes, Lemonade Code plays a soft ding, and when one needs your
input, a double ding, whichever session it's in. You can turn this off in
[Settings › Sessions › Sounds](#settings).

**Make room.** Drag the sidebar's edge to resize it; the width is remembered. Collapse it to a slim
rail of initials with the button at the top left. On a narrow window the sessions slide in as a
drawer, and a dot on the toggle tells you when one of them needs input.

<table>
<tr>
<td width="50%"><img src="images/narrow-drawer.png" alt="A narrow window with the sessions drawer open"></td>
<td width="50%"><img src="images/narrow-wrap.png" alt="A narrow window with the drawer closed and the toolbars wrapped"></td>
</tr>
<tr>
<td align="center"><sub>The drawer, open</sub></td>
<td align="center"><sub>Closed, with toolbars that wrap to fit</sub></td>
</tr>
</table>

**Put them in order.** Drag a session up or down the sidebar to move it. It lifts out of the list
and follows the pointer, its sub-sessions fade where they were because they move with it, and a line
shows where it will go. Let go and it glides into place; **Esc** puts it back. A session moves among
its siblings: the top-level sessions, or the sub-sessions of the same parent. A sub-session stays
under the session it came from, since its folder, branch and diff all start there. The collapsed
rail's tiles can't be dragged, so expand the sidebar first. Each session also declares **Move up**
and **Move down** as accessibility actions, but the desktop runtime the app is built on doesn't pass
those on to screen readers yet. The order is kept, like everything else, the next time the app
opens.

<img src="images/drag-session.png" width="100%" alt="checkout-flake lifted out of the sidebar, its sub-session faded, and a line under scratch where it will go">

**Right-click a session** to rename it, copy its folder path, open its folder in Finder, Explorer
or your Linux desktop's file manager, start a sub-session from it, [archive it](#archiving-sessions)
or close it. On macOS, a folder the system would hand to an app, like an application or an Xcode
project, or can't open as a folder, is shown in its parent instead. If the folder has gone, the app
says so. Middle-click closes it too. **⌘W**
closes the selected session and its sub-sessions. If that would leave a git worktree with no session
in it, you're asked first whether to delete the worktree too (see
[Closing a worktree's session](#closing-a-worktrees-session)). When the selected session closes, its
parent is selected, else the next session at its level, else the one before, as when archiving.

<img src="images/session-menu.png" width="100%" alt="The right-click menu of a session, naming it and its folder">

---

## The terminal

It's a real terminal, so everything you already use works: your prompt, your aliases, full-screen
programs and coding agents.

- **Select** by dragging. Double-click selects a word, triple-click a line, and Shift-click extends
  the selection.
- **Copy, paste and select all** with ⌘C, ⌘V and ⌘A on macOS, or Ctrl+Shift+C, Ctrl+Shift+V and
  Ctrl+Shift+A on Windows and Linux.
- **Copy as you select.** With [Settings › Terminal › Copy on select](#settings) on, a selection you
  make with the mouse is copied as soon as you finish it, whether you drag, Shift-click to extend it,
  double-click or triple-click. It's copied without the indentation its lines share, so text from an
  agent's indented reply pastes flush left, even when you start dragging at the first letter of a
  line rather than in the space before it. ⌘C (Ctrl+Shift+C) leaves the indentation out too while
  the setting is on. Select all doesn't copy by itself, and a click or a drag over empty space
  leaves the clipboard as it was. Each copy is confirmed by a brief **Copied the selection** toast
  that goes away by itself, leaving the terminal focused and the text selected. A warning already
  showing, like a disk running low, keeps its place instead. ⌘C copies without a toast.
- **Scroll back** with the mouse wheel. Full-screen programs that handle the mouse themselves, like
  Claude Code's fullscreen mode, get the wheel instead, so it scrolls their own view.
- **Open links** with Ctrl-click (or ⌘-click). That covers web addresses written out, even when they
  wrap onto the next line, and links that programs mark for the terminal. A bare `www.` address
  opens over https. Only web and mail links open; a link to a file shows it in your file manager
  instead of running it.
- **Type in any language.** Dead keys and input methods work like anywhere else, so on an
  international layout `'` then `e` types `é`.

---

## Reviewing changes

Switch a session to the **Diff** tab to see what changed in its folder.

<img src="images/review-diff.png" width="100%" alt="The diff with the changed files listed beside it">

- **Against the right branch.** Changes are compared with `main` by default (or your repository's
  default branch), and only what your branch changed shows, even when your local `main` is behind
  `origin/main`. A sub-session compares with its parent session's branch. Pick any other branch
  from the list next to **vs**: type part of a name to find it, and each branch says when it last
  changed and who made the change. **HEAD** compares with the last commit, so you see only what
  isn't committed yet.
- **Every changed file at a glance.** The list beside the diff names each changed file and its
  comments, and lights up the one you're reading as you scroll. Click a file to jump to it; a folded
  file opens. The list button next to **Changes** hides it. On a narrow window it starts hidden.
- **Everything included.** Uncommitted changes and new files that git doesn't track yet show up too.
- **Readable.** Code is coloured by language, with three lines of context around each change.
- **The whole file.** Press **Full file** to read a changed file top to bottom.
- **A file's path, to copy.** Select the path in a file's header and copy it with ⌘C (Ctrl+C on
  Windows and Linux), or press the copy button beside it.
- **Always fresh.** The diff reloads when you open it, when you press refresh, and when the agent in
  the terminal finishes working.

---

## Comments

Review the changes the way you'd review a pull request.

<img src="images/comment-line.png" width="100%" alt="One comment posted under line 17 and the comment box open on line 19">

- Click the **+** next to a line to comment on it.
- Drag across lines to comment on a range.
- Comments stay **unsent** until you send them, and the bar at the bottom counts them.
- Press **Preview** to see the exact text that will be sent.

<img src="images/comment-range.png" width="100%" alt="A comment on lines 24 to 26, and lines 28 to 32 selected with the comment box open">

---

## Sending comments

When you're ready, you have two choices.

**Paste into terminal** (⌘↵) pastes all your unsent comments into the program in the terminal, each
with its file and line. It's pasted, not run: nothing happens at a shell prompt, and you press Enter
yourself in whatever program you're using.

<img src="images/send-to-session.png" width="100%" alt="Three review comments pasted into Claude Code, which starts working through them">

**New sub-session** opens a fresh session for the review, so the work starts with a clean context:
just your comments and a pointer to the diff.

<img src="images/send-to-sub-session.png" width="100%" alt="review-1, a sub-session that starts with only the review comments">

Sent comments remember where they went, so you can see which session is handling which note.

---

## Sub-sessions and worktrees

Split work off into sub-sessions. Each one is its own terminal, nested under the session it came
from.

<img src="images/session-tree.png" width="100%" alt="A tree of sessions four levels deep, with the path to the selected one lit in lime">

A sub-session can start in one of two places:

| | Same folder | New worktree |
|---|---|---|
| **Folder** | The parent's folder | A new folder next to the repository, named after the branch, like `storefront.worktrees/generating-bugs` |
| **Branch** | The parent's branch | A new branch you name, starting from the parent's |
| **Name in the list** | `sub-1`, `sub-2`… | The worktree's, like `generating-bugs` |
| **Good for** | Reviews and quick follow-ups | Parallel work that must never collide |

The header says where a sub-session works now, not only where it started: **same folder** while
it's in the checkout its parent runs in, even when that's a worktree and wherever the parent's Claude
has gone, and **worktree** with its branch while it's in a linked worktree of its own, like one its
Claude Code went into.

A new worktree asks for its branch first, filled in with a playful suggestion like
`worktree/generating-bugs`. Press **Enter** to keep it, or type over it: everything is yours to
rename, `worktree/` included. The folder follows the name as you type, and so does the sub-session:
it's called after the last part of the branch, the same as its folder, so `worktree/generating-bugs`
shows up in the list and the header as `generating-bugs`. If a folder by that name is already there,
or a sibling has the name, `-2` is added to both. A name git won't take, or a branch that already
exists, is caught before anything is created. The same field opens from a session's right-click
menu. Rename the sub-session whenever you like; your name stays.

Before anything is created, the panel shows you the exact name, folder and branch you'll get.

<img src="images/new-worktree.png" width="100%" alt="The New sub-session panel previewing a new worktree's name, folder and branch">

<img src="images/worktree-created.png" width="100%" alt="sub-1 in the same folder and generating-bugs in its own worktree, both under bench-redis">

### Closing a worktree's session

When you close a session (right-click › **Close session**, a middle click or **⌘W**) and that would
leave a git worktree with no session in it, Lemonade Code asks before anything closes. So does a
session that closes by itself once its shell exits, with [Close exited sessions](#settings) on. That
covers a worktree you made for a sub-session and one an agent made for itself, like Claude Code
entering a worktree, and the worktrees of the sub-sessions that close with it. Only a worktree a session runs in
counts: one its Claude Code merely `cd`'d into may be someone else's, and is never offered. A
repository's main checkout is never offered either, and neither is a worktree another open session is
still in, or where any Claude Code running in it is working or was started, even one you suspended
with Ctrl-Z.

The dialog names the session and each worktree, with its folder and branch. A worktree with
uncommitted changes or new files says so: they're lost if you delete it.

| Choice | Does |
|---|---|
| **Close and delete worktree** | Closes the session, then deletes the worktree's folder with `git worktree remove`. The branch stays. |
| **Close, keep worktree** | Closes the session and leaves the folder as it is. |
| **Cancel** or **Esc** | Nothing closes. A session that was closing by itself stays exited, and isn't asked about again. |

When two exited sessions would each leave a worktree unused, they're asked about one at a time.
Closing a session that isn't in a worktree works as before, with no question.

<img src="images/close-worktree.png" width="100%" alt="Closing generating-bugs asks whether to delete its worktree too, warning that it has uncommitted changes and saying its branch stays">

---

## Archiving sessions

Done with a session for now, but not for good? Right-click it and pick **Archive**. Its terminal
stops, and whatever ran in it, and the session moves with its sub-sessions into **Archived** at the
bottom of the sidebar. Nothing about it is lost: its name, its folder, its worktree, its place in
the tree and the Claude Code conversation it had open are all kept, across restarts too. Archiving
never touches a worktree or a branch.

<img src="images/archived.png" width="100%" alt="The Archived section open at the bottom of the sidebar, listing review-2, flaky-login with its two sub-sessions and dotfiles, each with Restore and Delete buttons">

- **Archived** starts folded, with a count, and only shows while something is archived. Open it to
  see what ran in each session and where, and how many sub-sessions went with it.
- **Restore** brings a session back where it was in the tree, with its sub-sessions, and selects it.
  Each starts again in a fresh shell in its folder, the way it would after a restart: Claude Code
  resumes its conversation, and a plain shell shows what it showed before.
- **Delete for good** works like closing: if that leaves a git worktree with no session in it,
  you're asked first whether to delete the worktree too.
- Archived sessions don't [drag](#sessions): restore one to put it in order. One brought back after
  its siblings moved goes back before the one it sat before.

| When | What happens |
|---|---|
| You archive the session you're in | Its parent is selected, else the next session at its level, else the one before it |
| You archive the last open session | The main panel says nothing is open and offers a new terminal; the archived ones wait in the sidebar |
| A sub-session's parent is closed or archived while it's archived | It comes back at the top of the tree. With its parent open, it comes back under it |
| Its folder is gone when you restore it | It opens in your home folder, without resuming its agent, and a message names the folder |
| A sub-session can't come back when you restore it | That sub-session, and those under it, stay under Archived, and a message says how many |
| You archive a session while one of its sub-sessions is still starting | The new sub-session isn't created, and a message says so. Review comments handed to it stay unsent, to send again |
| Closing another session would leave unused a worktree an archived session is in, or its Claude Code was working in | The worktree isn't offered for deletion, since the archived session still needs it |

Archived sessions have no status, make no sound and don't keep the computer awake.

---

## File previews

Some files are easier to review when you can see them. These open on a **Preview** by default; the
chip in the file's header switches between the preview and the text diff.

| Kind | Files | Shown as |
|---|---|---|
| Images | PNG, JPEG, GIF, WebP, BMP, ICO | Before and after, side by side. Animated GIFs and WebPs play, with a pause button and a bar to scrub through their frames |
| Videos | MP4, MOV, M4V, WebM, MKV, AVI, OGV, MPEG | Before and after, side by side, with play, pause and a seek bar. They loop and play without sound |
| Sounds | WAV, MP3, M4A, AAC, Ogg, Opus, FLAC, AIFF, CAF, WMA and more | Before and after, side by side, each with its waveform, play, pause and a seek bar, and its length, codec, sample rate, channels and bitrate |
| Vector art | SVG | Before and after, side by side |
| 3D models | STL, OBJ, PLY, glTF, GLB | Before and after, side by side. Drag to turn, ⌘ or Ctrl + scroll to zoom, double-click to reset |
| Documents | Markdown | Formatted, the way GitHub shows it: tables, task lists, quotes, alerts, code blocks, and the HTML READMEs use, like centered blocks, tables of screenshots and `<details>` |
| Data | CSV, TSV | A table |

Switch between **Before**, **After** and **Side by side** for any file that changed on both sides.

Side by side, the two waveforms of a sound share one time scale, so a sound that got longer,
shorter, louder or quieter shows it at a glance. Click or drag along a waveform to jump there. Only
one sound plays at a time, and it stops when you scroll it away, fold it, or switch to another file
or tab. On a computer with no sound output, the preview still draws and says it can't play there.

Pictures in a Markdown file show too. Pictures from the repository are read from the same side of
the change as the document, so the **Before** side shows the pictures as they were. Pictures from the
web, like badges, are downloaded when the preview opens.

<img src="images/preview-3d.png" width="100%" alt="A 3D mug model before and after, side by side">

<img src="images/preview-image.png" width="100%" alt="An app icon before and after, side by side">

<img src="images/preview-markdown.png" width="100%" alt="A Markdown document drawn formatted">

<img src="images/preview-table.png" width="100%" alt="A CSV file drawn as a table">

---

## Devices

Turn on **Settings › Plugins › Mobile** and a phone button joins the top bar, with the number of
devices connected. It opens the Devices panel at the right of the session. Android needs Android's
platform tools (`adb`); iPhones and iPads need [libimobiledevice](https://libimobiledevice.org).
Lemonade Code finds them on your `PATH`, in the Android SDK and in Homebrew's folder.

<img src="images/devices.png" width="100%" alt="A Pixel 8's screen beside its logs, with two errors ready to send to claude">

- **One step at a time.** The panel opens on the list of devices, Android and iOS apart. Pick one to
  see its screen beside its logs, or above them when the screen is on its side or the panel is narrow,
  or switch to tabs from the header. Drag the panel's edge to resize it; a device's screen and logs
  together remember their own width.
- **Smooth on Android.** The screen streams as video, up to 60 frames a second while it moves, and
  starts again by itself when the phone turns. Devices that can't record their screen fall back to
  screenshots.
- **Use the phone from here.** On Android, clicks and drags on the screen reach the phone, and so do
  Back, Home, turning it sideways and, with the keyboard button on, your typing. iPhones and iPads
  show their screen over a cable only, to look at.
- **Logs that matter.** Android shows the lines of the app in front at first. Press the log's source
  under the lines to tick one or several of the phone's apps instead, or every app; an app's lines
  stay when it restarts. iOS shows the whole system log.
  Show only warnings or only errors, filter by text, pause the stream while you read, or clear it.
  Select lines with the mouse and copy them with ⌘C, Ctrl+C or a right-click, or copy every line
  shown with the copy button. The list holds still while you select or scroll back.
- **Hand it to the agent.** **Send errors** pastes the error lines into the session's terminal,
  saying which device and log they came from. The camera button saves a screenshot and pastes its
  path, which Claude Code attaches as a picture. Nothing runs until you press Enter.
- **Record the screen.** On Android, the red dot under the screen records it as an MP4, from the
  video the mirror streams, so nothing is encoded twice. It asks first at what size: the phone's
  full resolution, or the mirror's size, at most 1280 pixels on its longer side, for smaller files.
  Each shows its size in pixels, and the one picked last has a tick. At full resolution the mirror
  shows that full-size stream until the recording ends, which can cost it some frame rate. While it
  records, the dot turns into a stop button and the time counts up under the screen, and beside the
  device in the list; the recording goes on while you look at something else. The video goes to
  `Lemonade Code` in `~/Movies` on a Mac, in your videos folder on Linux and in `~/Videos` on
  Windows, named after the device and the time, and **Show in folder** finds it. A recording
  carries on when `screenrecord` starts again every few minutes, goes on in a second video when
  the screen turns, and keeps what it has when the phone is unplugged or the plugin is turned off.
  There's no length limit: when the disk has less than 2 GB free, a yellow line under the screen
  says so and the recording goes on, and if the disk fills up, what was written is kept and can
  still be found.
- **Told when a recording goes wrong.** A recording stops, keeping what it recorded, and says why
  under the screen and in the window's banner, when:
  - the video stops coming, because the mirror falls back on screenshots or the stream stays down
    for 20 seconds
  - the phone won't record at its full size
  - the pictures come out of order

  A screen that holds still sends nothing for as long as it's still, and that's fine. A device
  sending screenshots instead of video can't start a recording, and says so.
- **Pair new devices.** Pairing asks one thing per step: Android or iOS, then how. An Android phone
  scans a QR code, types a pairing code or is picked from the devices on your network with wireless
  debugging on. An iPhone is plugged in once and trusts this computer.
- **On another display.** The ↗ button moves the panel into a window of its own, and the main window
  gets its space back. The phone button gets a small ↗ mark and brings that window forward. ↙ puts
  the panel back.
- **Several at once.** The ↗ on a device in the list mirrors it in a window of its own, with its
  screen and logs, so two emulators can run side by side. Each window has its own tab, filter and
  keyboard, and clicks and typing reach that device only. The same ↗, lit while the window is open,
  closes it, and so does the window's own close button. Picking the device in the list brings its
  window forward. The window stays open when the panel closes, and closes by itself when the device
  disconnects.

<img src="images/pairing.png" width="100%" alt="Pairing an Android phone in three steps: the platform, the method, then the code">

---

## Settings

The gear at the top right opens settings: a short list of five groups, each showing its value.
General shows the theme and language, Sessions and Terminal how many of their switches are on. Open
one to change it on its own page; Language and Import sessions are a page further in. The back arrow
or Esc goes back one step at a time, then closes settings.

<img src="images/settings.png" width="100%" alt="The settings list: General, Sessions, Terminal, Plugins and Updates, each with its value">

**General**

- **Theme:** Dark, Light, or follow the System. The window's title bar follows it on macOS and
  Windows.
- **Animations:** on by default. Menus and panels open with a short fade, the sidebar glides to the
  rail, new sessions ease into the list, a session you drag glides into its new place and opened
  files push the diff along. Turn it off and every change happens at once.
- **Language:** English, Deutsch, Español, Français, Português or Slovenčina, or match the computer's
  own. The whole app changes at once.

**Sessions**

- **Close exited sessions:** a session whose shell exits closes by itself, and a toast names it.
  Off from the start. One with sub-sessions open under it waits until they're gone, and one that
  would leave a git worktree unused [asks first](#closing-a-worktrees-session), as closing it by
  hand does. Sessions already exited when you turn it on close too. A shell that ends within 5
  seconds of starting is left exited so you can read why, which also keeps a broken shell rc from
  closing every session as it comes back after a restart.
- **Keep awake while sessions work:** while any session is working, your computer won't go to
  sleep and the screen won't dim or lock. Once nothing is working, both behave as usual again. While
  it's holding the computer awake, a tag in the top bar says so.
- **Sounds:** a ding when an agent in any session finishes, and a double ding when one needs your
  input. On from the start. **Play** lets you hear each one, even while they're off.
- **Import sessions:** brings sessions over from [herdr](#bring-sessions-from-herdr).

**Terminal**

- **Copy on select:** a selection you make with the mouse in [the terminal](#the-terminal) is
  copied as soon as you finish it, without the indentation its lines share. Off from the start.
  Only the terminal does this, not the diff or the device logs.

**Plugins** turns on [Devices](#devices), and **Updates** shows the version you have, and the newer
one when it's out.

<img src="images/light-diff.png" width="100%" alt="The diff review in the light theme, with the Keeping awake tag in the top bar">

---

## Updates

Installed from a release file (DMG, MSI, .deb or tar.gz), Lemonade Code checks for a new version at
launch and every few hours, and whenever you press **Check for updates** in **Settings › Updates**.
When one is out, the gear gets a blue dot and the page says what's new. **Update now** downloads it
and checks it; **Restart now** puts the new version in place and brings your sessions back.

<img src="images/update.png" width="100%" alt="Settings › Updates offering version 1.9.0 with what's new">

Installed with Homebrew or the Snap Store? Those update the app for you.

---

## Sessions come back

Quit whenever you like. Every session is saved: its name, where it sits in the tree and in the order
you gave it, the folder its shell was in and the last 1,000 lines it showed. Next time you open the
app, each one comes back in a fresh shell in that folder, with its old output above the new prompt.

If Claude Code was running in a session, its conversation is resumed too, in the folder Claude was
started in, where it keeps the conversation, even if it was working somewhere else by then. With two
running in one session, the one in the foreground is resumed. Programs other than Claude Code start
fresh. Sessions are also saved while the app runs, so even after a crash you keep them (just not
their latest output). [Archived sessions](#archiving-sessions) stay archived: nothing starts for
them until you restore them.

---

## Bring sessions from herdr

Moving over from [herdr](https://herdr.dev)? **Settings › Sessions › Import sessions** lists the workspaces
herdr has, each with its name and folder. Tick the ones you want and press **Import**.

Each one becomes a Lemonade Code session the way a saved session comes back after a restart:

- **Same folder, same name.** A name you gave a workspace in herdr is kept as the session's own.
- **Worktrees stay nested.** A linked git worktree herdr groups under its repository becomes a
  sub-session of that repository's session.
- **Claude Code picks up where it left off.** When herdr's Claude Code integration recorded the
  conversation and Claude still has it, the session resumes it with `claude --resume`.

Importing copies: herdr's sessions stay as they are, and nothing in herdr is started, stopped or
changed. A session you imported before shows **Already imported** and can't be ticked again (with a
few exceptions listed in the [roadmap](ROADMAP.md#importing-sessions)), and one whose folder no
longer exists says so and stays unticked. If herdr is still running, the page asks you to quit it first, so
a conversation isn't open in both. A saved herdr layout Lemonade Code can't read, like one from a
newer herdr, is left out, and the page says so. herdr is the first tool Lemonade Code imports from; the page lists
each tool on its own.

<img src="images/import-sessions.png" width="100%" alt="Settings › Sessions › Import sessions listing herdr's workspaces, a worktree nested under its repository, one already imported and one whose folder is gone">

---

## Shortcuts

On Windows and Linux, use **Ctrl** wherever you see **⌘**.

| Keys | Does |
|---|---|
| **⌘T** | New terminal session |
| **⌘W** | Close the selected session and its sub-sessions, asking first about a worktree that would be left unused |
| **⌘↵** | Paste the unsent comments into the terminal |
| **Esc** | Close the open menu, panel or drawer, or put back a session you're dragging |

In the terminal:

| macOS | Windows, Linux | Does |
|---|---|---|
| ⌘C | Ctrl+Shift+C | Copy the selection |
| ⌘V | Ctrl+Shift+V | Paste |
| ⌘A | Ctrl+Shift+A | Select everything |
| ⌘-click | Ctrl-click | Open a link |

With the mouse:

| Action | Does |
|---|---|
| Right-click a session | Rename, copy folder path, open folder, start a sub-session, archive, close |
| Middle-click a session | Close it |
| Drag a session up or down | Move it among its siblings, with its sub-sessions |
| Click **+** beside a line | Comment on that line |
| Drag across lines | Comment on a range |
| Drag a 3D model | Turn it around |
| Double-click / triple-click in the terminal | Select a word / a line |
| Select in the terminal with **Copy on select** on | Copy the selection as soon as you finish |
