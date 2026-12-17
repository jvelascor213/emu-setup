package com.emusetup.app.core.manifest

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

enum class ManifestOrigin {
    EMBEDDED_CATALOG
}

data class LoadedManifest(
    val manifest: EmuManifest,
    val origin: ManifestOrigin = ManifestOrigin.EMBEDDED_CATALOG,
    val warning: String? = null
)

/**
 * Carga directamente el catálogo integrado de emuladores, perfiles de dispositivo y niveles de configuración
 * desde los assets embebidos de la app, sin requerir manifiesto remoto ni firma Ed25519.
 */
@Singleton
class ManifestRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    suspend fun loadManifest(): Result<LoadedManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.assets.open(EMBEDDED_MANIFEST_ASSET).use { it.readBytes().decodeToString() }
            val parsed = json.decodeFromString<EmuManifest>(raw)
            LoadedManifest(
                manifest = parsed,
                origin = ManifestOrigin.EMBEDDED_CATALOG,
                warning = null
            )
        }
    }

    companion object {
        const val EMBEDDED_MANIFEST_ASSET = "manifest/manifest.json"
    }
}
