package com.nexo.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap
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
    IconTheme.GLASS_WHITE -> intArrayOf() // Original app logo rendered on the shared white-glass tile.
    IconTheme.GLASS_DARK -> intArrayOf() // Every Vidrio Negro icon is generated from its app's original artwork.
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
internal fun iconArtworkBitmap(drawable: Drawable, theme: IconTheme): Bitmap {
    val glass = theme == IconTheme.GLASS_DARK || theme == IconTheme.GLASS_WHITE
    val adaptive = glass && drawable is AdaptiveIconDrawable
    val bitmap = if (adaptive) (drawable as AdaptiveIconDrawable).foreground.toBitmap(128,128,Bitmap.Config.ARGB_8888)
        else drawable.toBitmap(128,128,Bitmap.Config.ARGB_8888)
    if (!glass) return bitmap
    val original=bitmap.copy(Bitmap.Config.ARGB_8888,false)
    val originalCount=bitmap.alphaPixelCount()
    val originalColorCount=bitmap.colorPixelCount()
    removeUniformEdgeBackground(bitmap)
    val remaining=bitmap.alphaPixelCount()
    val remainingColorCount=bitmap.colorPixelCount()
    if(remaining<(originalCount*0.10f).toInt().coerceAtLeast(64) ||
        (originalColorCount>48 && remainingColorCount<(originalColorCount*0.55f).toInt())) { bitmap.recycle(); return original }
    original.recycle()
    val trimmed=if(adaptive) trimTransparentLogo(bitmap) else bitmap
    if(trimmed!==bitmap)bitmap.recycle()
    return trimmed
}

private fun Bitmap.colorPixelCount():Int {
    val p=IntArray(width*height);getPixels(p,0,width,0,0,width,height)
    return p.count { c -> if(Color.alpha(c)<80) false else {
        val mx=maxOf(Color.red(c),Color.green(c),Color.blue(c));val mn=minOf(Color.red(c),Color.green(c),Color.blue(c));mx-mn>28
    } }
}
private fun Bitmap.alphaPixelCount():Int { val p=IntArray(width*height);getPixels(p,0,width,0,0,width,height);return p.count{Color.alpha(it)>20} }

/** Remove a light/flat package tile only when it is connected to the outer edge; enclosed logo details stay intact. */
internal fun removeUniformEdgeBackground(bitmap: Bitmap, colorDistanceThreshold: Int = 42) {
    val w=bitmap.width;val h=bitmap.height
    val pixels=IntArray(w*h);bitmap.getPixels(pixels,0,w,0,0,w,h)
    val content=pixels.indices.filter{Color.alpha(pixels[it])>20}
    if(content.isEmpty())return
    var left=w;var top=h;var right=-1;var bottom=-1
    for(i in content){val x=i%w;val y=i/w;if(x<left)left=x;if(x>right)right=x;if(y<top)top=y;if(y>bottom)bottom=y}
    fun isBackground(c:Int):Boolean {
        if(Color.alpha(c)<165)return false
        val hi=maxOf(Color.red(c),Color.green(c),Color.blue(c));val lo=minOf(Color.red(c),Color.green(c),Color.blue(c))
        return hi>=212 && hi-lo<=54
    }
    fun near(a:Int,b:Int):Boolean = Color.alpha(a)>=100 && kotlin.math.abs(Color.red(a)-Color.red(b))+kotlin.math.abs(Color.green(a)-Color.green(b))+kotlin.math.abs(Color.blue(a)-Color.blue(b))<=colorDistanceThreshold
    val visited=BooleanArray(pixels.size);val q=java.util.ArrayDeque<Int>()
    fun seed(start:Int){if(start !in pixels.indices||visited[start]||!isBackground(pixels[start]))return;val base=pixels[start];q.add(start)
        while(q.isNotEmpty()){val i=q.removeFirst();if(i !in pixels.indices||visited[i]||!near(pixels[i],base))continue
            visited[i]=true;pixels[i]=Color.TRANSPARENT;val x=i%w;val y=i/w
            if(x>left)q.add(i-1);if(x<right)q.add(i+1);if(y>top)q.add(i-w);if(y<bottom)q.add(i+w)
        }
    }
    for(x in left..right){seed(top*w+x);seed(bottom*w+x)}
    for(y in top..bottom){seed(y*w+left);seed(y*w+right)}
    bitmap.setPixels(pixels,0,w,0,0,w,h)
}

