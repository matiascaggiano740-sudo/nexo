package com.nexo.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.AdaptiveIconDrawable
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

/** Three visible reference treatments; historic IDs remain to migrate saved preferences. */
enum class EmbeddedIconStyle(
    val id: String,
    val title: String,
    val source: IconPackSource,
    val thirdPartyPolicy: ThirdPartyIconPolicy,
) {
    WHITE_FLAT("white_flat", "Blanco plano · legado", IconPackSource.ARCTICONS, ThirdPartyIconPolicy.ARCTICONS_LINE),
    SOFT_SQUIRCLE("soft_squircle", "Soft Squircle · legado", IconPackSource.SIMPLE_ICONS, ThirdPartyIconPolicy.SIMPLE_ICONS_COLOR),
    ENAMEL_BLUE("enamel_blue_embedded", "Tintado", IconPackSource.ARCTICONS, ThirdPartyIconPolicy.ARCTICONS_LINE),
    LIQUID_GLASS("liquid_glass_icons", "Liquid Glass", IconPackSource.SIMPLE_ICONS, ThirdPartyIconPolicy.SIMPLE_ICONS_COLOR),
    DARK_GLASS("dark_glass_embedded", "Oscuro", IconPackSource.SIMPLE_ICONS, ThirdPartyIconPolicy.SIMPLE_ICONS_COLOR),
    WHITE_GLASS("white_glass", "Blanco", IconPackSource.SIMPLE_ICONS, ThirdPartyIconPolicy.SIMPLE_ICONS_COLOR),
    GEOMETRIC("vector_geometric", "Vector Geométrico · legado", IconPackSource.ARCTICONS, ThirdPartyIconPolicy.ARCTICONS_LINE),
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
    // Selector: Original del teléfono + Oscuro, Blanco, Tintado y Liquid Glass.
    // Los estilos/IDs previos siguen en el enum solo para migrar preferencias guardadas.
    val packs: List<EmbeddedIconPack> = listOf(
        // Put Liquid Glass first so it is visible immediately below Original in the selector.
        EmbeddedIconPack(EmbeddedIconStyle.LIQUID_GLASS, "Liquid Glass · placa translúcida, brillo y logo a color; se elige aparte del tema"),
        EmbeddedIconPack(EmbeddedIconStyle.DARK_GLASS, "Tratamiento oscuro con el arte del pack"),
        EmbeddedIconPack(EmbeddedIconStyle.WHITE_GLASS, "Tratamiento blanco con el arte del pack"),
        EmbeddedIconPack(EmbeddedIconStyle.ENAMEL_BLUE, "Tratamiento tintado azul con glifo claro"),
    )

    fun byStyle(style: EmbeddedIconStyle): EmbeddedIconPack? = packs.firstOrNull { it.style == style }
    fun find(id: String?): EmbeddedIconPack? = packs.firstOrNull { it.style.id == id }
}

/** Conserva selecciones antiguas al plegar las variantes retiradas dentro de los seis packs vigentes. */
internal fun canonicalNexoPackStyle(id: String?): EmbeddedIconStyle? = when (id) {
    "system" -> null
    EmbeddedIconStyle.ENAMEL_BLUE.id -> EmbeddedIconStyle.ENAMEL_BLUE
    EmbeddedIconStyle.LIQUID_GLASS.id -> EmbeddedIconStyle.LIQUID_GLASS
    EmbeddedIconStyle.DARK_GLASS.id -> EmbeddedIconStyle.DARK_GLASS
    EmbeddedIconStyle.WHITE_GLASS.id, "white_glass_embedded", EmbeddedIconStyle.WHITE_FLAT.id,
    EmbeddedIconStyle.SOFT_SQUIRCLE.id, EmbeddedIconStyle.GEOMETRIC.id,
    EmbeddedIconStyle.COLOR_ORIGINAL.id, EmbeddedIconStyle.COLOR_PORCELANA.id,
    EmbeddedIconStyle.COLOR_CREMA.id, EmbeddedIconStyle.COLOR_HIELO.id,
    EmbeddedIconStyle.COLOR_VIDRIO.id, EmbeddedIconStyle.COLOR_FONDO.id -> EmbeddedIconStyle.WHITE_GLASS
    else -> null
}

/** Historic setting mapping into the current reference treatments; Original remains native. */
fun embeddedStyleForLegacyPack(theme: IconTheme): EmbeddedIconStyle? = when (theme) {
    IconTheme.ORIGINAL -> null
    IconTheme.GLASS_WHITE, IconTheme.AZUL_MARINO, IconTheme.CREMA_MARINO, IconTheme.GEOMETRIC,
    IconTheme.COLOR_ORIGINAL, IconTheme.COLOR_PORCELANA, IconTheme.COLOR_CREMA,
    IconTheme.COLOR_HIELO, IconTheme.COLOR_VIDRIO, IconTheme.COLOR_FONDO -> EmbeddedIconStyle.WHITE_GLASS
    IconTheme.GLASS_DARK -> EmbeddedIconStyle.DARK_GLASS
    IconTheme.ENAMEL_BLUE -> EmbeddedIconStyle.ENAMEL_BLUE
    IconTheme.LIQUID_GLASS -> EmbeddedIconStyle.LIQUID_GLASS
}

/** Icon-pack selection is independent of NEXO's surface, typography, and wallpaper themes. */
fun nexoThemeForEmbeddedStyle(style: EmbeddedIconStyle): NexoTema? = null

internal data class PackMapping(val arc: String?, val simple: String?, val logo: String?, val color: Int?)

/** Corrections for packages whose filter entry points at a blank or missing glyph. */
private val PACKAGE_MAPPING_OVERRIDES = mapOf(
    "com.facebook.stella" to PackMapping(arc = null, simple = "metaai", logo = "meta-ai", color = 0xFF9844FF.toInt()),
    "com.meta.ai" to PackMapping(arc = null, simple = "metaai", logo = "meta-ai", color = 0xFF9844FF.toInt()),
)

/** Selects the real glyph from the collection declared by this pack, never a different set's tile/logo artwork. */
internal fun mappedIconAsset(style: EmbeddedIconStyle, mapping: PackMapping): String? = when (style.source) {
    IconPackSource.ARCTICONS -> mapping.arc?.let { "arc/$it" }
    IconPackSource.SIMPLE_ICONS -> mapping.simple?.let { "si/$it" }
    IconPackSource.SVG_LOGOS -> mapping.logo?.let { "logo/$it" }
}

/** Reads the bundled package to icon mapping and decodes the mapped WebP artworks on demand. */
internal object IconPackAssets {
    private val mappingCache = LruCache<String, PackMapping>(2048)
    // LruCache sizes are bytes, not item counts: keep decoded and rendered artwork within a
    // predictable memory budget on devices with different icon densities and heap limits.
    private val glyphCache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount.takeIf { it > 0 } ?: value.byteCount).coerceAtLeast(1)
    }
    private val renderedCache = object : LruCache<String, ImageBitmap>(12 * 1024 * 1024) {
        // The allocationByteCount can change after a consumer recycles a returned bitmap;
        // LruCache requires a stable weight for each key across put/get/trim operations.
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 4).coerceAtLeast(1)
    }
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
        val found = PACKAGE_MAPPING_OVERRIDES[packageName] ?: mapping[packageName] ?: return null
        mappingCache.put(packageName, found)
        return found
    }

    private val labelIndexes = HashMap<String, Map<String, String>>()

    private fun normalizeAssetName(value: String): String =
        java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase().filter { it.isLetterOrDigit() }

    @Synchronized
    private fun labelIndex(context: Context, collection: String): Map<String, String> {
        labelIndexes[collection]?.let { return it }
        val files = runCatching { context.assets.list("iconpacks/$collection")?.toList().orEmpty() }.getOrDefault(emptyList())
        val index = HashMap<String, String>(files.size)
        for (file in files) if (file.endsWith(".webp")) {
            val name = file.removeSuffix(".webp")
            val key = normalizeAssetName(name)
            if (key.isNotEmpty()) index.putIfAbsent(key, name)
        }
        labelIndexes[collection] = index
        return index
    }

    /** Finds a bundled glyph by app label when the Android package filter has no entry. */
    fun labelMappedName(context: Context, collection: String, label: String): String? {
        val target = normalizeAssetName(label)
        if (target.length < 3) return null
        val index = labelIndex(context, collection)
        index[target]?.let { return it }
        for (suffix in listOf("hd", "pro", "lite", "free", "app", "game")) {
            if (target.endsWith(suffix) && target.length - suffix.length >= 4) {
                index[target.removeSuffix(suffix)]?.let { return it }
            }
        }
        if (target.length >= 6) {
            index.entries.firstOrNull { (key, _) -> key.length >= 6 && (target.startsWith(key) || key.startsWith(target)) }?.let { return it.value }
        }
        return null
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
    EmbeddedIconStyle.GEOMETRIC,
)

