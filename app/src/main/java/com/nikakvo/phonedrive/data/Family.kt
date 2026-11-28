package com.nikakvo.phonedrive.data

/**
 * What an image is for, found from its bytes (volume label and the names in its top folder), never from the
 * file name. The list colours the type icon and shows the word, so it never depends on colour alone.
 */
enum class Family(val label: String) {
    WINDOWS("Windows"),
    LINUX("Linux"),
    /** A file system with no sign of Windows or Linux boot media: a drive for files. */
    DATA("Data"),
    /** Not known (blank, empty partition, unknown ISO, Ventoy, archives...). */
    NONE(""),
}

/** Pure parsers for [Family]: ISO 9660, FAT, exFAT and NTFS structures. No I/O here (unit tested on Linux). */
object FamilyScan {

    // Words are matched between non-letters, because "_" counts as a letter for \\b (Kali_Live, WIN11_24H2).
    // Windows ISO volume IDs: CCCOMA_X64FRE_EN-US_DV9, CPBA_X64FRE_..., IR5_CCSA_X64FRE_..., SSS_X64FREE_...,
    // GRMCULFRER_EN_DVD (Windows 7), ESD-ISO / ESD-USB (Media Creation Tool). Rufus copies them as the drive label.
    private val windowsLabel = Regex(
        "^[A-Z0-9_]*(X64|X86|A64|ARM64)FREE?(_.*)?$|^(GRMC|GSP1|HRM|HB1)[A-Z0-9_]*$|^ESD-(ISO|USB)$" +
            "|(.*[^A-Z0-9])?WIN(DOWS)?[ _-]?(7|8|8\\.1|10|11|PE)?([^A-Z].*)?|^HBCD.*",
        RegexOption.IGNORE_CASE,
    )

    private val linuxLabel = Regex(
        "(.*[^A-Z])?(kali|ubuntu|kubuntu|xubuntu|lubuntu|debian|fedora|linux|mint|manjaro|opensuse|suse|pop_?os" +
            "|endeavour(os)?|centos|rocky|alma(linux)?|rhel|nixos|zorin|elementary|tails|gentoo|slackware|alpine" +
            "|sysresccd|systemrescue|gparted|clonezilla|parrot|garuda|deepin|puppy|raspios|proxmox|cachyos|bazzite" +
            "|archiso)([^A-Z].*)?|^arch(linux)?([ _-].*)?$",
        RegexOption.IGNORE_CASE,
    )

    private val linuxNames = setOf("CASPER", "LIVE", "LIVEOS", "ISOLINUX", "SYSLINUX", "ARCH", "DISTS")

    fun fromLabel(label: String): Family? {
        val l = label.trim()
        if (l.isEmpty()) return null
        return when {
            windowsLabel.matches(l) -> Family.WINDOWS
            linuxLabel.matches(l) -> Family.LINUX
            else -> null
        }
    }

    /** [names]: top-folder names, upper case, without ISO ";1" versions. */
    fun fromNames(names: Set<String>): Family? = when {
        "BOOTMGR" in names || "BOOTMGR.EFI" in names || ("SOURCES" in names && "SETUP.EXE" in names) -> Family.WINDOWS
        names.any { it in linuxNames } -> Family.LINUX
        else -> null
    }

    /** Label first (it names the system), then the top-folder names. */
    fun classify(label: String, names: Set<String>): Family? = fromLabel(label) ?: fromNames(names)

    /** Family of an ISO from its PVD and the first bytes of its root directory (null = not read). */
    fun isoFamily(pvd: ByteArray, rootDir: ByteArray?): Family? =
        classify(isoVolumeId(pvd), rootDir?.let { isoNames(it) } ?: emptySet())

    /**
     * Where to read the label and top folder of a FAT, exFAT or NTFS volume with boot sector [boot] (at least
     * 120 bytes): offset from the volume start and length. Null for other file systems.
     */
    fun volumeRead(boot: ByteArray): Pair<Long, Int>? =
        fatRootDir(boot)?.let { it to 2048 }
            ?: FsLayout.exfatRootSector(boot)?.let { it * 512 to 2048 }
            ?: ntfsVolumeRecord(boot)?.let { (off, len) -> off to len.coerceAtMost(4096) }

