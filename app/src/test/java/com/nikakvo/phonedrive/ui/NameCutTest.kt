package com.nikakvo.phonedrive.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameCutTest {
    @Test fun shortNamesStay() {
        assertEquals("kali.iso", NameCut.middle("kali.iso", 40))
        assertEquals("abcdefghij", NameCut.middle("abcdefghij", 10))
    }

    @Test fun longNamesKeepTheirEnd() {
        val a = "x".repeat(60) + ".img"
        val b = "x".repeat(60) + " (2).img"
        val ca = NameCut.middle(a, 30)
        val cb = NameCut.middle(b, 30)
        assertEquals(30, ca.length)
        assertEquals(30, cb.length)
        assertTrue(cb.endsWith(" (2).img"))
        assertTrue(ca.contains('…'))
        assertNotEquals(ca, cb)
    }

    @Test fun pairsAreNotSplit() {
        val e = "😀"
        val cut = NameCut.middle(e.repeat(20), 9, 4)
        for (i in cut.indices) {
            if (Character.isHighSurrogate(cut[i])) assertTrue(i + 1 < cut.length && Character.isLowSurrogate(cut[i + 1]))
            if (Character.isLowSurrogate(cut[i])) assertTrue(i > 0 && Character.isHighSurrogate(cut[i - 1]))
        }
    }

    @Test fun tinyLimits() {
        assertEquals("a…z", NameCut.middle("abcdefz", 3))
        assertEquals("a…z", NameCut.middle("abcdefz", 1))
    }

    @Test fun joinKeepsTheModes() {
        val n = listOf("Kali - 2026.3 - Installer.iso" to " (CD-ROM)", "drivers.img" to " (Writable)")
        assertEquals("Kali - 2026.3 - Installer.iso (CD-ROM) + drivers.img (Writable)", NameCut.join(n, Int.MAX_VALUE))
        assertEquals("Kali - 2…aller.iso (CD-ROM) + drivers.img (Writable)", NameCut.join(n, 18))
    }

    @Test fun nextLimitAlwaysGetsShorterAndEnds() {
        val names = listOf("a".repeat(90), "b".repeat(80))
        var max = Int.MAX_VALUE
        var steps = 0
        while (true) {
            val n = NameCut.next(names, max, 5)
            if (n >= max) break
            assertTrue(names.maxOf { NameCut.middle(it, n).length } <= n)
            max = n; steps++
        }
        assertEquals(8, max)
        assertTrue(steps < 100)
    }
}
