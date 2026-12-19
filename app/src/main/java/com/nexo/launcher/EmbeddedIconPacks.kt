package com.nexo.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.drawable.toBitmap

/** Six NEXO-owned styles. These IDs are independent of persisted legacy theme IDs. */
enum class EmbeddedIconStyle(val id: String, val title: String, val thirdPartyPolicy: ThirdPartyIconPolicy) {
    WHITE_FLAT("white_flat", "Pack 1 · Blanco plano", ThirdPartyIconPolicy.MONOGRAM),
    SOFT_SQUIRCLE("soft_squircle", "Pack 2 · Soft Squircle", ThirdPartyIconPolicy.ORIGINAL_UNCHANGED),
    ENAMEL_BLUE("enamel_blue_embedded", "Pack 3 · Esmalte Azul", ThirdPartyIconPolicy.MONOGRAM),
    DARK_GLASS("dark_glass_embedded", "Pack 4 · Cristal Oscuro", ThirdPartyIconPolicy.MONOGRAM),
    WHITE_GLASS("white_glass_embedded", "Pack 5 · Vidrio Blanco", ThirdPartyIconPolicy.ORIGINAL_UNCHANGED),
    GEOMETRIC("vector_geometric", "Pack 6 · Vector Geométrico", ThirdPartyIconPolicy.MONOGRAM),
}

enum class ThirdPartyIconPolicy { MONOGRAM, ORIGINAL_UNCHANGED }

data class EmbeddedIconPack(
    val style: EmbeddedIconStyle,
    val description: String,
    val license: String = "NEXO-owned layout; Google Material Design Icons (round SVG) generic symbols under Apache-2.0",
)

object EmbeddedIconPackCatalog {
    val packs: List<EmbeddedIconPack> = listOf(
        EmbeddedIconPack(EmbeddedIconStyle.WHITE_FLAT, "Glifo blanco sobre fondo transparente"),
        EmbeddedIconPack(EmbeddedIconStyle.SOFT_SQUIRCLE, "Contenedor claro; arte original sin modificar"),
        EmbeddedIconPack(EmbeddedIconStyle.ENAMEL_BLUE, "Símbolo blanco sobre gradiente azul"),
        EmbeddedIconPack(EmbeddedIconStyle.DARK_GLASS, "Símbolo genérico o inicial; nunca recolorea logos"),
        EmbeddedIconPack(EmbeddedIconStyle.WHITE_GLASS, "Contenedor blanco; arte original sin modificar"),
        EmbeddedIconPack(EmbeddedIconStyle.GEOMETRIC, "Azules y blanco, sin contenedor ni sombra"),
    )

    fun byStyle(style: EmbeddedIconStyle): EmbeddedIconPack? = packs.firstOrNull { it.style == style }
    fun find(id: String?): EmbeddedIconPack? = packs.firstOrNull { it.style.id == id }
}

/** Only generic platform symbols are mapped. No third-party app/trademark is included. */
object SystemMaterialSymbolCatalog {
    private val packageToSymbol = mapOf(
        "com.android.settings" to R.drawable.nexo_ms_settings,
        "com.android.dialer" to R.drawable.nexo_ms_phone,
        "com.android.phone" to R.drawable.nexo_ms_phone,
        "com.android.camera2" to R.drawable.nexo_ms_camera,
        "com.android.calendar" to R.drawable.nexo_ms_calendar,
        "com.android.contacts" to R.drawable.nexo_ms_contacts,
        "com.android.documentsui" to R.drawable.nexo_ms_folder,
        "com.android.email" to R.drawable.nexo_ms_mail,
        "com.android.calculator2" to R.drawable.nexo_ms_apps,
    )

    fun drawableFor(packageName: String): Int? = packageToSymbol[packageName]
    fun mappedPackages(): Set<String> = packageToSymbol.keys
}

internal fun needsOriginalIconFallback(systemSymbolId: Int?, isSystemApplication: Boolean): Boolean =
    systemSymbolId == null && isSystemApplication

/**
 * Uses Material Symbols for known generic system apps and neutral initials for third parties in
 * monochrome styles. In the two color-preserving styles, third-party icons are kept unchanged
 * unless a documented, brand-specific permission is added. Rendering failure also falls back.
 */
