package com.emusetup.app.core.i18n

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {

    @Test
    fun fromTag_defaultsToSpanishAndResolvesEnglishVariants() {
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag("es"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag("es-MX"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag("fr-FR"))

        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("EN"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en-US"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en_GB"))
    }
}
