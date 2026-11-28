package com.nikakvo.phonedrive.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FamilyTest {
    private fun put(b: ByteArray, off: Int, s: String) = s.toByteArray(Charsets.ISO_8859_1).copyInto(b, off)
    private fun le(b: ByteArray, off: Int, v: Long, n: Int) { for (i in 0 until n) b[off + i] = (v shr (8 * i)).toByte() }

    @Test fun windowsLabels() {
        for (l in listOf("CCCOMA_X64FRE_EN-US_DV9", "CPBA_X64FRE_DE-DE_DV9", "IR5_CCSA_X64FRE_EN-US_DV9",
            "SSS_X64FREE_EN-US_DV9", "CCCOMA_A64FRE_EN-US_DV9", "GRMCULFRER_EN_DVD", "ESD-ISO", "ESD-USB",
            "WIN11", "Win11_24H2", "WINDOWS", "Windows 10", "WINPE", "HBCD_PE_X64", "my win10 stick")) {
            assertEquals(l, Family.WINDOWS, FamilyScan.fromLabel(l))
        }
    }

    @Test fun linuxLabels() {
        for (l in listOf("Kali Live", "Kali_Live", "kali-linux-2026.3", "Ubuntu 24.04 LTS amd64", "Fedora-WS-Live-41",
            "ARCH_202611", "Linux Mint 22 Cinnamon 64-bit", "debian 12.8.0 amd64 n", "openSUSE-Tumbleweed",
            "Pop_OS 24.04", "systemrescue", "MANJARO_KDE")) {
            assertEquals(l, Family.LINUX, FamilyScan.fromLabel(l))
        }
    }

    @Test fun otherLabelsStayUnknown() {
        for (l in listOf("", "PHONEDRIVE", "Adobe & CorelDRAW", "DATASTICK", "DARWIN", "WINDATA", "RECOVERY",
            "MINTED", "VTOYEFI", "UEFI_NTFS", "Тест диск 1")) {
            assertNull(l, FamilyScan.fromLabel(l))
        }
    }

    @Test fun topFolderNames() {
        assertEquals(Family.WINDOWS, FamilyScan.fromNames(setOf("BOOT", "EFI", "SOURCES", "BOOTMGR", "BOOTMGR.EFI")))
        assertEquals(Family.WINDOWS, FamilyScan.fromNames(setOf("SOURCES", "SETUP.EXE")))
        assertEquals(Family.LINUX, FamilyScan.fromNames(setOf("BOOT", "EFI", "CASPER")))
        assertEquals(Family.LINUX, FamilyScan.fromNames(setOf("ISOLINUX", "LIVE", "POOL", "DISTS")))
        assertNull(FamilyScan.fromNames(setOf("BOOT", "EFI")))
        assertNull(FamilyScan.fromNames(setOf("PHOTOS", "SOURCES")))
    }

    @Test fun isoVolumeIdAndRootDirectory() {
        val pvd = ByteArray(2048)
        pvd[0] = 1; put(pvd, 1, "CD001"); put(pvd, 40, "SOME LABEL".padEnd(32))
        le(pvd, 156 + 2, 20, 4); le(pvd, 156 + 10, 2048, 4)
        assertEquals("SOME LABEL", FamilyScan.isoVolumeId(pvd))
        assertEquals(20L * 2048 to 2048, FamilyScan.isoRootDir(pvd))

        val dir = ByteArray(2048)
        var o = 0
        fun rec(name: ByteArray) {
            val len = (33 + name.size + 1) and 0xFE
            dir[o] = len.toByte(); dir[o + 32] = name.size.toByte(); name.copyInto(dir, o + 33); o += len
        }
        rec(byteArrayOf(0)); rec(byteArrayOf(1))       // "." and ".."
        rec("BOOTMGR.;1".toByteArray()); rec("SOURCES".toByteArray())
        assertEquals(setOf("BOOTMGR", "SOURCES"), FamilyScan.isoNames(dir))
        assertEquals(Family.WINDOWS, FamilyScan.isoFamily(pvd, dir))
    }

    @Test fun fat32RootDirectory() {
        val boot = ByteArray(512)
        put(boot, 82, "FAT32   "); put(boot, 71, "NO NAME    ")
        le(boot, 11, 512, 2); boot[13] = 8; le(boot, 14, 32, 2); boot[16] = 2; le(boot, 36, 1000, 4); le(boot, 44, 2, 4)
        val r = FamilyScan.volumeRead(boot)!!
        assertEquals((32L + 2 * 1000) * 512 to 2048, r)

        val dir = ByteArray(2048)
        put(dir, 0, "RECOVERY   "); dir[11] = 0x08
        put(dir, 32, "Ab"); dir[32 + 11] = 0x0F                // long-name entry: skipped
        put(dir, 64, "BOOTMGR    "); dir[64 + 11] = 0x20
        put(dir, 96, "SOURCES    "); dir[96 + 11] = 0x10
        dir[128] = 0xE5.toByte()                               // deleted
        assertEquals("RECOVERY" to setOf("BOOTMGR", "SOURCES"), FamilyScan.fatDir(dir))
        assertEquals(Family.WINDOWS, FamilyScan.volumeFamily(boot, dir))
        // Data drive: no Windows or Linux signs.
        val data = ByteArray(2048); put(data, 0, "PHOTOS     "); data[11] = 0x10
        assertNull(FamilyScan.volumeFamily(boot, data))
    }

    @Test fun exfatRootDirectory() {
        val dir = ByteArray(2048)
        dir[0] = 0x83.toByte(); dir[1] = 5; "WIN11".toByteArray(Charsets.UTF_16LE).copyInto(dir, 2)
        // File "casper": 0x85 file + 0xC0 stream + 0xC1 name
        dir[32] = 0x85.toByte(); dir[33] = 2
        dir[64] = 0xC0.toByte(); dir[67] = 6
        dir[96] = 0xC1.toByte(); "casper".toByteArray(Charsets.UTF_16LE).copyInto(dir, 98)
        assertEquals("WIN11" to setOf("CASPER"), FamilyScan.exfatDir(dir))
        assertEquals(Family.WINDOWS, FamilyScan.classify("WIN11", setOf("CASPER")))   // the label wins
    }

    @Test fun ntfsVolumeLabel() {
        val boot = ByteArray(512)
        put(boot, 3, "NTFS    "); le(boot, 11, 512, 2); boot[13] = 8; le(boot, 48, 4, 8); boot[64] = 0xF6.toByte()
        assertEquals(4L * 4096 + 3 * 1024 to 1024, FamilyScan.ntfsVolumeRecord(boot))

        val rec = ByteArray(1024)
        put(rec, 0, "FILE"); le(rec, 4, 48, 2); le(rec, 6, 3, 2); le(rec, 20, 56, 2)
        // Update sequence: check value 0x0101 at the end of both sectors, real bytes kept in the array.
        le(rec, 48, 0x0101, 2); le(rec, 50, 0, 2); le(rec, 52, 0, 2); le(rec, 510, 0x0101, 2); le(rec, 1022, 0x0101, 2)
        val name = "CCCOMA_X64FRE_EN-US_DV9".toByteArray(Charsets.UTF_16LE)
        var p = 56
        le(rec, p, 0x30, 4); le(rec, p + 4, 24, 4); p += 24       // another attribute first
        le(rec, p, 0x60, 4); le(rec, p + 4, 24L + name.size, 4); le(rec, p + 16, name.size.toLong(), 4); le(rec, p + 20, 24, 2)
        name.copyInto(rec, p + 24); p += 24 + name.size
        le(rec, p, 0xFFFFFFFFL, 4)
        assertEquals("CCCOMA_X64FRE_EN-US_DV9", FamilyScan.ntfsLabel(rec))
        assertEquals(Family.WINDOWS, FamilyScan.volumeFamily(boot, rec))
    }
}