    /** Family of a volume from its boot sector and the bytes read at [volumeRead] (null = not read). */
    fun volumeFamily(boot: ByteArray, data: ByteArray?): Family? {
        val (label, names) = when {
            fatRootDir(boot) != null -> {
                val (l, n) = data?.let { fatDir(it) } ?: ("" to emptySet())
                l.ifEmpty { fatBootLabel(boot) } to n
            }
            FsLayout.exfatRootSector(boot) != null -> data?.let { exfatDir(it) } ?: ("" to emptySet())
            ntfsVolumeRecord(boot) != null -> (data?.let { ntfsLabel(it) } ?: "") to emptySet()
            else -> return null
        }
        return classify(label, names)
    }

    // ---- ISO 9660 ----------------------------------------------------------------------------------------------

    /** Volume ID of a primary volume descriptor [pvd] (the 2048-byte sector 16, at least 190 bytes). */
    fun isoVolumeId(pvd: ByteArray): String =
        if (pvd.size < 72 || pvd[0].toInt() != 1 || ascii(pvd, 1, 5) != "CD001") "" else ascii(pvd, 40, 32).trim()

    /** Byte offset and length of the root directory, from the PVD. Null when it does not look valid. */
    fun isoRootDir(pvd: ByteArray): Pair<Long, Int>? {
        if (pvd.size < 190 || ascii(pvd, 1, 5) != "CD001") return null
        val lba = le(pvd, 156 + 2, 4)
        val len = le(pvd, 156 + 10, 4)
        if (lba <= 16 || len <= 0) return null
        return lba * 2048 to len.coerceAtMost(4096L).toInt()
    }

    /** Names in an ISO 9660 directory extent [dir]. */
    fun isoNames(dir: ByteArray): Set<String> {
        val out = HashSet<String>()
        var i = 0
        while (i < dir.size) {
            val len = dir[i].toInt() and 0xFF
            if (len == 0) { i = (i / 2048 + 1) * 2048; continue }   // records never cross a sector
            if (i + 33 > dir.size || len < 34) break
            val n = dir[i + 32].toInt() and 0xFF
            if (i + 33 + n > dir.size) break
            if (n > 1 || (n == 1 && dir[i + 33] > 1)) {
                out += ascii(dir, i + 33, n).substringBefore(';').trimEnd('.').uppercase()
            }
            i += len
        }
        return out
    }

    // ---- FAT12/16/32 -------------------------------------------------------------------------------------------

    private fun isFat32(boot: ByteArray) = boot.size >= 90 && ascii(boot, 82, 5) == "FAT32"
    private fun isFat16(boot: ByteArray) = boot.size >= 62 && ascii(boot, 54, 3) == "FAT"

    /** Byte offset of the root directory from the volume start. Null when [boot] is not a sane FAT boot sector. */
    fun fatRootDir(boot: ByteArray): Long? {
        if (!isFat32(boot) && !isFat16(boot)) return null
        val bps = le(boot, 11, 2)
        val spc = boot[13].toLong() and 0xFF
        val reserved = le(boot, 14, 2)
        val fats = boot[16].toLong() and 0xFF
        if (bps !in setOf(512L, 1024L, 2048L, 4096L) || spc == 0L || fats == 0L) return null
        return if (isFat32(boot)) {
            val root = le(boot, 44, 4)
            if (root < 2) null else (reserved + fats * le(boot, 36, 4) + (root - 2) * spc) * bps
        } else (reserved + fats * le(boot, 22, 2)) * bps
    }

    /** Volume label in the FAT boot sector ("NO NAME" = none). */
    fun fatBootLabel(boot: ByteArray): String {
        val l = when { isFat32(boot) -> ascii(boot, 71, 11); isFat16(boot) -> ascii(boot, 43, 11); else -> "" }.trim()
        return if (l == "NO NAME") "" else l
    }

    /** (label entry, names) from a FAT directory [dir]. Long-name entries are skipped: 8.3 names are enough here. */
    fun fatDir(dir: ByteArray): Pair<String, Set<String>> {
        var label = ""
        val names = HashSet<String>()
        for (e in 0 until dir.size / 32) {
            val o = e * 32
            val first = dir[o].toInt() and 0xFF
            if (first == 0) break
            if (first == 0xE5) continue
            val attr = dir[o + 11].toInt() and 0xFF
            if (attr == 0x0F) continue
            if (attr and 0x08 != 0) { if (label.isEmpty()) label = ascii(dir, o, 11).trim(); continue }
            val base = ascii(dir, o, 8).trim()
            val ext = ascii(dir, o + 8, 3).trim()
            if (base == "." || base == "..") continue
            names += (if (ext.isEmpty()) base else "$base.$ext").uppercase()
        }
        return label to names
    }