private val SIMPLE_COLOR_PACKS = setOf(
    EmbeddedIconStyle.SOFT_SQUIRCLE,
    EmbeddedIconStyle.WHITE_GLASS,
    EmbeddedIconStyle.LIQUID_GLASS,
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
internal const val ICON_RENDERER_VERSION = 15
internal const val DARK_ICON_RENDERER_VERSION = 6
internal const val WHITE_ICON_RENDERER_VERSION = 2

private val DARK_TILE_WHITE_GLYPH_PACKAGES = setOf(
    "com.twitter.android", "com.x.android", "com.twitter.android.lite",
    "com.instagram.barcelona",
)

/**
 * Renders the selected pack for any launcher icon.
 * Uses the bundled real icon mapped for the package (Arcticons, Simple Icons or SVG Logos).
 * Apps without a bundled icon keep their own installed artwork restyled for the pack; no generic symbol is used.
 */
/** Picks artwork only from the pack's declared collection; absent coverage falls back to the installed app icon. */
private fun resolveGlyphCandidate(context: Context, style: EmbeddedIconStyle, packageName: String, appLabel: String): Pair<String, PackMapping?>? {
    val mapping = runCatching { IconPackAssets.mappingFor(context, packageName) }.getOrNull()
    mapping?.let { mappedIconAsset(style, it) }?.let { return it to mapping }
    when (style.source) {
        IconPackSource.ARCTICONS -> {
            mapping?.arc?.let { return "arc/$it" to mapping }
            IconPackAssets.labelMappedName(context, "arc", appLabel)?.let { return "arc/$it" to mapping }
        }
        IconPackSource.SIMPLE_ICONS -> {
            mapping?.simple?.let { return "si/$it" to mapping }
            IconPackAssets.labelMappedName(context, "si", appLabel)?.let { return "si/$it" to mapping }
        }
        IconPackSource.SVG_LOGOS -> {
            mapping?.logo?.let { return "logo/$it" to mapping }
            IconPackAssets.labelMappedName(context, "logo", appLabel)?.let { return "logo/$it" to mapping }
        }
    }
    return null
}

internal fun originalIconMountFraction(): Float = 0.80f

internal fun isDarkPackPlate(style: EmbeddedIconStyle): Boolean =
    style == EmbeddedIconStyle.DARK_GLASS || style == EmbeddedIconStyle.ENAMEL_BLUE

internal fun isDarkMonochromeGlyph(glyph: Bitmap): Boolean {
    if (glyph.isRecycled || glyph.width == 0 || glyph.height == 0) return false
    val pixels = IntArray(glyph.width * glyph.height)
    glyph.getPixels(pixels, 0, glyph.width, 0, 0, glyph.width, glyph.height)
    var visible = 0
    var darkNeutral = 0
    for (c in pixels) if (Color.alpha(c) > 32) {
        visible++
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        if (maxOf(r, g, b) < 80 && maxOf(r, g, b) - minOf(r, g, b) < 22) darkNeutral++
    }
    return visible > 64 && darkNeutral.toFloat() / visible >= 0.82f
}

// ===================== BLANCO PELUCHE 3D (WHITE_GLASS) =====================
private val WHITE_PLUSH_TIKTOK_PACKAGES = setOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
private data class PlushFurSet(val dark: Bitmap, val light: Bitmap)
@Volatile private var plushFurShared: PlushFurSet? = null
private val WHITE_PLUSH_FUR_LOCK = Any()

/** Shared deterministic felt texture tiles. Never exposed for recycling by a rendered icon. */
private fun plushFurSet(): PlushFurSet {
    plushFurShared?.let { return it }
    synchronized(WHITE_PLUSH_FUR_LOCK) {
        plushFurShared?.let { return it }
        val random = java.util.Random(20261229L)
        fun tile(light: Boolean): Bitmap {
            val size = 96
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val field = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
            for (y in 0 until 24) for (x in 0 until 24) {
                val a = random.nextInt(24) + 8
                field.setPixel(x, y, if (light) Color.argb(a, 255, 255, 255) else Color.argb(a, 10, 10, 12))
            }
            canvas.drawBitmap(field, null, RectF(0f, 0f, size.toFloat(), size.toFloat()), paint)
            field.recycle()
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 0.85f
            repeat(1200) {
                val x = random.nextFloat() * size; val y = random.nextFloat() * size
                val angle = random.nextFloat() * 6.2831855f; val length = 1.1f + random.nextFloat() * 2.5f
                val alpha = if (light) random.nextInt(38) + 16 else random.nextInt(36) + 12
                paint.color = if (light) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 8, 8, 10)
                canvas.drawLine(x, y, x + kotlin.math.cos(angle) * length, y + kotlin.math.sin(angle) * length, paint)
            }
            return out
        }
        return PlushFurSet(tile(false), tile(true)).also { plushFurShared = it }
    }
}

/** Two separable sliding-window max filters; O(width*height) alpha dilation. */
private fun dilatePlushAlpha(src: Bitmap, radius: Int): Bitmap {
    val w = src.width; val h = src.height
    val pixels = IntArray(w * h); src.getPixels(pixels, 0, w, 0, 0, w, h)
    val input = IntArray(pixels.size) { Color.alpha(pixels[it]) }
    fun pass(data: IntArray, horizontal: Boolean): IntArray {
        val lineCount = if (horizontal) h else w
        val lineLength = if (horizontal) w else h
        val result = IntArray(data.size)
        for (line in 0 until lineCount) {
            val deque = IntArray(lineLength)
            var head = 0; var tail = 0; var added = -1
            for (pos in 0 until lineLength) {
                val right = (pos + radius).coerceAtMost(lineLength - 1)
                while (added < right) {
                    added++
                    val index = if (horizontal) line * w + added else added * w + line
                    while (tail > head) {
                        val last = deque[tail - 1]
                        val lastIndex = if (horizontal) line * w + last else last * w + line
                        if (data[lastIndex] > data[index]) break
                        tail--
                    }
                    deque[tail++] = added
                }
                val left = (pos - radius).coerceAtLeast(0)
                while (tail > head && deque[head] < left) head++
                val best = deque[head]
                val sourceIndex = if (horizontal) line * w + best else best * w + line
                val targetIndex = if (horizontal) line * w + pos else pos * w + line
                result[targetIndex] = data[sourceIndex]
            }
        }
        return result
    }
    val expanded = pass(pass(input, horizontal = true), horizontal = false)
    val outPixels = IntArray(expanded.size) { Color.argb(expanded[it], 255, 255, 255) }
    return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
}

private fun plushContentBounds(src: Bitmap): android.graphics.Rect {
    val w = src.width; val h = src.height
    val px = IntArray(w * h); src.getPixels(px, 0, w, 0, 0, w, h)
    var l = w; var t = h; var r = -1; var b = -1
    for (i in px.indices) if (Color.alpha(px[i]) > 12) {
        val x = i % w; val y = i / w
        if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > b) b = y
    }
    return if (r < l || b < t) android.graphics.Rect(0, 0, w, h) else android.graphics.Rect(l, t, r + 1, b + 1)
}

private fun plushFitRect(content: android.graphics.Rect, maxBox: Float, centerY: Float = 95f): RectF {
    val scale = minOf(maxBox / content.width().toFloat(), maxBox / content.height().toFloat())
    val w = content.width() * scale; val h = content.height() * scale
    return RectF(96f - w / 2f, centerY - h / 2f, 96f + w / 2f, centerY + h / 2f)
}

private fun drawPlushSource(layer: Canvas, src: Bitmap, content: android.graphics.Rect, dst: RectF, filter: android.graphics.ColorFilter? = null) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    if (filter != null) paint.colorFilter = filter
    layer.drawBitmap(src, content, dst, paint)
}

private fun drawCreamPlushTile(canvas: Canvas) {
    val size = TILE_SIZE.toFloat()
    val bounds = RectF(7f, 7f, size - 7f, size - 7f)
    val radius = size * 0.26f
    // Soft blue-gray cast shadow, offset down, beneath the white porcelain tile.
    canvas.drawRoundRect(RectF(bounds.left, bounds.top + 3.5f, bounds.right, bounds.bottom + 3.5f), radius, radius,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(76, 88, 103, 126)
            maskFilter = android.graphics.BlurMaskFilter(6.5f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        })
    canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(10f, 10f, size - 12f, size - 12f,
            intArrayOf(Color.WHITE, Color.rgb(237, 243, 252)), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
    })
    // Keep tile glass/shine restrained; the 14/1000 white rim is applied last, after the mark.
    canvas.drawRoundRect(RectF(9f, 9f, size - 9f, 86f), radius * 0.91f, radius * 0.91f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 9f, 0f, 86f, Color.argb(35, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        })
}

private fun drawWhiteTileBorder(canvas: Canvas) {
    val size = TILE_SIZE.toFloat(); val radius = size * 0.26f
    canvas.drawRoundRect(RectF(8f, 8f, size - 8f, size - 8f), radius * 0.98f, radius * 0.98f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.7f; color = Color.argb(230, 255, 255, 255) })
}

private fun drawWhiteMarkOutlineIfNeeded(canvas: Canvas, logo: Bitmap, content: android.graphics.Rect, dst: RectF) {
    val mask = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    drawPlushSource(Canvas(mask), logo, content, dst)
    val px = IntArray(mask.width * mask.height); mask.getPixels(px, 0, mask.width, 0, 0, mask.width, mask.height)
    var visible = 0; var nearWhite = 0
    for (c in px) if (Color.alpha(c) > 48) {
        visible++
        if (Color.red(c) >= 226 && Color.green(c) >= 226 && Color.blue(c) >= 226) nearWhite++
    }
    if (visible > 80 && nearWhite.toFloat() / visible >= 0.72f) {
        val inner = dilatePlushAlpha(mask, 2)
        val outer = dilatePlushAlpha(mask, 3)
        val warm = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = android.graphics.PorterDuffColorFilter(Color.rgb(122, 103, 82), PorterDuff.Mode.SRC_IN)
        }
        val white = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = android.graphics.PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(outer, 0f, 0f, warm)
        canvas.drawBitmap(inner, 0f, 0f, white)
        inner.recycle(); outer.recycle()
    }
    mask.recycle()
}

private fun dominantWhiteMarkColor(bitmap: Bitmap): Int {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    var r = 0L; var g = 0L; var b = 0L; var n = 0
    for (c in pixels) {
        if (Color.alpha(c) < 96) continue
        val hi = maxOf(Color.red(c), Color.green(c), Color.blue(c))
        val lo = minOf(Color.red(c), Color.green(c), Color.blue(c))
        if (hi - lo < 38 || hi < 64) continue
        r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++
    }
    return if (n > 0) Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt()) else Color.rgb(202, 155, 54)
}

/** Cached White renderer halo: colored source silhouette, 112% size, +20/+35 logical offset. */
private fun drawWhiteColorHalo(canvas: Canvas, logo: Bitmap, content: android.graphics.Rect, dst: RectF) {
    val scale = 1.12f
    val w = dst.width() * scale; val h = dst.height() * scale
    val shifted = RectF(dst.centerX() - w / 2f + 3.84f, dst.centerY() - h / 2f + 6.72f,
        dst.centerX() + w / 2f + 3.84f, dst.centerY() + h / 2f + 6.72f)
    val mask = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    drawPlushSource(Canvas(mask), logo, content, shifted,
        PorterDuffColorFilter(dominantWhiteMarkColor(logo), PorterDuff.Mode.SRC_IN))
    val tile = Path().apply { addRoundRect(RectF(7f, 7f, TILE_SIZE - 7f, TILE_SIZE - 7f), TILE_SIZE * 0.26f, TILE_SIZE * 0.26f, Path.Direction.CW) }
    val save = canvas.save(); canvas.clipPath(tile)
    canvas.drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        alpha = 72
        maskFilter = android.graphics.BlurMaskFilter(5f, android.graphics.BlurMaskFilter.Blur.NORMAL)
    })
    canvas.restoreToCount(save); mask.recycle()
}

private fun drawGenericPlushLogo(canvas: Canvas, logo: Bitmap, dst: RectF) {
    val content = plushContentBounds(logo)
    drawWhiteColorHalo(canvas, logo, content, dst)

    // Low, cool contact shadow and a shallow underside make the colored symbol sit on the tile.
    val shadow = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    drawPlushSource(Canvas(shadow), logo, content, dst,
        PorterDuffColorFilter(Color.rgb(52, 66, 88), PorterDuff.Mode.SRC_IN))
    canvas.drawBitmap(shadow, 0f, 4.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = android.graphics.BlurMaskFilter(2.2f, android.graphics.BlurMaskFilter.Blur.NORMAL); alpha = 88
    })
    shadow.recycle()

    val depth = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val matrix = android.graphics.ColorMatrix(floatArrayOf(
        0.70f,0f,0f,0f,0f, 0f,0.70f,0f,0f,0f, 0f,0f,0.70f,0f,0f, 0f,0f,0f,1f,0f
    ))
    drawPlushSource(Canvas(depth), logo, content, dst, android.graphics.ColorMatrixColorFilter(matrix))
    canvas.drawBitmap(depth, 0f, 1.7f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 90 })
    depth.recycle()

    drawWhiteMarkOutlineIfNeeded(canvas, logo, content, dst)
    val logoLayer = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val lc = Canvas(logoLayer); drawPlushSource(lc, logo, content, dst)
    // Fine deterministic felt fibers affect only the existing logo alpha (never the tile/hollows).
    val fur = plushFurSet()
    lc.drawRect(RectF(0f, 0f, TILE_SIZE.toFloat(), TILE_SIZE.toFloat()), Paint().apply {
        shader = android.graphics.BitmapShader(fur.dark, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP); alpha = 48
    })
    // White 30% specular highlight, alpha-clipped to the top third of this logo only.
    lc.drawRect(RectF(dst.left, dst.top, dst.right, dst.top + dst.height() / 3f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(dst.left, dst.top, dst.right, dst.top + dst.height() / 3f,
            Color.argb(77, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    })
    canvas.drawBitmap(logoLayer, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG)); logoLayer.recycle()
}

