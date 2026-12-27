package com.nexo.launcher

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

const val DEFAULT_QUOTE = "Lo simple también es hermoso"

private fun prefs(ctx: Context) = ctx.getSharedPreferences("nexo", Context.MODE_PRIVATE)

fun savedCity(ctx: Context): String = prefs(ctx).getString("city", "") ?: ""
fun saveCity(ctx: Context, v: String) = prefs(ctx).edit().putString("city", v).apply()

fun savedQuote(ctx: Context): String = prefs(ctx).getString("quote", DEFAULT_QUOTE) ?: DEFAULT_QUOTE
fun saveQuote(ctx: Context, v: String) = prefs(ctx).edit().putString("quote", v).apply()

fun savePhoto(ctx: Context, uri: String) = prefs(ctx).edit().putString("photo", uri).remove("photo_backup_b64").apply()

fun loadCardPhoto(ctx: Context): ImageBitmap? {
    val p = prefs(ctx)
    val s = p.getString("photo", null)
    val fromUri = s?.let { uriText -> runCatching {
        val uri = Uri.parse(uriText)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxDimension = 1024
        var sample = 1
        while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }?.asImageBitmap()
    }.getOrNull() }
    return fromUri ?: p.getString("photo_backup_b64", null)?.takeIf { it.length <= 16_777_216 }?.let { encoded -> runCatching {
        val bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val maxDimension = 1024
        var sample = 1
        while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }.getOrNull() }
}