    // ---- exFAT -------------------------------------------------------------------------------------------------

    /** (label, names) from the first bytes of an exFAT root directory [dir]. */
    fun exfatDir(dir: ByteArray): Pair<String, Set<String>> {
        val label = FsLayout.exfatLabel(dir).orEmpty()
        val names = HashSet<String>()
        var e = 0
        val count = dir.size / 32
        while (e < count) {
            val o = e * 32
            val type = dir[o].toInt() and 0xFF
            if (type == 0) break
            if (type == 0x85) {
                val secondary = dir[o + 1].toInt() and 0xFF
                if (e + 1 < count && (dir[(e + 1) * 32].toInt() and 0xFF) == 0xC0) {
                    val nameLen = dir[(e + 1) * 32 + 3].toInt() and 0xFF
                    val sb = StringBuilder()
                    var k = e + 2
                    while (k <= e + secondary && k < count && (dir[k * 32].toInt() and 0xFF) == 0xC1 && sb.length < nameLen) {
                        sb.append(String(dir, k * 32 + 2, 30, Charsets.UTF_16LE))
                        k++
                    }
                    if (sb.length >= nameLen) names += sb.substring(0, nameLen).uppercase()
                }
                e += 1 + secondary
                continue
            }
            e++
        }
        return label to names
    }

    // ---- NTFS --------------------------------------------------------------------------------------------------

    /** Byte offset (from the volume start) and size of MFT record 3 ($Volume). Null when [boot] is not NTFS. */
    fun ntfsVolumeRecord(boot: ByteArray): Pair<Long, Int>? {
        if (boot.size < 72 || !ascii(boot, 3, 8).startsWith("NTFS")) return null
        val bps = le(boot, 11, 2)
        val spcRaw = boot[13].toInt() and 0xFF
        val spc = if (spcRaw <= 0x80) spcRaw.toLong() else 1L shl (256 - spcRaw)
        if (bps !in setOf(512L, 1024L, 2048L, 4096L) || spc == 0L) return null
        val cluster = bps * spc
        val c = boot[64].toInt()   // signed: >0 clusters per record, <0 record = 2^-c bytes
        val rec = if (c > 0) c * cluster else 1L shl (-c)
        if (rec !in 256L..65536L) return null
        return le(boot, 48, 8) * cluster + 3 * rec to rec.toInt()
    }

    /** Volume label from MFT record 3 ($VOLUME_NAME, attribute 0x60). "" when not found. */
    fun ntfsLabel(record: ByteArray, bps: Int = 512): String {
        if (record.size < 48 || ascii(record, 0, 4) != "FILE") return ""
        val r = record.copyOf()
        // Undo the update sequence: the last 2 bytes of every sector were swapped out for a check value.
        val usaOff = le(r, 4, 2).toInt()
        val usaCount = le(r, 6, 2).toInt()
        for (k in 1 until usaCount) {
            val end = k * bps - 2
            if (end + 2 > r.size || usaOff + 2 * k + 2 > r.size) break
            r[end] = r[usaOff + 2 * k]; r[end + 1] = r[usaOff + 2 * k + 1]
        }
        var p = le(r, 20, 2).toInt()
        while (p + 24 <= r.size) {
            val type = le(r, p, 4)
            if (type == 0xFFFFFFFFL) break
            val len = le(r, p + 4, 4).toInt()
            if (len <= 0 || p + len > r.size) break
            if (type == 0x60L && r[p + 8].toInt() == 0) {
                val cl = le(r, p + 16, 4).toInt()
                val co = le(r, p + 20, 2).toInt()
                if (p + co + cl <= r.size) return String(r, p + co, cl, Charsets.UTF_16LE).trim()
            }
            p += len
        }
        return ""
    }

    // ---- helpers -----------------------------------------------------------------------------------------------

    private fun ascii(b: ByteArray, off: Int, len: Int): String =
        if (b.size < off + len) "" else String(b, off, len, Charsets.ISO_8859_1)

    private fun le(b: ByteArray, off: Int, len: Int): Long {
        if (b.size < off + len) return 0
        var v = 0L
        for (i in len - 1 downTo 0) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        return v
    }
}