private fun whiteBrandGradient(packageName: String): IntArray = when (packageName) {
    "com.google.android.gm" -> intArrayOf(Color.rgb(66,133,244), Color.rgb(234,67,53), Color.rgb(251,188,5), Color.rgb(52,168,83), Color.rgb(66,133,244))
    "com.google.android.apps.docs", "com.google.android.apps.drive" -> intArrayOf(Color.rgb(52,168,83), Color.rgb(66,133,244), Color.rgb(251,188,5), Color.rgb(52,168,83))
    "com.google.android.apps.photos" -> intArrayOf(Color.rgb(66,133,244), Color.rgb(234,67,53), Color.rgb(251,188,5), Color.rgb(52,168,83))
    "com.android.chrome", "com.google.android.chrome" -> intArrayOf(Color.rgb(66,133,244), Color.rgb(234,67,53), Color.rgb(251,188,5), Color.rgb(52,168,83))
    "com.google.android.youtube" -> intArrayOf(Color.rgb(255,42,50), Color.rgb(210,0,20))
    "com.instagram.android", "com.instagram.android.lite" -> intArrayOf(0xFF833AB4.toInt(), 0xFFE1306C.toInt(), 0xFFF77737.toInt(), 0xFFFFDC80.toInt())
    "com.whatsapp", "com.whatsapp.w4b" -> intArrayOf(Color.rgb(37,211,102), Color.rgb(18,167,82))
    "com.spotify.music" -> intArrayOf(Color.rgb(30,215,96), Color.rgb(13,160,69))
    "org.telegram.messenger" -> intArrayOf(Color.rgb(42,171,238), Color.rgb(20,126,190))
    "com.pinterest" -> intArrayOf(Color.rgb(230,0,35), Color.rgb(174,0,25))
    "com.netflix.mediaclient" -> intArrayOf(Color.rgb(229,9,20), Color.rgb(160,0,10))
    "com.x.android", "com.twitter.android", "com.twitter.android.lite" -> intArrayOf(Color.rgb(46,55,67), Color.rgb(12,17,23))
    "com.facebook.katana" -> intArrayOf(Color.rgb(24,119,242), Color.rgb(8,83,180))
    "com.google.android.calendar", "com.android.calendar" -> intArrayOf(Color.rgb(66,133,244), Color.rgb(26,92,210))
    "com.google.android.dialer", "com.android.phone" -> intArrayOf(Color.rgb(52,168,83), Color.rgb(20,130,62))
    "com.google.android.GoogleCamera", "com.android.camera2" -> intArrayOf(Color.rgb(66,133,244), Color.rgb(234,67,53), Color.rgb(251,188,5), Color.rgb(52,168,83))
    "com.android.vending", "com.google.android.finsky" -> intArrayOf(Color.rgb(66,133,244), Color.rgb(52,168,83), Color.rgb(251,188,5), Color.rgb(234,67,53))
    else -> intArrayOf(Color.rgb(202, 155, 54), Color.rgb(189, 116, 47))
}

/** Rasterize caller-owned drawable content without ever recycling a Drawable-owned BitmapDrawable. */
private fun copyWhiteDrawable(drawable: Drawable): Bitmap {
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val old = android.graphics.Rect(drawable.bounds)
    try { drawable.setBounds(0, 0, TILE_SIZE, TILE_SIZE); drawable.draw(Canvas(out)) }
    finally { drawable.bounds = old }
    return out
}

/** Build brand art procedurally from the shared vector silhouette; no per-app logo bitmaps. */
private fun renderWhiteBrandArtwork(original: Drawable, packageName: String): Bitmap {
    val canonical = if (packageName in WHITE_PLUSH_TIKTOK_PACKAGES) "com.zhiliaoapp.musically" else packageName
    val source = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val mask = IconGlyphLibrary.glyph(source, canonical) // shared immutable 192px vector silhouette
    source.recycle()
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    if (packageName == "com.whatsapp" || packageName == "com.whatsapp.w4b") {
        // Shared package vector supplies the bubble/tail silhouette; cut a separate handset window.
        canvas.drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Color.rgb(37, 211, 102), PorterDuff.Mode.SRC_IN)
        })
        val phone = Path().apply {
            moveTo(69f, 57f); cubicTo(65f,57f,62f,62f,63f,68f); cubicTo(68f,91f,88f,111f,111f,118f)
            cubicTo(117f,119f,120f,115f,124f,109f); lineTo(128f,101f); cubicTo(130f,98f,127f,95f,124f,93f)
            lineTo(112f,87f); cubicTo(109f,85f,106f,87f,103f,91f); lineTo(98f,97f)
            cubicTo(89f,93f,82f,85f,78f,77f); lineTo(84f,70f); cubicTo(87f,67f,85f,63f,82f,61f); close()
        }
        canvas.drawPath(phone, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.TRANSPARENT; xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        })
        canvas.drawPath(phone, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
    } else {
        val colors = whiteBrandGradient(packageName)
        val stops = if (colors.size == 2) floatArrayOf(0f,1f) else FloatArray(colors.size) { it.toFloat() / (colors.size - 1) }
        canvas.drawRect(0f,0f,TILE_SIZE.toFloat(),TILE_SIZE.toFloat(),Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(24f, 28f, 168f, 164f, colors, stops, Shader.TileMode.CLAMP)
        })
        // Clip the authored mark silhouette out of the gradient without altering its negative spaces.
        canvas.drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        })
        if (packageName == "com.google.android.apps.docs" || packageName == "com.google.android.apps.drive") {
            val driveOpening = Path().apply { moveTo(82f, 88f); lineTo(111f, 88f); lineTo(128f, 116f); lineTo(66f, 116f); close() }
            canvas.drawPath(driveOpening, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(160, 255, 255, 255) })
        }
    }
    return out
}

private fun renderTikTokPlush(canvas: Canvas, source: Bitmap) {
    val alphaMask = Bitmap.createBitmap(source.width,source.height,Bitmap.Config.ARGB_8888)
    val pixels=IntArray(source.width*source.height);source.getPixels(pixels,0,source.width,0,0,source.width,source.height)
    val white=IntArray(pixels.size){ Color.argb(Color.alpha(pixels[it]),255,255,255) }
    alphaMask.setPixels(white,0,source.width,0,0,source.width,source.height)
    val dst=plushFitRect(plushContentBounds(alphaMask),TILE_SIZE*0.56f)
    val maskLayer=Bitmap.createBitmap(TILE_SIZE,TILE_SIZE,Bitmap.Config.ARGB_8888)
    drawPlushSource(Canvas(maskLayer),alphaMask,plushContentBounds(alphaMask),dst)
    val expanded=dilatePlushAlpha(maskLayer,3)
    fun drawRim(color:Int,dx:Float,dy:Float) {
        val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter=PorterDuffColorFilter(color,PorterDuff.Mode.SRC_IN) }
        canvas.drawBitmap(expanded,dx,dy,p)
    }
    // Warm contact shadow from the same authored note silhouette.
    val shadow=Bitmap.createBitmap(TILE_SIZE,TILE_SIZE,Bitmap.Config.ARGB_8888)
    val brown=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter=PorterDuffColorFilter(Color.rgb(78,58,44),PorterDuff.Mode.SRC_IN) }
    Canvas(shadow).drawBitmap(maskLayer,0f,0f,brown)
    canvas.drawBitmap(shadow,0f,4f,Paint(Paint.ANTI_ALIAS_FLAG).apply { maskFilter=android.graphics.BlurMaskFilter(6f,android.graphics.BlurMaskFilter.Blur.NORMAL);alpha=170 });shadow.recycle()
    drawRim(Color.rgb(166,214,211),-2.4f,-2.4f)
    drawRim(Color.rgb(232,174,183),2.4f,2.4f)
    val body=Bitmap.createBitmap(TILE_SIZE,TILE_SIZE,Bitmap.Config.ARGB_8888)
    val bodyPaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { colorFilter=PorterDuffColorFilter(Color.rgb(26,26,29),PorterDuff.Mode.SRC_IN) }
    Canvas(body).drawBitmap(maskLayer,0f,0f,bodyPaint)
    val fur=plushFurSet()
    Canvas(body).drawRect(RectF(0f,0f,TILE_SIZE.toFloat(),TILE_SIZE.toFloat()),Paint().apply {
        shader=android.graphics.BitmapShader(fur.dark,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
        xfermode=android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP);alpha=150
    })
    canvas.drawBitmap(body,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG));body.recycle();expanded.recycle();maskLayer.recycle();alphaMask.recycle()
}

