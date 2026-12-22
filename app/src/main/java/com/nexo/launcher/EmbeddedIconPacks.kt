package com.nexo.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONObject
import kotlin.math.min

/** Bundled icon collections with open licenses. */
enum class IconPackSource(val collection: String, val license: String) {
    ARCTICONS("arc", "Arcticons · CC BY-SA 4.0"),
    SIMPLE_ICONS("si", "Simple Icons · CC0 1.0"),
    SVG_LOGOS("logo", "SVG Logos (Gil Barba) · CC0 1.0"),
}

enum class ThirdPartyIconPolicy { ARCTICONS_LINE, SIMPLE_ICONS_COLOR, SVG_LOGOS_FULL_COLOR }

/** Six selectable NEXO styles plus legacy IDs kept for saved preference migration. */
enum class EmbeddedIconStyle(
    val id: String,
    val title: String,
    val source: IconPackSource,
    val thirdPartyPolicy: ThirdPartyIconPolicy,
) {
    WHITE_FLAT("white_flat", "Pack 1 · Blanco plano", IconPackSource.ARCTICONS, ThirdPartyIconPolicy.ARCTICONS_LINE),
    SOFT_SQUIRCLE("soft_squircle", "Pack 2 · Soft Squircle", IconPackSource.SIMPLE_ICONS, ThirdPartyIconPolicy.SIMPLE_ICONS_COLOR),
    ENAMEL_BLUE("enamel_blue_embedded", "Pack 3 · Esmalte Azul", IconPackSource.ARCTICONS, ThirdPartyIconPolicy.ARCTICONS_LINE),
    DARK_GLASS("dark_glass_embedded", "Pack 4 · Negro NEXO", IconPackSource.SVG_LOGOS, ThirdPartyIconPolicy.SVG_LOGOS_FULL_COLOR),
    WHITE_GLASS("white_glass", "Pack 5 · Vidrio Blanco", IconPackSource.SIMPLE_ICONS, ThirdPartyIconPolicy.SIMPLE_ICONS_COLOR),
    GEOMETRIC("vector_geometric", "Pack 6 · Vector Geométrico", IconPackSource.ARCTICONS, ThirdPartyIconPolicy.ARCTICONS_LINE),
    COLOR_ORIGINAL("color_original", "Pack 7 · Color Original", IconPackSource.SVG_LOGOS, ThirdPartyIconPolicy.SVG_LOGOS_FULL_COLOR),
    COLOR_PORCELANA("color_porcelana", "Pack 8 · Color Porcelana", IconPackSource.SVG_LOGOS, ThirdPartyIconPolicy.SVG_LOGOS_FULL_COLOR),
    COLOR_CREMA("color_crema", "Pack 9 · Color Crema", IconPackSource.SVG_LOGOS, ThirdPartyIconPolicy.SVG_LOGOS_FULL_COLOR),
    COLOR_HIELO("color_hielo", "Pack 10 · Color Hielo", IconPackSource.SVG_LOGOS, ThirdPartyIconPolicy.SVG_LOGOS_FULL_COLOR),
    COLOR_VIDRIO("color_vidrio", "Pack 11 · Color Vidrio", IconPackSource.SVG_LOGOS, ThirdPartyIconPolicy.SVG_LOGOS_FULL_COLOR),
    COLOR_FONDO("color_fondo", "Pack 12 · Color sin Placa", IconPackSource.SVG_LOGOS, ThirdPartyIconPolicy.SVG_LOGOS_FULL_COLOR),
}

data class EmbeddedIconPack(
    val style: EmbeddedIconStyle,
    val description: String,
    val license: String = "${style.source.license} · arte recoloreado y montado sobre placas NEXO",
)

