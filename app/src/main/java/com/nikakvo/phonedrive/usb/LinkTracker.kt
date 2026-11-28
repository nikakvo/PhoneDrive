package com.nikakvo.phonedrive.usb

/**
 * Adds what one reading of the USB state cannot know: how long a state has lasted and how often the link dropped.
 * Pure logic (time is passed in), so it is unit-tested with timelines measured on the phone.
 *
 * - Power only: plugging into a PC gives USB power about 1 s before the data link, so power without a data link
 *   counts as [Link.POWER_ONLY] only after it has lasted [POWER_ONLY_AFTER_MS].
 * - Dropping: a drop = the data link was up at the last reading and is gone now. [DROPS] drops within
 *   [WINDOW_MS] while USB power stays in = [Link.DROPPING]. PhoneDrive's own host/swap/eject re-connect the port
 *   on purpose; [expect] makes the drops in the next [QUIET_MS] not count. Cable out (no power) clears it at once.
 * - Short gaps: right after Connected, Reconnecting or Waiting shows only when it lasts [GRACE_MS]. Unplugging
 *   unbinds the controller ~0.6 s before the power goes, which would flash a wrong reason. During such a gap the
 *   whole last Connected reading of the controller (UDC, its state, speed, maximum speed) is kept, not only the label, so Status,
 *   Speed, "Visible to the PC" and the notification all show the same thing.
 */
class LinkTracker {
    private var powerNoDataSince = -1L
    private val drops = ArrayDeque<Long>()
    private var lastDataLink = false
    private var quietUntil = -1L
    private var shown: Link? = null
    private var gapSince = -1L
    private var lastConnected: UsbState? = null

    /** PhoneDrive is about to re-connect the USB port itself (host, swap, eject). */
    @Synchronized
    fun expect(now: Long) { quietUntil = now + QUIET_MS }

    @Synchronized
    fun settle(raw: UsbState, now: Long): UsbState {
        if (raw.power != "1") drops.clear()
        else if (lastDataLink && !raw.dataLink && now > quietUntil) drops.addLast(now)
        lastDataLink = raw.dataLink
        while (drops.isNotEmpty() && now - drops.first() > WINDOW_MS) drops.removeFirst()

        if (!raw.powerNoData) powerNoDataSince = -1L
        else if (powerNoDataSince < 0) powerNoDataSince = now
        val settled = raw.powerNoData && now - powerNoDataSince >= POWER_ONLY_AFTER_MS
        var s = raw.copy(powerOnlySettled = settled, unstable = drops.size >= DROPS, hold = null)

        val l = s.link
        if (shown == Link.CONNECTED && (l == Link.RECONNECTING || l == Link.WAITING)) {
            if (gapSince < 0) gapSince = now
            val lc = lastConnected
            if (now - gapSince < GRACE_MS && lc != null)
                s = s.copy(udc = lc.udc, udcState = lc.udcState, speed = lc.speed, maxSpeed = lc.maxSpeed, hold = Link.CONNECTED)
        } else {
            gapSince = -1L
        }
        if (s.hold == null && s.link == Link.CONNECTED) lastConnected = s
        shown = s.link
        return s
    }

    companion object {
        const val POWER_ONLY_AFTER_MS = 3000L
        const val WINDOW_MS = 15000L
        const val DROPS = 4
        const val QUIET_MS = 8000L
        const val GRACE_MS = 1200L
    }
}
