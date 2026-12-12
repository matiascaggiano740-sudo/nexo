package com.nexo.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.random.Random

enum class IconTheme(val key: String, val title: String) {
    ORIGINAL("original", "Sistema"),
    CRAYON("crayon", "Crayon"),
    LIQUID_GLASS("liquid", "Liquid Glass"),
    GLASS_WHITE("glass_white", "Vidrio Blanco"),
    GLASS_DARK("glass_dark", "Vidrio Oscuro");

    companion object {
        fun fromKey(key: String?): IconTheme = entries.firstOrNull { it.key == key } ?: ORIGINAL
    }
}

/** Every user-provided artwork file bundled for a pack. */
internal fun bundledIconAssets(theme: IconTheme): IntArray = when (theme) {
    IconTheme.ORIGINAL -> intArrayOf()
    IconTheme.CRAYON -> intArrayOf(
        R.drawable.icon_crayon_calendar,
        R.drawable.icon_crayon_camera,
        R.drawable.icon_crayon_contacts,
        R.drawable.icon_crayon_facebook,
        R.drawable.icon_liquid_photos,
        R.drawable.icon_crayon_gmail,
        R.drawable.icon_crayon_google,
        R.drawable.icon_crayon_keep,
        R.drawable.icon_crayon_meet,
        R.drawable.icon_crayon_message_bubble,
        R.drawable.icon_crayon_messenger,
        R.drawable.icon_crayon_phone,
        R.drawable.icon_crayon_settings,
        R.drawable.icon_crayon_spotify,
        R.drawable.icon_crayon_threads,
        R.drawable.icon_crayon_tiktok,
        R.drawable.icon_crayon_weather,
        R.drawable.icon_crayon_whatsapp
    )
    IconTheme.LIQUID_GLASS -> intArrayOf(
        R.drawable.icon_liquid_bible,
        R.drawable.icon_liquid_calculator,
        R.drawable.icon_liquid_calendar,
        R.drawable.icon_liquid_canva,
        R.drawable.icon_liquid_capcut,
        R.drawable.icon_liquid_chatgpt,
        R.drawable.icon_liquid_chrome,
        R.drawable.icon_liquid_contacts,
        R.drawable.icon_liquid_docs,
        R.drawable.icon_liquid_files,
        R.drawable.icon_liquid_gmail,
        R.drawable.icon_liquid_google,
        R.drawable.icon_liquid_instagram,
        R.drawable.icon_liquid_keep,
        R.drawable.icon_liquid_mail,
        R.drawable.icon_liquid_maps,
        R.drawable.icon_liquid_netflix,
        R.drawable.icon_liquid_phone,
        R.drawable.icon_crayon_gallery,
        R.drawable.icon_liquid_pinterest,
        R.drawable.icon_liquid_pinwheel,
        R.drawable.icon_liquid_play_store,
        R.drawable.icon_liquid_settings,
        R.drawable.icon_liquid_threads,
        R.drawable.icon_liquid_youtube
    )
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

fun savedIconTheme(context: Context): IconTheme = IconTheme.fromKey(
    context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).getString("theme", "original")
)


/** Decode the bundled original JPEG near launcher icon resolution, avoiding full-size bitmap allocations. */
fun decodeThemeIcon(context: Context, resourceId: Int): ImageBitmap? = runCatching {
    val options = BitmapFactory.Options().apply { inSampleSize = 4 }
    BitmapFactory.decodeResource(context.resources, resourceId, options)?.asImageBitmap()
}.getOrNull()