/** Adaptive foregrounds often contain wide transparent padding around a small logo; crop that padding before the shared 62% template. */
internal fun trimTransparentLogo(source: Bitmap, alphaThreshold: Int = 20, marginFraction: Float = 0.04f): Bitmap {
    val w=source.width; val h=source.height
    val pixels=IntArray(w*h); source.getPixels(pixels,0,w,0,0,w,h)
    var left=w; var top=h; var right=-1; var bottom=-1
    for(y in 0 until h) for(x in 0 until w) if(Color.alpha(pixels[y*w+x])>alphaThreshold) {
        if(x<left)left=x; if(x>right)right=x; if(y<top)top=y; if(y>bottom)bottom=y
    }
    if(right<left || bottom<top) return source
    val margin=(maxOf(right-left+1,bottom-top+1)*marginFraction).toInt().coerceAtLeast(1)
    val l=(left-margin).coerceAtLeast(0); val t=(top-margin).coerceAtLeast(0)
    val r=(right+margin+1).coerceAtMost(w); val b=(bottom+margin+1).coerceAtMost(h)
    if(l==0 && t==0 && r==w && b==h) return source
    return Bitmap.createBitmap(source,l,t,r-l,b-t)
}


/** Vidrio Negro: exact shared black-glass tile, original logo shape, neon color treatment and soft colored glow. */
private fun neonGlassIcon(original: Bitmap, dark: Boolean): ImageBitmap {
    val size = 256
    val tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(tile)
    val full = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
    val radius = size * (225f / 1000f)
    val clipPath = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
    val tileTop = if (dark) Color.rgb(10,10,10) else Color.WHITE
    val tileBottom = if (dark) Color.rgb(26,26,26) else Color.rgb(246,248,251)
    canvas.drawRoundRect(full, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, size.toFloat(), tileTop, tileBottom, android.graphics.Shader.TileMode.CLAMP)
    })
    canvas.save(); canvas.clipPath(clipPath)
    canvas.drawRect(0f, 0f, size.toFloat(), size * 0.48f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, size * 0.48f,
            intArrayOf(Color.argb(if (dark) 31 else 38,255,255,255), Color.argb(if (dark) 12 else 16,255,255,255), Color.TRANSPARENT),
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
    canvas.drawBitmap(glow, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = if (dark) 153 else 58 })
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


