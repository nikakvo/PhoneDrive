package com.nikakvo.phonedrive.data

/** Order of the image list. Equal values are ordered by name, so the list never jumps around. */
enum class SortBy(val label: String) {
    NAME_ASC("Name (A-Z)"),
    NAME_DESC("Name (Z-A)"),
    SIZE_DESC("Size (largest first)"),
    SIZE_ASC("Size (smallest first)"),
    DATE_DESC("Date (newest first)"),
    DATE_ASC("Date (oldest first)");

    companion object {
        fun of(name: String?): SortBy = entries.firstOrNull { it.name == name } ?: NAME_ASC
    }
}

/** Family filter of the image list. OTHER = images with no family word (blank, Ventoy, archives...). */
enum class FamilyFilter(val label: String) {
    ALL("All"),
    WINDOWS("Windows"),
    LINUX("Linux"),
    DATA("Data"),
    OTHER("Other");

    /** [family] null = not detected yet: such an image shows only under All until its content is known. */
    fun matches(family: Family?): Boolean = when (this) {
        ALL -> true
        WINDOWS -> family == Family.WINDOWS
        LINUX -> family == Family.LINUX
        DATA -> family == Family.DATA
        OTHER -> family == Family.NONE
    }
}

object ListView {
    private val byName = compareBy<ImageFile> { it.name.lowercase() }.thenBy { it.name }

    fun sort(list: List<ImageFile>, by: SortBy): List<ImageFile> = when (by) {
        SortBy.NAME_ASC -> list.sortedWith(byName)
        SortBy.NAME_DESC -> list.sortedWith(byName.reversed())
        SortBy.SIZE_DESC -> list.sortedWith(compareByDescending<ImageFile> { it.size }.then(byName))
        SortBy.SIZE_ASC -> list.sortedWith(compareBy<ImageFile> { it.size }.then(byName))
        SortBy.DATE_DESC -> list.sortedWith(compareByDescending<ImageFile> { it.modified }.then(byName))
        SortBy.DATE_ASC -> list.sortedWith(compareBy<ImageFile> { it.modified }.then(byName))
    }

    /** The images to show: [filter] on the detected family ([families] by root path), in [by] order. */
    fun apply(list: List<ImageFile>, families: Map<String, Family>, by: SortBy, filter: FamilyFilter): List<ImageFile> =
        sort(list.filter { filter.matches(families[it.rootPath]) }, by)
}
