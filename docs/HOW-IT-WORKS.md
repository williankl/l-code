# How it works

What Lemonade Code does behind the scenes, in plain words. For the code itself, see
[Architecture](ARCHITECTURE.md).

```mermaid
flowchart LR
    A["🖥️ Terminal<br/>you or an agent<br/>change code"] --> B["🔍 Diff<br/>what changed<br/>vs main"]
    B --> C["💬 Comments<br/>on lines<br/>and ranges"]
    C -->|Paste into terminal| A
    C -->|New sub-session| D["🌱 Sub-session<br/>clean context,<br/>same folder or worktree"]
    D --> B
```

- [Sessions](#sessions)
- [Full-screen programs](#full-screen-programs)
- [Following your shell](#following-your-shell)
- [Status](#status)
- [The diff](#the-diff)
- [Sending comments](#sending-comments)
- [Worktrees](#worktrees)
- [Saving and restoring sessions](#saving-and-restoring-sessions)
- [Keep awake](#keep-awake)
- [Sounds](#sounds)
- [Updates](#updates)
- [What goes over the network](#what-goes-over-the-network)

---

## Sessions

Each session runs your login shell (`$SHELL -l`) in a pseudo-terminal, the same thing a terminal
app gives you, starting in your home folder.

On Windows a session runs PowerShell in a ConPTY: `pwsh` if it's installed, otherwise Windows
PowerShell, otherwise `cmd.exe`. Your profile loads as usual.

## Full-screen programs

Programs like Claude Code's fullscreen mode, `vim` or `htop` draw on the terminal's *alternate
screen*. Like xterm's, it keeps no scrollback, so their repaints never pile up above your shell's
output, and leaving them brings that output right back. When such a program asks for mouse reports,
the wheel is sent to it, so it scrolls the program's own view.

## Following your shell

Every second, Lemonade Code asks the operating system which folder each shell is in (`/proc` on
Linux), then asks git which repository and branch that folder belongs to. That's how the session
name, the top bar, the diff and your comments keep up with every `cd`.

On macOS it asks the kernel itself, with the same calls `lsof` and `ps` make, instead of starting
them every second for every session: `lsof` goes through every process on the computer to answer
for one. The folder's name is the kernel's, exactly: an accent, an emoji or a backslash is just part
of it. A process the kernel says is gone, like the first of a pipeline that has finished while the
rest runs, has no folder, as `lsof` would find; nor has one whose path isn't UTF-8, a name APFS
doesn't allow.

It still starts `lsof` and `ps` whenever the kernel's answer isn't whole. `lsof` is given a UTF-8
locale, so it writes accents and emoji as they are, but what it prints is meant to be read, not
used as a path: it doubles a backslash and writes control characters out, a tab as `\t`. So in that
rare case a folder with a backslash or a control character in its name comes out wrong.

While a program the shell started holds the terminal, Lemonade Code asks for that program's folder
instead. A program can move without the shell: Claude Code entering a worktree changes its own folder
and leaves the shell's where it was. Once the program quits, the shell's folder counts again.

Claude Code also works in folders its process never enters: a `cd` in its shell tool carries over to
its next commands, but the operating system still says Claude is where it started. So Lemonade Code
reads where it says it works from the end of its conversation's transcript,
`~/.claude/projects/<folder>/<id>.jsonl`, where each line carries the folder it was written in. Only
lines this run of Claude wrote count, by their time against when it started, so the history of a
resumed conversation doesn't move the session; neither do its sub-agents' lines, nor a folder that's
gone. The transcript is read only when it grows, and only what was added since the last look, from
its end.

That folder counts only while that Claude holds the terminal: while its process is in the process
group the terminal's foreground belongs to, which also holds when it was started through a wrapper
like `npx`. A suspended Claude, or the pager or editor you run meanwhile, doesn't move the session;
with two Claudes under one shell, the one in the foreground counts. And it counts only once it's in
another checkout than the one Claude's process is in: within that one, the branch and the diff are
the same, so the session stays where the process is rather than following every `cd apps/web`.
Outside git, a folder inside the one Claude's process is in doesn't count either, so Claude started
in your home folder going into `~/Downloads` leaves the session named `~`; a checkout in there, or a
folder anywhere else, does count. Then the session shows that folder, its repository and branch. On
Windows, where the foreground can't be asked, a running Claude always counts.

Claude keeps the conversation by the folder it was started in, so that's the one a session starts
again in after a restart or from the archive, wherever Claude was working by then.

On Windows, the PowerShell prompt reports its folder to the terminal itself (with the OSC 9;9
escape sequence).

## Status

A session only shows a status while an agent reports one, so a plain shell shows none.

Claude Code sends a small probe when it starts (OSC 7501). Lemonade Code answers it, and from then on
Claude reports its own state, plus one for each background agent. The session then shows:

1. **needs input** if anything is blocked: a permission, a question or an error;
2. otherwise **working** if anything is busy, so a background agent counts even while the main one
   waits;
3. otherwise **idle**.

The status goes away when the agent quits, or once the shell has the terminal back if it crashed.

When the shell itself ends, the session shows **exited**, whatever was running in it. Its terminal
and its row stay until it's closed, by hand or, with Close exited sessions on, by the app: once no
sub-session is left under it, and only if its shell ran for at least 5 seconds, so one that dies at
once, like every session restored with a shell rc that fails, stays to be read.

## The diff

The diff compares the folder's **working tree** (everything on disk now, committed or not, new files
included) with its **merge base**: the commit where the branch split off from the branch you compare
with.

Which branch is that?

1. The one you picked from the list next to **vs**, if any.
2. For a sub-session, its parent session's branch.
3. Otherwise the repository's default branch: origin's `HEAD`, else `main`, else `master`.

If that branch also has a copy on the remote (the branch it tracks, or else `origin`'s branch of the
same name), the newer of the two split points counts. So when your local `main` is behind
`origin/main`, what others merged since doesn't show up as yours, and when it's ahead, the commits
you haven't pushed yet don't either.

The list of branches starts with the default branch, then the parent session's, then the rest as
git lists them. The diff reloads when you open it, when you press refresh, and when the agent in the
terminal finishes working.

## Sending comments

**Paste into terminal** writes your comments into the terminal wrapped in bracketed-paste markers,
the same way your terminal pastes text, and doesn't press Enter. A shell won't run it, and an agent
waits for you to submit it.

**New sub-session** starts a sub-session of the current one, in the same folder, named `review-1`
(then `review-2`, and so on), and pastes the comments into it. They open with a line naming the
branch and the `git diff` to run first, so an agent there starts from the change under review and
nothing else.

## Worktrees

A sub-session in a **new worktree** gets its own branch, named by you, and its own folder next to
the repository, named after the branch's last part. The branch starts from the parent's:

```
~/code/storefront                               ← the repository, on feat/rate-limit
~/code/storefront.worktrees/generating-bugs     ← the sub-session, on worktree/generating-bugs
```

The name starts out as a playful suggestion, `worktree/` plus two random words. Lemonade Code checks
it against git's rules for branch names and against the branches the repository already has before
running `git worktree add`, so a bad name leaves nothing half-made behind.

Both share one git history, so the work can be merged back like any branch, but edits in one never
touch the other.

The sub-session takes the folder's name, `generating-bugs` above, where a sub-session in the same
folder is numbered `sub-1`, `sub-2` and so on. The check of git's rules for branch names keeps
spaces, control characters, `\`, `:`, `*`, `?`, `[`, `~` and `^` out of that last part, and keeps it
from starting with a dot, so it can't be `.` or `..`. It doesn't rule out what only Windows forbids in a folder name, like `"`,
`<`, `>` and `|` or names such as `con` and `nul`. When a folder by that name is
already there, like a worktree kept from an earlier sub-session, or another sub-session of the same
parent goes by it, `-2`, `-3`… is added to the folder and the name alike; the branch stays as typed. A
name you give the sub-session yourself replaces it, and clearing yours brings it back. Sub-sessions
saved before keep the names they were saved with.

A session that isn't a sub-session is named after its folder anyway, so one whose agent moves it
into a worktree of its own, like Claude Code's `.claude/worktrees/<name>`, already shows that
worktree's name. A sub-session keeps the name it started with wherever its agent goes.

A sub-session's header says where it works now, however it got there. **Same folder** while it's in
the checkout its parent's programs run in, even from a folder further in, even when that checkout is a
worktree, and wherever the parent's Claude has gone; outside git, only in that very folder. Otherwise
**worktree**, with its branch, while its checkout is a linked worktree, which git tells apart by its
main checkout. Anywhere else, like another repository's main checkout, it names its own folder. A new worktree always goes in the
`.worktrees` folder beside the repository's main checkout, whichever of its worktrees the session
starting it is in.

**Closing.** Before a session closes, Lemonade Code asks git about the folder the session's programs
run in, and each sub-session's closing with it; not a folder its Claude Code only `cd`'d into, which
may be a worktree someone else made. A folder is in a *linked* worktree when `git rev-parse --git-dir`
and `--git-common-dir`, asked from its top-level folder, name different folders; in a repository's
main checkout they're the same one. A worktree that a session staying open, or an archived one, is
still in, by where it runs or where any Claude Code running in it works or was started, is left out.
That's every Claude under its shell, in the foreground or not: one suspended with Ctrl-Z carries on
in its folder after `fg`. Where it was started comes from its own `~/.claude/sessions/<pid>.json`, so
it counts even before Claude has said where it works. An archived session keeps those folders as
they were when it was archived.
If any are left, the dialog asks about them, with what `git status` says about uncommitted changes
and untracked files.

A session the app closes by itself, once its shell has exited, follows the same rules and asks the
same question, one session at a time. It looks again when git answers: if a sub-session was started
under it meanwhile, or the switch was turned off, it leaves the session be.

Deleting closes the sessions first and waits a moment for their shells, and whatever ran in them,
to end, so nothing is left in the folder. Then it runs `git worktree remove` from the repository's
main checkout, the first worktree `git worktree list` names, which deletes the folder and git's
record of it and keeps the branch. `--force` is added only for a worktree the dialog warned had
changes. If git still says no, for example because the worktree is locked or changed since, the
session stays closed, the worktree stays where it was, and the error banner says why.

## Saving and restoring sessions

When you quit, Lemonade Code saves every session to `sessions.json`, next to your settings: its name,
its place in the tree, the folder it was in (for Claude Code, the one it was started in), and the last
1,000 lines it showed. They're saved in the
order the sidebar shows them, each followed by its sub-sessions, so sessions dragged into a new order
come back in it. Then it ends the sessions and whatever was running in them.

At the next launch each session opens again in a fresh shell in the same folder, with its old output
above the new prompt. If that folder is gone, it starts at home instead.

If Claude Code was running, Lemonade Code finds which conversation it was in (from Claude's own
`~/.claude/sessions/<pid>.json`) and resumes it with `claude --resume <id>`. A conversation you
had already quit isn't resumed. With more than one Claude under the shell, it's the one holding the
terminal, the one whose folder is saved; while none does, as when they're all suspended, the most
recently started.

The file is also kept up to date while the app runs, so after a crash your sessions still come back,
just without their latest output.

**Archived sessions** are kept in the same file. Archiving a session saves it and its sub-sessions
the same way, with what each terminal showed and the conversation to resume, plus its branch, the
folder its agent was working in, and the siblings it sat between, then ends their shells. Nothing starts for them at launch. Restoring
one opens each again in a fresh shell, the way launch does, and puts it back before the sibling it
sat before, or after the one it sat after; under its parent if that's open, else at the top. Unlike
launch, a session whose folder has gone starts at home without resuming its agent, since a Claude
Code conversation belongs to the folder it was in.

Each session leaves the archive only as it joins the open ones, in the same step, so whatever is
saved meanwhile, or when the app quits part way, still has every session in one list or the other.
A sub-session that can't come back stays archived, with those under it, and the error banner says
so; if the first one can't, the whole archive stays where it was. What's left of an archive that
stopped part way shows each session left at the top as an archive of its own. While a restore
runs, its archive's rows are hidden, so it can't be restored or deleted twice.

A session never runs on its own under an archived parent. A new sub-session whose parent is archived
while its shell starts isn't created, and a review handed to it keeps its comments unsent; one
coming back from the archive stays archived. A `sessions.json` from before archiving has none, and
loads as it always did; one that lists a session twice brings it back once.

## Keep awake

With **Keep awake while sessions work** turned on, Lemonade Code asks the operating system not to
sleep, dim or lock the screen while any session is working, and lets go as soon as none are:

| Platform | How |
|---|---|
| macOS | `caffeinate -d -i`, which keeps both the system and the display awake |
| Linux | `systemd-inhibit` blocking idle and sleep, plus `gnome-session-inhibit` on GNOME, which only listens to its own session manager |
| Windows | PowerShell calling `SetThreadExecutionState` with the system and display flags |

Each helper watches the app's process, so if the app is ever killed, the computer can sleep again
within seconds.

## Sounds

With **Sounds** on, as they are from the start, Lemonade Code listens to every session's
[status](#status), the one on screen or not:

- **working → idle** plays one ding: the agent finished.
- **→ needs input**, from anything else, plays a double ding, the second a little higher.

A session that just opened, or came back at launch, plays nothing until its status changes. A plain
shell, an agent quitting, a session that exited and an archived one play nothing either. When several sessions change
within a third of a second, they play one sound, the double ding if any of them needs you.

The dings are drawn in code, a soft bell tone that fades away, and play through Java Sound on a
thread of their own. On a computer with no sound output, nothing plays.

## Updates

Installed from a release file (DMG, MSI, .deb or .tar.gz), the app looks for a newer release 10
seconds after launch and every 6 hours. A release counts when it's published, has a higher version
and carries both the file for your kind of install and a `SHA256SUMS` file.

When you press **Update now**, the app downloads the file and checks it against `SHA256SUMS`. When
you press **Restart now**, it quits, and a small helper swaps the new version in and starts it again,
sessions restored:

| Installed from | The helper |
|---|---|
| DMG | Copies the new app out of the DMG next to the old one, then swaps them |
| MSI | Runs `msiexec` to install the new MSI over the old one |
| .deb | Runs `pkexec dpkg -i`, which asks for your password |
| .tar.gz | Unpacks the new folder next to the old one, then swaps them |

Homebrew and Snap Store installs never check; those tools update the app themselves.

## What goes over the network

Very little, and your code, sessions and comments stay on your computer. Lemonade Code itself only
connects for two things:

- **The update check.** Installs from a release file ask GitHub's public API which releases exist,
  and download one when you press **Update now**.
- **Web pictures in Markdown previews.** When a Markdown file's preview shows a picture from the
  web, like a badge, it's downloaded then. Pictures from the repository are read locally.

Programs you run in its terminals, like Claude Code, connect wherever they normally do, and so do
`adb` and libimobiledevice when the Mobile plugin talks to a phone over Wi-Fi.
