package com.nikakvo.phonedrive.usb

import com.nikakvo.phonedrive.BuildConfig
import com.nikakvo.phonedrive.root.RootShell
import com.nikakvo.phonedrive.root.RootShell.q
import kotlinx.coroutines.delay

enum class HostMode(val label: String, val short: String) {
    READ_ONLY("Read-only USB", "Read-only"),
    WRITABLE("Writable USB", "Writable"),
    CDROM("CD-ROM", "CD-ROM"),
}

/** Where the USB mass storage function of this phone lives in configfs. */
data class GadgetPaths(
    val gadget: String,      // e.g. /config/usb_gadget/g1
    val function: String,    // e.g. /config/usb_gadget/g1/functions/mass_storage.0
    val lun: String,         // e.g. .../mass_storage.0/lun.0
    val hasCdrom: Boolean,
    val hasForcedEject: Boolean,
    /** lun.N/nofua exists: the kernel can ignore the PC's "write through" (FUA) requests. */
    val hasNofua: Boolean = false,
)

/** Real USB state, read straight from configfs and sysfs. Nothing here is guessed. */
data class UsbState(
    val supported: Boolean = false,
    val file: String = "",          // root path of the loaded image, "" = none
    val readOnly: Boolean = false,
    val cdrom: Boolean = false,
    /** lun.0/nofua = 1: fast writes (the phone does not flush every forced write at once). */
    val nofua: Boolean = false,
    val udc: String = "",           // USB controller the gadget is bound to, "" = unbound
    val udcState: String = "",      // "configured" = the PC has set the device up
    val speed: String = "",         // current_speed, e.g. high-speed / super-speed
    val maxSpeed: String = "",
    val linked: Boolean = false,    // mass storage function is part of the active USB configuration
    val usbConfig: String = "",     // sys.usb.config
    val power: String = "",         // /sys/class/power_supply/usb/online: "1" = USB power present, "" = not readable
    /** Set by [UsbMonitor]: power without a data link has lasted long enough to call it [Link.POWER_ONLY]. */
    val powerOnlySettled: Boolean = false,
    /** Set by [UsbMonitor]: with USB power in, the link state changed again and again in the last seconds. */
    val unstable: Boolean = false,
    /** Set by [UsbMonitor] for a moment: keep showing this link through a short gap (see [LinkTracker]). */
    val hold: Link? = null,
) {
    val loaded get() = file.isNotEmpty()
    val mode: HostMode?
        get() = when {
            !loaded -> null
            cdrom -> HostMode.CDROM
            readOnly -> HostMode.READ_ONLY
            else -> HostMode.WRITABLE
        }
    /** The image is loaded AND the phone is presenting the drive on the USB port. */
    val exposed get() = loaded && linked && udc.isNotEmpty()
    /**
     * A USB data link to a host is up: the controller state says the host has reset/addressed/configured it.
     * Only the state counts - dwc3 keeps an old current_speed after a soft disconnect.
     */
    val dataLink get() = udcState in LINK_STATES
    val pcReady get() = udcState == "configured"
    /** USB power, controller bound, no data link (raw, before [UsbMonitor] waits to see that it lasts). */
    val powerNoData get() = udc.isNotEmpty() && !dataLink && power == "1"
    /** The one connection state every screen, the banner and the notification show. */
    val link: Link
        get() = hold ?: when {
            unstable && power == "1" -> Link.DROPPING
            udc.isEmpty() -> if (power == "1") Link.RECONNECTING else Link.NO_CABLE
            pcReady -> Link.CONNECTED
            dataLink -> Link.WAITING
            power == "1" -> if (powerOnlySettled) Link.POWER_ONLY else Link.WAITING
            else -> Link.NO_CABLE
        }
}

private val LINK_STATES = setOf("default", "addressed", "configured", "suspended")

/** Connection to the PC, from real values only (UDC binding, UDC state, USB power). */
enum class Link {
    /** The PC has set the device up. */
    CONNECTED,
    /** A data link is up, or the cable was just plugged in: the PC has not finished setting the device up. */
    WAITING,
    /** The controller is unbound for a moment while the phone's USB service re-attaches it (cable in). */
    RECONNECTING,
    /** USB power for a few seconds already, but no data link: a charger or a charge-only cable. */
    POWER_ONLY,
    /** USB power stays, but the link keeps dropping (bad cable/port, or something re-switching USB). */
    DROPPING,
    /** No USB power and no data link. */
    NO_CABLE,
}

