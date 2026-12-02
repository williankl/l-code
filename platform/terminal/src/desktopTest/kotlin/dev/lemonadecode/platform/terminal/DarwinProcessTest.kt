package dev.lemonadecode.platform.terminal

import dev.lemonadecode.platform.process.ProcessParent
import dev.lemonadecode.platform.terminal.DarwinProcess.DirectoryRead
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The kernel read the way `ps` and `lsof` read it, against `ps` and `lsof` themselves
 * ([ProcessReaderOracles]), on live processes. For a folder, `lsof` is the measure only where it
 * prints the name as it is, in printable ASCII with no backslash; for any other name, the folder made
 * is. macOS only: elsewhere [DarwinProcess] isn't used, though its reading of a path's bytes is
 * checked everywhere.
 */
class DarwinProcessTest {
  private val mac = System.getProperty("os.name").orEmpty().startsWith("Mac")
  private val root = Files.createTempDirectory("lemonade-code-darwin").toFile().canonicalFile
  private val started = ConcurrentLinkedQueue<Process>()

  @AfterTest
  fun tearDown() {
    started.forEach { process ->
      process.descendants().forEach { it.destroyForcibly() }
      process.destroyForcibly()
    }
    root.deleteRecursively()
  }

  /** `sleep` running in [folder], started through `sh` with [prefix] first, as its own process. */
  private fun sleeper(folder: File, prefix: String = ""): Long {
    val process = ProcessBuilder("/bin/sh", "-c", "${prefix}exec sleep 60").directory(folder).start().also(started::add)
    // Once `sh` has become `sleep`, the folder is the one it will keep.
    val until = System.nanoTime() + 10_000_000_000
    while (!process.toHandle().info().command().orElse("").endsWith("/sleep")) {
      check(System.nanoTime() < until) { "sh never became sleep" }
      Thread.sleep(10)
    }
    return process.pid()
  }

  /** The folder read three ways: the reader the app uses now, the kernel alone, and `lsof`, as before. */
  private data class FolderReads(val reader: String?, val kernel: DirectoryRead, val lsof: String?) {
    /** The folder the kernel named, when it named one. */
    val kernelFolder: String? get() = (kernel as? DirectoryRead.Folder)?.path
  }

  private fun folderReads(pid: Long) = FolderReads(ProcessDirectory.of(pid), DarwinProcess.currentDirectory(pid), ProcessReaderOracles.directoryOf(pid))

  private fun assertSameGroups(pid: Long, what: String) {
    assertEquals(ProcessReaderOracles.terminalGroupOf(pid), ForegroundProcess.groupOf(pid), "terminal group of $what")
    assertEquals(ProcessReaderOracles.processGroupOf(pid), ForegroundProcess.processGroupOf(pid), "process group of $what")
    // Where the kernel answers, it answers what `ps` prints; where it doesn't, `ps` is asked.
    DarwinProcess.groups(pid)?.let { groups ->
      assertEquals(ProcessReaderOracles.terminalGroupOf(pid), groups.terminalGroup, "kernel's terminal group of $what")
      assertEquals(ProcessReaderOracles.processGroupOf(pid), groups.group, "kernel's process group of $what")
    }
  }

  @Test
  fun `a folder named in printable ASCII is read from the kernel, as lsof names it`() {
    if (!mac) return
    val names = listOf("plain", "with spaces", "quotes \"double\" and 'single'", "punctuation !#\$%&()*+,-.;<=>?@[]^_`{|}~", " leading and trailing ", "-dash")
    for (name in names) {
      val folder = File(root, name).apply { mkdirs() }
      val reads = folderReads(sleeper(folder))
      assertEquals(folder.path, reads.lsof, "lsof in [$name]")
      assertEquals(DirectoryRead.Folder(folder.path), reads.kernel, "the kernel in [$name]")
      assertEquals(reads.lsof, reads.reader, "the reader in [$name]")
    }
  }

