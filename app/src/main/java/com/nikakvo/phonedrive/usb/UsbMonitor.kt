package com.nikakvo.phonedrive.usb

import com.nikakvo.phonedrive.PhoneDriveApp
import android.os.SystemClock
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/**
 * Live USB state: polled while anybody (screen, notification service, tile) is watching, and right away after
 * every host/eject via [refresh]. Once a second while the app is on screen, every 3 s otherwise (only the
 * notification is watching) to save battery.
 */
object UsbMonitor {
    private val kick = Channel<Unit>(Channel.CONFLATED)
    private val screens = AtomicInteger(0)
    private val tracker = LinkTracker()
    private val quiet = QuietPort()

    val state: StateFlow<UsbState?> = flow {
        while (true) {
            emit(runCatching { Gadget.readState() }.getOrNull()?.let {
                val now = SystemClock.elapsedRealtime()
                quiet.update(it, now)
                tracker.settle(it, now)
            })
            withTimeoutOrNull(if (screens.get() > 0) 1000L else 3000L) { kick.receive() }
        }
    }.distinctUntilChanged()
        .stateIn(PhoneDriveApp.appScope, SharingStarted.WhileSubscribed(3000), null)

    /** The PC on the cable is off or just starting: the port has power, but no system took the phone for seconds. */
    fun noPc(): Boolean = quiet.noPc(SystemClock.elapsedRealtime())

    fun refresh() { kick.trySend(Unit) }

    /** PhoneDrive itself is about to re-connect the USB port: those drops are not "keeps dropping". */
    fun expectReconnect() = tracker.expect(SystemClock.elapsedRealtime())

    /** Called by the activity in onStart/onStop. */
    fun screenVisible(visible: Boolean) {
        if (visible) { screens.incrementAndGet(); refresh() } else screens.updateAndGet { maxOf(0, it - 1) }
    }
}
