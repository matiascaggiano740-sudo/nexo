package com.nexo.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

enum class IconTheme(val key: String, val title: String) {
    ORIGINAL("original", "Sistema"),
    GLASS_WHITE("glass_white", "Vidrio Blanco"),
    GLASS_DARK("glass_dark", "Vidrio Negro"),
    ENAMEL_BLUE("enamel_blue", "Esmalte Azul");

    companion object {
        fun fromKey(key: String?): IconTheme = entries.firstOrNull { it.key == key } ?: ORIGINAL
    }
}

/** Every user-provided artwork file bundled for a pack. */
internal fun bundledIconAssets(theme: IconTheme): IntArray = when (theme) {
    IconTheme.ORIGINAL -> intArrayOf()
    IconTheme.ENAMEL_BLUE -> intArrayOf()
    IconTheme.GLASS_WHITE -> intArrayOf(
        R.drawable.icon_glass_white_phone,
        R.drawable.icon_glass_white_translate,
        R.drawable.icon_glass_white_messages,
        R.drawable.icon_glass_white_camera,
        R.drawable.icon_glass_white_contacts,
        R.drawable.icon_glass_white_chrome,
        R.drawable.icon_glass_white_wallet,
        R.drawable.icon_glass_white_clock,
        R.drawable.icon_glass_white_whatsapp,
        R.drawable.icon_glass_white_spotify,
        R.drawable.icon_glass_white_instagram,
        R.drawable.icon_glass_white_facebook,
        R.drawable.icon_glass_white_messenger,
        R.drawable.icon_glass_white_tiktok,
        R.drawable.icon_glass_white_gmail,
        R.drawable.icon_glass_white_maps,
        R.drawable.icon_glass_white_youtube,
        R.drawable.icon_glass_white_gallery,
        R.drawable.icon_glass_white_settings,
        R.drawable.icon_glass_white_calendar
    )
    IconTheme.GLASS_DARK -> intArrayOf(
        R.drawable.icon_glass_dark_phone,
        R.drawable.icon_glass_dark_browser,
        R.drawable.icon_glass_dark_camera,
        R.drawable.icon_glass_dark_music,
        R.drawable.icon_glass_dark_photos,
        R.drawable.icon_glass_dark_netflix,
        R.drawable.icon_glass_dark_spotify,
        R.drawable.icon_glass_dark_instagram,
        R.drawable.icon_glass_dark_whatsapp,
        R.drawable.icon_glass_dark_lightroom,
        R.drawable.icon_glass_dark_translate,
        R.drawable.icon_glass_dark_messages,
        R.drawable.icon_glass_dark_contacts,
        R.drawable.icon_glass_dark_chrome,
        R.drawable.icon_glass_dark_wallet,
        R.drawable.icon_glass_dark_clock,
        R.drawable.icon_glass_dark_facebook,
        R.drawable.icon_glass_dark_messenger,
        R.drawable.icon_glass_dark_tiktok,
        R.drawable.icon_glass_dark_gmail,
        R.drawable.icon_glass_dark_maps,
        R.drawable.icon_glass_dark_youtube,
        R.drawable.icon_glass_dark_gallery,
        R.drawable.icon_glass_dark_settings,
        R.drawable.icon_glass_dark_calendar
    )
}

fun savedIconTheme(context: Context): IconTheme {
    val prefs = context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE)
    val saved = prefs.getString("theme", "original")
    if (IconThemeMigration.migrateRetiredPack(prefs)) return IconTheme.GLASS_WHITE
    return IconTheme.fromKey(saved)
}


/** Decode the bundled original JPEG near launcher icon resolution, avoiding full-size bitmap allocations. */
fun decodeThemeIcon(context: Context, resourceId: Int): ImageBitmap? = runCatching {
    val options = BitmapFactory.Options().apply { inSampleSize = 4 }
    BitmapFactory.decodeResource(context.resources, resourceId, options)?.asImageBitmap()
}.getOrNull()