  @Test
  fun `a folder whose name lsof would print escaped is named by the kernel, as it is`() {
    if (!mac) return
    val names = listOf("café ünï", "código", "日本語", "lemon 🍋", "new\nline", "tab\tstop", "back\\slash", "bell\u0007", "del\u007f")
    for (name in names) {
      val folder = File(root, name).apply { mkdirs() }
      val pid = sleeper(folder)
      assertEquals(DirectoryRead.Folder(folder.path), DarwinProcess.currentDirectory(pid), "the kernel in [$name]")
      assertEquals(folder.path, ProcessDirectory.of(pid), "the reader in [$name]")
    }
  }

  @Test
  fun `lsof started with the installed app's environment names an accented folder whole`() {
    if (!mac) return
    // What matters of the installed app's environment: a PATH, and no LANG or LC_* among the rest of
    // it (HOME, USER, TMPDIR and so on), in which `lsof` writes each byte past ASCII as `\xNN`.
    val installed = mapOf("PATH" to "/usr/bin:/bin:/usr/sbin:/sbin")
    // And an app started from a shell set to C, whose locale the one given to `lsof` must win over.
    val c = installed + mapOf("LC_ALL" to "C", "LANG" to "C", "LC_CTYPE" to "C")
    for (name in listOf("código", "café ünï", "日本語", "lemon 🍋")) {
      val folder = File(root, name).apply { mkdirs() }
      val pid = sleeper(folder)
      assertEquals(folder.path, ProcessDirectory.fromLsof(pid, installed), "lsof in [$name]")
      assertEquals(folder.path, ProcessDirectory.fromLsof(pid, c), "lsof in [$name], from C")
    }
  }

  @Test
  fun `a path is read from the kernel's bytes as UTF-8, and only when it is UTF-8`() {
    fun path(vararg parts: Any): ByteArray = parts.flatMap { part ->
      when (part) {
        is String -> part.toByteArray(Charsets.UTF_8).toList()
        is Int -> listOf(part.toByte())
        else -> error(part)
      }
    }.toByteArray()
    // What follows the NUL is whatever was in the buffer before, and isn't read.
    val names = listOf("/", "/Users/x/plain", "/Users/x/código", "/café ünï", "/日本語", "/lemon 🍋", "/new\nline", "/tab\tstop", "/back\\slash", "/bell\u0007", "/del\u007f", "/caret^G")
    for (name in names) {
      assertEquals<DirectoryRead>(DirectoryRead.Folder(name), DarwinProcess.folderIn(path(name, 0, "/after", 0xff)), "[$name]")
    }
    val notUtf8 = mapOf(
      "a lone 0xFF" to path("/a", 0xff, "b", 0),
      "a sequence cut short at the end" to path("/c", 0xc3, 0),
      "a three-byte sequence cut short" to path("/", 0xe6, 0x97, 0),
      "an overlong slash" to path("/a", 0xc0, 0xaf, 0),
      "an overlong three-byte slash" to path("/a", 0xe0, 0x80, 0xaf, 0),
      "a lone surrogate" to path("/a", 0xed, 0xa0, 0x80, 0),
      "a continuation byte alone" to path("/a", 0x80, 0),
    )
    for ((what, bytes) in notUtf8) assertEquals<DirectoryRead>(DirectoryRead.NotUtf8, DarwinProcess.folderIn(bytes), what)
    val unread = mapOf(
      "no NUL" to path("/Users/x/plain"),
      "nothing" to ByteArray(0),
      "an empty path" to path(0, "/after", 0),
      "a path not starting at /" to path("Users/x", 0),
      "one not UTF-8 nor starting at /" to path("x", 0xff, 0),
    )
    for ((what, bytes) in unread) assertEquals<DirectoryRead>(DirectoryRead.AskLsof, DarwinProcess.folderIn(bytes), what)
  }

  @Test
  fun `lsof is asked only when the kernel can't say, and never for a path that isn't UTF-8`() {
    val asked = mutableListOf<DirectoryRead>()
    fun folderOf(read: DirectoryRead) = ProcessDirectory.folderOf(read) {
      asked += read
      "/escaped/c\\xc3\\xb3digo"
    }
    assertEquals("/Users/x/código", folderOf(DirectoryRead.Folder("/Users/x/código")), "a folder")
    assertNull(folderOf(DirectoryRead.NoProcess), "no process")
    assertNull(folderOf(DirectoryRead.NotUtf8), "a path that isn't UTF-8")
    assertEquals(emptyList(), asked, "lsof asked")
    assertEquals("/escaped/c\\xc3\\xb3digo", folderOf(DirectoryRead.AskLsof))
    assertEquals(listOf<DirectoryRead>(DirectoryRead.AskLsof), asked, "lsof asked")
  }

