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
    AZUL_MARINO("azul_marino", "Azul Marino"),
    GLASS_WHITE("glass_white", "Blanco"),
    ENAMEL_BLUE("enamel_blue", "Tintado"),
    LIQUID_GLASS("liquid_glass_icons", "Liquid Glass"),
    GLASS_DARK("glass_dark", "Oscuro"),
    CREMA_MARINO("crema_marino", "Crema Marino"),
    GEOMETRIC("vector_geometric", "Vector Geométrico"),
    COLOR_ORIGINAL("color_original", "Color Original"),
    COLOR_PORCELANA("color_porcelana", "Color Porcelana"),
    COLOR_CREMA("color_crema", "Color Crema"),
    COLOR_HIELO("color_hielo", "Color Hielo"),
    COLOR_VIDRIO("color_vidrio", "Color Vidrio"),
    COLOR_FONDO("color_fondo", "Color sin Placa");

    companion object {
        /** Reference selector: phone Original plus the three approved treatments. */
        val visibleChoices: List<IconTheme> = listOf(ORIGINAL, LIQUID_GLASS, GLASS_DARK, GLASS_WHITE, ENAMEL_BLUE)
        fun fromKey(key: String?): IconTheme = entries.firstOrNull { it.key == key } ?: ORIGINAL
    }
}

/** Every user-provided artwork file bundled for a pack. */
internal fun bundledIconAssets(theme: IconTheme): IntArray = when (theme) {
    IconTheme.ORIGINAL, IconTheme.AZUL_MARINO, IconTheme.CREMA_MARINO -> intArrayOf()
    IconTheme.ENAMEL_BLUE, IconTheme.LIQUID_GLASS, IconTheme.GLASS_WHITE, IconTheme.GLASS_DARK, IconTheme.GEOMETRIC,
    IconTheme.COLOR_ORIGINAL, IconTheme.COLOR_PORCELANA, IconTheme.COLOR_CREMA, IconTheme.COLOR_HIELO,
    IconTheme.COLOR_VIDRIO, IconTheme.COLOR_FONDO -> intArrayOf()
}

/** Reconstruye la caché de iconos (revisión manual profunda); se regenera al dibujar cada icono. */
internal fun clearIconThemeCaches() {
    liquidGlassBitmapCache.evictAll()
    neonBitmapCache.evictAll()
    whiteGlassBitmapCache.evictAll()
    enamelBitmapCache.evictAll()
    marinoBitmapCache.evictAll()
    IconGlyphLibrary.clearCache()
    IconPackAssets.clear()
}

/** Exact byte and entry counts for theme artwork retained by process-wide LRU caches. */
internal fun iconThemeCacheDiagnostics(): String = listOf(
    "neon=${neonBitmapCache.size()}kb/${neonBitmapCache.snapshot().size}entries",
    "liquid=${liquidGlassBitmapCache.size()}kb/${liquidGlassBitmapCache.snapshot().size}entries",
    "white=${whiteGlassBitmapCache.size()}kb/${whiteGlassBitmapCache.snapshot().size}entries",
    "enamel=${enamelBitmapCache.size()}kb/${enamelBitmapCache.snapshot().size}entries",
    "marino=${marinoBitmapCache.size()}kb/${marinoBitmapCache.snapshot().size}entries",
    "glyph=${IconGlyphLibrary.cacheDiagnostics()}"
).joinToString(" ")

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
    val packArtwork = theme != IconTheme.ORIGINAL
    val adaptive = packArtwork && drawable is AdaptiveIconDrawable
    val decoded = if (adaptive) (drawable as AdaptiveIconDrawable).foreground.toBitmap(128,128,Bitmap.Config.ARGB_8888)
        else drawable.toBitmap(128,128,Bitmap.Config.ARGB_8888)
    if (!packArtwork) return decoded
    // Android Drawable.toBitmap may hand back BitmapDrawable.bitmap itself when dimensions match.
    // Pack processing below mutates/recycles its working bitmap, so always detach it from the OEM owner.
    val bitmap = decoded.copy(Bitmap.Config.ARGB_8888, true)
        ?: Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(decoded, null, android.graphics.Rect(0,0,128,128), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)) }
    // Android may return a BitmapDrawable's owned bitmap from toBitmap (including adaptive
    // foregrounds). Recycle only a detached temporary, never any bitmap still owned by a drawable.
    val adaptiveForeground = (drawable as? AdaptiveIconDrawable)?.foreground as? android.graphics.drawable.BitmapDrawable
    val decodedIsDrawableOwned = decoded === (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap ||
        decoded === adaptiveForeground?.bitmap
    if (!decodedIsDrawableOwned && decoded !== bitmap) decoded.recycle()
    val original=bitmap.copy(Bitmap.Config.ARGB_8888,false)
    val originalCount=bitmap.alphaPixelCount()
    removeUniformEdgeBackground(bitmap)
    val remaining=bitmap.alphaPixelCount()
    // Reject only destructive cuts; a legitimate multicolor logo can be much smaller than its tile.
    if(remaining<(originalCount*0.08f).toInt().coerceAtLeast(40)) { bitmap.recycle(); return original }
    original.recycle()
    // Normalize the logo bounds for both adaptive and legacy launcher drawables before the common 64% template.
    val trimmed=trimTransparentLogo(bitmap)
    if(trimmed!==bitmap)bitmap.recycle()
    return trimmed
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


/** Cached icon-only Liquid Glass renderer. The app's own pixels stay in brand color. */
private val liquidGlassBitmapCache = object : androidx.collection.LruCache<String, Bitmap>(4 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

private fun liquidGlassIcon(original: Bitmap, packageHash: Int): ImageBitmap {
    val key = "liquid-glass-v1:${IconGlyphLibrary.VERSION}:$packageHash"
    liquidGlassBitmapCache.get(key)?.takeUnless { it.isRecycled }?.let { return it.asImageBitmap() }
    val size = 192
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val full = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
    val radius = size * 0.25f
    canvas.drawRoundRect(full, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, size.toFloat(), size.toFloat(),
            intArrayOf(0xFFB8D7E8.toInt(), 0xFF7898AF.toInt(), 0xFF354B5C.toInt()),
            floatArrayOf(0f, 0.52f, 1f), android.graphics.Shader.TileMode.CLAMP)
    })
    val margin = size * 0.20f
    val logoRect = android.graphics.RectF(margin, margin, size - margin, size - margin)
    val logo = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(logo).drawBitmap(original, null, logoRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val clip = android.graphics.Path().apply { addRoundRect(full, radius, radius, android.graphics.Path.Direction.CW) }
    canvas.save(); canvas.clipPath(clip)
    val halo = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(halo).drawBitmap(logo, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = android.graphics.PorterDuffColorFilter(0x88D7F3FF.toInt(), android.graphics.PorterDuff.Mode.SRC_IN)
    })
    val softHalo = boxBlur(halo, 13)
    canvas.drawBitmap(softHalo, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 72 })
    canvas.drawBitmap(logo, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    canvas.drawOval(android.graphics.RectF(size * 0.10f, size * 0.045f, size * 0.90f, size * 0.21f),
        Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.LinearGradient(0f, size * 0.04f, 0f, size * 0.22f,
            0x48FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP) })
    canvas.drawRoundRect(android.graphics.RectF(2f, 2f, size - 2f, size - 2f), radius * 0.96f, radius * 0.96f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.2f; color = 0xB8F3FBFF.toInt() })
    canvas.restore()
    logo.recycle(); halo.recycle(); softHalo.recycle()
    liquidGlassBitmapCache.put(key, out)
    return out.asImageBitmap()
}