/** Use the foreground artwork, not the stock tile, for adaptive app icons in the generated packs. */
internal fun iconArtworkBitmap(drawable: Drawable, theme: IconTheme): Bitmap =
    if ((theme == IconTheme.GLASS_DARK || theme == IconTheme.ENAMEL_BLUE) && drawable is AdaptiveIconDrawable) {
        drawable.foreground.toBitmap(128, 128, Bitmap.Config.ARGB_8888)
    } else drawable.toBitmap(128, 128, Bitmap.Config.ARGB_8888)


/** Vidrio Negro: exact shared black-glass tile, original logo shape, neon color treatment and soft colored glow. */
private fun neonGlassDarkIcon(original: Bitmap): ImageBitmap {
    val size = 256
    val tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(tile)
    val full = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
    val radius = size * (225f / 1000f)
    val clipPath = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
    canvas.drawRoundRect(full, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, size.toFloat(), Color.rgb(10,10,10), Color.rgb(26,26,26), android.graphics.Shader.TileMode.CLAMP)
    })
    canvas.save(); canvas.clipPath(clipPath)
    canvas.drawRect(0f, 0f, size.toFloat(), size * 0.48f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, size * 0.48f,
            intArrayOf(Color.argb(31,255,255,255), Color.argb(12,255,255,255), Color.TRANSPARENT),
            floatArrayOf(0f, 0.36f, 1f), android.graphics.Shader.TileMode.CLAMP)
    })
    val logoSize = size * 0.62f
    val inset = (size - logoSize) / 2f
    val rect = android.graphics.RectF(inset, inset, inset + logoSize, inset + logoSize)
    val source = Bitmap.createScaledBitmap(original, logoSize.toInt(), logoSize.toInt(), true)
    val neon = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val src = IntArray(source.width * source.height); source.getPixels(src, 0, source.width, 0, 0, source.width, source.height)
    for (i in src.indices) {
        val c = src[i]
        if (Color.alpha(c) == 0) continue
        val hsv = FloatArray(3); Color.colorToHSV(c, hsv)
        hsv[1] = (hsv[1] * 1.30f).coerceAtMost(1f)
        hsv[2] = (hsv[2] * 1.20f).coerceAtMost(1f)
        src[i] = Color.HSVToColor(Color.alpha(c), hsv)
    }
    neon.setPixels(src, 0, neon.width, 0, 0, neon.width, neon.height)
    source.recycle()
    val layer = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(layer).drawBitmap(neon, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val glow = boxBlur(layer, 3)
    canvas.drawBitmap(glow, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 153 })
    canvas.drawBitmap(layer, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    // A fine, low-opacity white keyline on the inner logo edge keeps the original silhouette legible.
    val px = IntArray(size * size); layer.getPixels(px, 0, size, 0, 0, size, size)
    val edged = px.copyOf()
    for (y in 1 until size-1) for (x in 1 until size-1) {
        val idx=y*size+x
        if (Color.alpha(px[idx]) < 48) continue
        val edge = arrayOf(idx-1,idx+1,idx-size,idx+size,idx-size-1,idx-size+1,idx+size-1,idx+size+1).any { Color.alpha(px[it]) < 24 }
        if (edge) {
            val c=px[idx]; edged[idx]=Color.argb(Color.alpha(c), (Color.red(c)*0.80f+255*0.20f).toInt(), (Color.green(c)*0.80f+255*0.20f).toInt(), (Color.blue(c)*0.80f+255*0.20f).toInt())
        }
    }
    val outline=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888); outline.setPixels(edged,0,size,0,0,size,size)
    canvas.drawBitmap(outline,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)); canvas.restore()
    neon.recycle(); layer.recycle(); glow.recycle(); outline.recycle()
    return tile.asImageBitmap()
}