  @Test
  fun `a session whose shell enters an accented folder is in that folder`() = runBlocking<Unit> {
    if (!mac) return@runBlocking
    val folder = File(root, "código").apply { mkdirs() }
    val launch = TerminalLaunch(command = listOf("/bin/sh"), workingDirectory = root.path, environment = mapOf("PS1" to "$ "))
    TerminalSession(launch).use { session ->
      withTimeout(5_000) {
        while (session.foreground().directory != root.path) delay(20)
      }
      // The shell makes the name from its UTF-8 bytes, so neither the terminal's typing nor this
      // JVM's locale can change it on the way: `ó` is 0xC3 0xB3.
      session.send("cd \"\$(printf 'c\\303\\263digo')\"\r")
      var directory = session.foreground().directory
      withTimeoutOrNull(5_000) {
        while (directory != folder.path) {
          delay(20)
          directory = session.foreground().directory
        }
      }
      assertEquals(folder.path, directory)
      assertTrue(File(checkNotNull(directory)).isDirectory)
    }
  }

  @Test
  fun `a folder reached through a symbolic link, or tmp, reads as its real path`() {
    if (!mac) return
    val real = File(root, "real").apply { mkdirs() }
    val link = File(root, "link")
    Files.createSymbolicLink(link.toPath(), real.toPath())
    for (folder in listOf(link, File("/tmp"), File("/var/tmp"))) {
      val reads = folderReads(sleeper(folder))
      assertEquals<DirectoryRead>(DirectoryRead.Folder(checkNotNull(reads.lsof)), reads.kernel, "the kernel in $folder")
      assertEquals(reads.lsof, reads.reader, "the reader in $folder")
    }
    assertEquals("/private/tmp", ProcessDirectory.of(sleeper(File("/tmp"))))
  }

  @Test
  fun `a folder deleted under the process reads as lsof reads it`() {
    if (!mac) return
    val folder = File(root, "doomed").apply { mkdirs() }
    val pid = sleeper(folder)
    assertTrue(folder.delete())
    val reads = folderReads(pid)
    assertEquals(reads.lsof, reads.reader)
    assertTrue(reads.kernel != DirectoryRead.NoProcess)
    reads.kernelFolder?.let { assertEquals(reads.lsof, it) }
  }

  @Test
  fun `a folder whose path is longer than the kernel names reads as lsof reads it`() {
    if (!mac) return
    // Made and entered a part at a time: no single path given to the system is too long.
    val part = "p".repeat(200)
    val parts = 6
    check(ProcessBuilder("/bin/sh", "-c", (1..parts).joinToString(" && ") { "mkdir $part && cd $part" }).directory(root).start().waitFor() == 0)
    val pid = sleeper(root, prefix = (1..parts).joinToString("") { "cd $part && " })
    val reads = folderReads(pid)
    assertEquals(reads.lsof, reads.reader)
    assertTrue(reads.kernel != DirectoryRead.NoProcess)
    reads.kernelFolder?.let { assertEquals(reads.lsof, it) }
  }

  @Test
  fun `a process's groups are read from the kernel, as ps prints them`() {
    if (!mac) return
    val pid = sleeper(root)
    assertNotNull(DarwinProcess.groups(pid), "the kernel answers for a process of ours")
    assertSameGroups(pid, "a process of ours")
    assertSameGroups(ProcessHandle.current().pid(), "this process")
  }