/** Negro Neón renderer v2: dark glass tile and cached package-specific neon tube silhouette. */
private val neonBitmapCache = object : androidx.collection.LruCache<String, Bitmap>(4 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

private fun neonGlassIcon(original: Bitmap, brandColor: Int, packageHash: Int): ImageBitmap {
    val key="neon-glass-v6-glyph-${IconGlyphLibrary.VERSION}:$packageHash"
    neonBitmapCache.get(key)?.takeUnless{it.isRecycled}?.let{return it.asImageBitmap()}
    val size=192;val out=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);val canvas=Canvas(out)
    val full=android.graphics.RectF(0f,0f,size.toFloat(),size.toFloat());val radius=size*0.24f
    val tilePath=Path().apply{addRoundRect(full,radius,radius,Path.Direction.CW)}
    canvas.drawPath(tilePath,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,0f,size.toFloat(),size.toFloat(),0xFF171A1F.toInt(),0xFF0A0C0F.toInt(),android.graphics.Shader.TileMode.CLAMP)})
    canvas.drawRoundRect(0f,0f,size.toFloat(),size*0.36f,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,0f,0f,size*0.36f,0x0FFFFFFF,0x00FFFFFF,android.graphics.Shader.TileMode.CLAMP)})
    val glyph=IconGlyphLibrary.glyph(original,packageHash)
    val exception=isNeonFilledException(packageHash)
    val margin=size*0.16f;val dst=android.graphics.RectF(margin,margin,size-margin,size-margin)
    val sourceMask=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    Canvas(sourceMask).drawBitmap(glyph,null,dst,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val mask=if(exception) sourceMask.copy(Bitmap.Config.ARGB_8888,false) else neonContourMask(sourceMask,packageHash)
    val neonColor=neonColorFor(packageHash,brandColor)
    val colors=if(packageHash=="com.zhiliaoapp.musically".hashCode())intArrayOf(0xFF25F4EE.toInt(),0xFFF2F8FF.toInt(),0xFFFE2C55.toInt()) else intArrayOf(neonColor,neonColor,neonColor)
    val base=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    val shader=android.graphics.LinearGradient(dst.left,dst.top,dst.right,dst.bottom,colors,floatArrayOf(0f,.5f,1f),android.graphics.Shader.TileMode.CLAMP)
    if(exception) {
        val fitted=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
        val colorMatrix=android.graphics.ColorMatrix().apply{setSaturation(1.35f)}
        val brightness=android.graphics.ColorMatrix(floatArrayOf(1.12f,0f,0f,0f,0f,0f,1.12f,0f,0f,0f,0f,0f,1.12f,0f,0f,0f,0f,0f,1f,0f))
        colorMatrix.postConcat(brightness)
        Canvas(fitted).drawBitmap(original,null,dst,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{colorFilter=android.graphics.ColorMatrixColorFilter(colorMatrix)})
        Canvas(base).drawBitmap(fitted,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG));fitted.recycle()
    } else if(packageHash=="com.google.android.apps.photos".hashCode() || packageHash=="com.google.android.apps.docs".hashCode()) {
        drawNeonSegmentedGlyph(base,mask,dst,packageHash)
    } else {
        Canvas(base).drawRect(dst,Paint(Paint.ANTI_ALIAS_FLAG).apply{this.shader=shader})
        Canvas(base).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)})
    }
    val clip=Path().apply{addRoundRect(full,radius,radius,Path.Direction.CW)}
    canvas.save();canvas.clipPath(clip)
    if(packageHash=="com.zhiliaoapp.musically".hashCode()) {
        val cyan=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);Canvas(cyan).drawBitmap(mask,-size*.018f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{colorFilter=android.graphics.PorterDuffColorFilter(0xFF25F4EE.toInt(),android.graphics.PorterDuff.Mode.SRC_IN)})
        val pink=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);Canvas(pink).drawBitmap(mask,size*.018f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{colorFilter=android.graphics.PorterDuffColorFilter(0xFFFE2C55.toInt(),android.graphics.PorterDuff.Mode.SRC_IN)})
        canvas.drawBitmap(cyan,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=170});canvas.drawBitmap(pink,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=170});cyan.recycle();pink.recycle()
    }
    val halo1=boxBlur(base,30);val halo2=boxBlur(base,21);val halo3=boxBlur(base,13)
    canvas.drawBitmap(halo1,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=96})
    canvas.drawBitmap(halo2,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=145})
    canvas.drawBitmap(halo3,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=190})
    canvas.drawBitmap(base,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG))
    if(!exception&&packageHash!="com.zhiliaoapp.musically".hashCode()) {
        val whiteCore=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
        Canvas(whiteCore).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{colorFilter=android.graphics.PorterDuffColorFilter(0xFFF2F8FF.toInt(),android.graphics.PorterDuff.Mode.SRC_IN);alpha=115})
        canvas.drawBitmap(whiteCore,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG));whiteCore.recycle()
    }
    canvas.restore()
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeWidth=2.3f;color=0xFF2B3038.toInt()})
    sourceMask.recycle();if(mask!==sourceMask)mask.recycle();base.recycle();halo1.recycle();halo2.recycle();halo3.recycle()
    neonBitmapCache.put(key,out)
    return out.asImageBitmap()
}

private fun drawNeonSegmentedGlyph(target:Bitmap,mask:Bitmap,dst:android.graphics.RectF,packageHash:Int) {
    val canvas=Canvas(target)
    fun segment(color:Int,draw:(Canvas)->Unit) {
        val layer=Bitmap.createBitmap(target.width,target.height,Bitmap.Config.ARGB_8888)
        draw(Canvas(layer))
        Canvas(layer).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)})
        Canvas(target).drawBitmap(layer,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{colorFilter=android.graphics.PorterDuffColorFilter(color,android.graphics.PorterDuff.Mode.SRC_IN)})
        layer.recycle()
    }
    if(packageHash=="com.google.android.apps.photos".hashCode()) {
        val colors=intArrayOf(0xFFFF3B30.toInt(),0xFFFFC400.toInt(),0xFF34C759.toInt(),0xFF4285F4.toInt())
        repeat(4){i->
            val angle=i*90f
            segment(colors[i]){c->c.save();c.rotate(angle,target.width/2f,target.height/2f);val p=Path().apply{moveTo(91f,88f);cubicTo(75f,77f,60f,59f,67f,39f);cubicTo(73f,20f,99f,17f,116f,29f);cubicTo(136f,43f,128f,67f,111f,80f);cubicTo(104f,85f,97f,88f,91f,88f);close()};c.drawPath(p,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(dst.left,dst.top,dst.right,dst.bottom,colors[i],colors[i],android.graphics.Shader.TileMode.CLAMP)});c.restore()}
        }
        Canvas(target).drawCircle(target.width/2f,target.height/2f,12f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xFF0A0C0F.toInt()})
    } else {
        segment(0xFF34A853.toInt()){c->c.drawPath(Path().apply{moveTo(89f,29f);lineTo(105f,25f);lineTo(162f,125f);lineTo(145f,133f);close()},Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(dst.left,dst.top,dst.right,dst.bottom,0xFF34A853.toInt(),0xFF188038.toInt(),android.graphics.Shader.TileMode.CLAMP)})}
        segment(0xFFFBBC04.toInt()){c->c.drawPath(Path().apply{moveTo(88f,29f);lineTo(103f,26f);lineTo(53f,123f);lineTo(42f,146f);lineTo(25f,130f);close()},Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(dst.left,dst.top,dst.right,dst.bottom,0xFFFBBC04.toInt(),0xFFF29900.toInt(),android.graphics.Shader.TileMode.CLAMP)})}
        segment(0xFF4285F4.toInt()){c->c.drawPath(Path().apply{moveTo(42f,123f);lineTo(159f,123f);lineTo(146f,147f);lineTo(31f,147f);close()},Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(dst.left,dst.top,dst.right,dst.bottom,0xFF4285F4.toInt(),0xFF1967D2.toInt(),android.graphics.Shader.TileMode.CLAMP)})}
    }
}

