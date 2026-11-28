package com.nikakvo.phonedrive.data

/**
 * Pure byte layouts for new images with a file system: the partition table (GPT or MBR), a FAT32 volume and how
 * much of an exFAT volume (made by mkfs.exfat) has to be copied. No I/O here, so it is unit-tested.
 *
 * Why own code: on this phone newfs_msdos cannot format a regular file ("ioctl(BLKSSZGET) ... failed") and kernels
 * with baseband_guard deny every write to a loop device, so FAT32 is written here, following Microsoft's FAT spec
 * (fatgen103). exFAT uses /system/bin/mkfs.exfat on a sparse file of exactly the partition size.
 */
object FsLayout {

    const val SECTOR = 512
    /** First partition at 1 MiB, like Windows, Rufus and sgdisk. */
    const val PART_START = 2048L

    enum class Fs(val label: String, val mbrType: Int) {
        FAT32("FAT32", 0x0C),   // FAT32 with LBA
        EXFAT("exFAT", 0x07),   // exFAT / NTFS
    }

    /**
     * Partition table of a new image. GPT is what current PCs and Macs use; MBR also works on old PCs and TVs.
     * NONE: no table - all zeros for a blank image (Rufus, Ventoy write their own), or the file system starts at
     * sector 0 ("superfloppy", the way Windows formats some USB sticks).
     */
    enum class Table(val label: String, val article: String) { GPT("GPT", "a"), MBR("MBR", "an"), NONE("None", "no") }

    /** First sector of the partition (or of the file system with no table). */
    fun partStart(table: Table): Long = if (table == Table.NONE) 0L else PART_START

    /** A piece of bytes to write at [sector] (counted from the volume start, or from the disk start for the MBR). */
    class Chunk(val sector: Long, val bytes: ByteArray)

    class Fat32(
        val sectorsPerCluster: Int,
        val reservedSectors: Int,
        val fatSectors: Long,
        val clusters: Long,
        /** Sectors from the volume start that hold all the metadata (boot region, both FATs, root cluster). */
        val headSectors: Long,
        val chunks: List<Chunk>,
    )

    /** Smallest image for FAT32: below this the volume has too few clusters for FAT32 (65525). */
    const val FAT32_MIN_BYTES = 64L * 1024 * 1024
    /** exFAT below a few MB makes no sense. */
    const val EXFAT_MIN_BYTES = 8L * 1024 * 1024
    /** MBR sector fields are 32 bits. */
    const val MBR_MAX_SECTORS = 0xFFFFFFFFL

    /** Partition size in sectors for an image of [imageBytes]: from 1 MiB to the end. */
    fun partitionSectors(imageBytes: Long): Long = imageBytes / SECTOR - PART_START

    /**
     * Partition size in sectors for [table]. MBR: from 1 MiB to the end. GPT: from 1 MiB to the last usable
     * sector (the backup table takes the last 33 sectors), rounded down to whole MiB like Windows does.
     */
    fun partitionSectors(imageBytes: Long, table: Table): Long = when (table) {
        Table.NONE -> imageBytes / SECTOR
        Table.MBR -> partitionSectors(imageBytes)
        Table.GPT -> (gptLastUsable(imageBytes / SECTOR) - PART_START + 1) / PART_START * PART_START
    }

    /** Largest partition a table can describe (MBR sector fields are 32 bits). */
    fun tableMaxSectors(table: Table): Long = if (table == Table.MBR) MBR_MAX_SECTORS else Long.MAX_VALUE

    /**
     * Volume labels, 11 characters at most - the file systems have room for no more (NTFS, made on the PC, has 32).
     * FAT32: A-Z 0-9 space _ -, stored in capitals (the FAT spec; other characters depend on the PC's code page).
     * exFAT: any letters in any script (stored as UTF-16, case kept), no control characters and none of " * / : < > ? \ |.
     */
    fun cleanLabel(raw: String, fs: Fs): String {
        val t = raw.trim().take(11)
        return if (fs == Fs.FAT32) t.uppercase() else t
    }

    const val LABEL_MAX = 11
    private const val EXFAT_BAD = "\"*/:<>?\\|"