  @Test
  fun `a process's parent is read from the kernel, as ProcessHandle tells it`() {
    if (!mac) return
    val self = ProcessHandle.current()
    val parents = DarwinProcessParents()
    assertEquals(ProcessParent.Parent(self.pid()), parents.of(sleeper(root)))
    assertEquals(ProcessParent.Parent(self.parent().get().pid()), parents.of(self.pid()))
    assertEquals(self.parent().get().pid(), parents.ofThisProcess(), "getppid()")
    assertEquals(ProcessParent.Parent(0L), parents.of(1L), "launchd's parent is the kernel")
    val ended = ProcessBuilder("true").start().also { it.waitFor() }.pid()
    assertEquals(ProcessParent.NoProcess, parents.of(ended))
    assertEquals(ProcessParent.Unknown, parents.of(0L))
    assertEquals(ProcessParent.Unknown, parents.of(Int.MAX_VALUE + 1L))
  }

  @Test
  fun `a shell's foreground group reads as ps prints it, at its prompt and while a program runs`() = runBlocking<Unit> {
    if (!mac) return@runBlocking
    TerminalSession(TerminalLaunch(command = listOf("/bin/sh"), workingDirectory = root.path, environment = mapOf("PS1" to "$ "))).use { session ->
      withTimeout(5_000) {
        while (ForegroundProcess.groupOf(session.pid) != session.pid) delay(20)
      }
      assertSameGroups(session.pid, "the shell at its prompt")
      session.send("sleep 30\r")
      val program = withTimeout(5_000) {
        var found: Long? = null
        while (found == null) {
          delay(20)
          found = ProcessHandle.of(session.pid).get().children().findFirst().map { it.pid() }.orElse(null)
        }
        found
      }
      withTimeout(5_000) {
        while (ForegroundProcess.groupOf(session.pid) == session.pid) delay(20)
      }
      assertSameGroups(session.pid, "the shell running a program")
      assertSameGroups(program, "the program")
      assertEquals(TerminalForeground(group = program, directory = root.path), session.foreground())
      session.send("\u0003")
    }
  }

  @Test
  fun `a process that has ended, a zombie, one of another user's and a pid no one has read as before`() {
    if (!mac) return
    val ended = ProcessBuilder("true").start().also { it.waitFor() }.pid()
    // `sleep 0.1` ends while its parent, become `sleep 60`, never waits for it.
    val parent = ProcessBuilder("/bin/sh", "-c", "sleep 0.1 & echo \$!; exec sleep 60").start().also(started::add)
    val zombie = parent.inputStream.bufferedReader().readLine().trim().toLong()
    Thread.sleep(600)
    val unused = (99_000L downTo 2L).first { !ProcessHandle.of(it).isPresent }
    // What the kernel says: nothing of the gone, the zombie and the unused, as `lsof` passes over
    // them; another user's is `lsof`'s to answer, as before.
    val cases = mapOf(
      "an ended process" to (ended to DirectoryRead.NoProcess),
      "a zombie" to (zombie to DirectoryRead.NoProcess),
      "launchd, root's" to (1L to DirectoryRead.AskLsof),
      "a pid no one has" to (unused to DirectoryRead.NoProcess),
    )
    for ((what, case) in cases) {
      val (pid, kernel) = case
      assertSameGroups(pid, what)
      val reads = folderReads(pid)
      assertEquals(kernel, reads.kernel, "the kernel on $what")
      assertNull(reads.lsof, "lsof on $what")
      assertEquals(reads.lsof, reads.reader, "the folder of $what")
    }
    assertNull(DarwinProcess.groups(unused))
    assertNull(DarwinProcess.groups(0L))
    assertNull(DarwinProcess.groups(-1L))
    assertNull(DarwinProcess.groups(Int.MAX_VALUE + 1L))
    assertEquals(DirectoryRead.AskLsof, DarwinProcess.currentDirectory(0L))
    assertEquals(DirectoryRead.AskLsof, DarwinProcess.currentDirectory(Long.MAX_VALUE))
  }