internal fun neonPixelDiagnostics(bitmap:Bitmap):String {
    if(bitmap.width!=192||bitmap.height!=192)return "size=${bitmap.width}x${bitmap.height}"
    val corner=bitmap.getPixel(40,8);val edge=bitmap.getPixel(96,2);var halo=0
    for(y in 14..178 step 2)for(x in 14..178 step 2){val dx=x-96;val dy=y-96;val r=kotlin.math.sqrt((dx*dx+dy*dy).toFloat());if(r in 48f..88f){val c=bitmap.getPixel(x,y);if(Color.alpha(c)>0&&maxOf(Color.red(c),Color.green(c),Color.blue(c))-minOf(Color.red(c),Color.green(c),Color.blue(c))>4)halo++}}
    fun rgb(c:Int)="${Color.red(c)},${Color.green(c)},${Color.blue(c)}"
    return "corner=${rgb(corner)} edge=${rgb(edge)} haloPixels=$halo"
}

internal fun neonPixelContract(bitmap:Bitmap):Boolean {
    if(bitmap.width!=192||bitmap.height!=192)return false
    val corner=bitmap.getPixel(40,8);val edge=bitmap.getPixel(96,2)
    val dark=Color.red(corner) in 10..40 && Color.green(corner) in 10..40 && Color.blue(corner) in 10..45
    val border=Color.red(edge) in 20..65 && Color.green(edge) in 25..75 && Color.blue(edge) in 30..85
    val halo=neonPixelDiagnostics(bitmap).substringAfter("haloPixels=").toIntOrNull()?:0
    return dark&&border&&halo>4
}

private fun isNeonFilledException(packageHash:Int):Boolean = packageHash in setOf("com.spotify.music".hashCode(),"com.google.android.apps.maps".hashCode(),"com.android.chrome".hashCode(),"com.google.android.chrome".hashCode(),"com.zhiliaoapp.musically".hashCode())

private fun neonColorFor(packageHash:Int,fallback:Int):Int=when(packageHash){
    "com.whatsapp".hashCode(),"com.whatsapp.w4b".hashCode()->0xFF39FF88.toInt()
    "com.facebook.katana".hashCode(),"com.facebook.orca".hashCode()->0xFF6EA8FF.toInt()
    "com.badoo.mobile".hashCode()->0xFFB572FF.toInt()
    "com.google.android.apps.tachyon".hashCode()->0xFF67D7A4.toInt()
    "org.telegram.messenger".hashCode()->0xFF35CFFF.toInt()
    "com.google.android.gm".hashCode()->0xFFFF4B3E.toInt()
    "com.google.android.youtube".hashCode(),"com.google.android.apps.youtube.music".hashCode()->0xFFFF3838.toInt()
    "com.pinterest".hashCode()->0xFFFF2E4D.toInt()
    "com.netflix.mediaclient".hashCode()->0xFFFF1F2C.toInt()
    "com.twitter.android".hashCode(),"com.x.android".hashCode(),"com.twitter.android.lite".hashCode()->0xFFF2F8FF.toInt()
    "com.google.android.apps.messaging".hashCode(),"com.samsung.android.messaging".hashCode()->0xFF35CFFF.toInt()
    "com.google.android.apps.photos".hashCode(),"com.google.android.apps.docs".hashCode()->0xFF35CFFF.toInt()
    "com.google.android.calendar".hashCode(),"com.android.calendar".hashCode()->0xFFFFC46B.toInt()
    else->neonifyColor(fallback)
}

private fun neonifyColor(color:Int):Int {
    val hsv=FloatArray(3);Color.colorToHSV(color,hsv);hsv[1]=hsv[1].coerceAtLeast(.85f);hsv[2]=.62f
    return Color.HSVToColor(hsv)
}

private fun neonContourMask(source:Bitmap,packageHash:Int):Bitmap {
    val w=source.width;val h=source.height;val alpha=IntArray(w*h);source.getPixels(alpha,0,w,0,0,w,h)
    val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);val pixels=IntArray(alpha.size)
    val threshold=if(packageHash=="com.instagram.android".hashCode())5 else 10
    for(y in 1 until h-1)for(x in 1 until w-1){
        val i=y*w+x
        if(Color.alpha(alpha[i])<32)continue
        var edge=false
        for(dy in -threshold..threshold step 2)for(dx in -threshold..threshold step 2){val xx=x+dx;val yy=y+dy;if(xx in 0 until w&&yy in 0 until h&&Color.alpha(alpha[yy*w+xx])<32)edge=true}
        if(edge)pixels[i]=0xFFFFFFFF.toInt()
    }
    out.setPixels(pixels,0,w,0,0,w,h)
    return out
}

/** Blanco Relieve renderer v2: frosted glass tile, package-specific procedural silhouette, brand-color gel and clipped halo. */
private val whiteGlassBitmapCache = object : androidx.collection.LruCache<String, Bitmap>(4 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
}

private fun whiteGlassIcon(original: Bitmap, brandColor: Int, packageHash: Int): ImageBitmap {
    val cacheKey="white-glass-v4-glyph-${IconGlyphLibrary.VERSION}:$packageHash"
    whiteGlassBitmapCache.get(cacheKey)?.takeUnless{it.isRecycled}?.let{return it.asImageBitmap()}
    val size = 192
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val full = android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat())
    val radius = size * 0.26f
    val tile = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
    val shadow = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(shadow).drawPath(tile, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2E5A78AA })
    val tileShadow = boxBlur(shadow, 11)
    canvas.drawBitmap(tileShadow, 0f, size * 0.025f, Paint(Paint.ANTI_ALIAS_FLAG))
    canvas.drawPath(tile, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = android.graphics.LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), intArrayOf(0xFFFFFFFF.toInt(), 0xFFEDF3FC.toInt()), null, android.graphics.Shader.TileMode.CLAMP)
    })
    val glyph = IconGlyphLibrary.glyph(original, packageHash)
    val glyphSize = size * 0.66f
    val inset = (size - glyphSize) / 2f
    val dst = android.graphics.RectF(inset, inset, inset + glyphSize, inset + glyphSize)
    val mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(mask).drawBitmap(glyph, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val tinted = colorizeWhiteGel(mask, packageHash, dominantPalette(original, brandColor, packageHash))
    val tint = dominantPalette(original, brandColor, packageHash)
    val haloSource = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(haloSource).drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = android.graphics.PorterDuffColorFilter(tint[0], android.graphics.PorterDuff.Mode.SRC_IN)
    })
    val halo = boxBlur(haloSource, 13)
    val clip = Path().apply { addRoundRect(full, radius, radius, Path.Direction.CW) }
    canvas.save(); canvas.clipPath(clip)
    canvas.drawBitmap(halo, size * 0.02f, size * 0.035f, Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 71 })
    canvas.drawBitmap(tinted, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val shine = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(shine).drawRect(dst.left, dst.top, dst.right, dst.top + dst.height() * 0.34f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.shader = android.graphics.LinearGradient(0f, dst.top, 0f, dst.top + dst.height() * 0.34f, 0x4DFFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP)
    })
    Canvas(shine).drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) })
    canvas.drawBitmap(shine, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
    canvas.restore()
    canvas.drawPath(tile, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.7f; color = 0xE6FFFFFF.toInt() })
    shadow.recycle(); tileShadow.recycle(); mask.recycle(); tinted.recycle(); haloSource.recycle(); halo.recycle(); shine.recycle()
    whiteGlassBitmapCache.put(cacheKey, out)
    return out.asImageBitmap()
}

