package com.nikakvo.phonedrive.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FsLayoutTest {
    private fun le(b: ByteArray, off: Int, n: Int): Long {
        var v = 0L
        for (i in n - 1 downTo 0) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        return v
    }

    @Test fun mbrMatchesWhatWindowsWrites() {
        // Measured in the fix4 test round: Windows' entry for a 256 MB image starts "00 20 21 00" (CHS 0/32/33 for LBA 2048).
        val part = FsLayout.partitionSectors(256L * 1024 * 1024)
        val m = FsLayout.mbr(part, 0x0C, 0x11223344)
        assertArrayEquals(byteArrayOf(0x00, 0x20, 0x21, 0x00, 0x0C), m.copyOfRange(446, 451))
        assertEquals(2048L, le(m, 454, 4))
        assertEquals(part, le(m, 458, 4))
        assertEquals(0x55.toByte(), m[510]); assertEquals(0xAA.toByte(), m[511])
        assertEquals(0x11223344L, le(m, 440, 4))
    }

    @Test fun chsBeyond8GbIsLbaMarker() {
        assertArrayEquals(byteArrayOf(0xFE.toByte(), 0xFF.toByte(), 0xFF.toByte()), FsLayout.chs(20_000_000))
    }

    @Test fun fat32FollowsTheSpec() {
        for (mb in listOf(64L, 256L, 1024L, 9000L, 40000L, 200000L)) {
            val part = FsLayout.partitionSectors(mb * 1024 * 1024)
            val f = FsLayout.fat32(part, 2048, "phonedrive", 1)
            assertTrue("$mb MB clusters ${f.clusters}", f.clusters in 65525..268435444)
            assertTrue("$mb MB FAT holds all clusters", f.fatSectors * 128 >= f.clusters + 2)
            assertEquals(f.reservedSectors + 2 * f.fatSectors + f.sectorsPerCluster, f.headSectors)
            val boot = f.chunks.first { it.sector == 0L }.bytes
            assertEquals("FAT32   ", String(boot, 82, 8, Charsets.US_ASCII))
            assertEquals("PHONEDRIVE ", String(boot, 71, 11, Charsets.US_ASCII))
            assertEquals(part, le(boot, 32, 4))
            assertEquals(2048L, le(boot, 28, 4))
            assertEquals(part, FsLayout.fsSectors(boot))
            assertArrayEquals(boot, f.chunks.first { it.sector == 6L }.bytes)   // backup boot sector
        }
    }

    @Test fun fat32ClusterTable() {
        assertEquals(0, FsLayout.fat32ClusterSectors(66600))
        assertEquals(1, FsLayout.fat32ClusterSectors(532480))
        assertEquals(8, FsLayout.fat32ClusterSectors(532481))
        assertEquals(64, FsLayout.fat32ClusterSectors(67108865))
    }

    @Test fun exfatHeadFromBootSector() {
        // Values like a 256 MB partition made by mkfs.exfat (exfatprogs): heap at 4096, 4 KB clusters.
        val b = ByteArray(512)
        "EXFAT   ".toByteArray().copyInto(b, 3)
        fun put(off: Int, v: Long, n: Int) { for (i in 0 until n) b[off + i] = ((v shr (8 * i)) and 0xFF).toByte() }
        put(72, 522240, 8); put(80, 2048, 4); put(84, 512, 4); put(88, 4096, 4); put(92, 65024, 4); put(96, 5, 4)
        b[108] = 9; b[109] = 3
        // bitmap 65024/8 = 8128 B = 2 clusters, up-case 2 clusters -> clusters 2..5, root 5 -> last 6; +2 margin
        assertEquals(4096L + (6 - 2 + 1 + 2) * 8, FsLayout.exfatHeadSectors(b))
        assertEquals(522240L, FsLayout.fsSectors(b))
        assertNull(FsLayout.exfatHeadSectors(ByteArray(512)))
    }

    @Test fun labels() {
        val F = FsLayout.Fs.FAT32; val E = FsLayout.Fs.EXFAT
        assertTrue(FsLayout.labelValid("PHONE DRIVE", F))
        assertTrue(!FsLayout.labelValid("TOO LONG LABEL", F))
        assertTrue(!FsLayout.labelValid("Привет", F))
        assertTrue(FsLayout.labelValid("Привет диск", E))          // 11 characters, Cyrillic
        assertTrue(!FsLayout.labelValid("Привет диск1", E))        // 12
        assertTrue(FsLayout.labelValid("Tears' (C)!", E))
        assertTrue(!FsLayout.labelValid("A/B", E)); assertTrue(!FsLayout.labelValid("A:B", E)); assertTrue(!FsLayout.labelValid("A|B", E))
        assertTrue(!FsLayout.labelValid("\uD83D\uDE00", E))       // emoji = surrogate pair
        assertTrue(FsLayout.labelAscii("PHONEDRIVE")); assertTrue(!FsLayout.labelAscii("Диск"))
        assertEquals("ABC", FsLayout.cleanLabel(" abc ", F))
        assertEquals("abc", FsLayout.cleanLabel("abc", E))
    }

    @Test fun exfatLabelEntry() {
        // Root directory sector as mkfs.exfat (exfatprogs) leaves it without -L: empty label entry first.
        val root = ByteArray(512)
        root[0] = 0x83.toByte(); root[32] = 0x20; root[64] = 0x81.toByte(); root[96] = 0x82.toByte()
        val out = FsLayout.exfatWithLabel(root, "Тест диск 1")!!
        assertEquals(0x83.toByte(), out[0]); assertEquals(11.toByte(), out[1])
        assertEquals("Тест диск 1", FsLayout.exfatLabel(out))
        assertArrayEquals(root.copyOfRange(32, 512), out.copyOfRange(32, 512))   // nothing else touched
        assertNull(FsLayout.exfatWithLabel(ByteArray(512), "X"))                 // no label entry
        assertNull(FsLayout.exfatLabel(ByteArray(512)))
        // root directory position from the boot sector: heap 4096, 8 sectors per cluster, root cluster 5
        val b = ByteArray(512); "EXFAT   ".toByteArray().copyInto(b, 3)
        b[88] = 0x00; b[89] = 0x10; b[96] = 5; b[108] = 9; b[109] = 3
        assertEquals(4096L + 3 * 8, FsLayout.exfatRootSector(b))
    }

    @Test fun noTableUsesTheWholeImage() {
        assertEquals(0L, FsLayout.partStart(FsLayout.Table.NONE))
        assertEquals(2048L, FsLayout.partStart(FsLayout.Table.GPT))
        assertEquals(524288L, FsLayout.partitionSectors(256L * 1024 * 1024, FsLayout.Table.NONE))
        val f = FsLayout.fat32(524288, 0, "SUPER", 1)                          // superfloppy FAT32
        val boot = f.chunks.first { it.sector == 0L }.bytes
        assertEquals(0L, le(boot, 28, 4)); assertEquals(524288L, le(boot, 32, 4))
        assertEquals("an", FsLayout.Table.MBR.article); assertEquals("a", FsLayout.Table.GPT.article)
        // smallest images with a table: 3 MB GPT, 2 MB MBR give a 1 MiB partition
        assertEquals(2048L, FsLayout.partitionSectors(3L * 1024 * 1024, FsLayout.Table.GPT))
        assertEquals(2048L, FsLayout.partitionSectors(2L * 1024 * 1024, FsLayout.Table.MBR))
        assertTrue(FsLayout.partitionSectors(2L * 1024 * 1024, FsLayout.Table.GPT) < 2048)
    }
    private fun crc(b: ByteArray) = java.util.zip.CRC32().also { it.update(b) }.value

    @Test fun gptFollowsTheUefiSpec() {
        for (mb in listOf(64L, 256L, 40960L, 3L * 1024 * 1024)) {
            val total = mb * 1024 * 1024 / 512
            val part = FsLayout.partitionSectors(mb * 1024 * 1024, FsLayout.Table.GPT)
            assertEquals(0L, part % 2048)
            val g = FsLayout.gpt(total, part, FsLayout.BASIC_DATA_GUID, FsLayout.randomGuid(), FsLayout.randomGuid(), "Basic data partition")
            val head = g.head.bytes
            assertEquals(0L, g.head.sector); assertEquals(34 * 512, head.size)
            assertEquals(total - 33, g.tail.sector); assertEquals(33 * 512, g.tail.bytes.size)
            // protective MBR
            assertEquals(0xEE.toByte(), head[446 + 4]); assertEquals(1L, le(head, 446 + 8, 4))
            assertEquals(minOf(total - 1, 0xFFFFFFFFL), le(head, 446 + 12, 4))
            assertEquals(0x55.toByte(), head[510]); assertEquals(0xAA.toByte(), head[511])
            // primary header
            val h = head.copyOfRange(512, 1024)
            assertEquals("EFI PART", String(h, 0, 8, Charsets.US_ASCII))
            assertEquals(1L, le(h, 24, 8)); assertEquals(total - 1, le(h, 32, 8))
            assertEquals(34L, le(h, 40, 8)); assertEquals(total - 34, le(h, 48, 8)); assertEquals(2L, le(h, 72, 8))
            val hc = h.copyOf(92); for (i in 16 until 20) hc[i] = 0
            assertEquals(le(h, 16, 4), crc(hc))
            val entries = head.copyOfRange(1024, 1024 + 16384)
            assertEquals(le(h, 88, 4), crc(entries))
            // the partition: basic data, 1 MiB to inside the last usable sector
            assertArrayEquals(FsLayout.guidBytes(FsLayout.BASIC_DATA_GUID), entries.copyOf(16))
            assertArrayEquals(byteArrayOf(0xA2.toByte(), 0xA0.toByte(), 0xD0.toByte(), 0xEB.toByte()), entries.copyOf(4))
            assertEquals(2048L, le(entries, 32, 8)); assertEquals(2048L + part - 1, le(entries, 40, 8))
            assertTrue(2048L + part - 1 <= total - 34)
            // backup: same entries, then a header pointing back to the primary
            assertArrayEquals(entries, g.tail.bytes.copyOf(16384))
            val b = g.tail.bytes.copyOfRange(16384, 16384 + 512)
            assertEquals(total - 1, le(b, 24, 8)); assertEquals(1L, le(b, 32, 8)); assertEquals(total - 33, le(b, 72, 8))
            val bc = b.copyOf(92); for (i in 16 until 20) bc[i] = 0
            assertEquals(le(b, 16, 4), crc(bc))
        }
    }
}
