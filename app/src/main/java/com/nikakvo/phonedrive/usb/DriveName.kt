package com.nikakvo.phonedrive.usb

/**
 * The drive name the PC shows: 16 ASCII characters that keep what tells images apart.
 *
 * Steps, each only while the name is still longer than 16:
 * 1. separators (" - ", "_", "-", spaces) become single spaces, words without letters or digits go;
 * 2. version-like words go (2026.3, v.7850, v10075, 1.1.18, 4+ digit numbers), never the first word;
 * 3. the longest words except the last are shortened, never below 3 characters, keeping a number at the end
 *    of a word ("Win10" -> "Wi10"); then the last word, not below 5 characters ("Recovery" -> "Recov");
 * 4. whole words are dropped from the middle, right to left, keeping the first and the last word
 *    (the last word is often what differs: GPT / MBR, Live / Installer);
 * 5. only then is the end cut.
 */
object DriveName {
    private const val MAX = 16
    private val version = Regex("^v\\.?\\d+(\\.\\d+)*$|^\\d+(\\.\\d+)+$|^\\d{4,}$", RegexOption.IGNORE_CASE)
    private val lettersThenNumber = Regex("^([A-Za-z]+)(\\d+[A-Za-z0-9]*)$")

    /**
     * The 4-character SCSI revision field from the app version: "1.2.0" or "1.2.0-debug" -> "1.20".
     * The PC shows it in the drive properties.
     */
    fun revision(versionName: String): String {
        val p = versionName.substringBefore('-').split('.').filter { it.isNotEmpty() }
        val r = when (p.size) {
            0 -> ""
            1 -> p[0]
            else -> p[0] + "." + p.drop(1).joinToString("")
        }
        return r.filter { it.code in 32..126 }.take(4).padEnd(4)
    }

    fun of(rootFile: String): String {
        val base = rootFile.substringAfterLast('/').substringBeforeLast('.')
        val ascii = base.map { if (it.code in 33..126 && it != '\'') it else ' ' }.joinToString("")
        val words = ascii.split(Regex("[\\s_]+|\\s*-\\s*"))
            .filter { it.isNotBlank() && it.any(Char::isLetterOrDigit) }
            .toMutableList()
        if (words.isEmpty()) return ascii.trim().take(MAX)
        fun len() = words.sumOf { it.length } + words.size - 1

        // 2. versions
        if (len() > MAX) {
            var i = words.lastIndex
            while (i >= 1 && len() > MAX) {
                if (version.matches(words[i])) words.removeAt(i)
                i--
            }
        }
        // 3. shorten the longest words; the last word only when nothing else can be shortened, and not below
        //    5 characters while there are middle words that step 4 could drop instead
        while (len() > MAX) {
            val last = words.lastIndex
            val notLast = words.indices.filter { it != last && shorten(words[it], 3).length < words[it].length }
            val idx: Int
            val min: Int
            if (notLast.isNotEmpty()) {
                idx = notLast.maxBy { words[it].length }; min = 3
            } else {
                idx = last; min = if (words.size > 2) 5 else 3
                if (shorten(words[idx], min).length >= words[idx].length) break
            }
            val over = len() - MAX
            words[idx] = shorten(words[idx], maxOf(min, words[idx].length - over))
        }
        // 4. drop middle words, right to left
        while (len() > MAX && words.size > 2) words.removeAt(words.lastIndex - 1)
        // 5. last resort
        return words.joinToString(" ").take(MAX)
    }

    /** Cuts a word to [target] characters but keeps a number at its end. */
    fun shorten(w: String, target: Int): String {
        val m = lettersThenNumber.matchEntire(w) ?: return w.take(target)
        val (letters, num) = m.destructured
        return letters.take(maxOf(2, target - num.length)) + num
    }
}