/** WHITE_GLASS renderer. Returns a fresh bitmap; the caller may freely recycle its Android copy. */
internal fun renderWhitePlushIcon(context: Context, original: Drawable, packageName: String): ImageBitmap {
    val logical = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(logical).apply { scale(1000f / TILE_SIZE, 1000f / TILE_SIZE) }
    drawCreamPlushTile(canvas)
    val canonical = if (packageName in WHITE_PLUSH_TIKTOK_PACKAGES) "com.zhiliaoapp.musically" else packageName
    val proceduralPackages = setOf(
        "com.google.android.gm", "com.google.android.apps.docs", "com.google.android.apps.drive",
        "com.whatsapp", "com.whatsapp.w4b", "com.instagram.android", "com.instagram.android.lite",
        "com.android.chrome", "com.google.android.chrome", "com.google.android.apps.photos",
        "com.google.android.youtube", "com.spotify.music", "org.telegram.messenger", "com.pinterest",
        "com.netflix.mediaclient", "com.x.android", "com.twitter.android", "com.twitter.android.lite",
        "com.facebook.katana", "com.google.android.calendar", "com.android.calendar",
        "com.google.android.dialer", "com.android.phone", "com.google.android.GoogleCamera", "com.android.camera2",
        "com.android.vending", "com.google.android.finsky", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill"
    )
    if (canonical in proceduralPackages && IconGlyphLibrary.hasOwnGlyph(canonical)) {
        if (packageName in WHITE_PLUSH_TIKTOK_PACKAGES) {
            // Explicitly approved transparent repository mark is read only as the note alpha mask.
            val tiktokMask = runCatching { IconPackAssets.glyph(context, "logo", "tiktok-icon") }.getOrNull()
            if (tiktokMask != null) renderTikTokPlush(canvas, tiktokMask)
            else {
                val source = Bitmap.createBitmap(TILE_SIZE,TILE_SIZE,Bitmap.Config.ARGB_8888)
                val mask = IconGlyphLibrary.glyph(source, canonical)
                source.recycle()
                renderTikTokPlush(canvas, mask)
            }
        } else {
            val artwork = renderWhiteBrandArtwork(original, packageName)
            drawGenericPlushLogo(canvas, artwork, plushFitRect(plushContentBounds(artwork), TILE_SIZE * 0.60f))
            artwork.recycle()
        }
    } else {
        val extracted = iconArtworkBitmap(original, IconTheme.GLASS_WHITE)
        val artwork = if (extracted.alphaPixelCountForPlush() >= 200) extracted else {
            extracted.recycle(); copyWhiteDrawable(original)
        }
        drawGenericPlushLogo(canvas, artwork, plushFitRect(plushContentBounds(artwork), TILE_SIZE * 0.60f))
        artwork.recycle()
    }
    drawWhiteTileBorder(canvas)
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    Canvas(out).drawBitmap(logical, null, RectF(0f, 0f, TILE_SIZE.toFloat(), TILE_SIZE.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    logical.recycle()
    return out.asImageBitmap()
}

private fun Bitmap.alphaPixelCountForPlush():Int {
    val p=IntArray(width*height);getPixels(p,0,width,0,0,width,height);return p.count{Color.alpha(it)>200}
}



/**
 * Liquid Glass is a material treatment over the factory drawable, not an alternate logo set.
 * Preserve the OEM icon's complete color/shape, then add contact shadow, glass tint and specular
 * reflections constrained to the drawable's alpha.
 */
private fun renderSystemMaterialIcon(context: Context, original: Drawable, style: EmbeddedIconStyle): ImageBitmap {
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawTile(canvas, style)
    // Rasterize into a caller-owned bitmap: Drawable.toBitmap may return a BitmapDrawable's
    // backing bitmap when sizes match. Never recycle memory owned by the PackageManager drawable.
    val originalBounds = android.graphics.Rect(original.bounds)
    val raw = runCatching {
        Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also { bitmap ->
            val sourceDrawable = if (original is AdaptiveIconDrawable) original.foreground ?: original else original
            val savedBounds = android.graphics.Rect(sourceDrawable.bounds)
            try {
                sourceDrawable.setBounds(0, 0, bitmap.width, bitmap.height)
                sourceDrawable.draw(Canvas(bitmap))
            } finally { sourceDrawable.bounds = savedBounds }
        }
    }.getOrNull() ?: return out.asImageBitmap()
    original.bounds = originalBounds
    val source = if (original !is AdaptiveIconDrawable) stripFlatEdgeBackground(raw).also { stripped ->
        if (stripped !== raw) raw.recycle()
    } else raw
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    var left = source.width; var top = source.height; var right = -1; var bottom = -1
    pixels.forEachIndexed { i, pixel -> if (Color.alpha(pixel) > 12) {
        val x = i % source.width; val y = i / source.width
        left = min(left, x); top = min(top, y); right = maxOf(right, x); bottom = maxOf(bottom, y)
    } }
    if (right < left || bottom < top) { source.recycle(); return out.asImageBitmap() }
    val content = android.graphics.Rect(left, top, right + 1, bottom + 1)
    // Oscuro uses one centered optical box for Adaptive and legacy sources.
    val darkStyle = style == EmbeddedIconStyle.DARK_GLASS
    val fitBox = if (darkStyle) 120f else 124f
    val centerY = if (darkStyle) 96f else 94f
    val fit = minOf(fitBox / content.width(), fitBox / content.height())
    val w = content.width() * fit; val h = content.height() * fit
    val dst = RectF(96f - w / 2f, centerY - h / 2f, 96f + w / 2f, centerY + h / 2f)
    val logo = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    Canvas(logo).drawBitmap(source, content, RectF(0f, 0f, logo.width.toFloat(), logo.height.toFloat()),
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    // Contact shadow and a small cool glass rim are clipped to the logo's own alpha silhouette.
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(0x80526070.toInt(), PorterDuff.Mode.SRC_IN)
        maskFilter = android.graphics.BlurMaskFilter(if (darkStyle) 2.5f else 4f, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    val shadowOffsetX = if (darkStyle) 1f else 1.5f
    val shadowOffsetY = if (darkStyle) 2.5f else 4f
    canvas.drawBitmap(logo, null, RectF(dst.left + shadowOffsetX, dst.top + shadowOffsetY, dst.right + shadowOffsetX, dst.bottom + shadowOffsetY), shadowPaint)
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(if (darkStyle) 0x70FFFFFF else 0xAFFFFFFF.toInt(), PorterDuff.Mode.SRC_IN)
    }
    val rimOutset = if (darkStyle) 1f else 1.8f
    canvas.drawBitmap(logo, null, RectF(dst.left - rimOutset, dst.top - rimOutset, dst.right + rimOutset, dst.bottom + rimOutset), rimPaint)
    canvas.drawBitmap(logo, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    // Only Oscuro avoids a second full-strength mark pass; Liquid Glass preserves its prior look.
    val save = canvas.saveLayer(dst, null)
    if (!darkStyle) canvas.drawBitmap(logo, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        // Neutral white specular keeps the OEM logo's actual color distribution intact.
        shader = LinearGradient(dst.left, dst.top, dst.right, dst.bottom,
            if (darkStyle) intArrayOf(0x34FFFFFF, 0x12FFFFFF, 0x00FFFFFF) else intArrayOf(0x62FFFFFF, 0x20FFFFFF, 0x00FFFFFF),
            if (darkStyle) floatArrayOf(0f, 0.34f, 1f) else floatArrayOf(0f, 0.38f, 1f), Shader.TileMode.CLAMP)
        xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    }
    canvas.drawRoundRect(dst, 18f, 18f, gloss)
    canvas.restoreToCount(save)
    source.recycle(); logo.recycle()
    return out.asImageBitmap()
}

private fun renderLiquidGlassIcon(context: Context, original: Drawable): ImageBitmap =
    renderSystemMaterialIcon(context, original, EmbeddedIconStyle.LIQUID_GLASS)

/** Oscuro-only dimensional renderer, matched to the supplied Samsung Phone/Gallery/Messages reference. */
internal fun renderDarkReferenceIcon(context: Context, original: Drawable, packageName: String, appLabel: String): ImageBitmap {
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawTile(canvas, EmbeddedIconStyle.DARK_GLASS)
    val glyphPackage = when (packageName) {
        "com.samsung.android.dialer" -> "com.google.android.dialer"
        "com.samsung.android.messaging" -> "com.google.android.apps.messaging"
        "com.samsung.android.gallery3d" -> "com.google.android.apps.photos"
        else -> packageName
    }
    val label = appLabel.trim().lowercase(java.util.Locale.ROOT)
    val referenceMark = when {
        glyphPackage == "com.google.android.dialer" || packageName == "com.android.phone" || packageName == "com.samsung.android.dialer" -> "phone"
        glyphPackage == "com.google.android.apps.messaging" -> "messages"
        glyphPackage == "com.google.android.apps.photos" || label.contains("gallery") || label.contains("galería") || label.contains("fotos") -> "gallery"
        glyphPackage == "com.whatsapp" || glyphPackage == "com.whatsapp.w4b" -> "whatsapp"
        glyphPackage == "com.google.android.youtube" -> "youtube"
        glyphPackage == "com.x.android" || glyphPackage == "com.twitter.android" || glyphPackage == "com.twitter.android.lite" -> "x"
        else -> null
    }
    if (referenceMark != null) {
        when (referenceMark) {
            "phone" -> drawDarkReferencePhone(canvas)
            "messages" -> drawDarkReferenceMessages(canvas)
            "gallery" -> drawDarkReferenceGallery(canvas)
            "whatsapp" -> drawDarkReferenceWhatsApp(canvas)
            "youtube" -> drawDarkReferenceYouTube(canvas)
            "x" -> drawDarkReferenceX(canvas)
        }
        return out.asImageBitmap()
    }

    val adaptive = android.os.Build.VERSION.SDK_INT >= 26 && original is AdaptiveIconDrawable
    val drawable = if (adaptive) original.foreground ?: original else original
    val raw = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val oldBounds = android.graphics.Rect(drawable.bounds)
    try { drawable.setBounds(0, 0, raw.width, raw.height); drawable.draw(Canvas(raw)) }
    finally { drawable.bounds = oldBounds }
    val art = if (!adaptive) stripDarkNeonEdgeBackground(raw).also { if (it !== raw) raw.recycle() } else raw

    val mask = if (IconGlyphLibrary.hasOwnGlyph(glyphPackage)) {
        IconGlyphLibrary.glyph(art, glyphPackage).copy(Bitmap.Config.ARGB_8888, false)
    } else croppedMask(art)
    val brand = preferredDarkBrandTone(packageName, dominantInstalledNeonTone(art), null, null)
        ?: 0xFF37E9FF.toInt()
    art.recycle()
    if (mask == null || !hasUsefulLogoSilhouette(mask)) {
        mask?.recycle()
        drawDarkReferenceInitial(canvas, appLabel, brand)
        return out.asImageBitmap()
    }

    val content = croppedMask(mask)
    mask.recycle()
    if (content == null) { drawDarkReferenceInitial(canvas, appLabel, brand); return out.asImageBitmap() }
    val box = TILE_SIZE * 0.68f
    val scale = minOf(box / content.width, box / content.height)
    val w = content.width * scale; val h = content.height * scale
    val dst = RectF((TILE_SIZE - w) / 2f, (TILE_SIZE - h) / 2f, (TILE_SIZE + w) / 2f, (TILE_SIZE + h) / 2f)
    val alpha = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    Canvas(alpha).drawBitmap(content, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
    })
    content.recycle()

    // Soft contact shadow and a short, same-silhouette extrusion create volume without a square rim.
    val shadow = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    Canvas(shadow).drawBitmap(alpha, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        .apply { colorFilter = PorterDuffColorFilter(0xB0000000.toInt(), PorterDuff.Mode.SRC_IN) })
    canvas.drawBitmap(shadow, 0f, 3.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = android.graphics.BlurMaskFilter(4f, android.graphics.BlurMaskFilter.Blur.NORMAL)
    })
    shadow.recycle()
    val extrusionColor = shadeDarkReferenceColor(brand, 0.48f)
    val extrusion = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(extrusionColor, PorterDuff.Mode.SRC_IN)
    }
    for (step in 4 downTo 1) canvas.drawBitmap(alpha, step * 0.65f, step * 1.15f, extrusion)

    // Smooth colored face gradient clipped exactly to the glyph alpha, brighter at the crown.
    val face = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val faceCanvas = Canvas(face)
    faceCanvas.drawBitmap(alpha, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        .apply { colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN) })
    faceCanvas.drawRect(RectF(0f, 0f, TILE_SIZE.toFloat(), TILE_SIZE.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(0f, dst.top, 0f, dst.bottom,
            intArrayOf(shadeDarkReferenceColor(brand, 1.24f), brand, shadeDarkReferenceColor(brand, 0.76f)),
            floatArrayOf(0f, 0.50f, 1f), Shader.TileMode.CLAMP)
        xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
    })
    // A restrained upper-left specular pass, clipped to the colored face (never a tile-shaped shine).
    faceCanvas.drawRect(RectF(dst.left, dst.top, dst.right, dst.top + h * 0.46f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(dst.left, dst.top, dst.right * 0.72f, dst.top + h * 0.46f,
            0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    })
    canvas.drawBitmap(face, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    face.recycle(); alpha.recycle()
    return out.asImageBitmap()
}

private fun shadeDarkReferenceColor(color: Int, factor: Float): Int = Color.rgb(
    (Color.red(color) * factor).toInt().coerceIn(0, 255),
    (Color.green(color) * factor).toInt().coerceIn(0, 255),
    (Color.blue(color) * factor).toInt().coerceIn(0, 255))

private fun drawDarkReferenceInitial(canvas: Canvas, label: String, color: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        this.color = color; textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        setShadowLayer(2.5f, 1f, 3f, 0xAA000000.toInt())
    }
    paint.textSize = 108f
    val fm = paint.fontMetrics
    canvas.drawText(label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?", 96f, 96f - (fm.ascent + fm.descent) / 2f, paint)
}

/** Paint one brand-colored vector as a small extruded object with a lit, softly graded face. */
private fun drawDarkReferenceRaisedPath(canvas: Canvas, path: Path, color: Int, highlight: Boolean = true) {
    val bounds = android.graphics.RectF(); path.computeBounds(bounds, true)
    val dark = shadeDarkReferenceColor(color, 0.48f)
    val side = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = dark; setShadowLayer(2.5f, 0f, 2f, 0x99000000.toInt()) }
    canvas.save(); canvas.translate(0f, 5f); canvas.drawPath(path, side); canvas.restore()
    val face = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(bounds.left, bounds.top, bounds.right * 0.78f, bounds.bottom,
            intArrayOf(shadeDarkReferenceColor(color, 1.30f), color, shadeDarkReferenceColor(color, 0.82f)),
            floatArrayOf(0f, 0.46f, 1f), Shader.TileMode.CLAMP)
    }
    canvas.drawPath(path, face)
    if (highlight) {
        val gleam = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0x54FFFFFF; style = Paint.Style.STROKE; strokeWidth = 2.3f
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        canvas.save(); canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.centerY() + bounds.height() * 0.04f)
        canvas.drawPath(Path(path), gleam); canvas.restore()
    }
}

