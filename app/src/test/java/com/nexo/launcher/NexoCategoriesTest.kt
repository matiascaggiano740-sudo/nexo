package com.nexo.launcher

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.junit.Assert.assertEquals
import org.junit.Test

class NexoCategoriesTest {
    @Test fun packageClassificationIsOfflineAndStable() {
        val app = AppItem("WhatsApp", "com.whatsapp", Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).asImageBitmap(), Intent(), category = android.content.pm.ApplicationInfo.CATEGORY_UNDEFINED)
        assertEquals("Comunicación", nexoOfflineCategory(app))
        assertEquals("Trabajo", drawerCategoryForApp(app, mapOf(app.pkg to "Redes Sociales"), emptyMap()))
    }
}