object EmbeddedIconPackCatalog {
    // Seis estilos NEXO; el Original del teléfono se lista aparte y no se transforma.
    // Los IDs antiguos se conservan en el enum para leer preferencias ya guardadas.
    val packs: List<EmbeddedIconPack> = listOf(
        EmbeddedIconPack(EmbeddedIconStyle.WHITE_FLAT, "Logo propio en blanco sobre base NEXO oscura"),
        EmbeddedIconPack(EmbeddedIconStyle.SOFT_SQUIRCLE, "Logos originales a color sobre placa clara suave"),
        EmbeddedIconPack(EmbeddedIconStyle.ENAMEL_BLUE, "Logo blanco sobre esmalte azul profundo"),
        EmbeddedIconPack(EmbeddedIconStyle.DARK_GLASS, "Logo propio blanco sobre vidrio negro NEXO"),
        EmbeddedIconPack(EmbeddedIconStyle.WHITE_GLASS, "Logo original a color sobre vidrio blanco"),
        EmbeddedIconPack(EmbeddedIconStyle.GEOMETRIC, "Logo blanco sobre forma geométrica azul"),
    )

    fun byStyle(style: EmbeddedIconStyle): EmbeddedIconPack? = packs.firstOrNull { it.style == style }
    fun find(id: String?): EmbeddedIconPack? = packs.firstOrNull { it.style.id == id }
}

/** Conserva selecciones antiguas al plegar las variantes retiradas dentro de los seis packs vigentes. */
internal fun canonicalNexoPackStyle(id: String?): EmbeddedIconStyle? = when (id) {
    EmbeddedIconStyle.WHITE_FLAT.id -> EmbeddedIconStyle.WHITE_FLAT
    EmbeddedIconStyle.SOFT_SQUIRCLE.id, EmbeddedIconStyle.COLOR_ORIGINAL.id,
    EmbeddedIconStyle.COLOR_PORCELANA.id, EmbeddedIconStyle.COLOR_HIELO.id, EmbeddedIconStyle.COLOR_FONDO.id -> EmbeddedIconStyle.SOFT_SQUIRCLE
    EmbeddedIconStyle.ENAMEL_BLUE.id -> EmbeddedIconStyle.ENAMEL_BLUE
    EmbeddedIconStyle.DARK_GLASS.id -> EmbeddedIconStyle.DARK_GLASS
    EmbeddedIconStyle.WHITE_GLASS.id, "white_glass_embedded", EmbeddedIconStyle.COLOR_CREMA.id, EmbeddedIconStyle.COLOR_VIDRIO.id -> EmbeddedIconStyle.WHITE_GLASS
    EmbeddedIconStyle.GEOMETRIC.id -> EmbeddedIconStyle.GEOMETRIC
    else -> null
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
    IconTheme.COLOR_ORIGINAL, IconTheme.COLOR_PORCELANA, IconTheme.COLOR_HIELO, IconTheme.COLOR_FONDO -> EmbeddedIconStyle.SOFT_SQUIRCLE
    IconTheme.COLOR_CREMA, IconTheme.COLOR_VIDRIO -> EmbeddedIconStyle.WHITE_GLASS
}

internal data class PackMapping(val arc: String?, val simple: String?, val logo: String?, val color: Int?)

/** Selects the real glyph from the collection declared by this pack, never a different set's tile/logo artwork. */
internal fun mappedIconAsset(style: EmbeddedIconStyle, mapping: PackMapping): String? = when (style.source) {
    IconPackSource.ARCTICONS -> mapping.arc?.let { "arc/$it" }
    IconPackSource.SIMPLE_ICONS -> mapping.simple?.let { "si/$it" }
    IconPackSource.SVG_LOGOS -> mapping.logo?.let { "logo/$it" }
}

/** Reads the bundled package to icon mapping and decodes the mapped WebP artworks on demand. */
internal object IconPackAssets {
    private val mappingCache = LruCache<String, PackMapping>(2048)
    private val glyphCache = LruCache<String, Bitmap>(6 * 1024)
    private val renderedCache = LruCache<String, ImageBitmap>(10 * 1024)
    @Volatile private var mapLoaded = false
    private val mapping = HashMap<String, PackMapping>(38000)