private fun drawDarkReferencePhone(canvas: Canvas) {
    val handset = Path().apply {
        moveTo(52f, 38f); cubicTo(46f, 38f, 39f, 47f, 39f, 55f)
        cubicTo(44f, 96f, 94f, 147f, 136f, 153f); cubicTo(145f, 154f, 154f, 145f, 154f, 137f)
        lineTo(151f, 128f); lineTo(132f, 110f); cubicTo(128f, 106f, 124f, 107f, 119f, 111f)
        lineTo(107f, 121f); cubicTo(91f, 114f, 77f, 100f, 70f, 84f)
        lineTo(81f, 72f); cubicTo(85f, 68f, 85f, 63f, 81f, 59f)
        lineTo(62f, 41f); cubicTo(59f, 39f, 55f, 38f, 52f, 38f); close()
    }
    drawDarkReferenceRaisedPath(canvas, handset, 0xFF22D95A.toInt())
    val shine = Path().apply { moveTo(48f, 54f); cubicTo(50f, 83f, 84f, 119f, 111f, 132f) }
    canvas.drawPath(shine, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x47FFFFFF; style = Paint.Style.STROKE; strokeWidth = 3f; strokeCap = Paint.Cap.ROUND })
}

private fun drawDarkReferenceMessages(canvas: Canvas) {
    val bubble = Path().apply { addRoundRect(RectF(34f, 40f, 158f, 132f), 31f, 31f, Path.Direction.CW); moveTo(56f, 122f); lineTo(47f, 154f); lineTo(85f, 130f); close() }
    drawDarkReferenceRaisedPath(canvas, bubble, 0xFF1689FF.toInt())
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF102944.toInt(); setShadowLayer(1f, 0f, 1f, 0x77000000) }
    listOf(69f, 96f, 123f).forEach { canvas.drawCircle(it, 86f, 5.2f, dotPaint) }
    canvas.drawRoundRect(RectF(50f, 47f, 139f, 51f), 2f, 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x48FFFFFF })
}

/** Rounded Samsung Gallery flower rendered as six distinct softly shaded petals. */
private fun drawDarkReferenceGallery(canvas: Canvas) {
    val colors = intArrayOf(0xFFFA3C79.toInt(), 0xFFE827A1.toInt(), 0xFFC82BC4.toInt(), 0xFFF14E48.toInt(), 0xFFFF812F.toInt(), 0xFFFF3F75.toInt())
    val petal = Path().apply {
        moveTo(90f, 94f); cubicTo(75f, 75f, 65f, 58f, 69f, 42f)
        cubicTo(73f, 23f, 91f, 18f, 103f, 31f); cubicTo(115f, 45f, 105f, 70f, 101f, 94f); close()
    }
    colors.forEachIndexed { index, color ->
        canvas.save(); canvas.rotate(index * 60f, 96f, 96f)
        drawDarkReferenceRaisedPath(canvas, petal, color)
        val gleam = Path().apply { moveTo(79f, 43f); cubicTo(77f, 55f, 83f, 69f, 91f, 82f) }
        canvas.drawPath(gleam, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0x4AFFFFFF; style = Paint.Style.STROKE; strokeWidth = 2.2f; strokeCap = Paint.Cap.ROUND })
        canvas.restore()
    }
    canvas.drawCircle(96f, 96f, 8.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = LinearGradient(89f, 88f, 103f, 104f, Color.WHITE, 0xFFE3DCE6.toInt(), Shader.TileMode.CLAMP) })
}

private fun drawDarkReferenceWhatsApp(canvas: Canvas) {
    // Match the supplied WhatsApp mark: green rounded-square face, white outlined chat
    // bubble with its lower-left tail, and the separate diagonal handset inside.
    val tile = Path().apply { addRoundRect(RectF(18f, 18f, 174f, 174f), 39f, 39f, Path.Direction.CW) }
    drawDarkReferenceRaisedPath(canvas, tile, 0xFF45D76A.toInt())

    val white = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF8FFFA.toInt(); style = Paint.Style.STROKE
        strokeWidth = 8.5f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    val bubble = Path().apply {
        moveTo(61f, 128f)
        cubicTo(50f, 117f, 44f, 103f, 44f, 88f)
        cubicTo(44f, 58f, 67f, 43f, 96f, 43f)
        cubicTo(126f, 43f, 149f, 64f, 149f, 94f)
        cubicTo(149f, 122f, 128f, 141f, 99f, 141f)
        cubicTo(91f, 141f, 85f, 140f, 79f, 138f)
        lineTo(48f, 154f)
        lineTo(61f, 128f)
    }
    canvas.drawPath(bubble, white)

    // Classic WhatsApp receiver: broad curved center and two clearly flared ends.
    val receiver = Path().apply {
        moveTo(69f, 62f)
        cubicTo(65f, 62f, 62f, 66f, 63f, 71f)
        cubicTo(67f, 91f, 86f, 111f, 106f, 117f)
        cubicTo(111f, 119f, 115f, 116f, 118f, 112f)
        lineTo(123f, 105f)
        cubicTo(125f, 102f, 124f, 99f, 121f, 97f)
        lineTo(110f, 91f)
        cubicTo(107f, 89f, 104f, 90f, 102f, 93f)
        lineTo(97f, 99f)
        cubicTo(88f, 95f, 82f, 89f, 78f, 81f)
        lineTo(84f, 75f)
        cubicTo(87f, 72f, 86f, 69f, 84f, 67f)
        lineTo(74f, 62f)
        cubicTo(72f, 61f, 70f, 61f, 69f, 62f)
        close()
    }
    drawDarkReferenceRaisedPath(canvas, receiver, 0xFFF8FFFA.toInt(), highlight = false)
}

private fun drawDarkReferenceYouTube(canvas: Canvas) {
    val body = Path().apply { addRoundRect(RectF(31f, 51f, 161f, 141f), 24f, 24f, Path.Direction.CW) }
    drawDarkReferenceRaisedPath(canvas, body, 0xFFFF2638.toInt())
    val play = Path().apply { moveTo(83f, 72f); lineTo(125f, 96f); lineTo(83f, 120f); close() }
    drawDarkReferenceRaisedPath(canvas, play, 0xFFF8FAFF.toInt(), highlight = false)
}

/** X brand mark based on its tapered interlocking blade silhouette, not a font X. */
private fun drawDarkReferenceX(canvas: Canvas) {
    // Normalized outline follows the X wordmark's asymmetric stems and long lower-right terminal.
    fun sx(x: Float) = 25f + (x - 1.25f) * 5.9f
    fun sy(y: Float) = 28f + (y - 2.25f) * 5.9f
    val mark = Path().apply {
        moveTo(sx(18.244f), sy(2.25f)); lineTo(sx(21.552f), sy(2.25f))
        lineTo(sx(14.325f), sy(10.51f)); lineTo(sx(22.827f), sy(21.75f))
        lineTo(sx(16.17f), sy(21.75f)); lineTo(sx(10.956f), sy(14.933f))
        lineTo(sx(4.989f), sy(21.75f)); lineTo(sx(1.681f), sy(21.75f))
        lineTo(sx(9.411f), sy(12.915f)); lineTo(sx(1.254f), sy(2.25f))
        lineTo(sx(8.08f), sy(2.25f)); lineTo(sx(12.793f), sy(8.481f)); close()
        // The slim overlapping inner blade is part of the logo silhouette, not a plain cross.
        moveTo(sx(17.083f), sy(19.77f)); lineTo(sx(18.916f), sy(19.77f))
        lineTo(sx(7.084f), sy(4.126f)); lineTo(sx(5.117f), sy(4.126f)); close()
    }
    drawDarkReferenceRaisedPath(canvas, mark, 0xFFEAF3FF.toInt(), highlight = true)
}

private fun renderDarkSystemIcon(context: Context, original: Drawable, packageName: String, appLabel: String): ImageBitmap =
    renderDarkReferenceIcon(context, original, packageName, appLabel)