    fun labelValid(raw: String, fs: Fs): Boolean {
        val t = raw.trim()
        if (t.length > LABEL_MAX) return false
        return if (fs == Fs.FAT32) t.all { it.isLetterOrDigit() && it.code < 128 || it == ' ' || it == '_' || it == '-' }
        else t.all { it.code >= 0x20 && it.code != 0x7F && it !in EXFAT_BAD && !it.isSurrogate() }
    }

    /** True when mkfs.exfat -L can take the label on any phone (plain ASCII, no locale needed). */
    fun labelAscii(label: String): Boolean = label.all { it.code in 0x20..0x7E }

    // ---- MBR ---------------------------------------------------------------------------------------------------

    /** CHS of an LBA for a 255-head, 63-sector geometry; FE FF FF when it does not fit (the usual "use LBA"). */
    fun chs(lba: Long): ByteArray {
        if (lba >= 1024L * 255 * 63) return byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0xFF.toByte())
        val c = lba / (255 * 63)
        val h = (lba / 63) % 255
        val s = lba % 63 + 1
        return byteArrayOf(h.toByte(), (s or ((c shr 2) and 0xC0)).toByte(), (c and 0xFF).toByte())
    }

    /** One MBR sector with one partition from [PART_START] over [partSectors] sectors. */
    fun mbr(partSectors: Long, type: Int, diskId: Int): ByteArray {
        require(partSectors in 1..MBR_MAX_SECTORS)
        val b = ByteArray(SECTOR)
        // Boot code: INT 18h ("not bootable, try the next device") instead of running zeros.
        b[0] = 0xCD.toByte(); b[1] = 0x18
        le(b, 440, diskId.toLong() and 0xFFFFFFFFL, 4)
        val e = 446
        b[e] = 0x00                                            // not active
        chs(PART_START).copyInto(b, e + 1)
        b[e + 4] = type.toByte()
        chs(PART_START + partSectors - 1).copyInto(b, e + 5)
        le(b, e + 8, PART_START, 4)
        le(b, e + 12, partSectors, 4)
        b[510] = 0x55; b[511] = 0xAA.toByte()
        return b
    }

    // ---- GPT ---------------------------------------------------------------------------------------------------

    /** Sectors of the partition entry array: 128 entries of 128 bytes. */
    private const val GPT_ENTRY_SECTORS = 32
    private const val GPT_ENTRIES = 128
    private const val GPT_ENTRY_SIZE = 128
    /** "Microsoft basic data" - the type Windows gives FAT32, exFAT and NTFS partitions. */
    const val BASIC_DATA_GUID = "EBD0A0A2-B9E5-4433-87C0-68B6B72699C7"

    fun gptLastUsable(totalSectors: Long): Long = totalSectors - 1 - 1 - GPT_ENTRY_SECTORS

    /** A GUID in GPT byte order (first three fields little endian, the rest as written). */
    fun guidBytes(text: String): ByteArray {
        val h = text.replace("-", "")
        require(h.length == 32)
        val b = ByteArray(16) { h.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        fun swap(i: Int, j: Int) { val t = b[i]; b[i] = b[j]; b[j] = t }
        swap(0, 3); swap(1, 2); swap(4, 5); swap(6, 7)
        return b
    }

    class Gpt(
        /** Protective MBR, primary header and entries: sectors 0..33. */
        val head: Chunk,
        /** Backup entries and backup header: the last 33 sectors. */
        val tail: Chunk,
    )

    /**
     * GPT for a disk of [totalSectors] with one partition from [PART_START] over [partSectors] sectors,
     * following the UEFI spec (protective MBR, primary + backup header, CRC32 of header and entries).
     */
    fun gpt(totalSectors: Long, partSectors: Long, typeGuid: String, diskGuid: String, partGuid: String, name: String): Gpt {
        val lastUsable = gptLastUsable(totalSectors)
        require(partSectors >= 1 && PART_START + partSectors - 1 <= lastUsable) { "Partition does not fit the GPT" }

        val entries = ByteArray(GPT_ENTRIES * GPT_ENTRY_SIZE)
        guidBytes(typeGuid).copyInto(entries, 0)
        guidBytes(partGuid).copyInto(entries, 16)
        le(entries, 32, PART_START, 8)
        le(entries, 40, PART_START + partSectors - 1, 8)
        // attributes 0; name in UTF-16LE, at most 36 characters
        name.take(36).toByteArray(Charsets.UTF_16LE).copyInto(entries, 56)
        val entriesCrc = crc32(entries)

        fun header(myLba: Long, altLba: Long, entriesLba: Long): ByteArray {
            val h = ByteArray(SECTOR)
            "EFI PART".toByteArray(Charsets.US_ASCII).copyInto(h, 0)
            le(h, 8, 0x00010000, 4)                             // revision 1.0
            le(h, 12, 92, 4)                                    // header size
            le(h, 24, myLba, 8)
            le(h, 32, altLba, 8)
            le(h, 40, 2L + GPT_ENTRY_SECTORS, 8)                // first usable LBA: 34
            le(h, 48, lastUsable, 8)
            guidBytes(diskGuid).copyInto(h, 56)
            le(h, 72, entriesLba, 8)
            le(h, 80, GPT_ENTRIES.toLong(), 4)
            le(h, 84, GPT_ENTRY_SIZE.toLong(), 4)
            le(h, 88, entriesCrc, 4)
            le(h, 16, crc32(h.copyOf(92)), 4)                   // CRC over the 92 header bytes, CRC field 0
            return h
        }

        val pmbr = ByteArray(SECTOR)
        pmbr[0] = 0xCD.toByte(); pmbr[1] = 0x18                 // INT 18h, like the MBR above
        val e = 446
        pmbr[e + 1] = 0x00; pmbr[e + 2] = 0x02; pmbr[e + 3] = 0x00   // CHS of LBA 1
        pmbr[e + 4] = 0xEE.toByte()                             // GPT protective
        chs(minOf(totalSectors - 1, MBR_MAX_SECTORS)).copyInto(pmbr, e + 5)
        le(pmbr, e + 8, 1, 4)
        le(pmbr, e + 12, minOf(totalSectors - 1, MBR_MAX_SECTORS), 4)
        pmbr[510] = 0x55; pmbr[511] = 0xAA.toByte()

        val backupLba = totalSectors - 1
        val backupEntries = backupLba - GPT_ENTRY_SECTORS
        val head = pmbr + header(1, backupLba, 2) + entries
        val tail = entries + header(backupLba, 1, backupEntries)
        return Gpt(Chunk(0, head), Chunk(backupEntries, tail))
    }

    private fun crc32(b: ByteArray): Long = java.util.zip.CRC32().also { it.update(b) }.value

    /** A random version 4 GUID as text. */
    fun randomGuid(): String = java.util.UUID.randomUUID().toString().uppercase()

    // ---- FAT32 -------------------------------------------------------------------------------------------------

    /** Sectors per cluster from Microsoft's FAT32 table (by volume size in sectors). 0 = too small. */
    fun fat32ClusterSectors(volSectors: Long): Int = when {
        volSectors <= 66600 -> 0
        volSectors <= 532480 -> 1
        volSectors <= 16777216 -> 8
        volSectors <= 33554432 -> 16
        volSectors <= 67108864 -> 32
        else -> 64
    }

    /**
     * A FAT32 volume of [volSectors] sectors whose first sector is [hiddenSectors] from the disk start.
     * Everything after the returned chunks must read as zeros (a fresh fallocate'd or sparse file does).
     */
    fun fat32(volSectors: Long, hiddenSectors: Long, label: String, volumeId: Int): Fat32 {
        val spc = fat32ClusterSectors(volSectors)
        require(spc > 0) { "Too small for FAT32" }
        require(volSectors <= MBR_MAX_SECTORS) { "Too big for FAT32" }
        val rsvd = 32
        // fatgen103: FATSz for FAT32
        val tmp1 = volSectors - rsvd
        val tmp2 = (256L * spc + 2) / 2
        val fatSz = (tmp1 + tmp2 - 1) / tmp2
        val clusters = (volSectors - rsvd - 2 * fatSz) / spc
        require(clusters in 65525..268435444) { "Cluster count $clusters does not fit FAT32" }
        val dataStart = rsvd + 2 * fatSz
        val lab = cleanLabel(label, Fs.FAT32)
        val volLab = (lab.ifEmpty { "NO NAME" }).padEnd(11, ' ').toByteArray(Charsets.US_ASCII)

        val boot = ByteArray(SECTOR)
        boot[0] = 0xEB.toByte(); boot[1] = 0x58; boot[2] = 0x90.toByte()
        "MSWIN4.1".toByteArray(Charsets.US_ASCII).copyInto(boot, 3)
        le(boot, 11, SECTOR.toLong(), 2)
        boot[13] = spc.toByte()
        le(boot, 14, rsvd.toLong(), 2)
        boot[16] = 2                                            // number of FATs
        boot[21] = 0xF8.toByte()                                // media: fixed disk
        le(boot, 24, 63, 2)                                     // sectors per track
        le(boot, 26, 255, 2)                                    // heads
        le(boot, 28, hiddenSectors, 4)
        le(boot, 32, volSectors, 4)
        le(boot, 36, fatSz, 4)
        le(boot, 44, 2, 4)                                      // root directory cluster
        le(boot, 48, 1, 2)                                      // FSInfo sector
        le(boot, 50, 6, 2)                                      // backup boot sector
        boot[64] = 0x80.toByte()                                // drive number
        boot[66] = 0x29                                         // extended boot signature
        le(boot, 67, volumeId.toLong() and 0xFFFFFFFFL, 4)
        volLab.copyInto(boot, 71)
        "FAT32   ".toByteArray(Charsets.US_ASCII).copyInto(boot, 82)
        boot[90] = 0xCD.toByte(); boot[91] = 0x18               // not bootable: INT 18h
        boot[510] = 0x55; boot[511] = 0xAA.toByte()

        val info = ByteArray(SECTOR)
        le(info, 0, 0x41615252, 4)
        le(info, 484, 0x61417272, 4)
        le(info, 488, clusters - 1, 4)                          // free clusters (root uses one)
        le(info, 492, 3, 4)                                     // next free cluster
        info[510] = 0x55; info[511] = 0xAA.toByte()

        val third = ByteArray(SECTOR).also { it[510] = 0x55; it[511] = 0xAA.toByte() }

        val fat = ByteArray(SECTOR)
        le(fat, 0, 0x0FFFFFF8, 4)                               // media in entry 0
        le(fat, 4, 0x0FFFFFFF, 4)                               // entry 1: clean, no errors
        le(fat, 8, 0x0FFFFFFF, 4)                               // root directory: one cluster, end of chain

        val root = ByteArray(SECTOR)
        if (lab.isNotEmpty()) {
            volLab.copyInto(root, 0)
            root[11] = 0x08                                     // volume label entry
        }

        val chunks = listOf(
            Chunk(0, boot), Chunk(1, info), Chunk(2, third),
            Chunk(6, boot), Chunk(7, info), Chunk(8, third),
            Chunk(rsvd.toLong(), fat), Chunk(rsvd + fatSz, fat),
            Chunk(dataStart, root),
        )
        return Fat32(spc, rsvd, fatSz, clusters, dataStart + spc, chunks)
    }

    // ---- exFAT -------------------------------------------------------------------------------------------------

    /**
     * Sectors from the volume start that mkfs.exfat wrote, from its boot sector [boot] (at least 120 bytes):
     * boot regions, FAT, then the cluster heap up to and including the allocation bitmap, the up-case table and
     * the root directory (mkfs.exfat puts them first in the heap), plus two clusters of margin.
     * Null when [boot] is not an exFAT boot sector.
     */
    fun exfatHeadSectors(boot: ByteArray): Long? {
        if (boot.size < 120 || String(boot, 3, 8, Charsets.ISO_8859_1) != "EXFAT   ") return null
        val bpsShift = boot[108].toInt() and 0xFF
        val spcShift = boot[109].toInt() and 0xFF
        if (bpsShift != 9 || spcShift > 16) return null          // we write 512-byte sectors only
        val volLen = rd(boot, 72, 8)
        val heap = rd(boot, 88, 4)
        val clusterCount = rd(boot, 92, 4)
        val rootCluster = rd(boot, 96, 4)
        val spc = 1L shl spcShift
        val clusterBytes = spc * SECTOR
        val bitmapClusters = ((clusterCount + 7) / 8 + clusterBytes - 1) / clusterBytes
        val upcaseClusters = (5836 + clusterBytes - 1) / clusterBytes
        val lastUsed = maxOf(rootCluster, 2 + bitmapClusters + upcaseClusters)
        val head = heap + (lastUsed - 2 + 1 + 2) * spc
        return minOf(head, volLen)
    }

    /** File system size in sectors from a boot sector, null when unknown. For "bigger than its partition" checks. */
    fun fsSectors(boot: ByteArray): Long? {
        if (boot.size < 90) return null
        val oem = String(boot, 3, 8, Charsets.ISO_8859_1)
        return when {
            oem.startsWith("NTFS") -> rd(boot, 40, 8).takeIf { it > 0 }?.plus(1)   // backup boot sector after the volume
            oem == "EXFAT   " -> rd(boot, 72, 8).takeIf { it > 0 }
            String(boot, 82, 5, Charsets.ISO_8859_1) == "FAT32" ||
                String(boot, 54, 3, Charsets.ISO_8859_1) == "FAT" ->
                (rd(boot, 19, 2).takeIf { it > 0 } ?: rd(boot, 32, 4)).takeIf { it > 0 }
            else -> null
        }
    }

    /** Sector of the exFAT root directory, from the boot sector, counted from the volume start. Null when unknown. */
    fun exfatRootSector(boot: ByteArray): Long? {
        if (boot.size < 120 || String(boot, 3, 8, Charsets.ISO_8859_1) != "EXFAT   ") return null
        val spcShift = boot[109].toInt() and 0xFF
        if ((boot[108].toInt() and 0xFF) != 9 || spcShift > 16) return null
        val root = rd(boot, 96, 4)
        if (root < 2) return null
        return rd(boot, 88, 4) + (root - 2) * (1L shl spcShift)
    }

    /**
     * The first root directory sector [rootSector] with the volume label entry (0x83) set to [label] (UTF-16LE,
     * at most 11 characters). mkfs.exfat writes this entry first, empty, when no label is given. Null when the
     * sector has no such entry. The label entry has no checksum, so nothing else changes.
     */
    fun exfatWithLabel(rootSector: ByteArray, label: String): ByteArray? {
        if (rootSector.size < 32 || label.length > LABEL_MAX) return null
        val i = (0 until rootSector.size / 32).firstOrNull { (rootSector[it * 32].toInt() and 0xFF) in setOf(0x83, 0x03) }
            ?: return null
        val out = rootSector.copyOf()
        val e = i * 32
        java.util.Arrays.fill(out, e, e + 32, 0)
        out[e] = (if (label.isEmpty()) 0x03 else 0x83).toByte()
        out[e + 1] = label.length.toByte()
        label.toByteArray(Charsets.UTF_16LE).copyInto(out, e + 2)
        return out
    }

    /** The label in an exFAT root directory sector, null when there is no label entry. */
    fun exfatLabel(rootSector: ByteArray): String? {
        for (i in 0 until rootSector.size / 32) {
            val e = i * 32
            if ((rootSector[e].toInt() and 0xFF) == 0x83) {
                val n = (rootSector[e + 1].toInt() and 0xFF).coerceAtMost(LABEL_MAX)
                return String(rootSector, e + 2, n * 2, Charsets.UTF_16LE)
            }
        }
        return null
    }

    // ---- helpers -----------------------------------------------------------------------------------------------

    private fun le(b: ByteArray, off: Int, v: Long, n: Int) {
        for (i in 0 until n) b[off + i] = ((v shr (8 * i)) and 0xFF).toByte()
    }

    private fun rd(b: ByteArray, off: Int, n: Int): Long {
        var v = 0L
        for (i in n - 1 downTo 0) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        return v
    }
}