    @Synchronized
    private fun ensureMap(context: Context) {
        if (mapLoaded) return
        runCatching {
            val json = context.assets.open("iconpacks/map.json").bufferedReader().use { it.readText() }
            val root = JSONObject(json)
            val keys = root.keys()
            while (keys.hasNext()) {
                val pkg = keys.next()
                val o = root.optJSONObject(pkg) ?: continue
                val hex = o.optString("c", "").trim().removePrefix("#")
                val color = runCatching { Color.parseColor("#$hex") }.getOrNull()?.takeIf { hex.length == 6 }
                mapping[pkg] = PackMapping(
                    arc = o.optString("a", "").takeIf { it.isNotBlank() },
                    simple = o.optString("s", "").takeIf { it.isNotBlank() },
                    logo = o.optString("l", "").takeIf { it.isNotBlank() },
                    color = color,
                )
            }
        }
        mapLoaded = true
    }

    fun mappingFor(context: Context, packageName: String): PackMapping? {
        mappingCache.get(packageName)?.let { return it }
        ensureMap(context)
        val found = mapping[packageName] ?: return null
        mappingCache.put(packageName, found)
        return found
    }

    fun mappedName(context: Context, style: EmbeddedIconStyle, packageName: String): String? {
        val m = mappingFor(context, packageName) ?: return null
        return when (style.source) {
            IconPackSource.ARCTICONS -> m.arc
            IconPackSource.SIMPLE_ICONS -> m.simple
            IconPackSource.SVG_LOGOS -> m.logo
        }
    }

    fun bundledIconName(context: Context, style: EmbeddedIconStyle, packageName: String): String? = mappedName(context, style, packageName)

