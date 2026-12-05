package com.nikakvo.phonedrive.usb

import android.content.Context
import androidx.core.content.ContextCompat
import com.nikakvo.phonedrive.PhoneDriveApp
import com.nikakvo.phonedrive.service.HostService
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Host/eject entry point for the screen, the notification and the tile. Keeps one action at a time. */
object HostController {
    private val lock = Mutex()

    suspend fun host(context: Context, rootFile: String, mode: HostMode): Result<String?> = lock.withLock {
        val prefs = PhoneDriveApp.prefs
        UsbMonitor.expectReconnect()
        val res = Gadget.host(rootFile, mode, prefs.current().fastWrites)
        if (res.isFailure) {
            // A refused host can leave mass storage mode with an empty drive (the old image was already
            // ejected). Put the USB mode back like an eject, so the PC never keeps a stale drive.
            val s = runCatching { Gadget.readState() }.getOrNull()
            if (s != null && !s.loaded && s.usbConfig.contains("mass_storage")) {
                Gadget.eject(prefs.prevUsbConfig())
                prefs.setPrevUsbConfig(null)
            }
        }
        UsbMonitor.expectReconnect()
        UsbMonitor.refresh()
        res.map { outcome ->
            outcome.cdCapped?.let { prefs.setCdCapped(it, Gadget.kernel()) }
            // Remember the USB mode from before hosting only once; a swap keeps the first one.
            if (outcome.prevUsbConfig != null && prefs.prevUsbConfig() == null) {
                prefs.setPrevUsbConfig(outcome.prevUsbConfig)
            }
            ensureService(context)
            outcome.warning
        }
    }

    suspend fun eject(): Result<Unit> = lock.withLock {
        val prefs = PhoneDriveApp.prefs
        UsbMonitor.expectReconnect()
        val res = Gadget.eject(prefs.prevUsbConfig())
        if (res.isSuccess) prefs.setPrevUsbConfig(null)
        UsbMonitor.expectReconnect()
        UsbMonitor.refresh()
        res
    }

    /** Starts the notification service (it stops itself as soon as nothing is hosted). */
    fun ensureService(context: Context) {
        ContextCompat.startForegroundService(context, HostService.intent(context))
    }
}