/** Small separable box blur; radius 3/256 equals about 12 px on the 1024 px design canvas. */
private fun boxBlur(input: Bitmap, radius: Int): Bitmap {
    val w=input.width; val h=input.height; val src=IntArray(w*h); input.getPixels(src,0,w,0,0,w,h)
    val tmp=IntArray(src.size); val out=IntArray(src.size)
    for(y in 0 until h) for(x in 0 until w) {
        var a=0;var r=0;var g=0;var b=0;var n=0
        for(k in (x-radius).coerceAtLeast(0)..(x+radius).coerceAtMost(w-1)){val c=src[y*w+k];a+=Color.alpha(c);r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);n++}
        tmp[y*w+x]=Color.argb(a/n,r/n,g/n,b/n)
    }
    for(y in 0 until h) for(x in 0 until w) {
        var a=0;var r=0;var g=0;var b=0;var n=0
        for(k in (y-radius).coerceAtLeast(0)..(y+radius).coerceAtMost(h-1)){val c=tmp[k*w+x];a+=Color.alpha(c);r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);n++}
        out[y*w+x]=Color.argb(a/n,r/n,g/n,b/n)
    }
    return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply{setPixels(out,0,w,0,0,w,h)}
}

/** Generated fallback in the same style, from the phone original. 128px, same as the bundled assets. */
fun fallbackThemedIcon(original: Bitmap, theme: IconTheme, seed: Long = 0L, preserveBrandColor: Boolean = false): ImageBitmap? {
    if (theme == IconTheme.ORIGINAL) return null
    val size = 128
    if (theme == IconTheme.GLASS_DARK) return runCatching { neonGlassDarkIcon(original) }.getOrNull()
    if (theme == IconTheme.ENAMEL_BLUE) return runCatching {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val full = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
        val radius = size * 0.29f
        canvas.drawRoundRect(full, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val iconSize = (size * 0.52f).toInt()
        val icon = Bitmap.createScaledBitmap(original, iconSize, iconSize, true)
        val iconLeft = (size - iconSize) / 2f
        val iconTop = (size - iconSize) / 2f
        val iconRect = android.graphics.RectF(iconLeft, iconTop, iconLeft + iconSize, iconTop + iconSize)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            setShadowLayer(2.5f, 0f, 1f, Color.argb(45, 25, 90, 180))
        }
        canvas.drawBitmap(icon, null, iconRect, shadow)
        val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (!preserveBrandColor) {
            iconPaint.colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(
                0.15f, 0.20f, 0.08f, 0f, 15f,
                0.12f, 0.38f, 0.16f, 0f, 60f,
                0.08f, 0.25f, 0.55f, 0f, 135f,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        canvas.drawBitmap(icon, null, iconRect, iconPaint)
        if (!preserveBrandColor) {
            canvas.save(); canvas.clipRect(iconRect)
            canvas.drawRoundRect(iconRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(iconLeft, iconTop, iconLeft, iconTop + iconSize,
                    intArrayOf(Color.argb(80, 255, 255, 255), Color.TRANSPARENT, Color.argb(45, 25, 90, 220)),
                    null, android.graphics.Shader.TileMode.CLAMP)
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_ATOP)
            })
            canvas.restore()
        }
        icon.recycle()
        canvas.drawRoundRect(full, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 1.1f; color = Color.argb(32, 40, 90, 150)
        })
        out.asImageBitmap()
    }.getOrNull()
    return runCatching {
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val dark = theme == IconTheme.GLASS_DARK
    val radius = size * (230f / 1024f)
    val full = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
    val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, size.toFloat(),
            if (dark) Color.rgb(42, 42, 46) else Color.WHITE,
            if (dark) Color.rgb(11, 11, 13) else Color.rgb(233, 238, 245),
            android.graphics.Shader.TileMode.CLAMP)
    }
    canvas.drawRoundRect(full, radius, radius, background)
    val clip = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
    canvas.save(); canvas.clipPath(clip)
    val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, size * 0.48f,
            Color.argb(if (dark) 31 else 102, 255, 255, 255), Color.TRANSPARENT,
            android.graphics.Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, size.toFloat(), size * 0.48f, sheen)
    val inset = size * 0.225f
    val icon = Bitmap.createScaledBitmap(original, (size - inset * 2).toInt(), (size - inset * 2).toInt(), true)
    val dst = android.graphics.RectF(inset, inset, size - inset, size - inset)
    canvas.drawBitmap(icon, null, dst, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        setShadowLayer(size * 0.018f, 0f, size * 0.008f, Color.argb(65, 0, 0, 0))
    })
    canvas.drawBitmap(icon, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    icon.recycle(); canvas.restore()
    canvas.drawRoundRect(full, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = if (dark) 1.2f else 2f
        color = Color.argb(if (dark) 26 else 153, 255, 255, 255)
    })
    out.asImageBitmap()
    }.getOrNull()
}

