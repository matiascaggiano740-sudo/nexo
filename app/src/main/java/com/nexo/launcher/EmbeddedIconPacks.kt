package com.nexo.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.min

/** Six NEXO-owned styles. These IDs are independent of persisted legacy theme IDs. */
enum class EmbeddedIconStyle(val id: String, val title: String, val thirdPartyPolicy: ThirdPartyIconPolicy) {
    WHITE_FLAT("white_flat", "Pack 1 · Blanco plano", ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK),
    SOFT_SQUIRCLE("soft_squircle", "Pack 2 · Soft Squircle", ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK),
    ENAMEL_BLUE("enamel_blue_embedded", "Pack 3 · Esmalte Azul", ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK),
    DARK_GLASS("dark_glass_embedded", "Pack 4 · Cristal Oscuro", ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK),
    WHITE_GLASS("white_glass_embedded", "Pack 5 · Vidrio Blanco", ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK),
    GEOMETRIC("vector_geometric", "Pack 6 · Vector Geométrico", ThirdPartyIconPolicy.RESTYLED_OWN_ARTWORK),
}

/** Every bundled pack restyles the app's own installed artwork; no generic symbol replaces a brand logo. */
enum class ThirdPartyIconPolicy { RESTYLED_OWN_ARTWORK }

data class EmbeddedIconPack(
    val style: EmbeddedIconStyle,
    val description: String,
    val license: String = "NEXO-owned layout; Google Material Design Icons (round SVG) generic symbols under Apache-2.0",
)

object EmbeddedIconPackCatalog {
    val packs: List<EmbeddedIconPack> = listOf(
        EmbeddedIconPack(EmbeddedIconStyle.WHITE_FLAT, "Silueta blanca del icono original sobre fondo transparente"),
        EmbeddedIconPack(EmbeddedIconStyle.SOFT_SQUIRCLE, "Squircle claro con sombra suave y el icono original a color"),
        EmbeddedIconPack(EmbeddedIconStyle.ENAMEL_BLUE, "Placa azul esmaltada con brillo y silueta blanca del icono"),
        EmbeddedIconPack(EmbeddedIconStyle.DARK_GLASS, "Cristal oscuro con reflejo, borde y silueta blanca del icono"),
        EmbeddedIconPack(EmbeddedIconStyle.WHITE_GLASS, "Vidrio blanco con sombra suave, borde y el icono original a color"),
        EmbeddedIconPack(EmbeddedIconStyle.GEOMETRIC, "Rombo geométrico azul con silueta blanca del icono"),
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

private val MONOCHROME_PACKS = setOf(
    EmbeddedIconStyle.WHITE_FLAT,
    EmbeddedIconStyle.ENAMEL_BLUE,
    EmbeddedIconStyle.DARK_GLASS,
    EmbeddedIconStyle.GEOMETRIC,
)

/**
 * Renders the selected pack for any launcher icon.
 * Mapped system packages use a Material Design Icon; every other package (system or third-party)
 * keeps its own installed artwork, restyled for the pack (white silhouette or color art on the tile).
 */
fun renderEmbeddedPackIcon(
    context: Context,
    original: Drawable,
    style: EmbeddedIconStyle,
    packageName: String,
    appLabel: String,
): ImageBitmap = runCatching {
    val systemSymbol = SystemMaterialSymbolCatalog.drawableFor(packageName)
    if (systemSymbol != null) renderPackTile(context, style, systemSymbol)
    else renderOwnArtwork(context, original, style)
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
    IconTheme.GEOMETRIC -> EmbeddedIconStyle.GEOMETRIC
}

private fun renderOwnArtwork(context: Context, original: Drawable, style: EmbeddedIconStyle): ImageBitmap {
    // Work on our own copy so iconArtworkBitmap never recycles the caller's drawable bitmap.
    val source: Drawable = if (original is BitmapDrawable && original.bitmap != null) {
        BitmapDrawable(context.resources, original.bitmap.copy(Bitmap.Config.ARGB_8888, true))
    } else original
    // Crop transparent padding and remove a flat package tile so the real logo fills the pack box.
    val artwork = iconArtworkBitmap(source, IconTheme.GLASS_WHITE)
    if (style in MONOCHROME_PACKS) {
        val silhouette = monochromeSilhouette(artwork, Color.WHITE)
        if (silhouette != null) {
            val result = compositeOnTile(context, style, silhouette, 0.62f)
            silhouette.recycle()
            artwork.recycle()
            return result
        }
    }
    val box = if (style == EmbeddedIconStyle.WHITE_FLAT) 0.66f else 0.58f
    val result = compositeOnTile(context, style, artwork, box)
    artwork.recycle()
    return result
}

/** Converts the app's own artwork into a single-color silhouette, preserving its alpha shape. */
private fun monochromeSilhouette(source: Bitmap, color: Int): Bitmap? {
    val w = source.width
    val h = source.height
    if (w <= 0 || h <= 0) return null
    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)
    var visible = 0
    var opaque = 0
    for (p in pixels) {
        val a = Color.alpha(p)
        if (a > 20) visible++
        if (a > 200) opaque++
    }
    if (visible < (w * h) * 0.04f) return null
    var border = 0
    var borderOpaque = 0
    fun countBorder(x: Int, y: Int) {
        border++
        if (Color.alpha(pixels[y * w + x]) > 200) borderOpaque++
    }
    for (x in 0 until w) { countBorder(x, 0); countBorder(x, h - 1) }
    for (y in 1 until h - 1) { countBorder(0, y); countBorder(w - 1, y) }
    // A full-bleed photo/gradient tile has no silhouette outline; keep its own color art on the pack tile instead of a solid block.
    if (opaque > visible * 0.82f && borderOpaque > border * 0.5f) return null
    val tinted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
    }
    Canvas(tinted).drawBitmap(source, 0f, 0f, paint)
    return tinted
}