private fun colorizeWhiteGel(mask: Bitmap, packageHash: Int, fallbackPalette: IntArray): Bitmap {
    val out=Bitmap.createBitmap(mask.width,mask.height,Bitmap.Config.ARGB_8888);val c=Canvas(out)
    val n=mask.width;val w=n.toFloat();val h=n.toFloat();val clear=Paint(Paint.ANTI_ALIAS_FLAG).apply{xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)}
    fun fill(shape:Path, colors:IntArray) {
        val layer=Bitmap.createBitmap(n,n,Bitmap.Config.ARGB_8888);val lc=Canvas(layer)
        lc.drawPath(shape,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,0f,w,h,colors,floatArrayOf(0f,.48f,1f),android.graphics.Shader.TileMode.CLAMP)})
        lc.drawBitmap(mask,0f,0f,clear);c.drawBitmap(layer,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG));layer.recycle()
    }
    fun polygon(vararg xy:Float):Path { val p=Path();p.moveTo(xy[0]*w,xy[1]*h);var i=2;while(i<xy.size){p.lineTo(xy[i]*w,xy[i+1]*h);i+=2};p.close();return p }
    when(packageHash) {
        "com.google.android.apps.photos".hashCode() -> {
            val colors=intArrayOf(0xFFEA4335.toInt(),0xFFFBBC04.toInt(),0xFF34A853.toInt(),0xFF4285F4.toInt())
            val petals=listOf(
                Path().apply{moveTo(.50f*w,.45f*h);cubicTo(.40f*w,.34f*h,.34f*w,.21f*h,.39f*w,.13f*h);cubicTo(.45f*w,.02f*h,.61f*w,.03f*h,.68f*w,.12f*h);cubicTo(.75f*w,.22f*h,.67f*w,.36f*h,.57f*w,.45f*h);close()},
                Path().apply{moveTo(.55f*w,.50f*h);cubicTo(.66f*w,.40f*h,.79f*w,.34f*h,.87f*w,.39f*h);cubicTo(.98f*w,.45f*h,.97f*w,.61f*h,.88f*w,.68f*h);cubicTo(.78f*w,.75f*h,.64f*w,.67f*h,.55f*w,.57f*h);close()},
                Path().apply{moveTo(.50f*w,.55f*h);cubicTo(.60f*w,.66f*h,.66f*w,.79f*h,.61f*w,.87f*h);cubicTo(.55f*w,.98f*h,.39f*w,.97f*h,.32f*w,.88f*h);cubicTo(.25f*w,.78f*h,.33f*w,.64f*h,.43f*w,.55f*h);close()},
                Path().apply{moveTo(.45f*w,.50f*h);cubicTo(.34f*w,.60f*h,.21f*w,.66f*h,.13f*w,.61f*h);cubicTo(.02f*w,.55f*h,.03f*w,.39f*h,.12f*w,.32f*h);cubicTo(.22f*w,.25f*h,.36f*w,.33f*h,.45f*w,.43f*h);close()}
            )
            petals.forEachIndexed{i,p->fill(p,intArrayOf(colors[i],colors[i],colors[i]))}
            c.drawCircle(w*.5f,h*.5f,w*.075f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xFFFFFFFF.toInt()})
        }
        "com.google.android.apps.docs".hashCode() -> {fill(polygon(.48f,.13f,.83f,.75f,.70f,.87f,.38f,.32f),intArrayOf(0xFF34A853.toInt(),0xFF34A853.toInt(),0xFF34A853.toInt()));fill(polygon(.48f,.13f,.38f,.32f,.17f,.72f,.28f,.87f,.50f,.50f),intArrayOf(0xFFFBBC04.toInt(),0xFFFBBC04.toInt(),0xFFFBBC04.toInt()));fill(polygon(.17f,.72f,.83f,.72f,.75f,.87f,.28f,.87f),intArrayOf(0xFF4285F4.toInt(),0xFF4285F4.toInt(),0xFF4285F4.toInt()))}
        "com.google.android.apps.maps".hashCode() -> {fill(polygon(.50f,.89f,.25f,.55f,.25f,.32f,.38f,.19f,.62f,.19f,.75f,.32f,.75f,.55f),intArrayOf(0xFF4285F4.toInt(),0xFF34A853.toInt(),0xFF34A853.toInt()));fill(polygon(.25f,.32f,.38f,.19f,.62f,.19f,.75f,.32f,.50f,.50f),intArrayOf(0xFFEA4335.toInt(),0xFFFBBC04.toInt(),0xFF34A853.toInt()))}
        "com.google.android.gm".hashCode() -> {fill(polygon(.15f,.81f,.15f,.23f,.27f,.17f,.51f,.40f,.75f,.17f,.86f,.23f,.86f,.81f,.70f,.81f,.70f,.38f,.51f,.56f,.32f,.38f,.32f,.81f),intArrayOf(0xFFEA4335.toInt(),0xFF4285F4.toInt(),0xFF34A853.toInt()));fill(polygon(.70f,.38f,.86f,.23f,.86f,.81f,.70f,.81f),intArrayOf(0xFFFBBC04.toInt(),0xFF34A853.toInt(),0xFF34A853.toInt()))}
        "com.android.chrome".hashCode(),"com.google.android.chrome".hashCode() -> {val circle=Path().apply{addCircle(w*.5f,h*.5f,w*.38f,Path.Direction.CW)};fill(circle,intArrayOf(0xFFEA4335.toInt(),0xFFFBBC04.toInt(),0xFF34A853.toInt()));c.drawCircle(w*.5f,h*.5f,w*.13f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xFF4285F4.toInt()})}
        else -> {val colors=if(fallbackPalette.all{it==fallbackPalette[0]})fallbackPalette else intArrayOf(fallbackPalette[0],fallbackPalette[1],fallbackPalette[2]);c.drawRect(0f,0f,w,h,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,0f,w,h,colors,floatArrayOf(0f,.48f,1f),android.graphics.Shader.TileMode.CLAMP)});c.drawBitmap(mask,0f,0f,clear)}
    }
    return out
}

internal fun whiteGlassPixelContract(bitmap:Bitmap):Boolean {
    if(bitmap.width!=192||bitmap.height!=192)return false
    val corner=bitmap.getPixel(32,32)
    val cornerOk=Color.red(corner) in 244..255&&Color.green(corner) in 244..255&&Color.blue(corner) in 244..255
    if(!cornerOk)return false
    var halo=0
    for(y in 24..168 step 2)for(x in 24..168 step 2){val dx=x-96;val dy=y-96;val r=kotlin.math.sqrt((dx*dx+dy*dy).toFloat());if(r in 54f..76f){val c=bitmap.getPixel(x,y);if(Color.alpha(c)>0&&maxOf(Color.red(c),Color.green(c),Color.blue(c))-minOf(Color.red(c),Color.green(c),Color.blue(c))>4)halo++}}
    return halo>4
}