/** Last-resort active-pack treatment; it never returns the untouched system artwork. */
internal fun glassFallbackEmergency(theme: IconTheme): ImageBitmap {
    if (theme == IconTheme.ENAMEL_BLUE) {
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawRoundRect(android.graphics.RectF(0f, 0f, 128f, 128f), 36f, 36f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(45, 125, 220) }
        canvas.drawCircle(64f, 64f, 20f, glyph)
        return bitmap.asImageBitmap()
    }
    val dark = theme == IconTheme.GLASS_DARK
    val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) Color.rgb(22, 22, 25) else Color.rgb(238, 242, 247)
    }
    canvas.drawRoundRect(android.graphics.RectF(0f, 0f, 128f, 128f), 30f, 30f, fill)
    val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 2f
        color = if (dark) Color.argb(50, 255, 255, 255) else Color.argb(180, 255, 255, 255)
    }
    canvas.drawRoundRect(android.graphics.RectF(2f, 2f, 126f, 126f), 29f, 29f, border)
    return bitmap.asImageBitmap()
}

/** Exact Drive artwork first. Apps without an exact match use the generated fallback below, so none keep the POCO original. */
fun themedIconResource(theme: IconTheme, packageName: String): Int? = when (theme) {
    IconTheme.ORIGINAL -> null
    IconTheme.ENAMEL_BLUE -> null
    IconTheme.GLASS_WHITE -> when (packageName) {
        "com.google.android.dialer", "com.android.dialer", "com.miui.dialer" -> R.drawable.icon_glass_white_phone
        "com.google.android.apps.translate" -> R.drawable.icon_glass_white_translate
        "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging", "com.samsung.android.messaging" -> R.drawable.icon_glass_white_messages
        "com.android.camera", "com.miui.camera", "com.android.camera2", "com.google.android.GoogleCamera" -> R.drawable.icon_glass_white_camera
        "com.google.android.contacts", "com.android.contacts" -> R.drawable.icon_glass_white_contacts
        "com.android.chrome", "com.google.android.chrome" -> R.drawable.icon_glass_white_chrome
        "com.google.android.apps.walletnfcrel" -> R.drawable.icon_glass_white_wallet
        "com.google.android.deskclock", "com.android.deskclock" -> R.drawable.icon_glass_white_clock
        "com.whatsapp", "com.whatsapp.w4b" -> R.drawable.icon_glass_white_whatsapp
        "com.spotify.music" -> R.drawable.icon_glass_white_spotify
        "com.instagram.android" -> R.drawable.icon_glass_white_instagram
        "com.facebook.katana" -> R.drawable.icon_glass_white_facebook
        "com.facebook.orca" -> R.drawable.icon_glass_white_messenger
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> R.drawable.icon_glass_white_tiktok
        "com.google.android.gm" -> R.drawable.icon_glass_white_gmail
        "com.google.android.apps.maps" -> R.drawable.icon_glass_white_maps
        "com.google.android.youtube" -> R.drawable.icon_glass_white_youtube
        "com.miui.gallery", "com.google.android.apps.photos" -> R.drawable.icon_glass_white_gallery
        "com.android.settings" -> R.drawable.icon_glass_white_settings
        "com.google.android.calendar", "com.android.calendar" -> R.drawable.icon_glass_white_calendar
        else -> null
    }
    IconTheme.GLASS_DARK -> null // Always render the original package icon through the neon template.
}