fun renderEmbeddedPackIcon(
    context: Context,
    original: Drawable,
    style: EmbeddedIconStyle,
    packageName: String,
    appLabel: String,
): ImageBitmap {
    if (style == EmbeddedIconStyle.WHITE_GLASS) {
        val whiteKey = "v$WHITE_ICON_RENDERER_VERSION:${style.id}:app:$packageName"
        IconPackAssets.rendered(context, whiteKey)?.let { return it }
        return renderWhitePlushIcon(context, original, packageName).also { IconPackAssets.putRendered(whiteKey, it) }
    }
    // Expensive per-app material treatments use their own renderer cache.
    val expensiveStyle = style == EmbeddedIconStyle.WHITE_GLASS || style == EmbeddedIconStyle.DARK_GLASS || style == EmbeddedIconStyle.LIQUID_GLASS
    val rendererVersion = when (style) {
        EmbeddedIconStyle.DARK_GLASS -> DARK_ICON_RENDERER_VERSION
        EmbeddedIconStyle.WHITE_GLASS -> WHITE_ICON_RENDERER_VERSION
        else -> ICON_RENDERER_VERSION
    }
    val expensiveKey = if (expensiveStyle) "v$rendererVersion:${style.id}:app:$packageName" else null
    expensiveKey?.let { IconPackAssets.rendered(context, it)?.let { cached -> return cached } }
    if (style == EmbeddedIconStyle.LIQUID_GLASS || style == EmbeddedIconStyle.DARK_GLASS) {
        val result = if (style == EmbeddedIconStyle.LIQUID_GLASS) renderLiquidGlassIcon(context, original)
            else renderDarkSystemIcon(context, original, packageName, appLabel)
        return result.also { expensiveKey?.let { key -> IconPackAssets.putRendered(key, it) } }
    }
    if (style == EmbeddedIconStyle.WHITE_GLASS) {
        return renderWhitePlushIcon(context, original, packageName).also { result ->
            expensiveKey?.let { IconPackAssets.putRendered(it, result) }
        }
    }
    val candidate = resolveGlyphCandidate(context, style, packageName, appLabel)
    val chosenKey = candidate?.first
    val mapping = candidate?.second
    val mappedBitmap = if (chosenKey != null) {
        val slash = chosenKey.indexOf('/')
        runCatching { IconPackAssets.glyph(context, chosenKey.substring(0, slash), chosenKey.substring(slash + 1)) }.getOrNull()
    } else null
    val tintColor = when {
        style in MONOCHROME_PACKS -> Color.WHITE
        chosenKey?.startsWith("arc/") == true -> mapping?.color ?: 0xFF1B3A6B.toInt()
        else -> Color.WHITE
    }
    val tintWhite = style in MONOCHROME_PACKS
    val cacheKey = if (chosenKey != null) {
        if (tintWhite || chosenKey.startsWith("si/") || chosenKey.startsWith("logo/")) "v$ICON_RENDERER_VERSION:${style.id}:$chosenKey"
        else "v$ICON_RENDERER_VERSION:${style.id}:$chosenKey:${tintColor.toUInt().toString(16)}"
    } else null
    cacheKey?.let { key -> IconPackAssets.rendered(context, key)?.let { return it } }
    val result = if (mappedBitmap != null) renderMappedBitmap(style, mappedBitmap, tintWhite = tintWhite, tintColor = tintColor)
    else renderFallbackOwnArtwork(context, original, style)
    if (cacheKey != null) IconPackAssets.putRendered(cacheKey, result)
    return result
}

/** Uniform dark-neon treatment used only by Oscuro. */
private const val NEON_SATURATION = 0.96f
private const val NEON_LIGHTNESS = 0.56f
private fun isChromatic(color: Int): Boolean {
    val r=Color.red(color); val g=Color.green(color); val b=Color.blue(color)
    return maxOf(r,g,b)>42 && maxOf(r,g,b)-minOf(r,g,b)>28
}
private fun hslNeon(hue: Float): Int {
    val h=((hue%360f)+360f)%360f/360f; val c=(1f-kotlin.math.abs(2f*NEON_LIGHTNESS-1f))*NEON_SATURATION
    val x=c*(1f-kotlin.math.abs((h*6f)%2f-1f)); val m=NEON_LIGHTNESS-c/2f
    val (r,g,b)=when((h*6f).toInt()) { 0->Triple(c,x,0f);1->Triple(x,c,0f);2->Triple(0f,c,x);3->Triple(0f,x,c);4->Triple(x,0f,c);else->Triple(c,0f,x) }
    return Color.rgb(((r+m)*255).toInt(),((g+m)*255).toInt(),((b+m)*255).toInt())
}
internal fun neonBrandColor(color: Int): Int {
    val hsv=FloatArray(3); Color.colorToHSV(color,hsv); return hslNeon(hsv[0])
}

/** Known brand accents prevent unrelated mapped icons from inheriting one shared Google-blue hue. */
internal fun preferredDarkBrandTone(packageName: String, installedTone: Int?, mappedTone: Int?, mappedColor: Int?): Int? {
    val brand = when (packageName) {
        "com.whatsapp", "com.whatsapp.w4b" -> Color.rgb(0, 205, 95)
        "com.google.android.dialer", "com.android.phone", "com.samsung.android.dialer" -> Color.rgb(42, 202, 94)
        "com.google.android.apps.messaging", "com.samsung.android.messaging" -> Color.rgb(32, 139, 255)
        "com.google.android.apps.photos", "com.samsung.android.gallery3d" -> Color.rgb(244, 55, 143)
        "com.facebook.katana", "com.facebook.orca" -> Color.rgb(8, 102, 255)
        "com.instagram.android" -> Color.rgb(225, 48, 108)
        "com.pinterest" -> Color.rgb(230, 0, 35)
        "org.telegram.messenger" -> Color.rgb(38, 165, 228)
        "com.google.android.gm" -> Color.rgb(234, 67, 53)
        "com.google.android.youtube", "com.google.android.apps.youtube.music" -> Color.rgb(255, 35, 48)
        "com.google.android.apps.maps" -> Color.rgb(234, 67, 53)
        "com.google.android.apps.docs" -> Color.rgb(52, 168, 83)
        "com.google.android.apps.photos" -> Color.rgb(251, 188, 4)
        "com.google.android.keep" -> Color.rgb(255, 187, 0)
        "com.google.ar.lens" -> Color.rgb(66, 133, 244)
        "com.google.android.apps.tachyon" -> Color.rgb(0, 137, 123)
        "com.google.android.videos" -> Color.rgb(161, 66, 244)
        "com.google.android.apps.docs.editors.docs" -> Color.rgb(66, 133, 244)
        "com.google.android.apps.docs.editors.sheets" -> Color.rgb(52, 168, 83)
        "com.google.android.apps.docs.editors.slides" -> Color.rgb(251, 188, 4)
        "com.android.chrome", "com.google.android.chrome" -> Color.rgb(251, 188, 4)
        "com.twitter.android", "com.x.android" -> Color.WHITE
        else -> null
    }
    if (brand == null) return installedTone ?: mappedTone ?: mappedColor
    // Known brands must not inherit a launcher/OEM themed-monochrome tint (often the same blue
    // for every app). Use the curated brand accent so the pack keeps distinct, recognizable hues.
    return if (isChromatic(brand)) neonBrandColor(brand) else Color.WHITE
}

