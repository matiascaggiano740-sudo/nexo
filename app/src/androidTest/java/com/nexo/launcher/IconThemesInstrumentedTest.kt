package com.nexo.launcher

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IconThemesInstrumentedTest {
    @Test fun glassPacksGenerateStyledFallbacksForUnmappedApps() {
        val original = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        assertNull(fallbackThemedIcon(original, IconTheme.ORIGINAL))
        assertNotNull(fallbackThemedIcon(original, IconTheme.GLASS_WHITE))
        assertNotNull(fallbackThemedIcon(original, IconTheme.GLASS_DARK))
    }

}
