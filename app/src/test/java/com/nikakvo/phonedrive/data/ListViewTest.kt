package com.nikakvo.phonedrive.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ListViewTest {
    private fun img(name: String, size: Long, modified: Long) = ImageFile("/data/media/0/iso/$name", name, size, modified)
    private val a = img("alpha.iso", 300, 10)
    private val b = img("Beta.img", 100, 30)
    private val c = img("gamma.img", 100, 20)
    private val list = listOf(c, a, b)
    private fun names(l: List<ImageFile>) = l.map { it.name }

    @Test fun sortOrders() {
        assertEquals(listOf("alpha.iso", "Beta.img", "gamma.img"), names(ListView.sort(list, SortBy.NAME_ASC)))
        assertEquals(listOf("gamma.img", "Beta.img", "alpha.iso"), names(ListView.sort(list, SortBy.NAME_DESC)))
        // equal sizes: by name
        assertEquals(listOf("alpha.iso", "Beta.img", "gamma.img"), names(ListView.sort(list, SortBy.SIZE_DESC)))
        assertEquals(listOf("Beta.img", "gamma.img", "alpha.iso"), names(ListView.sort(list, SortBy.SIZE_ASC)))
        assertEquals(listOf("Beta.img", "gamma.img", "alpha.iso"), names(ListView.sort(list, SortBy.DATE_DESC)))
        assertEquals(listOf("alpha.iso", "gamma.img", "Beta.img"), names(ListView.sort(list, SortBy.DATE_ASC)))
    }

    @Test fun filterByFamily() {
        val fam = mapOf(a.rootPath to Family.LINUX, b.rootPath to Family.NONE)   // gamma not detected yet
        assertEquals(3, ListView.apply(list, fam, SortBy.NAME_ASC, FamilyFilter.ALL).size)
        assertEquals(listOf("alpha.iso"), names(ListView.apply(list, fam, SortBy.NAME_ASC, FamilyFilter.LINUX)))
        assertEquals(listOf("Beta.img"), names(ListView.apply(list, fam, SortBy.NAME_ASC, FamilyFilter.OTHER)))
        assertEquals(emptyList<String>(), names(ListView.apply(list, fam, SortBy.NAME_ASC, FamilyFilter.WINDOWS)))
    }

    @Test fun unknownSortNameFallsBack() {
        assertEquals(SortBy.NAME_ASC, SortBy.of(null))
        assertEquals(SortBy.NAME_ASC, SortBy.of("BOGUS"))
        assertEquals(SortBy.DATE_DESC, SortBy.of("DATE_DESC"))
    }
}