    fun glyph(context: Context, collection: String, name: String): Bitmap? {
        val key = "$collection/$name"
        glyphCache.get(key)?.takeUnless { it.isRecycled }?.let { return it }
        val bitmap = runCatching {
            context.assets.open("iconpacks/$collection/$name.webp").use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return null
        glyphCache.put(key, bitmap)
        return bitmap
    }

    fun rendered(context: Context, key: String): ImageBitmap? = renderedCache.get(key)?.takeUnless { it.asAndroidBitmap().isRecycled }

    fun putRendered(key: String, bitmap: ImageBitmap) { renderedCache.put(key, bitmap) }

    fun clear() {
        renderedCache.evictAll()
        glyphCache.evictAll()
        mappingCache.evictAll()
    }
}

private val MONOCHROME_PACKS = setOf(
    EmbeddedIconStyle.WHITE_FLAT,
    EmbeddedIconStyle.ENAMEL_BLUE,
    EmbeddedIconStyle.DARK_GLASS,
    EmbeddedIconStyle.GEOMETRIC,
)

private val SIMPLE_COLOR_PACKS = setOf(
    EmbeddedIconStyle.SOFT_SQUIRCLE,
    EmbeddedIconStyle.WHITE_GLASS,
)

private val FULL_COLOR_PACKS = setOf(
    EmbeddedIconStyle.COLOR_ORIGINAL,
    EmbeddedIconStyle.COLOR_PORCELANA,
    EmbeddedIconStyle.COLOR_CREMA,
    EmbeddedIconStyle.COLOR_HIELO,
    EmbeddedIconStyle.COLOR_VIDRIO,
    EmbeddedIconStyle.COLOR_FONDO,
)

private const val TILE_SIZE = 192

/**
 * Renders the selected pack for any launcher icon.
 * Uses the bundled real icon mapped for the package (Arcticons, Simple Icons or SVG Logos).
 * Apps without a bundled icon keep their own installed artwork restyled for the pack; no generic symbol is used.
 */
fun renderEmbeddedPackIcon(
    context: Context,
    original: Drawable,
    style: EmbeddedIconStyle,
    packageName: String,
    appLabel: String,
): ImageBitmap {
    // Chrome's four-color mark is an intentional exception in the Esmalte Azul reference.
    if (style == EmbeddedIconStyle.ENAMEL_BLUE && packageName in setOf("com.android.chrome", "com.google.android.chrome")) {
        return original.toBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    val mapping = runCatching { IconPackAssets.mappingFor(context, packageName) }.getOrNull()
    // Keep the app's own brand mark while changing only its treatment. Each pack must use
    // the collection selected in its specification (e.g. Arcticons for monochrome packs);
    // a full-color SVG logo may include an opaque app tile that becomes a generic white blob.
    val chosenKey: String? = mapping?.let { mappedIconAsset(style, it) }
    val cacheKey = if (chosenKey != null) "${style.id}:$chosenKey" else null
    cacheKey?.let { key -> IconPackAssets.rendered(context, key)?.let { return it } }
    val mappedBitmap = if (chosenKey != null) {
        val slash = chosenKey.indexOf('/')
        runCatching { IconPackAssets.glyph(context, chosenKey.substring(0, slash), chosenKey.substring(slash + 1)) }.getOrNull()
    } else null
    val result = if (mappedBitmap != null) {
        renderMappedBitmap(style, mappedBitmap, tintWhite = style in MONOCHROME_PACKS)
    } else {
        runCatching { renderFallbackOwnArtwork(context, original, style) }.getOrNull()
            ?: original.toBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    if (cacheKey != null) IconPackAssets.putRendered(cacheKey, result)
    return result
}

/** Draws the pack tile and the mapped glyph (192x192 ARGB bitmap). */
internal fun renderMappedBitmap(style: EmbeddedIconStyle, glyph: Bitmap, tintWhite: Boolean): ImageBitmap {
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawTile(canvas, style)
    val boxFraction = when (style) {
        EmbeddedIconStyle.WHITE_FLAT -> 0.70f
        EmbeddedIconStyle.GEOMETRIC -> 0.60f
        EmbeddedIconStyle.DARK_GLASS -> 0.70f
        EmbeddedIconStyle.COLOR_FONDO -> 0.78f
        EmbeddedIconStyle.SOFT_SQUIRCLE, EmbeddedIconStyle.WHITE_GLASS -> 0.66f
        EmbeddedIconStyle.ENAMEL_BLUE -> 0.68f
        else -> 0.66f
    }
    drawGlyph(canvas, style, glyph, boxFraction, tintWhite)
    return out.asImageBitmap()
}

/** Tile backgrounds matching the approved previews. */
private fun drawTile(canvas: Canvas, style: EmbeddedIconStyle) {
    val size = TILE_SIZE.toFloat()
    val bounds = RectF(0f, 0f, size, size)
    val radius = size * 0.25f
    val stroke2 = 2.4f
    when (style) {
        EmbeddedIconStyle.WHITE_FLAT -> {
            // Soft dark backing keeps the unchanged white glyph readable on light wallpaper areas.
            val inset = size * 0.075f
            canvas.drawRoundRect(RectF(inset, inset, size - inset, size - inset), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x990C1424.toInt()
            })
        }
        EmbeddedIconStyle.COLOR_FONDO -> Unit
        EmbeddedIconStyle.SOFT_SQUIRCLE, EmbeddedIconStyle.COLOR_ORIGINAL -> {
            canvas.drawRoundRect(RectF(5f, 8f, 187f, 190f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x385A78AA })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size, intArrayOf(0xFFFFFFFF.toInt(), 0xFFF8FAFC.toInt(), 0xFFE8EFF7.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            })
            canvas.drawRoundRect(RectF(2.2f, 2.2f, 189.8f, 189.8f), radius * 0.95f, radius * 0.95f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xA6FFFFFF.toInt(); this.style = Paint.Style.STROKE; strokeWidth = stroke2
            })
        }
        EmbeddedIconStyle.DARK_GLASS -> {
            canvas.drawRoundRect(RectF(5f, 8f, 187f, 190f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x70000000 })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size, intArrayOf(0xFF252B35.toInt(), 0xFF171B22.toInt(), 0xFF0D1015.toInt()), floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP)
            })
            val clip = Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) }
            val save = canvas.save(); canvas.clipPath(clip)
            canvas.drawRect(RectF(0f, 0f, size, size * 0.42f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, size * 0.42f, 0x24FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
            })
            canvas.restoreToCount(save)
            canvas.drawRoundRect(RectF(1.6f, 1.6f, 190.4f, 190.4f), radius * 0.97f, radius * 0.97f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x553C4A5D; this.style = Paint.Style.STROKE; strokeWidth = stroke2
            })
        }
        EmbeddedIconStyle.ENAMEL_BLUE -> {
            // Deep, dimensional enamel: a rich blue base, a soft crown of light, and a restrained polished rim.
            canvas.drawRoundRect(RectF(5f, 8f, 187f, 190f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x590A1B35 })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, size * 0.18f, size,
                    intArrayOf(0xFF3D78C2.toInt(), 0xFF2C61A8.toInt(), 0xFF193E78.toInt()),
                    floatArrayOf(0f, 0.44f, 1f), Shader.TileMode.CLAMP,
                )
            })
            val enamelClip = Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) }
            val save = canvas.save()
            canvas.clipPath(enamelClip)
            canvas.drawRect(RectF(0f, 0f, size, size * 0.68f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, size * 0.68f,
                    intArrayOf(0x2EFFFFFF, 0x12FFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
                )
            })
            // A compact reflected highlight reads as polished enamel without the oversized flat oval.
            canvas.drawOval(RectF(42f, 18f, 151f, 43f), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x14FFFFFF })
            canvas.restoreToCount(save)
            canvas.drawRoundRect(RectF(2.2f, 2.2f, 189.8f, 189.8f), radius * 0.96f, radius * 0.96f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x52C9E1FF; this.style = Paint.Style.STROKE; strokeWidth = 1.8f
            })
        }
        EmbeddedIconStyle.WHITE_GLASS, EmbeddedIconStyle.COLOR_VIDRIO -> {
            canvas.drawRoundRect(RectF(5f, 8f, 187f, 190f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x405A78AA })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size, 0xFFFFFFFF.toInt(), 0xFFF4F7FB.toInt(), Shader.TileMode.CLAMP)
            })
            canvas.drawRoundRect(RectF(1.2f, 1.2f, 190.8f, 190.8f), radius * 0.98f, radius * 0.98f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFC7D2E0.toInt(); this.style = Paint.Style.STROKE; strokeWidth = stroke2 + 0.3f
            })
        }
        EmbeddedIconStyle.GEOMETRIC -> {
            val c = size / 2f
            val d = size * 0.47f
            canvas.drawPath(diamondPath(c, c + 3f, d), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40000000 })
            canvas.drawPath(diamondPath(c, c, d), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size, 0xFF1B3A6B.toInt(), 0xFF3D6DB5.toInt(), Shader.TileMode.CLAMP)
            })
        }
        EmbeddedIconStyle.COLOR_PORCELANA -> {
            canvas.drawRoundRect(RectF(5f, 7f, 187f, 189f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x225A78AA })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            canvas.drawRoundRect(RectF(1.4f, 1.4f, 190.6f, 190.6f), radius * 0.97f, radius * 0.97f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE3EAF3.toInt(); this.style = Paint.Style.STROKE; strokeWidth = stroke2
            })
        }
        EmbeddedIconStyle.COLOR_CREMA -> {
            canvas.drawRoundRect(RectF(5f, 8f, 187f, 190f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x407A5C2E })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size, 0xFFFBF6EC.toInt(), 0xFFEFE4CF.toInt(), Shader.TileMode.CLAMP)
            })
            canvas.drawRoundRect(RectF(1.8f, 1.8f, 190.2f, 190.2f), radius * 0.96f, radius * 0.96f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xB3FFFFFF.toInt(); this.style = Paint.Style.STROKE; strokeWidth = stroke2 + 0.4f
            })
        }
        EmbeddedIconStyle.COLOR_HIELO -> {
            canvas.drawRoundRect(RectF(5f, 8f, 187f, 190f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x305A78AA })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size, 0xFFF3F8FF.toInt(), 0xFFDDEBFF.toInt(), Shader.TileMode.CLAMP)
            })
            canvas.drawRoundRect(RectF(1.6f, 1.6f, 190.4f, 190.4f), radius * 0.97f, radius * 0.97f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFC7D8F2.toInt(); this.style = Paint.Style.STROKE; strokeWidth = stroke2
            })
        }
    }
}

