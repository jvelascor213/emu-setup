package com.emusetup.app.core.providers

import com.emusetup.app.core.manifest.ReleaseSourceSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReleaseProviderRegistry @Inject constructor(
    private val providers: Set<@JvmSuppressWildcards ReleaseProvider>
) {
    suspend fun resolveAsset(
        source: ReleaseSourceSpec,
        preferPinned: Boolean = true
    ): Result<ResolvedReleaseAsset> {
        val provider = providers.firstOrNull { it.supports(source.provider) }
            ?: return Result.failure(IllegalArgumentException("Proveedor no soportado: ${source.provider}"))
        return provider.resolveAsset(source, preferPinned)
    }
}
