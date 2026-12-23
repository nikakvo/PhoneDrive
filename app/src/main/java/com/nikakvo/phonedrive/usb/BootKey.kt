package com.nikakvo.phonedrive.usb

import com.nikakvo.phonedrive.PhoneDriveApp
import com.nikakvo.phonedrive.root.RootShell
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** What the boot key is doing. Only from what the script on the phone reports. */
enum class KeyPhase {
    IDLE,
    /** Adding the keyboard to the USB connection. */
    ADDING,
    /** The PC runs: waiting until it restarts. */
    WAIT_RESTART,
    /** The PC is off or restarting: waiting until it starts. */
    WAIT_START,
    SENDING,
    /** All keys sent; the keyboard is still there for the key pad. */
    DONE,
    /** The PC did not start in time. */
    TIMEOUT,
}

data class KeySession(
    val phase: KeyPhase = KeyPhase.IDLE,
    val target: BootTarget? = null,
    val plan: KeyPlan? = null,
    val step: Int = 0,
) {
    val active get() = phase in setOf(KeyPhase.ADDING, KeyPhase.WAIT_RESTART, KeyPhase.WAIT_START, KeyPhase.SENDING)
}

/** The USB boot keyboard: adds it, presses the boot key when the PC starts, and the key pad. */
object BootKey {
    private val _session = MutableStateFlow(KeySession())
    val session = _session.asStateFlow()

    private var runner: Job? = null
    private var runNo = 0
    /** Id of the run whose reports count, "" = none. */
    @Volatile private var current = ""
    /** Key pad presses, one after the other. */
    private val padLock = Mutex()

    private val dir: File get() = PhoneDriveApp.instance.cacheDir
    private val runFile get() = File(dir, KeyScripts.RUN_FILE)

    /** The descriptor and one 8-byte report per key, as files root copies into the kernel. */
    private fun writeFiles() {
        // Android may empty the cache folder at any time, so look every time.
        if (File(dir, KeyScripts.DESC_FILE).exists() && File(dir, KeyScripts.UP_FILE).exists() &&
            Key.entries.all { File(dir, it.file).exists() }) return
        File(dir, KeyScripts.DESC_FILE).writeBytes(KeyScripts.DESCRIPTOR)
        File(dir, KeyScripts.UP_FILE).writeBytes(ByteArray(8))
        Key.entries.forEach { File(dir, it.file).writeBytes(it.report()) }
    }

    /** The keyboard on the phone's side: /dev node, state file, and whether a PC was there before it was added. */
    private data class Board(val node: String, val state: String, val wasUp: Boolean)

    /** Makes sure the keyboard is there. Call it under [HostController]'s lock. */
    private suspend fun add(): Result<Board> {
        val p = Gadget.paths() ?: return Result.failure(Exception("This kernel has no USB mass storage support."))
        writeFiles()
        UsbMonitor.expectReconnect()
        val r = RootShell.run(KeyScripts.add(p.gadget, p.function, dir.absolutePath))
        UsbMonitor.refresh()
        if (!r.ok) return Result.failure(Exception((r.err + r.out).lastOrNull { it.isNotBlank() && '=' !in it }.orEmpty().ifEmpty { "Adding the keyboard failed (code ${r.code})." }))
        fun value(k: String) = r.out.firstOrNull { it.startsWith("$k=") }?.removePrefix("$k=")?.trim().orEmpty()
        val udc = value("udc")
        if (udc.isEmpty()) return Result.failure(Exception("The phone's USB controller was not found."))
        return Result.success(Board(value("node"), "/sys/class/udc/$udc/state", value("was") !in listOf("", "not attached")))
    }

    /**
     * Adds the keyboard when needed, waits for the PC to start and presses the keys of [plan]. [now] = do not wait:
     * press them right away.
     */
    suspend fun start(target: BootTarget, plan: KeyPlan, now: Boolean = false): Result<Unit> = HostController.exclusive {
        halt()
        _session.value = KeySession(KeyPhase.ADDING, target, plan)
        val board = add().getOrElse { _session.value = KeySession(); return@exclusive Result.failure(it) }
        val id = "${System.currentTimeMillis()}-${++runNo}"
        runFile.writeText("$id\n")
        current = id
        val script = KeyScripts.runner(plan, id, dir.absolutePath, board.node, board.state, now, board.wasUp)
        runner = PhoneDriveApp.appScope.launch {
            var ended = false
            RootShell.stream(script) { line ->
                // An older run that is still waiting for its last release has no say any more.
                if (current != id) return@stream
                val s = _session.value
                when {
                    line == "phase=restart" -> _session.value = s.copy(phase = KeyPhase.WAIT_RESTART)
                    line == "phase=start" -> _session.value = s.copy(phase = KeyPhase.WAIT_START)
                    line.startsWith("phase=send:") -> _session.value =
                        s.copy(phase = KeyPhase.SENDING, step = line.substringAfter(':').toIntOrNull() ?: 0)
                    line == "end=done" -> { ended = true; _session.value = s.copy(phase = KeyPhase.DONE) }
                    line == "end=timeout" -> { ended = true; _session.value = s.copy(phase = KeyPhase.TIMEOUT) }
                }
                // The PC's restart is expected: not a bad cable.
                UsbMonitor.expectReconnect()
                UsbMonitor.refresh()
            }
            if (!ended && current == id) _session.value = KeySession()
        }
        Result.success(Unit)
    }

    /** Stops waiting or pressing. The keyboard stays: taking it away would re-connect the drive. */
    suspend fun stop() = endRunner("stopped", 5_000)

    /** Stops everything at once, before the gadget is changed. */
    suspend fun halt() {
        endRunner(KeyScripts.OFF, 3_000)
        // A key pad press that is being written ends within a moment too.
        withTimeoutOrNull(1_000) { padLock.withLock { } }
    }

    private suspend fun endRunner(word: String, waitMs: Long) {
        // Also when no run is known here: one from before the app was restarted reads this file too.
        runCatching { runFile.writeText("$word\n") }
        runner?.let { job -> withTimeoutOrNull(waitMs) { job.join() } }
        runner = null
        current = ""
        _session.value = KeySession()
    }

    /** Adds the keyboard only, for the key pad. */
    suspend fun connect(): Result<Unit> = HostController.exclusive { add().map { } }

    /** Presses [key] once. A running automatic key press is stopped first: the user has taken over. */
    suspend fun press(key: Key): Result<Unit> = padLock.withLock {
        if (_session.value.active) stop()
        val board = HostController.exclusive {
            // Not "off" any more, or the release of this key would not be repeated.
            runFile.writeText("pad\n")
            add()
        }.getOrElse { return Result.failure(it) }
        val r = RootShell.runOwn(KeyScripts.press(key, dir.absolutePath, board.node, board.state))
        when (r.text.trim()) {
            "ok" -> Result.success(Unit)
            "nopc" -> Result.failure(Exception("The PC does not see the keyboard yet."))
            else -> Result.failure(Exception("The PC is not reading the keyboard right now."))
        }
    }

    /** Takes the keyboard away. The drive re-connects for about a second. */
    suspend fun remove(): Result<Unit> = HostController.exclusive {
        halt()
        val p = Gadget.paths() ?: return@exclusive Result.success(Unit)
        UsbMonitor.expectReconnect()
        val r = RootShell.run(KeyScripts.remove(p.gadget) + "\n[ ! -d \"\$H\" ] || { echo \"The keyboard could not be removed.\"; exit 1; }")
        UsbMonitor.expectReconnect()
        UsbMonitor.refresh()
        if (r.ok) Result.success(Unit) else Result.failure(Exception(r.errorText))
    }
}