private fun diamondPath(cx: Float, cy: Float, d: Float): Path = Path().apply {
    moveTo(cx, cy - d); lineTo(cx + d, cy); lineTo(cx, cy + d); lineTo(cx - d, cy); close()
}

private fun drawGlyph(canvas: Canvas, style: EmbeddedIconStyle, glyph: Bitmap, boxFraction: Float, tintWhite: Boolean) {
    val size = TILE_SIZE.toFloat()
    val box = size * boxFraction
    val source = when (style) {
        // Preserve authored geometry and pixel contract for Esmalte Azul.
        EmbeddedIconStyle.ENAMEL_BLUE -> android.graphics.Rect(0, 0, glyph.width, glyph.height)
        else -> {
            val pixels = IntArray(glyph.width * glyph.height)
            glyph.getPixels(pixels, 0, glyph.width, 0, 0, glyph.width, glyph.height)
            var left = glyph.width; var top = glyph.height; var right = -1; var bottom = -1
            for (index in pixels.indices) if (Color.alpha(pixels[index]) > 8) {
                val x = index % glyph.width; val y = index / glyph.width
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
            if (right < left || bottom < top) return
            android.graphics.Rect(left, top, right + 1, bottom + 1)
        }
    }
    val sourceWidth = source.width().toFloat(); val sourceHeight = source.height().toFloat()
    val scale = minOf(box / sourceWidth, box / sourceHeight)
    val fittedWidth = sourceWidth * scale; val fittedHeight = sourceHeight * scale
    val dx = (size - fittedWidth) / 2f; val dy = (size - fittedHeight) / 2f
    val dst = RectF(dx, dy, dx + fittedWidth, dy + fittedHeight)
    val shadow = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (tintWhite) shadow.colorFilter = PorterDuffColorFilter(0x70000000, PorterDuff.Mode.SRC_IN)
    if (style == EmbeddedIconStyle.WHITE_FLAT) canvas.drawBitmap(glyph, source, RectF(dst.left, dst.top + size * 0.018f, dst.right, dst.bottom + size * 0.018f), shadow)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (tintWhite) paint.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(glyph, source, dst, paint)
}

/** Fallback for packages without a bundled icon: keep the app's own installed artwork restyled, never a generic glyph. */
private fun renderFallbackOwnArtwork(context: Context, original: Drawable, style: EmbeddedIconStyle): ImageBitmap {
    val source: Drawable = if (original is BitmapDrawable && original.bitmap != null) {
        BitmapDrawable(context.resources, original.bitmap.copy(Bitmap.Config.ARGB_8888, true))
    } else original
    val artwork = iconArtworkBitmap(source, IconTheme.GLASS_WHITE)
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawTile(canvas, style)
    if (style in MONOCHROME_PACKS) {
        val silhouette = monochromeSilhouette(artwork, Color.WHITE)
        if (silhouette != null) {
            drawGlyph(canvas, style, silhouette, if (style == EmbeddedIconStyle.WHITE_FLAT) 0.62f else if (style == EmbeddedIconStyle.GEOMETRIC) 0.5f else 0.62f, tintWhite = false)
            silhouette.recycle(); artwork.recycle()
            return out.asImageBitmap()
        }
    }
    drawGlyph(canvas, style, artwork, if (style == EmbeddedIconStyle.COLOR_FONDO) 0.78f else if (style == EmbeddedIconStyle.WHITE_FLAT) 0.62f else 0.58f, tintWhite = false)
    artwork.recycle()
    return out.asImageBitmap()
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
    if (opaque > visible * 0.82f && borderOpaque > border * 0.5f) return null
    val tinted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
    }
    Canvas(tinted).drawBitmap(source, 0f, 0f, paint)
    return tinted
}
