package com.nikakvo.phonedrive.data

/**
 * Converts between the paths users know (/storage/emulated/0/...) and the real paths on /data/media.
 * The kernel must open the image through the real path: the /storage/emulated view is a FUSE mount,
 * which is slow and can disappear while the image is hosted.
 */
object Paths {
    private val emulated = Regex("^/storage/emulated/(\\d+)(/.*)?$")

    fun toRoot(path: String): String {
        val p = path.trimEnd('/').ifEmpty { "/" }
        emulated.matchEntire(p)?.let { m -> return "/data/media/${m.groupValues[1]}${m.groupValues[2]}" }
        if (p == "/sdcard" || p.startsWith("/sdcard/")) return "/data/media/0" + p.removePrefix("/sdcard")
        if (p == "/storage/self/primary" || p.startsWith("/storage/self/primary/"))
            return "/data/media/0" + p.removePrefix("/storage/self/primary")
        return p
    }

    fun toUser(path: String): String {
        val m = Regex("^/data/media/(\\d+)(/.*)?$").matchEntire(path) ?: return path
        return "/storage/emulated/${m.groupValues[1]}${m.groupValues[2]}"
    }

    fun name(path: String): String = path.trimEnd('/').substringAfterLast('/')

    /** Internal shared storage: where the folder picker starts. There is no default images folder. */
    const val STORAGE_TOP = "/storage/emulated/0"
}