/** Generated fallback in the same style, from the phone original. 128px, same as the bundled assets. */
fun fallbackThemedIcon(original: Bitmap, theme: IconTheme, seed: Long = 0L): ImageBitmap? {
    if (theme == IconTheme.ORIGINAL) return null
    return runCatching {
        val size = 128
        if (theme == IconTheme.LIQUID_GLASS) {
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val full = RectF(0f, 0f, size.toFloat(), size.toFloat())
            val radius = size * 0.27f
            val clip = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
            canvas.save(); canvas.clipPath(clip)
            val frost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(),
                    Color.rgb(255, 255, 255), Color.rgb(222, 235, 244), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(full, frost)
            val random = Random(seed xor 0x4C49515549444CL)
            repeat(150) {
                val x = random.nextFloat() * size
                val y = random.nextFloat() * size
                val alpha = 8 + random.nextInt(18)
                val speck = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(alpha, 255, 255, 255) }
                canvas.drawCircle(x, y, 0.5f + random.nextFloat() * 1.8f, speck)
            }
            canvas.restore()
            canvas.drawRoundRect(full, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = 2.0f; color = Color.argb(190, 255, 255, 255)
            })
            val inset = size * 0.19f
            val icon = Bitmap.createScaledBitmap(original, (size - inset * 2).toInt(), (size - inset * 2).toInt(), true)
            val dst = RectF(inset, inset, size - inset, size - inset)
            val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { setShadowLayer(3.2f, 0f, 1.5f, Color.argb(50, 28, 47, 66)) }
            canvas.drawBitmap(icon, null, dst, shadow)
            canvas.drawBitmap(icon, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            icon.recycle()
            return@runCatching out.asImageBitmap()
        }
        if (theme == IconTheme.CRAYON) {
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val full = RectF(0f, 0f, size.toFloat(), size.toFloat())
            val radius = size * 0.26f
            val clip = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
            canvas.save(); canvas.clipPath(clip); canvas.drawColor(Color.rgb(255, 248, 232))
            val inset = size * 0.13f
            val icon = Bitmap.createScaledBitmap(original, (size - inset * 2).toInt(), (size - inset * 2).toInt(), true)
            val dst = RectF(inset, inset, size - inset, size - inset)
            canvas.drawBitmap(icon, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = 235 })
            val random = Random(seed xor 0x435241594F4EL)
            val colors = intArrayOf(Color.rgb(228, 89, 72), Color.rgb(244, 177, 63), Color.rgb(83, 163, 117), Color.rgb(76, 139, 205), Color.rgb(178, 103, 176))
            repeat(95) {
                val x = inset + random.nextFloat() * (size - 2 * inset)
                val y = inset + random.nextFloat() * (size - 2 * inset)
                val length = 3f + random.nextFloat() * 8f
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors[random.nextInt(colors.size)]; alpha = 28 + random.nextInt(48)
                    strokeWidth = 1.0f + random.nextFloat() * 1.4f; strokeCap = Paint.Cap.ROUND
                }
                canvas.drawLine(x, y, x + length, y + random.nextFloat() * 3f - 1.5f, paint)
            }
            canvas.restore(); icon.recycle()
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f; color = Color.argb(210, 74, 58, 45) }
            canvas.drawRoundRect(RectF(1f, 1f, size - 1f, size - 1f), radius, radius, border)
            val rough = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.2f; color = Color.argb(110, 173, 113, 73) }
            canvas.drawRoundRect(RectF(3f, 2f, size - 3f, size - 2f), radius * 0.96f, radius * 0.96f, rough)
            return@runCatching out.asImageBitmap()
        }
        if (theme == IconTheme.GLASS_WHITE || theme == IconTheme.GLASS_DARK) {
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val full = RectF(0f, 0f, size.toFloat(), size.toFloat())
            val radius = size * (230f / 1024f)
            val dark = theme == IconTheme.GLASS_DARK
            val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, size.toFloat(),
                    if (dark) Color.rgb(42, 42, 46) else Color.WHITE,
                    if (dark) Color.rgb(11, 11, 13) else Color.rgb(233, 238, 245), Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(full, radius, radius, background)
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE; strokeWidth = if (dark) 1.2f else 2.0f
                color = Color.argb(if (dark) 26 else 153, 255, 255, 255)
            }
            canvas.drawRoundRect(RectF(1f, 1f, size - 1f, size - 1f), radius, radius, border)
            val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, 0f, 0f, size * 0.42f,
                    Color.argb(if (dark) 31 else 102, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            }
            canvas.save(); canvas.clipPath(Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) })
            canvas.drawRect(0f, 0f, size.toFloat(), size * 0.48f, sheen); canvas.restore()
            val inset = size * 0.225f
            val icon = Bitmap.createScaledBitmap(original, (size - inset * 2).toInt(), (size - inset * 2).toInt(), true)
            val dst = RectF(inset, inset, size - inset, size - inset)
            val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { setShadowLayer(size * 0.018f, 0f, size * 0.008f, Color.argb(65, 0, 0, 0)) }
            canvas.drawBitmap(icon, null, dst, shadow)
            canvas.drawBitmap(icon, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            icon.recycle()
            return@runCatching out.asImageBitmap()
        }
        val scaled = Bitmap.createScaledBitmap(original, size, size, true)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = size * 0.26f
        val full = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val clip = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        if (theme == IconTheme.CRAYON) canvas.drawColor(Color.rgb(255, 254, 249))
        else {
            val bg = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, size.toFloat(), Color.rgb(255, 255, 255), Color.rgb(210, 226, 232), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(full, bg)
        }
        val inset = size * 0.08f
        canvas.drawBitmap(scaled, null, RectF(inset, inset, size - inset, size - inset), null)
        if (theme == IconTheme.CRAYON) {
            val paper = Paint().apply { color = Color.argb(28, 255, 248, 220); style = Paint.Style.FILL }
            canvas.drawRect(full, paper)
        } else {
            val highlight = Paint().apply {
                shader = LinearGradient(0f, 0f, 0f, size * 0.55f, Color.argb(110, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(full, highlight)
            val shade = Paint().apply {
                shader = LinearGradient(0f, size * 0.6f, 0f, size.toFloat(), Color.argb(0, 0, 0, 0), Color.argb(55, 0, 0, 0), Shader.TileMode.CLAMP)
            }
            canvas.drawRect(full, shade)
        }
        canvas.restore()
        if (theme == IconTheme.CRAYON) {
            val border = Paint().apply { style = Paint.Style.STROKE; strokeWidth = size * 0.025f; isAntiAlias = true; color = Color.argb(190, 60, 55, 50) }
            canvas.drawRoundRect(RectF(1f, 1f, size - 1f, size - 1f), radius, radius, border)
            val jitter = Random(seed).nextFloat() * 2f - 1f
            val second = Paint().apply { style = Paint.Style.STROKE; strokeWidth = size * 0.012f; isAntiAlias = true; color = Color.argb(120, 60, 55, 50) }
            canvas.drawRoundRect(RectF(3f + jitter, 2f, size - 2f + jitter, size - 3f), radius, radius, second)
        } else {
            val border = Paint().apply { style = Paint.Style.STROKE; strokeWidth = size * 0.025f; isAntiAlias = true; color = Color.argb(190, 255, 255, 255) }
            canvas.drawRoundRect(full, radius, radius, border)
            val inner = Paint().apply { style = Paint.Style.STROKE; strokeWidth = size * 0.008f; isAntiAlias = true; color = Color.argb(90, 255, 255, 255) }
            canvas.drawRoundRect(RectF(size * 0.05f, size * 0.05f, size * 0.95f, size * 0.95f), radius * 0.85f, radius * 0.85f, inner)
        }
        out.asImageBitmap()
    }.getOrNull()
}

/** Exact Drive artwork first. Apps without an exact match use the generated fallback below, so none keep the POCO original. */
fun themedIconResource(theme: IconTheme, packageName: String): Int? = when (theme) {
    IconTheme.ORIGINAL -> null
    IconTheme.CRAYON -> when (packageName) {
        "com.google.android.apps.photos", "com.miui.gallery" -> R.drawable.icon_liquid_photos
        "com.android.settings", "com.miui.securitycenter" -> R.drawable.icon_crayon_settings
        "com.google.android.keep" -> R.drawable.icon_crayon_keep
        "com.miui.weather2", "com.google.android.apps.weather" -> R.drawable.icon_crayon_weather
        "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging", "com.samsung.android.messaging" -> R.drawable.icon_crayon_message_bubble
        "com.whatsapp", "com.whatsapp.w4b" -> R.drawable.icon_crayon_whatsapp
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> R.drawable.icon_crayon_tiktok
        "com.google.android.googlequicksearchbox" -> R.drawable.icon_crayon_google
        "com.google.android.dialer", "com.android.dialer", "com.miui.dialer" -> R.drawable.icon_crayon_phone
        "com.spotify.music" -> R.drawable.icon_crayon_spotify
        "com.google.android.contacts", "com.android.contacts" -> R.drawable.icon_crayon_contacts
        "com.google.android.calendar", "com.android.calendar" -> R.drawable.icon_crayon_calendar
        "com.facebook.katana" -> R.drawable.icon_crayon_facebook
        "com.android.camera", "com.miui.camera", "com.android.camera2" -> R.drawable.icon_crayon_camera
        "com.facebook.orca" -> R.drawable.icon_crayon_messenger
        "com.google.android.apps.tachyon" -> R.drawable.icon_crayon_meet
        "com.google.android.gm" -> R.drawable.icon_crayon_gmail
        "com.instagram.barcelona" -> R.drawable.icon_crayon_threads
        else -> null
    }
    IconTheme.LIQUID_GLASS -> when (packageName) {
        "com.android.chrome" -> R.drawable.icon_liquid_chrome
        "com.openai.chatgpt" -> R.drawable.icon_liquid_chatgpt
        "com.google.android.googlequicksearchbox" -> R.drawable.icon_liquid_google
        "com.netflix.mediaclient" -> R.drawable.icon_liquid_netflix
        "com.android.settings" -> R.drawable.icon_liquid_settings
        "com.instagram.barcelona" -> R.drawable.icon_liquid_threads
        "com.google.android.apps.photos", "com.miui.gallery" -> R.drawable.icon_crayon_gallery
        "com.google.android.apps.docs" -> R.drawable.icon_liquid_docs
        "com.instagram.android" -> R.drawable.icon_liquid_instagram
        "com.pinterest" -> R.drawable.icon_liquid_pinterest
        "com.android.vending" -> R.drawable.icon_liquid_play_store
        "com.google.android.contacts", "com.android.contacts" -> R.drawable.icon_liquid_contacts
        "com.google.android.dialer", "com.android.dialer", "com.miui.dialer" -> R.drawable.icon_liquid_phone
        "com.canva.editor" -> R.drawable.icon_liquid_canva
        "com.google.android.youtube" -> R.drawable.icon_liquid_youtube
        "com.lemon.lvoverseas" -> R.drawable.icon_liquid_capcut
        "com.google.android.gm" -> R.drawable.icon_liquid_gmail
        "com.google.android.calendar" -> R.drawable.icon_liquid_calendar
        "com.google.android.calculator", "com.android.calculator2", "com.miui.calculator" -> R.drawable.icon_liquid_calculator
        "com.google.android.apps.nbu.files" -> R.drawable.icon_liquid_files
        "com.android.email", "com.miui.email" -> R.drawable.icon_liquid_mail
        "com.google.android.keep" -> R.drawable.icon_liquid_keep
        "com.google.android.apps.maps" -> R.drawable.icon_liquid_maps
        else -> null
    }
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
        "com.miui.gallery" -> R.drawable.icon_glass_white_gallery
        "com.android.settings" -> R.drawable.icon_glass_white_settings
        "com.google.android.calendar", "com.android.calendar" -> R.drawable.icon_glass_white_calendar
        else -> null
    }
    IconTheme.GLASS_DARK -> when (packageName) {
        "com.google.android.dialer", "com.android.dialer", "com.miui.dialer" -> R.drawable.icon_glass_dark_phone
        "com.android.chrome", "com.google.android.chrome" -> R.drawable.icon_glass_dark_chrome
        "com.android.camera", "com.miui.camera", "com.android.camera2", "com.google.android.GoogleCamera" -> R.drawable.icon_glass_dark_camera
        "com.google.android.apps.youtube.music" -> R.drawable.icon_glass_dark_music
        "com.miui.gallery", "com.google.android.apps.photos" -> R.drawable.icon_glass_dark_photos
        "com.netflix.mediaclient" -> R.drawable.icon_glass_dark_netflix
        "com.spotify.music" -> R.drawable.icon_glass_dark_spotify
        "com.instagram.android" -> R.drawable.icon_glass_dark_instagram
        "com.whatsapp", "com.whatsapp.w4b" -> R.drawable.icon_glass_dark_whatsapp
        "com.adobe.lrmobile" -> R.drawable.icon_glass_dark_lightroom
        "com.google.android.apps.translate" -> R.drawable.icon_glass_dark_translate
        "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging", "com.samsung.android.messaging" -> R.drawable.icon_glass_dark_messages
        "com.google.android.contacts", "com.android.contacts" -> R.drawable.icon_glass_dark_contacts
        "com.google.android.apps.walletnfcrel" -> R.drawable.icon_glass_dark_wallet
        "com.google.android.deskclock", "com.android.deskclock" -> R.drawable.icon_glass_dark_clock
        "com.facebook.katana" -> R.drawable.icon_glass_dark_facebook
        "com.facebook.orca" -> R.drawable.icon_glass_dark_messenger
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> R.drawable.icon_glass_dark_tiktok
        "com.google.android.gm" -> R.drawable.icon_glass_dark_gmail
        "com.google.android.apps.maps" -> R.drawable.icon_glass_dark_maps
        "com.google.android.youtube" -> R.drawable.icon_glass_dark_youtube
        "com.android.settings" -> R.drawable.icon_glass_dark_settings
        "com.google.android.calendar", "com.android.calendar" -> R.drawable.icon_glass_dark_calendar
        else -> null
    }
}
