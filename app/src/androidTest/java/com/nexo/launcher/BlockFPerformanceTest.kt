package com.nexo.launcher

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.ViewGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Bloque F: ANR, cajón con muchos iconos, cachés/blur y cambio de pack completo sin mezcla. */
class BlockFPerformanceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun drawerWithManyIconsOpensAndScrollsWithoutBlockingTheMainThread() {
        val icon = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }.asImageBitmap()
        val apps = (0 until 320).map { index ->
            AppItem("Aplicación de prueba $index", "com.nexo.performance.app$index", icon, Intent(Intent.ACTION_MAIN))
        }
        val host = ComposeView(composeRule.activity).apply {
            setContent { MaterialTheme { Drawer(apps, close = {}) } }
        }
        val density = composeRule.activity.resources.displayMetrics.density
        val started = SystemClock.uptimeMillis()
        composeRule.runOnUiThread {
            composeRule.activity.addContentView(
                host,
                ViewGroup.LayoutParams((360 * density).toInt(), (720 * density).toInt())
            )
        }
        composeRule.waitForIdle()
        val composed = SystemClock.uptimeMillis() - started
        composeRule.onNodeWithTag("app-drawer-list").assertExists()
        composeRule.onNodeWithTag("app-drawer-list").performScrollToIndex(70)
        composeRule.waitForIdle()
        val total = SystemClock.uptimeMillis() - started
        assertTrue("El cajón con 320 apps compone en ${composed}ms", composed < 5_000)
        assertTrue("Desplazarse por 320 apps no bloquea el hilo principal (${total}ms)", total < 10_000)
        composeRule.runOnUiThread { (host.parent as? ViewGroup)?.removeView(host) }
        composeRule.waitForIdle()
    }

    @Test
    fun fullPackChangeNeverMixesCachedIcons() {
        val source = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(source).drawCircle(64f, 64f, 34f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 150, 220) })
        val seed = "com.nexo.performance.pack".hashCode().toLong()
        val packs = listOf(IconTheme.GLASS_WHITE, IconTheme.GLASS_DARK, IconTheme.ENAMEL_BLUE, IconTheme.AZUL_MARINO, IconTheme.CREMA_MARINO, IconTheme.GEOMETRIC)
        val signatures = mutableMapOf<String, String>()
        packs.forEach { theme ->
            val first = fallbackThemedIcon(source, theme, seed)?.asAndroidBitmap()
            assertTrue("El pack ${theme.key} renderiza", first != null)
            val second = fallbackThemedIcon(source, theme, seed)?.asAndroidBitmap()
            assertTrue("La caché del pack ${theme.key} es estable", first!!.sameAs(second!!))
            signatures[theme.key] = "${first.width}x${first.height}:${first.getPixel(2, 2)}:${first.getPixel(first.width / 2, first.height / 2)}"
        }
        assertEquals("Cada pack tiene una firma propia, sin mezcla de caché", packs.size, signatures.values.toSet().size)
        clearIconThemeCaches()
        val afterClear = fallbackThemedIcon(source, IconTheme.GLASS_WHITE, seed)?.asAndroidBitmap()
        assertTrue("Tras reconstruir la caché el pack sigue renderizando", afterClear != null)
        assertEquals("La reconstrucción no mezcla packs", signatures[IconTheme.GLASS_WHITE.key], "${afterClear!!.width}x${afterClear.height}:${afterClear.getPixel(2, 2)}:${afterClear.getPixel(afterClear.width / 2, afterClear.height / 2)}")
        source.recycle()
    }

    @Test
    fun deepRepairRunsOffTheMainThreadAndKeepsUiResponsive() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var ticks = 0
        var worstTickMs = 0L
        val started = SystemClock.uptimeMillis()
        val repair = Thread {
            runBlocking { RepairEngine.deepRepair(instrumentation.targetContext) { } }
        }.apply { start() }
        while (repair.isAlive && SystemClock.uptimeMillis() - started < 20_000) {
            val tickStart = SystemClock.uptimeMillis()
            instrumentation.runOnMainSync { ticks++ }
            worstTickMs = maxOf(worstTickMs, SystemClock.uptimeMillis() - tickStart)
            Thread.sleep(10)
        }
        repair.join(5_000)
        val elapsed = SystemClock.uptimeMillis() - started
        assertTrue("La revisión profunda termina en ${elapsed}ms", elapsed < 20_000)
        assertTrue("El hilo principal respondió ${ticks} veces durante la revisión", ticks >= 1)
        assertTrue("El hilo principal nunca quedó bloqueado más de ${worstTickMs}ms", worstTickMs < 1_000)
    }
}