fun renderEmbeddedPackIcon(
    context: Context,
    original: Drawable,
    style: EmbeddedIconStyle,
    packageName: String,
    appLabel: String,
): ImageBitmap = runCatching {
    val pack = EmbeddedIconPackCatalog.byStyle(style) ?: error("Unknown embedded pack")
    val systemSymbol = SystemMaterialSymbolCatalog.drawableFor(packageName)
    val applicationInfo = runCatching {
        context.packageManager.getApplicationInfo(packageName, 0)
    }.getOrNull()
    val isSystemApplication = applicationInfo?.let {
        it.flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or
            android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    } == true
    if (needsOriginalIconFallback(systemSymbol, isSystemApplication)) {
        return@runCatching original.toBitmap(192, 192, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    if (systemSymbol == null && pack.style.thirdPartyPolicy == ThirdPartyIconPolicy.ORIGINAL_UNCHANGED) {
        return@runCatching renderOriginalOnPackTile(context, original, style)
    }
    renderPackTile(context, style, systemSymbol, appLabel)
}.getOrElse {
    original.toBitmap(192, 192, Bitmap.Config.ARGB_8888).asImageBitmap()
}

/** Legacy six-pack setting mapping; ORIGINAL remains the system icon and is intentionally not transformed. */
fun embeddedStyleForLegacyPack(theme: IconTheme): EmbeddedIconStyle? = when (theme) {
    IconTheme.ORIGINAL -> null
    IconTheme.GLASS_WHITE -> EmbeddedIconStyle.SOFT_SQUIRCLE
    IconTheme.GLASS_DARK -> EmbeddedIconStyle.DARK_GLASS
    IconTheme.ENAMEL_BLUE -> EmbeddedIconStyle.ENAMEL_BLUE
    IconTheme.AZUL_MARINO -> EmbeddedIconStyle.WHITE_FLAT
    IconTheme.CREMA_MARINO -> EmbeddedIconStyle.WHITE_GLASS
}

/** Preserve the complete original third-party artwork and color while applying the selected NEXO tile beneath it. */
private fun renderOriginalOnPackTile(context: Context, original: Drawable, style: EmbeddedIconStyle): ImageBitmap {
    val size = 192
    val tile = renderPackTile(context, style, symbolId = null, appLabel = "", drawMonogram = false)
        .asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(tile)
    val artwork = original.constantState?.newDrawable()?.mutate() ?: original
    val inset = 24
    artwork.setBounds(inset, inset, size - inset, size - inset)
    artwork.draw(canvas)
    return tile.asImageBitmap()
}

private fun renderPackTile(
    context: Context,
    style: EmbeddedIconStyle,
    symbolId: Int?,
    appLabel: String,
    drawMonogram: Boolean = true,
): ImageBitmap {
    val size = 192
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val white = Color.WHITE
    val navy = Color.rgb(27, 58, 107)
    val blue = Color.rgb(61, 109, 181)
    val light = Color.rgb(248, 250, 252)
    val bounds = RectF(0f, 0f, size.toFloat(), size.toFloat())
    val radius = 48f
    when (style) {
        EmbeddedIconStyle.WHITE_FLAT -> bitmap.eraseColor(Color.TRANSPARENT)
        EmbeddedIconStyle.SOFT_SQUIRCLE -> {
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF8FAFC.toInt() })
            canvas.drawRoundRect(RectF(8f, 8f, 184f, 184f), 40f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x12000000; this.style = Paint.Style.STROKE; strokeWidth = 3f })
        }
        EmbeddedIconStyle.ENAMEL_BLUE -> {
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(0f, 0f, 0f, size.toFloat(), 0xFF1E4E8C.toInt(), 0xFF2B6CB0.toInt(), android.graphics.Shader.TileMode.CLAMP)
            })
            canvas.drawOval(RectF(28f, 12f, 164f, 58f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF })
        }
        EmbeddedIconStyle.DARK_GLASS -> {
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6161A22.toInt() })
            canvas.drawRoundRect(RectF(2f, 2f, 190f, 190f), 46f, 46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1FFFFFFF; this.style = Paint.Style.STROKE; strokeWidth = 2f })
        }
        EmbeddedIconStyle.WHITE_GLASS -> {
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            canvas.drawRoundRect(RectF(2f, 2f, 190f, 190f), 46f, 46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD0D7E2.toInt(); this.style = Paint.Style.STROKE; strokeWidth = 2f })
        }
        EmbeddedIconStyle.GEOMETRIC -> {
            bitmap.eraseColor(Color.TRANSPARENT)
            val diamond = Path().apply { moveTo(96f, 12f); lineTo(180f, 96f); lineTo(96f, 180f); lineTo(12f, 96f); close() }
            canvas.drawPath(diamond, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.LinearGradient(12f, 12f, 180f, 180f, navy, blue, android.graphics.Shader.TileMode.CLAMP) })
        }
    }
    val glyphColor = when (style) {
        EmbeddedIconStyle.WHITE_FLAT, EmbeddedIconStyle.ENAMEL_BLUE, EmbeddedIconStyle.DARK_GLASS -> white
        EmbeddedIconStyle.SOFT_SQUIRCLE, EmbeddedIconStyle.WHITE_GLASS -> Color.BLACK
        EmbeddedIconStyle.GEOMETRIC -> white
    }
    if (symbolId != null) {
        val drawable = context.getDrawable(symbolId) ?: error("Material system symbol missing")
        drawable.setTint(glyphColor)
        val inset = if (style == EmbeddedIconStyle.WHITE_FLAT) 34 else 48
        drawable.setBounds(inset, inset, size - inset, size - inset)
        drawable.draw(canvas)
    } else if (drawMonogram) {
        val initial = appLabel.trim().firstOrNull()?.uppercaseChar()?.toString().orEmpty()
        if (initial.isEmpty()) error("Missing app name for monogram")
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = glyphColor
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
            textSize = if (style == EmbeddedIconStyle.WHITE_FLAT || style == EmbeddedIconStyle.ENAMEL_BLUE) 96f else 82f
        }
        canvas.drawText(initial, size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2f, paint)
    }
    return bitmap.asImageBitmap()
}