private fun rgbColorDistance(a: Int, b: Int): Float {
    val dr = Color.red(a) - Color.red(b); val dg = Color.green(a) - Color.green(b); val db = Color.blue(a) - Color.blue(b)
    return kotlin.math.sqrt((dr * dr + dg * dg + db * db).toFloat())
}
/** Extract a detached, logo-only working bitmap without letting pack processing recycle OEM-owned pixels. */
internal fun installedArtworkForNeon(context: Context, drawable: Drawable): Bitmap {
    // Read color from the source art itself. The previous WHITE-pack extraction intentionally
    // removes color, which made red/green brands incorrectly fall back to shared mapping hues.
    val adaptive = android.os.Build.VERSION.SDK_INT >= 26 && drawable is AdaptiveIconDrawable
    val rawDrawable = if (adaptive) drawable.foreground else drawable
    val rendered = rawDrawable.toBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val detached = rendered.copy(Bitmap.Config.ARGB_8888, true)
        ?: Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(rendered, null, RectF(0f, 0f, 128f, 128f), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
    if (rendered !== detached && rendered !== (rawDrawable as? android.graphics.drawable.BitmapDrawable)?.bitmap) rendered.recycle()
    if (adaptive) return detached
    val cutout = stripDarkNeonEdgeBackground(detached)
    if (cutout !== detached) detached.recycle()
    return cutout
}

internal fun dominantInstalledNeonTone(source: Bitmap): Int? {
    val pixels = IntArray(source.width * source.height)
    source.getPixels(pixels, 0, source.width, 0, 0, source.width, source.height)
    var visible = 0
    var chromatic = 0
    for (color in pixels) if (Color.alpha(color) > 48) {
        visible++
        if (isChromatic(color)) chromatic++
    }
    if (chromatic < maxOf(24, (visible * 0.035f).toInt())) return null
    // Estimate tone from colored logo pixels only; neutral adaptive plate/shadow must not bias hue.
    val hueHistogram = FloatArray(360)
    val saturationHistogram = FloatArray(360)
    for (color in pixels) if (Color.alpha(color) > 64 && isChromatic(color)) {
        val hsv = FloatArray(3); Color.colorToHSV(color, hsv)
        val hue = hsv[0].toInt().coerceIn(0,359)
        val weight = hsv[1] * (0.25f + hsv[2])
        hueHistogram[hue] += weight
        saturationHistogram[hue] += hsv[1]
    }
    val hue = hueHistogram.indices.maxByOrNull { hueHistogram[it] } ?: return null
    return hslNeon(hue.toFloat())
}

private data class NeonTone(val color:Int,val outline:Boolean)
private fun neonTone(source:Bitmap,preferred:Int?):NeonTone {
    val px=IntArray(source.width*source.height); source.getPixels(px,0,source.width,0,0,source.width,source.height)
    var chromatic=0; var light=0; var dark=0; var visible=0
    val hist=FloatArray(360)
    for(c in px) if(Color.alpha(c)>48) {
        visible++
        if(isChromatic(c)) { chromatic++; val hsv=FloatArray(3);Color.colorToHSV(c,hsv);hist[hsv[0].toInt().coerceIn(0,359)]+=hsv[1]*(0.35f+hsv[2]) }
        else { val v=(Color.red(c)+Color.green(c)+Color.blue(c))/3; if(v>190)light++ else if(v<72)dark++ }
    }
    // A real black/white mark must not inherit a chromatic table default: give it the
    // requested white edge and preserve the dark center instead of hiding it on the tile.
    if(chromatic < maxOf(8,(visible*.03f).toInt()) && dark>maxOf(8,light)) return NeonTone(Color.BLACK,true)
    if(preferred!=null) {
        if(isChromatic(preferred)) return NeonTone(neonBrandColor(preferred),false)
        val v=(Color.red(preferred)+Color.green(preferred)+Color.blue(preferred))/3
        return if(v>=188) NeonTone(Color.WHITE,false) else NeonTone(Color.BLACK,true)
    }
    val hue=hist.indices.maxByOrNull{hist[it]}
    if(hue!=null&&hist[hue]>0f)return NeonTone(hslNeon(hue.toFloat()),false)
    return if(light>dark||visible==0)NeonTone(Color.WHITE,false)else NeonTone(Color.BLACK,true)
}
private fun hasUsefulLogoSilhouette(source:Bitmap):Boolean {
    if(source.width<=0||source.height<=0)return false
    val px=IntArray(source.width*source.height);source.getPixels(px,0,source.width,0,0,source.width,source.height)
    val visible=px.count{Color.alpha(it)>28};if(visible<=px.size*.025f||visible>=px.size*.82f)return false
    var l=source.width;var r=-1;var t=source.height;var b=-1
    for(i in px.indices)if(Color.alpha(px[i])>28){val x=i%source.width;val y=i/source.width;l=minOf(l,x);r=maxOf(r,x);t=minOf(t,y);b=maxOf(b,y)}
    val bw=r-l+1;val bh=b-t+1
    if(bw>0&&bh>0&&bw*bh>px.size*.12f){var rows=0;var cols=0
        for(y in t..b){var a=source.width;var z=-1;for(x in l..r)if(Color.alpha(px[y*source.width+x])>28){a=minOf(a,x);z=maxOf(z,x)};if(z>=a&&z-a+1>=bw*.90f)rows++}
        for(x in l..r){var a=source.height;var z=-1;for(y in t..b)if(Color.alpha(px[y*source.width+x])>28){a=minOf(a,y);z=maxOf(z,y)};if(z>=a&&z-a+1>=bh*.90f)cols++}
        if(rows>=bh*.85f&&cols>=bw*.85f)return false
    }
    val bins=HashSet<Int>();for(c in px)if(Color.alpha(c)>28){bins+=((Color.red(c) shr 4) shl 8) or ((Color.green(c) shr 4) shl 4) or (Color.blue(c) shr 4);if(bins.size>900)return false}
    return true
}
private fun croppedMask(source:Bitmap):Bitmap? {
    val px=IntArray(source.width*source.height);source.getPixels(px,0,source.width,0,0,source.width,source.height)
    var l=source.width;var t=source.height;var r=-1;var b=-1
    for(i in px.indices)if(Color.alpha(px[i])>8){val x=i%source.width;val y=i/source.width;l=minOf(l,x);t=minOf(t,y);r=maxOf(r,x);b=maxOf(b,y)}
    if(r<l||b<t)return null
    val w=r-l+1;val h=b-t+1;val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);val dst=IntArray(w*h)
    for(y in 0 until h)for(x in 0 until w){val a=Color.alpha(px[(t+y)*source.width+l+x]);dst[y*w+x]=Color.argb(a,255,255,255)}
    out.setPixels(dst,0,w,0,0,w,h);return out
}
private fun dilateMask(source:Bitmap,radius:Int):Bitmap {
    val w=source.width;val h=source.height;val src=IntArray(w*h);source.getPixels(src,0,w,0,0,w,h);val dst=IntArray(src.size)
    for(y in 0 until h)for(x in 0 until w){var a=0;for(dy in -radius..radius)for(dx in -radius..radius)if(dx*dx+dy*dy<=radius*radius){val xx=x+dx;val yy=y+dy;if(xx in 0 until w&&yy in 0 until h)a=maxOf(a,Color.alpha(src[yy*w+xx]))};dst[y*w+x]=Color.argb(a,255,255,255)}
    return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also{it.setPixels(dst,0,w,0,0,w,h)}
}
private fun drawSolidMask(canvas:Canvas,mask:Bitmap,color:Int,boxFraction:Float){
    val box=TILE_SIZE*boxFraction;val scale=minOf(box/mask.width,box/mask.height);val w=mask.width*scale;val h=mask.height*scale
    val dst=RectF((TILE_SIZE-w)/2f,(TILE_SIZE-h)/2f,(TILE_SIZE+w)/2f,(TILE_SIZE+h)/2f)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{colorFilter=PorterDuffColorFilter(color,PorterDuff.Mode.SRC_IN)}
    canvas.drawBitmap(mask,null,dst,paint)
}
internal fun renderDarkNeonSilhouette(source:Bitmap,preferredColor:Int?,appLabel:String):ImageBitmap{
    val out=Bitmap.createBitmap(TILE_SIZE,TILE_SIZE,Bitmap.Config.ARGB_8888);val canvas=Canvas(out);drawTile(canvas,EmbeddedIconStyle.DARK_GLASS)
    val mask=croppedMask(source);if(mask==null||!hasUsefulLogoSilhouette(source)){drawNeonInitial(canvas,appLabel,neonTone(source,preferredColor).let{if(it.outline)0xFF37E9FF.toInt() else it.color});mask?.recycle();return out.asImageBitmap()}
    val tone=neonTone(source,preferredColor)
    if(tone.outline){val expanded=dilateMask(mask,(minOf(mask.width,mask.height)*.024f).toInt().coerceAtLeast(2));drawSolidMask(canvas,expanded,Color.WHITE,mappedGlyphBoxFraction(EmbeddedIconStyle.DARK_GLASS));expanded.recycle()}
    drawSolidMask(canvas,mask,tone.color,mappedGlyphBoxFraction(EmbeddedIconStyle.DARK_GLASS));mask.recycle();return out.asImageBitmap()
}
private fun drawNeonInitial(canvas:Canvas,label:String,color:Int){
    val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply{this.color=color;textAlign=Paint.Align.CENTER;typeface=android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD)}
    paint.textSize=112f;val fm=paint.fontMetrics;canvas.drawText(label.trim().firstOrNull()?.uppercaseChar()?.toString()?:"?",TILE_SIZE/2f,TILE_SIZE/2f-(fm.ascent+fm.descent)/2f,paint)
}
private fun darkPackForeground(context:Context,drawable:Drawable):Bitmap{
    val isAdaptive = android.os.Build.VERSION.SDK_INT>=26 && drawable is AdaptiveIconDrawable
    val foreground=if(isAdaptive) drawable.foreground?.constantState?.newDrawable(context.resources)?.mutate()?:drawable.foreground?:drawable else drawable.constantState?.newDrawable(context.resources)?.mutate()?:drawable
    val rendered=foreground.toBitmap(TILE_SIZE,TILE_SIZE,Bitmap.Config.ARGB_8888)
    // Drawable.toBitmap may return a BitmapDrawable's original bitmap; never recycle caller-owned input.
    val raw=rendered.copy(Bitmap.Config.ARGB_8888,true) ?: Bitmap.createBitmap(TILE_SIZE,TILE_SIZE,Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawBitmap(rendered,null,RectF(0f,0f,TILE_SIZE.toFloat(),TILE_SIZE.toFloat()),Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }
    if(rendered!==raw && rendered!==((foreground as? android.graphics.drawable.BitmapDrawable)?.bitmap)) rendered.recycle()
    if(isAdaptive)return raw
    val cut=stripDarkNeonEdgeBackground(raw);if(cut!==raw)raw.recycle();return cut
}
private fun renderDarkNeonFallback(context:Context,drawable:Drawable,preferred:Int?,label:String):ImageBitmap{
    val fg=darkPackForeground(context,drawable);val out=if(hasUsefulLogoSilhouette(fg))renderDarkNeonSilhouette(fg,preferred,label) else {
        val tile=Bitmap.createBitmap(TILE_SIZE,TILE_SIZE,Bitmap.Config.ARGB_8888);val canvas=Canvas(tile);drawTile(canvas,EmbeddedIconStyle.DARK_GLASS)
        val tone=neonTone(fg,preferred);drawNeonInitial(canvas,label,if(tone.outline)0xFF37E9FF.toInt() else tone.color);tile.asImageBitmap()
    };fg.recycle();return out
}
internal fun stripDarkNeonEdgeBackground(source:Bitmap):Bitmap{
    val w=source.width;val h=source.height;if(w<=0||h<=0)return source
    val copy=source.copy(Bitmap.Config.ARGB_8888,true)?:return source;val px=IntArray(w*h);copy.getPixels(px,0,w,0,0,w,h);val counts=HashMap<Int,Int>()
    val sx=(w/24).coerceAtLeast(1);val sy=(h/24).coerceAtLeast(1)
    fun sample(x:Int,y:Int){val c=px[y*w+x];if(Color.alpha(c)>110){val bin=(Color.red(c) shr 5 shl 10) or (Color.green(c) shr 5 shl 5) or (Color.blue(c) shr 5);counts[bin]=(counts[bin]?:0)+1}}
    for(x in 0 until w step sx){sample(x,0);sample(x,h-1)};for(y in 0 until h step sy){sample(0,y);sample(w-1,y)}
    val bg=counts.entries.sortedByDescending{it.value}.take(8).map{(bin,_)->Color.rgb(((bin shr 10 and 31)*32+16),((bin shr 5 and 31)*32+16),((bin and 31)*32+16))};if(bg.isEmpty())return copy
    fun near(a:Int,b:Int)=Color.alpha(a)>72&&kotlin.math.abs(Color.red(a)-Color.red(b))+kotlin.math.abs(Color.green(a)-Color.green(b))+kotlin.math.abs(Color.blue(a)-Color.blue(b))<=54
    val seen=BooleanArray(px.size);val q=ArrayDeque<Int>();fun seed(i:Int){if(!seen[i]&&bg.any{near(px[i],it)}){seen[i]=true;q.add(i)}}
    for(x in 0 until w){seed(x);seed((h-1)*w+x)};for(y in 1 until h-1){seed(y*w);seed(y*w+w-1)}
    while(q.isNotEmpty()){val i=q.removeFirst();px[i]=Color.TRANSPARENT;val x=i%w;val y=i/w;fun visit(n:Int){if(!seen[n]&&bg.any{near(px[n],it)}){seen[n]=true;q.add(n)}};if(x>0)visit(i-1);if(x<w-1)visit(i+1);if(y>0)visit(i-w);if(y<h-1)visit(i+w)}
    copy.setPixels(px,0,w,0,0,w,h);return copy
}

/** Draws the pack tile and the mapped glyph (192x192 ARGB bitmap). */
internal fun renderMappedBitmap(style: EmbeddedIconStyle, glyph: Bitmap, tintWhite: Boolean, tintColor: Int = Color.WHITE): ImageBitmap {
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawTile(canvas, style)
    val boxFraction = mappedGlyphBoxFraction(style)
    drawGlyph(canvas, style, glyph, boxFraction, tintWhite, tintColor)
    return out.asImageBitmap()
}

internal fun mappedGlyphBoxFraction(style: EmbeddedIconStyle): Float = when (style) {
    EmbeddedIconStyle.WHITE_FLAT -> 0.70f
    EmbeddedIconStyle.GEOMETRIC -> 0.60f
    EmbeddedIconStyle.DARK_GLASS -> 0.82f
    EmbeddedIconStyle.COLOR_FONDO -> 0.78f
    EmbeddedIconStyle.SOFT_SQUIRCLE, EmbeddedIconStyle.WHITE_GLASS -> 0.80f
    EmbeddedIconStyle.ENAMEL_BLUE -> 0.68f
    else -> 0.66f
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
            // Glossy black raised tile from the reference; each original Android mark is mounted above it.
            canvas.drawRoundRect(RectF(5f, 8f, 187f, 190f), radius, radius,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB0000000.toInt() })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size,
                    intArrayOf(0xFF28282E.toInt(), 0xFF111116.toInt(), 0xFF050507.toInt()),
                    floatArrayOf(0f, 0.48f, 1f), Shader.TileMode.CLAMP)
            })
            val clip = Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) }
            val save = canvas.save(); canvas.clipPath(clip)
            canvas.drawRect(RectF(0f, 0f, size, size * 0.44f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, size * 0.44f,
                    intArrayOf(0x42FFFFFF, 0x16FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP)
            })
            canvas.restoreToCount(save)
            canvas.drawRoundRect(RectF(1.5f, 1.5f, 190.5f, 190.5f), radius * 0.97f, radius * 0.97f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x547E8791; this.style = Paint.Style.STROKE; strokeWidth = 2.2f })
            canvas.drawRoundRect(RectF(5f, 5f, 187f, 187f), radius * 0.91f, radius * 0.91f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF; this.style = Paint.Style.STROKE; strokeWidth = 1f })
        }
        EmbeddedIconStyle.LIQUID_GLASS -> {
            // Milky, near-clear pearl glass with a thick luminous bevel, like the user reference.
            canvas.drawRoundRect(RectF(6f, 9f, 186f, 190f), radius, radius,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x526B7280 })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size,
                    intArrayOf(0xFFF9FCFF.toInt(), 0xFFE8F0F5.toInt(), 0xFFD1DCE5.toInt(), 0xFFF5F8FA.toInt()),
                    floatArrayOf(0f, 0.44f, 0.78f, 1f), Shader.TileMode.CLAMP)
            })
            val glassClip = Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) }
            val save = canvas.save(); canvas.clipPath(glassClip)
            canvas.drawRect(RectF(0f, 0f, size, size * 0.58f), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, size * 0.58f,
                    intArrayOf(0xAFFFFFFF.toInt(), 0x55FFFFFF, 0x10FFFFFF, 0x00FFFFFF),
                    floatArrayOf(0f, 0.22f, 0.58f, 1f), Shader.TileMode.CLAMP)
            })
            canvas.drawRoundRect(RectF(17f, 10f, 146f, 18f), 4f, 4f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x9CFFFFFF.toInt() })
            canvas.drawRoundRect(RectF(24f, 23f, 105f, 27f), 2f, 2f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x50FFFFFF })
            canvas.drawRect(RectF(0f, size * 0.86f, size, size), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, size * 0.86f, 0f, size,
                    0x00FFFFFF, 0x55B8C9D8, Shader.TileMode.CLAMP)
            })
            canvas.restoreToCount(save)
            canvas.drawRoundRect(RectF(2f, 2f, size - 2f, size - 2f), radius * 0.97f, radius * 0.97f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xF2FFFFFF.toInt(); this.style = Paint.Style.STROKE; strokeWidth = 2.8f })
            canvas.drawRoundRect(RectF(6f, 6f, size - 6f, size - 6f), radius * 0.86f, radius * 0.86f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x667F98AA; this.style = Paint.Style.STROKE; strokeWidth = 1.4f })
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
            // Pack 6 has a rounded blue tile; the icon itself stays the pack's mapped glyph.
            canvas.drawRoundRect(RectF(5f, 8f, 187f, 190f), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x590A1B35 })
            canvas.drawRoundRect(bounds, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size, size, 0xFF3D5F9E.toInt(), 0xFF142D62.toInt(), Shader.TileMode.CLAMP)
            })
            canvas.drawRoundRect(RectF(2f, 2f, size - 2f, size - 2f), radius * 0.96f, radius * 0.96f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x663C5E9D; this.style = Paint.Style.STROKE; strokeWidth = stroke2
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

private fun drawGlyph(canvas: Canvas, style: EmbeddedIconStyle, glyph: Bitmap, boxFraction: Float, tintWhite: Boolean, tintColor: Int = Color.WHITE) {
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
    if (tintWhite) paint.colorFilter = PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
    canvas.drawBitmap(glyph, source, dst, paint)
}

/** Fallback for packages without a bundled icon: restyle the app's own artwork inside the pack, never mixing a raw color tile into a monochrome pack. */
private fun renderFallbackOwnArtwork(context: Context, original: Drawable, style: EmbeddedIconStyle): ImageBitmap {
    if (style == EmbeddedIconStyle.DARK_GLASS) return renderDarkNeonFallback(context, original, null, "N")
    val source: Drawable = if (original is BitmapDrawable && original.bitmap != null) {
        BitmapDrawable(context.resources, original.bitmap.copy(Bitmap.Config.ARGB_8888, true))
    } else original.constantState?.newDrawable(context.resources)?.mutate() ?: original.mutate()
    val rawArtwork = iconArtworkBitmap(source, IconTheme.GLASS_WHITE)
    val artwork = stripFlatEdgeBackground(rawArtwork)
    if (rawArtwork !== artwork) rawArtwork.recycle()
    val out = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    drawTile(canvas, style)
    if (style in MONOCHROME_PACKS) {
        val glyph = extractMonochromeGlyph(artwork)
        if (glyph != null) {
            val box = if (style == EmbeddedIconStyle.WHITE_FLAT) 0.62f else if (style == EmbeddedIconStyle.GEOMETRIC) 0.5f else 0.62f
            drawGlyph(canvas, style, glyph, box, tintWhite = false)
            glyph.recycle()
        }
        artwork.recycle()
        return out.asImageBitmap()
    }
    if (isFullBleedArtwork(artwork)) {
        val clip = Path().apply { addRoundRect(RectF(0f, 0f, TILE_SIZE.toFloat(), TILE_SIZE.toFloat()), TILE_SIZE * 0.25f, TILE_SIZE * 0.25f, Path.Direction.CW) }
        val save = canvas.save(); canvas.clipPath(clip)
        canvas.drawBitmap(artwork, null, RectF(0f, 0f, TILE_SIZE.toFloat(), TILE_SIZE.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restoreToCount(save)
    } else {
        drawGlyph(canvas, style, artwork, if (style == EmbeddedIconStyle.COLOR_FONDO) 0.78f else 0.58f, tintWhite = false)
    }
    artwork.recycle()
    return out.asImageBitmap()
}

/** Removes a flat or gradient tile background connected to the outer edge, keeping enclosed logo details. */
private fun stripFlatEdgeBackground(source: Bitmap): Bitmap {
    val w = source.width; val h = source.height
    if (w <= 0 || h <= 0) return source
    val copy = source.copy(Bitmap.Config.ARGB_8888, true) ?: return source
    val pixels = IntArray(w * h)
    copy.getPixels(pixels, 0, w, 0, 0, w, h)
    val corners = listOf(0 to 0, w - 1 to 0, 0 to h - 1, w - 1 to h - 1)
        .map { (x, y) -> pixels[y * w + x] }.filter { Color.alpha(it) > 100 }
    if (corners.isEmpty()) return copy
    // A flat app tile has a single edge color. Multicolor/full-bleed OEM art can have different
    // corner colors; never flood-remove all of those connected brand regions as a background.
    fun rgbDistance(a: Int, b: Int): Int = kotlin.math.abs(Color.red(a) - Color.red(b)) +
        kotlin.math.abs(Color.green(a) - Color.green(b)) + kotlin.math.abs(Color.blue(a) - Color.blue(b))
    if (corners.any { corner -> corners.any { rgbDistance(corner, it) > 72 } }) return copy
    fun near(a: Int, b: Int): Boolean = Color.alpha(a) > 80 &&
        kotlin.math.abs(Color.red(a) - Color.red(b)) + kotlin.math.abs(Color.green(a) - Color.green(b)) + kotlin.math.abs(Color.blue(a) - Color.blue(b)) <= 72
    val visited = BooleanArray(pixels.size)
    val queue = ArrayDeque<Int>()
    fun seed(i: Int) {
        if (visited[i]) return
        if (corners.any { near(pixels[i], it) }) { visited[i] = true; queue.add(i) }
    }
    for (x in 0 until w) { seed(x); seed((h - 1) * w + x) }
    for (y in 1 until h - 1) { seed(y * w); seed(y * w + w - 1) }
    while (queue.isNotEmpty()) {
        val i = queue.removeFirst()
        pixels[i] = Color.TRANSPARENT
        val x = i % w; val y = i / w
        fun visit(n: Int) {
            if (visited[n]) return
            if (corners.any { near(pixels[n], it) }) { visited[n] = true; queue.add(n) }
        }
        if (x > 0) visit(i - 1); if (x < w - 1) visit(i + 1)
        if (y > 0) visit(i - w); if (y < h - 1) visit(i + w)
    }
    copy.setPixels(pixels, 0, w, 0, 0, w, h)
    return copy
}

private fun extractMonochromeGlyph(artwork: Bitmap): Bitmap? =
    monochromeSilhouette(artwork, Color.WHITE) ?: monochromeDetail(artwork, Color.WHITE)

private fun isFullBleedArtwork(bitmap: Bitmap): Boolean {
    val w = bitmap.width; val h = bitmap.height
    if (w <= 0 || h <= 0) return false
    val pixels = IntArray(w * h); bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val opaque = pixels.count { Color.alpha(it) > 200 }
    if (opaque < pixels.size * 0.82f) return false
    var border = 0; var borderOpaque = 0
    fun count(x: Int, y: Int) { border++; if (Color.alpha(pixels[y * w + x]) > 200) borderOpaque++ }
    for (x in 0 until w) { count(x, 0); count(x, h - 1) }
    for (y in 1 until h - 1) { count(0, y); count(w - 1, y) }
    return borderOpaque > border * 0.5f
}

/** For photos or gradients that cannot be cut out: white edge lines of the app's own artwork. */
private fun monochromeDetail(source: Bitmap, color: Int): Bitmap? {
    val w = source.width; val h = source.height
    if (w < 3 || h < 3) return null
    val pixels = IntArray(w * h); source.getPixels(pixels, 0, w, 0, 0, w, h)
    val lum = FloatArray(w * h)
    for (i in pixels.indices) {
        val c = pixels[i]; val a = Color.alpha(c) / 255f
        lum[i] = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) * a
    }
    val out = IntArray(w * h)
    var count = 0
    for (y in 1 until h - 1) for (x in 1 until w - 1) {
        val i = y * w + x
        val gx = lum[i + 1] - lum[i - 1]
        val gy = lum[i + w] - lum[i - w]
        if (kotlin.math.sqrt(gx * gx + gy * gy) > 42f) { out[i] = color; count++ }
    }
    if (count < 24) return null
    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bitmap.setPixels(out, 0, w, 0, 0, w, h)
    return bitmap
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
