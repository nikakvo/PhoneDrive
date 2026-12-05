package com.nikakvo.phonedrive.usb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveNameTest {
    private val expected = mapOf(
        "Adobe & CorelDRAW.img" to "Adobe CorelDRAW",
        "Kali - 2026.3 - Installer.iso" to "Kali Installer",
        "Kali - 2026.3 - Live.iso" to "Kali 2026.3 Live",
        "Windows 10 Pro - 22H2 - v.7850 - GPT.img" to "Win 10 Pro GPT",
        "Windows 10 Pro - 22H2 - v.7850 - MBR.img" to "Win 10 Pro MBR",
        "Windows 10 x64 Recovery.img" to "Win 10 x64 Recov",
        "Windows 10 x86 Recovery.img" to "Win 10 x86 Recov",
        "Windows 11 Pro  - 26H2 - v.10075 WP.img" to "Win 11 Pro WP",
        "Windows 11 Pro  - 26H2 - v.10075.img" to "Wind 11 Pro 26H2",
        "Windows 11 Recovery.img" to "Wind 11 Recovery",
        "probe-Win10_22H2_BulgarianX64_GPT.img" to "pro Wi10 22H GPT",
        "probe-a.img" to "probe a",
        "probe----.img" to "probe",
    )

    @Test fun namesOfTearsImages() {
        expected.forEach { (file, name) -> assertEquals(file, name, DriveName.of("/data/media/0/iso/$file")) }
    }

    @Test fun alwaysAtMost16AndDistinctForTearsImages() {
        val names = expected.keys.take(10).map { DriveName.of("/x/$it") }
        names.forEach { assertTrue(it, it.length <= 16) }
        assertEquals(names.size, names.toSet().size)
        assertTrue(DriveName.of("/x/probe-Тест-very-long-name-1234567890.img").length <= 16)
    }

    @Test fun revisionFromVersion() {
        assertEquals("1.20", DriveName.revision("1.2.0"))
        assertEquals("1.20", DriveName.revision("1.2.0-debug"))
        assertEquals("1.10", DriveName.revision("1.1.0"))
        assertEquals("2.0 ", DriveName.revision("2.0"))
        assertEquals("    ", DriveName.revision(""))
    }
}