/** Shared white-glass tile: source logo unchanged, 62% centered, with restrained 3D color shadow. */
private fun whiteGlassIcon(original: Bitmap): ImageBitmap {
    val size=256
    val out=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(out)
    val full=android.graphics.RectF(0f,0f,size.toFloat(),size.toFloat())
    val radius=size*0.225f
    val clip=Path().apply{addRoundRect(full,radius,radius,Path.Direction.CW)}
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,0f,0f,size.toFloat(),Color.WHITE,Color.rgb(246,248,251),android.graphics.Shader.TileMode.CLAMP)})
    canvas.save();canvas.clipPath(clip)
    canvas.drawRect(0f,0f,size.toFloat(),size*0.5f,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,0f,0f,size*0.5f,intArrayOf(Color.argb(48,255,255,255),Color.argb(14,255,255,255),Color.TRANSPARENT),floatArrayOf(0f,0.4f,1f),android.graphics.Shader.TileMode.CLAMP)})
    val logoSize=(size*0.62f).toInt(); val left=(size-logoSize)/2f;val rect=android.graphics.RectF(left,left,left+logoSize,left+logoSize)
    val sourceLogo=Bitmap.createScaledBitmap(original,logoSize,logoSize,true)
    val logo=enhanceWhiteLogo(sourceLogo)
    if(logo!==sourceLogo)sourceLogo.recycle()
    val glowColor=sampleLogoColor(logo)
    val shadow=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    Canvas(shadow).drawBitmap(logo,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{colorFilter=android.graphics.PorterDuffColorFilter(Color.WHITE,android.graphics.PorterDuff.Mode.SRC_IN)})
    val blur=boxBlur(shadow,3)
    canvas.drawBitmap(blur,0f,2f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=150;setShadowLayer(12f,0f,3.5f,Color.argb(175,Color.red(glowColor),Color.green(glowColor),Color.blue(glowColor)))})
    canvas.drawBitmap(logo,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{setShadowLayer(9f,0f,2.5f,Color.argb(160,Color.red(glowColor),Color.green(glowColor),Color.blue(glowColor)))})
    canvas.drawBitmap(logo,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    canvas.restore()
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeWidth=1.5f;color=Color.argb(38,80,95,115)})
    logo.recycle();shadow.recycle();blur.recycle()
    return out.asImageBitmap()
}
private fun enhanceWhiteLogo(source:Bitmap):Bitmap {
    val out=source.copy(Bitmap.Config.ARGB_8888,true);val p=IntArray(out.width*out.height);out.getPixels(p,0,out.width,0,0,out.width,out.height)
    for(i in p.indices){val c=p[i];if(Color.alpha(c)==0)continue;val hsv=FloatArray(3);Color.colorToHSV(c,hsv);hsv[1]=(hsv[1]*1.18f).coerceAtMost(1f);hsv[2]=(hsv[2]*1.06f).coerceAtMost(1f);p[i]=Color.HSVToColor(Color.alpha(c),hsv)}
    out.setPixels(p,0,out.width,0,0,out.width,out.height);return out
}
private fun sampleLogoColor(bitmap:Bitmap):Int {
    var r=0;var g=0;var b=0;var n=0
    for(y in 1..3) for(x in 1..3){val c=bitmap.getPixel(bitmap.width*x/4,bitmap.height*y/4);if(Color.alpha(c)>40){r+=Color.red(c);g+=Color.green(c);b+=Color.blue(c);n++}}
    return if(n==0) Color.rgb(100,140,190) else Color.rgb(r/n,g/n,b/n)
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
    if (theme == IconTheme.GLASS_DARK) return runCatching { neonGlassIcon(original, dark = true) }.getOrNull()
    if (theme == IconTheme.GLASS_WHITE) return runCatching { whiteGlassIcon(original) }.getOrNull()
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
    val radius = size * (230f / 1024f)
    val full = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
    val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, size.toFloat(), Color.WHITE, Color.rgb(233, 238, 245), android.graphics.Shader.TileMode.CLAMP)
    }
    canvas.drawRoundRect(full, radius, radius, background)
    val clip = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
    canvas.save(); canvas.clipPath(clip)
    val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, 0f, size * 0.48f, Color.argb(102, 255, 255, 255), Color.TRANSPARENT, android.graphics.Shader.TileMode.CLAMP)
    }
    canvas.drawRect(0f, 0f, size.toFloat(), size * 0.48f, sheen)
    val inset = size * 0.225f
    val icon = Bitmap.createScaledBitmap(original, (size - inset * 2).toInt(), (size - inset * 2).toInt(), true)
    val dst = android.graphics.RectF(inset, inset, size - inset, size - inset)
    canvas.drawBitmap(icon, null, dst, Paint(Paint.ANTI_ALIAS_FLAG).apply { setShadowLayer(size * 0.018f, 0f, size * 0.008f, Color.argb(65, 0, 0, 0)) })
    canvas.drawBitmap(icon, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    icon.recycle(); canvas.restore()
    canvas.drawRoundRect(full, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { style=Paint.Style.STROKE; strokeWidth=2f; color=Color.argb(153,255,255,255) })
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
    IconTheme.GLASS_WHITE -> null // Render each original app logo on the same clean white tile.
    IconTheme.GLASS_DARK -> null // Always render the original package icon through the neon template.
}
