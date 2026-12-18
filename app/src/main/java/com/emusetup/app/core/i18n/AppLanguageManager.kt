package com.emusetup.app.core.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Idiomas soportados por Emu Setup.
 * Español es el idioma por defecto del producto; Inglés es seleccionable en Configuración → Aplicación.
 */
enum class AppLanguage(val tag: String) {
    SPANISH("es"),
    ENGLISH("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            val normalized = tag?.trim()?.lowercase(Locale.ROOT).orEmpty()
            return if (normalized == "en" || normalized.startsWith("en-") || normalized.startsWith("en_")) {
                ENGLISH
            } else {
                SPANISH
            }
        }
    }
}

val LocalAppLanguage = compositionLocalOf { AppLanguage.SPANISH }

/**
 * Envuelve un árbol Compose con un Context y Configuration localizados al [language] activo.
 * Garantiza cambio instantáneo de todos los `stringResource(...)` tanto en dispositivo real
 * como en pruebas de Compose sin requerir recreación manual.
 */
@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val (localizedContext, localizedConfig) = remember(baseContext, baseConfig, language) {
        val locale = Locale.forLanguageTag(language.tag)
        val cfg = Configuration(baseConfig).apply {
            setLocale(locale)
            setLocales(LocaleList(locale))
        }
        val ctx = baseContext.createConfigurationContext(cfg)
        ctx to cfg
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalAppLanguage provides language,
        content = content
    )
}

/**
 * Persiste y aplica el idioma de la aplicación usando Android 13+ [LocaleManager]
 * (API pública sin root/ADB) respaldado por SharedPreferences.
 */
@Singleton
class AppLanguageManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _language = MutableStateFlow(readInitialLanguage())
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    val currentLanguage: AppLanguage
        get() = _language.value

    private fun readInitialLanguage(): AppLanguage {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val lm = context.getSystemService(LocaleManager::class.java)
            val appLocales = lm?.applicationLocales
            if (appLocales != null && !appLocales.isEmpty) {
                val fromSystem = AppLanguage.fromTag(appLocales.get(0)?.toLanguageTag())
                prefs.edit().putString(KEY_LANGUAGE_TAG, fromSystem.tag).apply()
                return fromSystem
            }
        }
        val stored = prefs.getString(KEY_LANGUAGE_TAG, null)
        return AppLanguage.fromTag(stored)
    }

    fun setLanguage(lang: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE_TAG, lang.tag).apply()
        _language.value = lang
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                val lm = context.getSystemService(LocaleManager::class.java)
                val target = LocaleList.forLanguageTags(lang.tag)
                if (lm != null && lm.applicationLocales != target) {
                    lm.applicationLocales = target
                }
            }
        }
    }

    fun localizedContext(lang: AppLanguage = currentLanguage): Context {
        val locale = Locale.forLanguageTag(lang.tag)
        val cfg = Configuration(context.resources.configuration).apply {
            setLocale(locale)
            setLocales(LocaleList(locale))
        }
        return context.createConfigurationContext(cfg)
    }

    companion object {
        private const val PREFS_NAME = "emu_setup_language_prefs"
        private const val KEY_LANGUAGE_TAG = "app_language_tag"
    }
}
