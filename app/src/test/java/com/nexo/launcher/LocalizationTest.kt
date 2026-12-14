package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalizationTest {
    @Test
    fun translatesCoreLauncherLabelsForEverySupportedLanguage() {
        assertEquals("Apps", localizeUiText("Aplicaciones", "en-US"))
        assertEquals("App", localizeUiText("Aplicaciones", "it-IT"))
        assertEquals("Applications", localizeUiText("Aplicaciones", "fr-FR"))
        assertEquals("앱", localizeUiText("Aplicaciones", "ko-KR"))
        assertEquals("アプリ", localizeUiText("Aplicaciones", "ja-JP"))
    }

    @Test
    fun translatesDynamicCountsAndRetainsNumbers() {
        assertEquals("3 results", localizeUiText("3 resultados", "en"))
        assertEquals("2 opzioni", localizeUiText("2 opciones", "it"))
        assertEquals("결과 4개", localizeUiText("4 resultados", "ko"))
        assertEquals("2ページを削除しますか？", localizeUiText("¿Borrar página 2?", "ja"))
        assertEquals("This page contains 2 apps and 1 widget. They will be removed with the page.",
            localizeUiText("Esta página contiene 2 aplicación(es) y 1 widget(s). Se quitarán junto con la página.", "en"))
    }

    @Test
    fun leavesAppNamesAndUserTextUntouchedAndSpanishIsFallback() {
        assertEquals("WhatsApp", localizeUiText("WhatsApp", "en"))
        assertEquals("Texto personal", localizeUiText("Texto personal", "fr"))
        assertEquals("Aplicaciones", localizeUiText("Aplicaciones", "es"))
    }
}
