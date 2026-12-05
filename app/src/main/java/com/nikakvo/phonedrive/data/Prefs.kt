package com.nikakvo.phonedrive.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore(name = "settings")

data class Settings(
    /** User path of the images folder, e.g. /storage/emulated/0/iso. "" = not chosen yet (first start). */
    val imageDir: String = "",
    val keepAwake: Boolean = true,
    /** nofua=1 for Writable images: faster writes, the phone flushes them a few seconds later (off by default). */
    val fastWrites: Boolean = false,
    /** False only until the stored settings are read, so "choose a folder" never flashes up for a moment. */
    val loaded: Boolean = false,
)

class Prefs(private val context: Context) {
    private object K {
        val imageDir = stringPreferencesKey("image_dir")
        val keepAwake = booleanPreferencesKey("keep_awake")
        val fastWrites = booleanPreferencesKey("fast_writes")
        val created = stringSetPreferencesKey("created_images")   // root paths of images PhoneDrive created
        val prevUsb = stringPreferencesKey("prev_usb_config")     // USB mode before hosting started
        val cdCapped = booleanPreferencesKey("cd_capped")         // kernel cuts CD-ROM images at 2.36 GB (learned)
        val cdCappedKernel = stringPreferencesKey("cd_capped_kernel") // `uname -r -v` the flag was learned on
    }

    val settings: Flow<Settings> = context.store.data.map {
        Settings(
            imageDir = it[K.imageDir].orEmpty(),
            keepAwake = it[K.keepAwake] ?: true,
            fastWrites = it[K.fastWrites] ?: false,
            loaded = true,
        )
    }

    val createdImages: Flow<Set<String>> = context.store.data.map { it[K.created] ?: emptySet() }

    suspend fun current(): Settings = settings.first()

    suspend fun setImageDir(path: String) = context.store.edit { it[K.imageDir] = path }
    suspend fun setKeepAwake(v: Boolean) = context.store.edit { it[K.keepAwake] = v }
    suspend fun setFastWrites(v: Boolean) = context.store.edit { it[K.fastWrites] = v }

    suspend fun addCreated(rootPath: String) = context.store.edit {
        it[K.created] = (it[K.created] ?: emptySet()) + rootPath
    }

    suspend fun renameCreated(from: String, to: String) = context.store.edit {
        val s = it[K.created] ?: emptySet()
        if (from in s) it[K.created] = s - from + to
    }

    suspend fun removeCreated(rootPath: String) = context.store.edit {
        it[K.created] = (it[K.created] ?: emptySet()) - rootPath
    }

    /**
     * null = not known yet for [kernel] (no CD-ROM host of a big image since this kernel was flashed).
     * A new kernel (e.g. one without the 2.36 GB cap) makes PhoneDrive learn it again.
     */
    fun cdCapped(kernel: String): Flow<Boolean?> =
        context.store.data.map { if (it[K.cdCappedKernel] == kernel) it[K.cdCapped] else null }
    suspend fun setCdCapped(v: Boolean, kernel: String) = context.store.edit {
        it[K.cdCapped] = v; it[K.cdCappedKernel] = kernel
    }

    suspend fun prevUsbConfig(): String? = context.store.data.first()[K.prevUsb]
    suspend fun setPrevUsbConfig(v: String?) = context.store.edit {
        if (v == null) it.remove(K.prevUsb) else it[K.prevUsb] = v
    }
}