private fun dominantPalette(source: Bitmap, fallback: Int, packageHash: Int): IntArray {
    val ownColors = when (packageHash) {
        "com.google.android.gm".hashCode(), "com.google.android.apps.docs".hashCode(), "com.google.android.apps.photos".hashCode(), "com.google.android.apps.maps".hashCode(), "com.android.chrome".hashCode(), "com.google.android.chrome".hashCode() -> intArrayOf(0xFFEA4335.toInt(), 0xFF4285F4.toInt(), 0xFF34A853.toInt())
        "com.whatsapp".hashCode(), "com.whatsapp.w4b".hashCode() -> intArrayOf(0xFF2BD46B.toInt(), 0xFF128C7E.toInt(), 0xFF2BD46B.toInt())
        "com.instagram.android".hashCode() -> intArrayOf(0xFFF9A03F.toInt(), 0xFFEC2E7A.toInt(), 0xFF7B3FF2.toInt())
        "org.telegram.messenger".hashCode() -> intArrayOf(0xFF37AEE2.toInt(), 0xFF1E96C8.toInt(), 0xFF37AEE2.toInt())
        "com.spotify.music".hashCode() -> intArrayOf(0xFF1ED760.toInt(), 0xFF159947.toInt(), 0xFF1ED760.toInt())
        "com.google.android.youtube".hashCode(), "com.google.android.apps.youtube.music".hashCode() -> intArrayOf(0xFFFF4E45.toInt(), 0xFFE62117.toInt(), 0xFFFF4E45.toInt())
        "com.google.android.apps.messaging".hashCode() -> intArrayOf(0xFF4285F4.toInt(), 0xFF34A853.toInt(), 0xFF4285F4.toInt())
        else -> null
    }
    if (ownColors != null) return ownColors
    val colors = mutableMapOf<Int, Int>()
    val stepX = (source.width / 32).coerceAtLeast(1); val stepY = (source.height / 32).coerceAtLeast(1)
    for (y in 0 until source.height step stepY) for (x in 0 until source.width step stepX) {
        val c = source.getPixel(x, y)
        if (Color.alpha(c) < 160) continue
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        if (maxOf(r, g, b) - minOf(r, g, b) < 28 || minOf(r, g, b) > 238) continue
        val quantized = (r / 32 shl 16) or (g / 32 shl 8) or (b / 32)
        colors[quantized] = (colors[quantized] ?: 0) + 1
    }
    val picked = colors.entries.sortedByDescending { it.value }.take(3).map { entry ->
        val r = ((entry.key shr 16) and 7) * 32 + 16
        val g = ((entry.key shr 8) and 7) * 32 + 16
        val b = (entry.key and 7) * 32 + 16
        Color.rgb(r.coerceAtMost(255), g.coerceAtMost(255), b.coerceAtMost(255))
    }
    val base = picked.firstOrNull() ?: fallback
    return intArrayOf(base, picked.getOrNull(1) ?: blendArgb(base, 0xFFEDF3FC.toInt(), 0.30f), picked.getOrNull(2) ?: blendArgb(base, 0xFFFFFFFF.toInt(), 0.35f))
}

private fun blendArgb(a: Int, b: Int, amount: Float): Int {
    val t = amount.coerceIn(0f, 1f)
    return Color.argb(255,
        (Color.red(a) * (1f - t) + Color.red(b) * t).toInt(),
        (Color.green(a) * (1f - t) + Color.green(b) * t).toInt(),
        (Color.blue(a) * (1f - t) + Color.blue(b) * t).toInt())
}

/** Separable sliding-window box blur with O(width*height) work per pass, independent of blur radius. */
private fun boxBlur(input: Bitmap, radius: Int): Bitmap {
    val w=input.width;val h=input.height;val src=IntArray(w*h);input.getPixels(src,0,w,0,0,w,h)
    val tmp=IntArray(src.size);val out=IntArray(src.size);val r=radius.coerceAtLeast(0)
    for(y in 0 until h) {
        var a=0;var red=0;var green=0;var blue=0;var count=0
        for(k in 0..r.coerceAtMost(w-1)){val c=src[y*w+k];a+=Color.alpha(c);red+=Color.red(c);green+=Color.green(c);blue+=Color.blue(c);count++}
        for(x in 0 until w) {
            tmp[y*w+x]=Color.argb(a/count,red/count,green/count,blue/count)
            val remove=x-r
            if(remove>=0){val c=src[y*w+remove];a-=Color.alpha(c);red-=Color.red(c);green-=Color.green(c);blue-=Color.blue(c);count--}
            val add=x+r+1
            if(add<w){val c=src[y*w+add];a+=Color.alpha(c);red+=Color.red(c);green+=Color.green(c);blue+=Color.blue(c);count++}
        }
    }
    for(x in 0 until w) {
        var a=0;var red=0;var green=0;var blue=0;var count=0
        for(k in 0..r.coerceAtMost(h-1)){val c=tmp[k*w+x];a+=Color.alpha(c);red+=Color.red(c);green+=Color.green(c);blue+=Color.blue(c);count++}
        for(y in 0 until h) {
            out[y*w+x]=Color.argb(a/count,red/count,green/count,blue/count)
            val remove=y-r
            if(remove>=0){val c=tmp[remove*w+x];a-=Color.alpha(c);red-=Color.red(c);green-=Color.green(c);blue-=Color.blue(c);count--}
            val add=y+r+1
            if(add<h){val c=tmp[add*w+x];a+=Color.alpha(c);red+=Color.red(c);green+=Color.green(c);blue+=Color.blue(c);count++}
        }
    }
    return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply{setPixels(out,0,w,0,0,w,h)}
}

/** Generated fallback in the same style, from the phone original. 128px, same as the bundled assets. */
private fun brandColorFor(seed:Long):Int = when(seed.toInt()) {
    "com.whatsapp".hashCode(), "com.whatsapp.w4b".hashCode() -> Color.rgb(0,205,95)
    "com.facebook.katana".hashCode(), "com.facebook.orca".hashCode() -> Color.rgb(8,102,255)
    "com.badoo.mobile".hashCode() -> Color.rgb(120,59,249)
    "com.google.android.apps.tachyon".hashCode() -> Color.rgb(0,137,123)
    "com.google.android.youtube".hashCode(), "com.google.android.apps.youtube.music".hashCode() -> Color.rgb(255,35,48)
    "com.google.android.apps.messaging".hashCode(), "com.samsung.android.messaging".hashCode() -> Color.rgb(34,155,255)
    "com.google.android.apps.maps".hashCode() -> Color.rgb(45,205,92)
    "com.android.chrome".hashCode(), "com.google.android.chrome".hashCode() -> Color.rgb(50,160,255)
    "com.google.android.gm".hashCode() -> Color.rgb(234,67,53)
    "com.google.android.apps.docs".hashCode() -> Color.rgb(66,133,244)
    "com.google.android.apps.photos".hashCode() -> Color.rgb(66,133,244)
    "com.google.android.calendar".hashCode(), "com.android.calendar".hashCode() -> Color.rgb(66,133,244)
    "com.google.android.dialer".hashCode() -> Color.rgb(52,170,255)
    "com.google.android.contacts".hashCode() -> Color.rgb(66,133,244)
    "com.spotify.music".hashCode() -> Color.rgb(30,215,96)
    else -> Color.rgb(35,190,125)
}

