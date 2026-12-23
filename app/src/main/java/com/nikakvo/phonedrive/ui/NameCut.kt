package com.nikakvo.phonedrive.ui

/** Shortens long file names in the middle, pure (unit tested on Linux). */
object NameCut {
    /**
     * [name] cut to at most [max] characters with "…" in the middle, so the end stays visible: two long names that
     * differ only at the end ("x.img", "x (2).img") still look different. The last [tail] characters are kept
     * (at most half of [max]); a character pair (emoji) is never split.
     */
    fun middle(name: String, max: Int, tail: Int = 14): String {
        if (name.length <= max) return name
        var t = minOf(tail, max / 2).coerceAtLeast(1)
        var head = (max - t - 1).coerceAtLeast(1)
        if (Character.isHighSurrogate(name[head - 1])) head--
        if (Character.isLowSurrogate(name[name.length - t])) t--
        return name.take(head) + "…" + name.takeLast(t)
    }

    /**
     * Several names in one text: [names] with something after each ("(CD-ROM)"), joined by " + ". Every name is cut
     * to at most [max] characters.
     */
    fun join(names: List<Pair<String, String>>, max: Int): String =
        names.joinToString(" + ") { (name, after) -> middle(name, max) + after }

    /** The next, shorter limit when a text made with [max] was [over] characters too long. Ends at 8. */
    fun next(names: List<String>, max: Int, over: Int): Int {
        val now = minOf(max, names.maxOfOrNull { it.length } ?: 0)
        val cut = names.count { it.length >= now }.coerceAtLeast(1)
        return (now - (over.coerceAtLeast(1) + cut - 1) / cut).coerceAtLeast(8)
    }
}