/** [cdCapped]: after a CD-ROM host of an image larger than [CD_CAP_BYTES]: true = the kernel cut it, false = full size. */
data class HostOutcome(val prevUsbConfig: String?, val warning: String?, val cdCapped: Boolean? = null)

/** Mainline f_mass_storage shows at most 256*60*75-1 sectors (about 2.36 GB) of a CD-ROM image. */
const val CD_CAP_BYTES = 1151999L * 2048
/** The kernel refuses CD-ROM images smaller than 300 sectors. */
const val CD_MIN_BYTES = 300L * 2048

object Gadget {

    @Volatile private var cached: GadgetPaths? = null
    @Volatile private var kernelId: String? = null

    /** Kernel release + build string; changes whenever another kernel is flashed. */
    suspend fun kernel(): String = kernelId ?: RootShell.run("uname -r -v").text.trim().also { kernelId = it }

    /** Finds the mass storage function, preferring the gadget that is bound to the USB controller. */
    suspend fun paths(): GadgetPaths? {
        cached?.let { return it }
        val r = RootShell.run(
            """
            for c in /config /sys/kernel/config; do [ -d ${'$'}c/usb_gadget ] && break; done
            best=""
            for g in ${'$'}c/usb_gadget/*; do
              for f in ${'$'}g/functions/mass_storage.*; do
                [ -d "${'$'}f/lun.0" ] || continue
                if [ -n "${'$'}(cat ${'$'}g/UDC 2>/dev/null)" ]; then best="${'$'}g|${'$'}f"; break 2; fi
                [ -z "${'$'}best" ] && best="${'$'}g|${'$'}f"
              done
            done
            [ -n "${'$'}best" ] || exit 1
            echo "${'$'}best"
            L="${'$'}{best#*\|}/lun.0"  # \| : a bare | in the pattern is not matched by mksh
            [ -e "${'$'}L/cdrom" ] && echo cdrom=1 || echo cdrom=0
            [ -e "${'$'}L/forced_eject" ] && echo forced=1 || echo forced=0
            [ -e "${'$'}L/nofua" ] && echo nofua=1 || echo nofua=0
            """.trimIndent()
        )
        if (!r.ok || r.out.isEmpty()) return null
        val (g, f) = r.out[0].split('|', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        if (f.isEmpty()) return null
        return GadgetPaths(
            gadget = g,
            function = f,
            lun = "$f/lun.0",
            hasCdrom = r.out.contains("cdrom=1"),
            hasForcedEject = r.out.contains("forced=1"),
            hasNofua = r.out.contains("nofua=1"),
        ).also { cached = it }
    }

    suspend fun readState(): UsbState {
        val p = paths() ?: return UsbState(supported = false)
        val fn = p.function.substringAfterLast('/')
        val r = RootShell.run(
            """
            G=${q(p.gadget)}; L=${q(p.lun)}
            U=${'$'}(cat ${'$'}G/UDC 2>/dev/null)
            echo "file=${'$'}(cat ${'$'}L/file 2>/dev/null)"
            echo "ro=${'$'}(cat ${'$'}L/ro 2>/dev/null)"
            echo "cdrom=${'$'}(cat ${'$'}L/cdrom 2>/dev/null)"
            echo "nofua=${'$'}(cat ${'$'}L/nofua 2>/dev/null)"
            echo "udc=${'$'}U"
            if [ -n "${'$'}U" ]; then
              echo "udcstate=${'$'}(cat /sys/class/udc/${'$'}U/state 2>/dev/null)"
              echo "speed=${'$'}(cat /sys/class/udc/${'$'}U/current_speed 2>/dev/null)"
              echo "maxspeed=${'$'}(cat /sys/class/udc/${'$'}U/maximum_speed 2>/dev/null)"
            fi
            linked=0
            for c in ${'$'}G/configs/*; do
              for l in ${'$'}c/*; do
                [ -L "${'$'}l" ] || continue
                case "${'$'}(readlink "${'$'}l")" in */${fn}) linked=1 ;; esac
              done
            done
            echo "linked=${'$'}linked"
            echo "usbconfig=${'$'}(getprop sys.usb.config)"
            echo "power=${'$'}(cat /sys/class/power_supply/usb/online 2>/dev/null)"
            """.trimIndent()
        )
        val kv = r.out.mapNotNull { line ->
            val i = line.indexOf('=')
            if (i <= 0) null else line.substring(0, i) to line.substring(i + 1).trim()
        }.toMap()
        return UsbState(
            supported = true,
            file = kv["file"].orEmpty(),
            readOnly = kv["ro"] == "1",
            cdrom = kv["cdrom"] == "1",
            nofua = kv["nofua"] == "1",
            udc = kv["udc"].orEmpty(),
            udcState = kv["udcstate"].orEmpty(),
            speed = kv["speed"].orEmpty(),
            maxSpeed = kv["maxspeed"].orEmpty(),
            linked = kv["linked"] == "1",
            usbConfig = kv["usbconfig"].orEmpty(),
            power = kv["power"].orEmpty(),
        )
    }

    /**
     * Clears the LUN. On kernels with forced_eject (lun.N/forced_eject, write-only) that comes first: it drops a
     * medium-removal lock the PC may hold and empties the LUN in one step, without disconnecting the drive.
     * Otherwise the file is cleared normally, and if the PC holds the lock (the kernel answers EBUSY) the gadget is
     * detached from the USB controller for a moment (that resets the lock), the file cleared and attached again.
     */
    private fun ejectLunScript(p: GadgetPaths) = """
        L=${q(p.lun)}; G=${q(p.gadget)}
        if [ -n "${'$'}(cat ${'$'}L/file)" ]; then
          # Fast writes on: switching nofua back to 0 makes the kernel flush the open image to storage first.
          [ "${'$'}(cat ${'$'}L/nofua 2>/dev/null)" = 1 ] && echo 0 > ${'$'}L/nofua 2>/dev/null
          [ -e ${'$'}L/forced_eject ] && echo 1 > ${'$'}L/forced_eject 2>/dev/null
          if [ -n "${'$'}(cat ${'$'}L/file)" ] && ! echo > ${'$'}L/file 2>/dev/null; then
            U=${'$'}(cat ${'$'}G/UDC 2>/dev/null)
            if [ -n "${'$'}U" ]; then
              echo > ${'$'}G/UDC; sleep 0.3
              echo > ${'$'}L/file 2>/dev/null
              echo "${'$'}U" > ${'$'}G/UDC
            fi
          fi
        fi
        [ -z "${'$'}(cat ${'$'}L/file)" ] || { echo "The PC is still using the drive. Eject it on the PC and try again."; exit 3; }
    """.trimIndent()

    /**
     * SCSI INQUIRY text the PC shows as the drive name: 8 vendor + 16 product + 4 revision characters (ASCII).
     * Windows then shows e.g. "PhoneDrv Kali Live USB Device" instead of "Linux File-Stor Gadget".
     */
    fun inquiryFor(rootFile: String): String = "PhoneDrv" + DriveName.of(rootFile).padEnd(16) + DriveName.revision(BuildConfig.VERSION_NAME)

    /**
     * Hosts [rootFile] (a /data/media/... path) in [mode].
     * If another image is hosted it is swapped out without leaving USB mass storage mode.
     * [fastWrites] sets nofua=1 for a Writable image (kernels with lun.N/nofua); every other host sets it to 0.
     */
    suspend fun host(rootFile: String, mode: HostMode, fastWrites: Boolean = false): Result<HostOutcome> {
        val p = paths() ?: return Result.failure(Exception("This kernel has no USB mass storage support."))
        if (mode == HostMode.CDROM && !p.hasCdrom)
            return Result.failure(Exception("This kernel has no CD-ROM emulation."))
        val ro = if (mode == HostMode.WRITABLE) 0 else 1
        val cd = if (mode == HostMode.CDROM) 1 else 0
        val nf = if (mode == HostMode.WRITABLE && fastWrites) 1 else 0
        val r = RootShell.run(
            """
            P=${q(rootFile)}
            [ -f "${'$'}P" ] || { echo "Image file not found."; exit 2; }
            if [ $cd = 1 ] && [ "${'$'}(stat -c %s "${'$'}P")" -lt $CD_MIN_BYTES ]; then
              echo "Too small for CD-ROM (the kernel needs at least 600 KB). Use Read-only USB."; exit 7
            fi
            L=${q(p.lun)}
            ${ejectLunScript(p)}
            [ -e ${'$'}L/inquiry_string ] && echo ${q(inquiryFor(rootFile))} > ${'$'}L/inquiry_string 2>/dev/null
            if [ -e ${'$'}L/cdrom ]; then echo $cd > ${'$'}L/cdrom || { echo "Could not set the CD-ROM flag."; exit 4; }; fi
            echo $ro > ${'$'}L/ro || { echo "Could not set the read-only flag."; exit 5; }
            [ -e ${'$'}L/nofua ] && echo $nf > ${'$'}L/nofua 2>/dev/null
            echo "${'$'}P" > ${'$'}L/file || { echo "The kernel refused to open the image."; exit 6; }
            prev=${'$'}(getprop sys.usb.config)
            echo "prev=${'$'}prev"
            # Already in mass storage mode (a swap, or an empty drive after a refused host): the PC reads the
            # device type (CD or disk) and the drive name only when the device connects, so it would keep the
            # old ones. Re-attach the gadget to the controller once (about 0.5 s) so the PC sees the new image.
            case "${'$'}prev" in *mass_storage*)
              U=${'$'}(cat ${'$'}G/UDC 2>/dev/null)
              if [ -n "${'$'}U" ]; then echo > ${'$'}G/UDC; sleep 0.5; echo "${'$'}U" > ${'$'}G/UDC; echo reattached; fi
              ;;
            esac
            """.trimIndent()
        )
        if (!r.ok) return Result.failure(Exception(r.errorText.ifEmpty { "Hosting failed (code ${r.code})." }))
        val prev = r.out.firstOrNull { it.startsWith("prev=") }?.removePrefix("prev=")?.trim().orEmpty()
        val alreadyMassStorage = prev.contains("mass_storage")
        if (!alreadyMassStorage) RootShell.run("setprop sys.usb.config mass_storage")

        // Wait (max ~4 s) until the vendor USB stack has really put the drive on the port.
        var exposed = false
        for (i in 0 until 20) {
            delay(200)
            val s = readState()
            if (s.exposed && s.file == rootFile) { exposed = true; break }
        }
        var warning = if (exposed) null
        else "The image is loaded, but the phone did not switch its USB port to mass storage mode."

        // CD-ROM of a big image: the kernel says "file too big ... using only first N blocks" when it caps it.
        var cdCapped: Boolean? = null
        if (mode == HostMode.CDROM) {
            val size = RootShell.run("stat -c %s ${q(rootFile)}").out.firstOrNull()?.trim()?.toLongOrNull() ?: 0L
            if (size > CD_CAP_BYTES) {
                val d = RootShell.run("dmesg 2>/dev/null | grep -F ${q("file too big: $rootFile")} | tail -1")
                cdCapped = d.out.any { it.isNotBlank() }
                if (cdCapped == true) warning = "This kernel shows only the first 2.3 GB of a CD-ROM image, so " +
                    "${rootFile.substringAfterLast('/')} will not work as CD-ROM. Host it as Read-only USB."
            }
        }
        return Result.success(HostOutcome(if (alreadyMassStorage) null else prev.ifEmpty { null }, warning, cdCapped))
    }

    /**
     * Puts the USB mode back. With a saved mode from before hosting it is always set again: while the cable is out
     * HyperOS switches the gadget to MTP by itself and would bring mass storage back on replug.
     * Without a saved mode (hosted by another app) only a mass storage mode is changed, to MTP.
     */
    private fun restoreScript(restoreTo: String?): String {
        val saved = restoreTo?.takeIf { it.isNotBlank() && !it.contains("mass_storage") }
        return if (saved != null) "setprop sys.usb.config ${q(saved)}"
        else "case \"${'$'}(getprop sys.usb.config)\" in *mass_storage*) setprop sys.usb.config mtp ;; esac"
    }

    /** Ejects the image and puts the USB mode back to [restoreTo] (the mode before hosting). */
    suspend fun eject(restoreTo: String?): Result<Unit> {
        val p = paths() ?: return Result.failure(Exception("This kernel has no USB mass storage support."))
        val r = RootShell.run(
            """
            ${ejectLunScript(p)}
            echo 0 > ${'$'}L/ro 2>/dev/null
            [ -e ${'$'}L/cdrom ] && echo 0 > ${'$'}L/cdrom 2>/dev/null
            [ -e ${'$'}L/nofua ] && echo 0 > ${'$'}L/nofua 2>/dev/null
            [ -e ${'$'}L/inquiry_string ] && echo > ${'$'}L/inquiry_string 2>/dev/null
            sync
            ${restoreScript(restoreTo)}
            exit 0
            """.trimIndent()
        )
        return if (r.ok) Result.success(Unit) else Result.failure(Exception(r.errorText.ifEmpty { "Eject failed." }))
    }
}