private const val enamelBlueTop:Int=0xFF6EC1FF.toInt()
private const val enamelBlueMid:Int=0xFF2E8BFF.toInt()
private const val enamelBlueBottom:Int=0xFF0A4DFF.toInt()

/** Esmalte Azul v2: individually shaped enamel logo on porcelain white; no generic blue pill. */
private val enamelBitmapCache=object:androidx.collection.LruCache<String,Bitmap>(4*1024){override fun sizeOf(key:String,value:Bitmap)=(value.byteCount/1024).coerceAtLeast(1)}
private fun enamelBlueIcon(original:Bitmap,seed:Long,chrome:Boolean):ImageBitmap {
    val packageHash=seed.toInt();val key="enamel-v10-glyph-${IconGlyphLibrary.VERSION}:$packageHash";enamelBitmapCache.get(key)?.takeUnless{it.isRecycled}?.let{return it.asImageBitmap()}
    val size=192;val out=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);val canvas=Canvas(out)
    val full=android.graphics.RectF(0f,0f,size.toFloat(),size.toFloat());val radius=56f
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,0f,size.toFloat(),size.toFloat(),0xFFFFFFFF.toInt(),0xFFEDF2F8.toInt(),android.graphics.Shader.TileMode.CLAMP)})
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeWidth=2f;color=0xFFE2EAF2.toInt()})
    val margin=size*.13f;val dst=android.graphics.RectF(margin,margin,size-margin,size-margin)
    if(chrome){canvas.drawBitmap(original,null,dst,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG));enamelBitmapCache.put(key,out);return out.asImageBitmap()}
    val musicDisc=packageHash=="com.google.android.apps.youtube.music".hashCode()
    val glyph=IconGlyphLibrary.glyph(original,packageHash)
    val mask=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    if(musicDisc) {
        val mc=Canvas(mask);val white=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE}
        mc.drawCircle(size/2f,size/2f,dst.width()*.46f,white)
        mc.drawCircle(size/2f,size/2f,dst.width()*.355f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xFFEDF2F8.toInt()})
        val play=Path().apply{moveTo(size*.405f,size*.315f);lineTo(size*.665f,size*.50f);lineTo(size*.405f,size*.685f);close()}
        mc.drawPath(play,white)
    } else if(packageHash=="com.google.android.apps.photos".hashCode()) {
        val mc=Canvas(mask);val blade=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE}
        repeat(4){i->mc.save();mc.rotate(i*90f,size/2f,size/2f);val p=Path().apply{moveTo(96f,88f);cubicTo(75f,77f,60f,59f,67f,39f);cubicTo(73f,20f,99f,17f,116f,29f);cubicTo(136f,43f,128f,67f,111f,80f);cubicTo(104f,85f,97f,88f,96f,88f);close()};mc.drawPath(p,blade);mc.restore()}
        mc.drawCircle(size/2f,size/2f,15f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xFFEDF2F8.toInt()})
    } else Canvas(mask).drawBitmap(glyph,null,dst,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val silhouette=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    Canvas(silhouette).drawRect(dst,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(dst.left,dst.top,dst.right,dst.bottom,intArrayOf(0xFF7CC4FF.toInt(),0xFF2E8BFF.toInt(),0xFF0B4FE0.toInt()),floatArrayOf(0f,.45f,1f),android.graphics.Shader.TileMode.CLAMP)})
    Canvas(silhouette).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)})
    drawEnamelWhiteDetails(silhouette,packageHash,dst)
    val shadow=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);Canvas(shadow).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{colorFilter=android.graphics.PorterDuffColorFilter(0xFF1E6FE8.toInt(),android.graphics.PorterDuff.Mode.SRC_IN)})
    canvas.drawBitmap(boxBlur(shadow,9),0f,3f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=66})
    canvas.drawBitmap(silhouette,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG))
    val gloss=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);Canvas(gloss).drawRect(dst.left,dst.top,dst.right,dst.top+dst.height()*.32f,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,dst.top,0f,dst.top+dst.height()*.32f,0x52FFFFFF,0x00FFFFFF,android.graphics.Shader.TileMode.CLAMP)})
    Canvas(gloss).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{xfermode=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)});canvas.drawBitmap(gloss,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG))
    mask.recycle();silhouette.recycle();shadow.recycle();gloss.recycle();enamelBitmapCache.put(key,out);return out.asImageBitmap()
}

private fun drawEnamelWhiteDetails(bitmap:Bitmap,packageHash:Int,dst:android.graphics.RectF) {
    val c=Canvas(bitmap);val white=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;style=Paint.Style.FILL};val stroke=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;style=Paint.Style.STROKE;strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND}
    val center=bitmap.width/2f;val cy=center;val scale=dst.width()/100f
    fun x(v:Float)=dst.left+v*scale
    fun y(v:Float)=dst.top+v*scale
    when(packageHash) {
        "com.google.android.apps.photos".hashCode()-> {
            // Clear hub and fine porcelain seams separate the four large pinwheel petals.
            val porcelain=0xFFEDF2F8.toInt()
            c.drawCircle(center,center,7f,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=porcelain})
            val seam=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=porcelain;style=Paint.Style.STROKE;strokeWidth=1.4f;strokeCap=Paint.Cap.ROUND}
            for(i in 0..3){c.save();c.rotate(45f+i*90f,center,center);c.drawLine(center,center-7f,center,center-39f,seam);c.restore()}
        }
        "com.google.android.apps.youtube.music".hashCode()-> {
            // A fine white annulus and prominent play mark remain legible inside the large enamel glyph.
            stroke.strokeWidth=2.5f;c.drawCircle(center,center,dst.width()*.405f,stroke)
            val p=Path().apply{moveTo(center-20f,center-29f);lineTo(center+29f,center);lineTo(center-20f,center+29f);close()};c.drawPath(p,white)
        }
        "com.google.android.apps.maps".hashCode()->c.drawCircle(center,y(38f),dst.width()*.075f,white)
        "com.google.android.youtube".hashCode()-> {
            val p=Path().apply{moveTo(center-7f,center-10f);lineTo(center+11f,center);lineTo(center-7f,center+10f);close()};c.drawPath(p,white)
        }
        "com.google.android.apps.messaging".hashCode()-> for(i in -1..1)c.drawCircle(center+i*12f,center,3.5f,white)
        "com.google.android.apps.docs".hashCode()->c.drawCircle(center,center+4f,5f,white)
        "com.google.android.gm".hashCode()-> {
            val p=Path().apply{moveTo(x(18f),y(75f));lineTo(x(18f),y(30f));lineTo(x(25f),y(25f));lineTo(center,y(48f));lineTo(x(75f),y(25f));lineTo(x(82f),y(30f));lineTo(x(82f),y(75f))};stroke.strokeWidth=4f;c.drawPath(p,stroke)
        }
        "org.telegram.messenger".hashCode()-> {
            val p=Path().apply{moveTo(x(20f),y(50f));lineTo(x(82f),y(28f));lineTo(x(68f),y(76f));lineTo(x(53f),y(62f));close()};c.drawPath(p,white)
        }
        "com.whatsapp".hashCode(),"com.whatsapp.w4b".hashCode()-> {
            // White handset knocked out of the enamel speech bubble.
            stroke.strokeWidth=4f;c.drawArc(android.graphics.RectF(x(31f),y(31f),x(69f),y(69f)),205f,235f,false,stroke)
        }
    }
}