private fun compositeOnTile(context: Context, style: EmbeddedIconStyle, artwork: Bitmap, boxFraction: Float): ImageBitmap {
    val tile = renderPackTile(context, style, symbolId = null).asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, true)
    val size = tile.width.toFloat()
    val box = size * boxFraction
    val scale = min(box / artwork.width, box / artwork.height)
    val drawW = artwork.width * scale
    val drawH = artwork.height * scale
    val left = (size - drawW) / 2f
    val top = (size - drawH) / 2f
    val canvas = Canvas(tile)
    // White flat icons need a soft dark edge to stay legible over light wallpapers.
    if (style == EmbeddedIconStyle.WHITE_FLAT) {
        val shadowTop = top + size * 0.018f
        canvas.drawBitmap(
            artwork, null, RectF(left, shadowTop, left + drawW, shadowTop + drawH),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                colorFilter = PorterDuffColorFilter(0x55000000, PorterDuff.Mode.SRC_IN)
            }
        )
    }
    canvas.drawBitmap(
        artwork, null, RectF(left, top, left + drawW, top + drawH),
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    )
    return tile.asImageBitmap()
}

private fun renderPackTile(
    context: Context,
    style: EmbeddedIconStyle,
    symbolId: Int?,
): ImageBitmap {
    val size = 192
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val white = Color.WHITE
    val navy = Color.rgb(27, 58, 107)
    val blue = Color.rgb(61, 109, 181)
    val bounds = RectF(0f, 0f, size.toFloat(), size.toFloat())
    val radius = 48f
    when (style) {
        EmbeddedIconStyle.WHITE_FLAT -> bitmap.eraseColor(Color.TRANSPARENT)
        EmbeddedIconStyle.SOFT_SQUIRCLE -> {
            val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x245A78AA; setShadowLayer(9f, 0f, 5f, 0x405A78AA) }
            canvas.drawRoundRect(RectF(5f, 6f, 187f, 189f), radius, radius, shadow)
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(12f, 0f, 180f, 192f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFF8FAFC.toInt(), 0xFFEAF0F7.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
            })
            canvas.drawRoundRect(RectF(3f, 3f, 189f, 189f), 46f, 46f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66FFFFFF; this.style = Paint.Style.STROKE; strokeWidth = 2f })
        }
        EmbeddedIconStyle.ENAMEL_BLUE -> {
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(0f, 0f, 0f, size.toFloat(), 0xFF1E4E8C.toInt(), 0xFF2B6CB0.toInt(), android.graphics.Shader.TileMode.CLAMP)
            })
            canvas.drawOval(RectF(28f, 12f, 164f, 58f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF })
        }
        EmbeddedIconStyle.DARK_GLASS -> {
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), intArrayOf(0xE91B202A.toInt(), 0xE6161A22.toInt(), 0xE910141C.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
            })
            canvas.drawRoundRect(RectF(3f, 3f, 189f, 189f), 45f, 45f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF; this.style = Paint.Style.STROKE; strokeWidth = 2f })
            canvas.drawRoundRect(RectF(14f, 12f, 178f, 72f), 30f, 30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.LinearGradient(0f, 12f, 0f, 72f, 0x26FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP) })
        }
        EmbeddedIconStyle.WHITE_GLASS -> {
            canvas.drawRoundRect(RectF(5f, 6f, 187f, 189f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x225A78AA; setShadowLayer(5f, 0f, 3f, 0x335A78AA) })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(8f, 0f, 184f, 192f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFF8FAFC.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
            })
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
    }
    return bitmap.asImageBitmap()
}