  @Test
  fun `a pipeline in front whose first process has ended reads as before, in zsh and in bash`() = runBlocking<Unit> {
    if (!mac) return@runBlocking
    val shells = listOf(listOf("/bin/zsh", "-f", "-i"), listOf("/bin/bash", "--noprofile", "--norc", "-i")).filter { File(it.first()).exists() }
    check(shells.isNotEmpty())
    for (command in shells) {
      TerminalSession(TerminalLaunch(command = command, workingDirectory = root.path, environment = mapOf("PS1" to "$ "))).use { session ->
        withTimeout(10_000) {
          while (ForegroundProcess.groupOf(session.pid) != session.pid) delay(20)
        }
        // `true` leads the pipeline's group and ends at once; `sleep` keeps the group, and the terminal, held.
        session.send("/usr/bin/true | sleep 30\r")
        val leader = withTimeout(10_000) {
          var group: Long? = null
          while (group == null) {
            delay(20)
            group = ForegroundProcess.groupOf(session.pid)?.takeIf { it != session.pid && !ProcessHandle.of(it).isPresent }
          }
          group
        }
        val member = ProcessHandle.of(session.pid).get().children().findFirst().get().pid()
        assertEquals(leader, ProcessReaderOracles.processGroupOf(member), "${command.first()}: sleep is in the ended leader's group")
        assertSameGroups(session.pid, "${command.first()} running the pipeline")
        assertEquals(DirectoryRead.NoProcess, DarwinProcess.currentDirectory(leader), command.first())
        assertNull(ProcessReaderOracles.directoryOf(leader), command.first())
        assertNull(ProcessDirectory.of(leader), command.first())
        // What the session sees, against the same read through `ps` and `lsof`: the shell's own folder.
        val before = TerminalForeground(
          group = ProcessReaderOracles.terminalGroupOf(session.pid),
          directory = ProcessReaderOracles.directoryOf(leader) ?: ProcessReaderOracles.directoryOf(session.pid),
        )
        assertEquals(TerminalForeground(group = leader, directory = root.path), before, command.first())
        assertEquals(before, session.foreground(), command.first())
        session.send("\u0003")
      }
    }
  }

  @Test
  fun `many reads while processes start and end answer for the process asked about, or not at all`() {
    if (!mac) return
    val steady = File(root, "steady").apply { mkdirs() }
    val steadyPid = sleeper(steady)
    val steadyGroups = DarwinProcess.groups(steadyPid)
    val running = AtomicBoolean(true)
    val reads = AtomicLong()
    val answered = AtomicLong()
    val failures = ConcurrentLinkedQueue<String>()
    val recent = ConcurrentLinkedQueue<Long>()
    val churn = (1..3).map {
      thread(name = "churn-$it") {
        while (running.get()) {
          val process = ProcessBuilder("/bin/sh", "-c", "sleep 0.0\$((RANDOM % 5))").directory(steady).start()
          recent.add(process.pid())
          while (recent.size > 32) recent.poll()
          if (Random.nextBoolean()) process.waitFor() else process.destroyForcibly()
        }
      }
    }
    val readers = (1..4).map {
      thread(name = "reader-$it") {
        while (running.get()) {
          val pid = when (Random.nextInt(4)) {
            0 -> recent.randomOrNull() ?: steadyPid
            1 -> Random.nextLong(1, 100_000)
            2 -> listOf(0L, -1L, Int.MAX_VALUE.toLong(), Int.MAX_VALUE + 1L, Long.MAX_VALUE).random()
            else -> steadyPid
          }
          val folder = DarwinProcess.currentDirectory(pid)
          val groups = DarwinProcess.groups(pid)
          if (folder is DirectoryRead.Folder || groups != null) answered.incrementAndGet()
          if (pid == steadyPid && (folder != DirectoryRead.Folder(steady.path) || groups != steadyGroups)) failures += "steady: $folder $groups"
          if (folder is DirectoryRead.Folder && !folder.path.startsWith("/")) failures += "folder of $pid: $folder"
          reads.incrementAndGet()
        }
      }
    }
    Thread.sleep(8_000)
    running.set(false)
    (churn + readers).forEach { it.join() }
    assertTrue(failures.isEmpty(), failures.take(5).joinToString())
    assertTrue(reads.get() > 10_000, "reads: ${reads.get()}")
    assertTrue(answered.get() > 0)
  }

  private fun <T> ConcurrentLinkedQueue<T>.randomOrNull(): T? = toList().randomOrNull()
}