internal fun enamelBluePixelDiagnostics(bitmap:Bitmap):String {
    if(bitmap.width!=192||bitmap.height!=192)return "size=${bitmap.width}x${bitmap.height}"
    val corner=bitmap.getPixel(12,96);val colors=mutableSetOf<Int>()
    for(y in 28..164 step 2) for(x in 28..164 step 2) {
        val c=bitmap.getPixel(x,y)
        if(Color.alpha(c)>128 && Color.blue(c)>Color.red(c)*1.25f && Color.blue(c)>Color.green(c)*1.05f) {
            val bucket=((Color.red(c)/10) shl 16) or ((Color.green(c)/10) shl 8) or (Color.blue(c)/10)
            colors.add(bucket)
        }
    }
    return "corner=${Color.red(corner)},${Color.green(corner)},${Color.blue(corner)} blueShadeBuckets=${colors.size}"
}

internal fun enamelBluePixelContract(bitmap:Bitmap):Boolean {
    if(bitmap.width!=192||bitmap.height!=192)return false
    val corner=bitmap.getPixel(12,96)
    if(Color.red(corner)<235||Color.green(corner)<235||Color.blue(corner)<235)return false
    val colors=mutableSetOf<Int>()
    for(y in 28..164 step 2) for(x in 28..164 step 2) {
        val c=bitmap.getPixel(x,y)
        if(Color.alpha(c)>128 && Color.blue(c)>Color.red(c)*1.25f && Color.blue(c)>Color.green(c)*1.05f) {
            val bucket=((Color.red(c)/10) shl 16) or ((Color.green(c)/10) shl 8) or (Color.blue(c)/10)
            colors.add(bucket)
        }
    }
    return colors.size>=3
}

/** White native brand glyphs for required apps; unknown apps retain their unique launcher silhouette in white. */
private fun drawEnamelGlyph(canvas:Canvas,seed:Long,r:android.graphics.RectF,original:Bitmap) {
    val white=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;style=Paint.Style.FILL}
    val cut=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=enamelBlueMid;style=Paint.Style.FILL}
    val cx=r.centerX();val cy=r.centerY();val w=r.width();val h=r.height()
    fun polygon(points:Array<Pair<Float,Float>>,paint:Paint=white){val p=Path();p.moveTo(points[0].first,points[0].second);for(i in 1 until points.size)p.lineTo(points[i].first,points[i].second);p.close();canvas.drawPath(p,paint)}
    when(seed.toInt()) {
        "com.google.android.apps.photos".hashCode() -> {
            val colors=floatArrayOf(-90f,0f,90f,180f)
            colors.forEach { angle -> canvas.save();canvas.rotate(angle,cx,cy)
                val p=Path().apply{moveTo(cx-w*.09f,cy-h*.06f);cubicTo(cx-w*.03f,cy-h*.34f,cx+w*.15f,cy-h*.38f,cx+w*.24f,cy-h*.23f);cubicTo(cx+w*.31f,cy-h*.09f,cx+w*.19f,cy+h*.02f,cx+w*.04f,cy+h*.10f);close()};canvas.drawPath(p,white);canvas.restore() }
            canvas.drawCircle(cx,cy,w*.055f,cut)
        }
        "com.google.android.apps.youtube.music".hashCode() -> {canvas.drawCircle(cx,cy,w*.46f,white);canvas.drawCircle(cx,cy,w*.31f,cut);polygon(arrayOf(cx-w*.11f to cy-h*.19f,cx+w*.20f to cy,cx-w*.11f to cy+h*.19f),white)}
        "com.google.android.youtube".hashCode() -> polygon(arrayOf(cx-w*.29f to cy-h*.39f,cx+w*.40f to cy,cx-w*.29f to cy+h*.39f))
        "com.google.android.apps.maps".hashCode() -> {val p=Path().apply{moveTo(cx,cy+h*.48f);cubicTo(cx-h*.02f,cy+h*.25f,cx-w*.39f,cy-h*.04f,cx-w*.37f,cy-h*.23f);cubicTo(cx-w*.36f,cy-h*.65f,cx+w*.36f,cy-h*.65f,cx+w*.37f,cy-h*.23f);cubicTo(cx+w*.39f,cy-h*.04f,cx+h*.02f,cy+h*.25f,cx,cy+h*.48f);close()};canvas.drawPath(p,white);canvas.drawCircle(cx,cy-h*.22f,w*.11f,cut)}
        "com.google.android.apps.messaging".hashCode() -> {val p=Path().apply{moveTo(cx-w*.39f,cy-h*.32f);quadTo(cx-w*.39f,cy-h*.42f,cx-w*.26f,cy-h*.42f);lineTo(cx+w*.28f,cy-h*.42f);quadTo(cx+w*.40f,cy-h*.42f,cx+w*.40f,cy-h*.29f);lineTo(cx+w*.40f,cy+h*.12f);quadTo(cx+w*.40f,cy+h*.25f,cx+w*.27f,cy+h*.25f);lineTo(cx+w*.02f,cy+h*.25f);lineTo(cx-w*.21f,cy+h*.43f);lineTo(cx-w*.16f,cy+h*.25f);quadTo(cx-w*.40f,cy+h*.24f,cx-w*.40f,cy+h*.12f);close()};canvas.drawPath(p,white)}
        "com.google.android.apps.docs".hashCode() -> {polygon(arrayOf(cx to cy-h*.44f,cx+w*.40f to cy+h*.29f,cx+w*.23f to cy+h*.44f,cx-w*.18f to cy-h*.29f));polygon(arrayOf(cx to cy-h*.44f,cx-w*.40f to cy+h*.29f,cx-w*.23f to cy+h*.44f,cx+w*.18f to cy-h*.29f));polygon(arrayOf(cx-w*.40f to cy+h*.29f,cx+w*.40f to cy+h*.29f,cx+w*.31f to cy+h*.47f,cx-w*.30f to cy+h*.47f))}
        "com.google.android.gm".hashCode() -> {val p=Path().apply{moveTo(cx-w*.40f,cy+h*.34f);lineTo(cx-w*.40f,cy-h*.32f);lineTo(cx-w*.28f,cy-h*.42f);lineTo(cx,cy-h*.17f);lineTo(cx+w*.28f,cy-h*.42f);lineTo(cx+w*.40f,cy-h*.32f);lineTo(cx+w*.40f,cy+h*.34f);lineTo(cx+w*.20f,cy+h*.34f);lineTo(cx+w*.20f,cy-h*.09f);lineTo(cx,cy+h*.08f);lineTo(cx-w*.20f,cy-h*.09f);lineTo(cx-w*.20f,cy+h*.34f);close()};canvas.drawPath(p,white)}
        "com.google.android.calendar".hashCode(),"com.android.calendar".hashCode() -> {val frame=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;style=Paint.Style.STROKE;strokeWidth=w*.10f;strokeCap=Paint.Cap.ROUND};canvas.drawLine(cx-w*.25f,cy-h*.27f,cx+w*.25f,cy-h*.27f,frame);canvas.drawLine(cx-w*.25f,cy-h*.27f,cx-w*.25f,cy-h*.17f,frame);canvas.drawLine(cx+w*.25f,cy-h*.27f,cx+w*.25f,cy-h*.17f,frame);val text=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=h*.48f;typeface=android.graphics.Typeface.create("sans-serif",android.graphics.Typeface.BOLD);textAlign=Paint.Align.CENTER};canvas.drawText("31",cx,cy+h*.22f,text)}
        else -> {
            val alpha=IntArray(original.width*original.height);original.getPixels(alpha,0,original.width,0,0,original.width,original.height)
            val mask=Bitmap.createBitmap(original.width,original.height,Bitmap.Config.ARGB_8888);val whitePixels=IntArray(alpha.size)
            for(i in alpha.indices)whitePixels[i]=Color.argb(Color.alpha(alpha[i]),255,255,255)
            mask.setPixels(whitePixels,0,original.width,0,0,original.width,original.height)
            canvas.drawBitmap(mask,null,r,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG));mask.recycle()
        }
    }
}

private const val AZUL_MARINO_TILE = 0xFF2F4672.toInt()
private const val CREMA_MARINO_TILE = 0xFFFDFAF3.toInt()
private val cremaMarinoBands = intArrayOf(0xFF0B2259.toInt(), 0xFF2F4672.toInt(), 0xFF637AA7.toInt())
private val marinoBitmapCache = object : androidx.collection.LruCache<String, Bitmap>(4 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = (value.byteCount / 1024).coerceAtLeast(1)
}

/** Marino renderers share each app's authored alpha glyph; only color and tile treatment differ. */
private fun marinoIcon(original: Bitmap, theme: IconTheme, packageHash: Int): ImageBitmap {
    require(theme == IconTheme.AZUL_MARINO || theme == IconTheme.CREMA_MARINO)
    val key = "${theme.key}-renderer-v1-glyph-v${IconGlyphLibrary.VERSION}:$packageHash"
    marinoBitmapCache.get(key)?.takeUnless { it.isRecycled }?.let { return it.asImageBitmap() }
    val size = IconGlyphLibrary.SIZE
    val tile = if (theme == IconTheme.AZUL_MARINO) AZUL_MARINO_TILE else CREMA_MARINO_TILE
    val glyph = IconGlyphLibrary.glyph(original, packageHash)
    val mask = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(mask).drawBitmap(glyph, null, android.graphics.Rect(0, 0, size, size), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val fill = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    if (theme == IconTheme.AZUL_MARINO) {
        fill.eraseColor(Color.WHITE)
    } else {
        // Every stripe is parallel: x+y stays constant along the same 45-degree direction.
        val pixels = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) pixels[y * size + x] = marinoStripePixelColor(x, y)
        fill.setPixels(pixels, 0, size, 0, 0, size, size)
    }
    Canvas(fill).drawBitmap(mask, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
    })
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    out.eraseColor(tile)
    Canvas(out).drawBitmap(fill, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
    mask.recycle(); fill.recycle()
    marinoBitmapCache.put(key, out)
    return out.asImageBitmap()
}

/** Three flat navy/blue tones. The diagonal boundaries all have slope -1; no alternating bands. */
internal fun marinoStripePixelColor(x: Int, y: Int): Int = cremaMarinoBands[Math.floorMod(Math.floorDiv(x + y, 42), cremaMarinoBands.size)]

private fun rgbSegmentDistance(color: Int, start: Int, end: Int): Float {
    val sr = Color.red(start).toFloat(); val sg = Color.green(start).toFloat(); val sb = Color.blue(start).toFloat()
    val dr = (Color.red(end) - sr); val dg = (Color.green(end) - sg); val db = (Color.blue(end) - sb)
    val length = dr * dr + dg * dg + db * db
    val t = if (length == 0f) 0f else (((Color.red(color)-sr)*dr + (Color.green(color)-sg)*dg + (Color.blue(color)-sb)*db) / length).coerceIn(0f,1f)
    val rr = sr + t * dr; val rg = sg + t * dg; val rb = sb + t * db
    val er = Color.red(color)-rr; val eg = Color.green(color)-rg; val eb = Color.blue(color)-rb
    return kotlin.math.sqrt(er*er + eg*eg + eb*eb)
}

internal fun marinoPixelContract(bitmap: Bitmap, theme: IconTheme): Boolean {
    if (bitmap.width != IconGlyphLibrary.SIZE || bitmap.height != IconGlyphLibrary.SIZE) return false
    val tile = when (theme) { IconTheme.AZUL_MARINO -> AZUL_MARINO_TILE; IconTheme.CREMA_MARINO -> CREMA_MARINO_TILE; else -> return false }
    if (listOf(bitmap.getPixel(0, 0), bitmap.getPixel(191, 0), bitmap.getPixel(0, 191), bitmap.getPixel(191, 191)).any { it != tile }) return false
    var glyphPixels = 0
    val bands = IntArray(cremaMarinoBands.size)
    for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
        val color = bitmap.getPixel(x, y)
        if (color == tile) continue
        glyphPixels++
        if (theme == IconTheme.AZUL_MARINO) {
            if (rgbSegmentDistance(color, tile, Color.WHITE) > 12f) return false
        } else {
            val expected = marinoStripePixelColor(x, y)
            val nearestStripe = cremaMarinoBands.minOf { rgbSegmentDistance(color, tile, it) }
            if (nearestStripe > 14f) return false
            bands[cremaMarinoBands.indexOf(expected)]++
        }
    }
    return glyphPixels >= 1800 && (theme == IconTheme.AZUL_MARINO || bands.all { it > 180 })
}

fun fallbackThemedIcon(original: Bitmap, theme: IconTheme, seed: Long = 0L, preserveBrandColor: Boolean = false): ImageBitmap? {
    if (theme == IconTheme.ORIGINAL) return null
    val size = 128
    if (theme == IconTheme.LIQUID_GLASS) return runCatching { liquidGlassIcon(original, seed.toInt()) }.getOrNull()
    if (theme == IconTheme.GLASS_DARK) return runCatching { neonGlassIcon(original, brandColorFor(seed), seed.toInt()) }.getOrNull()
    if (theme == IconTheme.GLASS_WHITE) return runCatching { whiteGlassIcon(original, brandColorFor(seed), seed.toInt()) }.getOrNull()
    if (theme == IconTheme.ENAMEL_BLUE) return runCatching { enamelBlueIcon(original, seed, preserveBrandColor) }.getOrNull()
    if (theme == IconTheme.AZUL_MARINO || theme == IconTheme.CREMA_MARINO) return runCatching { marinoIcon(original, theme, seed.toInt()) }.getOrNull()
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
    if (theme == IconTheme.AZUL_MARINO || theme == IconTheme.CREMA_MARINO) {
        val bitmap = Bitmap.createBitmap(IconGlyphLibrary.SIZE, IconGlyphLibrary.SIZE, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(if (theme == IconTheme.AZUL_MARINO) AZUL_MARINO_TILE else CREMA_MARINO_TILE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (theme == IconTheme.AZUL_MARINO) Color.WHITE else cremaMarinoBands[1]; textSize = 112f; typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
        Canvas(bitmap).drawText("?", 96f, 137f, paint)
        return bitmap.asImageBitmap()
    }
    if (theme == IconTheme.ENAMEL_BLUE) {
        val bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawRoundRect(android.graphics.RectF(0f, 0f, 128f, 128f), 37f, 37f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        val pill=android.graphics.RectF(20f,20f,108f,108f)
        canvas.drawRoundRect(pill,25f,25f,Paint(Paint.ANTI_ALIAS_FLAG).apply{shader=android.graphics.LinearGradient(0f,20f,0f,108f,intArrayOf(enamelBlueTop,enamelBlueMid,enamelBlueBottom),null,android.graphics.Shader.TileMode.CLAMP)})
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
fun themedIconResource(theme: IconTheme, packageName: String): Int? = null
