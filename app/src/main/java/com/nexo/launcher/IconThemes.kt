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
    GLASS_WHITE("glass_white", "Blanco Relieve"),
    GLASS_DARK("glass_dark", "Negro Neón"),
    ENAMEL_BLUE("enamel_blue", "Esmalte Azul");

    companion object {
        fun fromKey(key: String?): IconTheme = entries.firstOrNull { it.key == key } ?: ORIGINAL
    }
}

/** Every user-provided artwork file bundled for a pack. */
internal fun bundledIconAssets(theme: IconTheme): IntArray = when (theme) {
    IconTheme.ORIGINAL -> intArrayOf()
    IconTheme.ENAMEL_BLUE -> intArrayOf()
    IconTheme.GLASS_WHITE -> intArrayOf() // Original logo receives the shared Blanco Relieve treatment.
    IconTheme.GLASS_DARK -> intArrayOf() // Original logo receives the shared Negro Neón treatment.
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
    val packArtwork = theme == IconTheme.GLASS_DARK || theme == IconTheme.GLASS_WHITE || theme == IconTheme.ENAMEL_BLUE
    val adaptive = packArtwork && drawable is AdaptiveIconDrawable
    val bitmap = if (adaptive) (drawable as AdaptiveIconDrawable).foreground.toBitmap(128,128,Bitmap.Config.ARGB_8888)
        else drawable.toBitmap(128,128,Bitmap.Config.ARGB_8888)
    if (!packArtwork) return bitmap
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


/** Negro Neón: a black squircle, original app artwork and one uniform colored halo. */
private fun neonGlassIcon(original: Bitmap, brandColor: Int): ImageBitmap {
    val size=256;val out=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);val canvas=Canvas(out)
    val full=android.graphics.RectF(0f,0f,size.toFloat(),size.toFloat());val radius=size*0.225f
    val clip=Path().apply{addRoundRect(full,radius,radius,Path.Direction.CW)}
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.BLACK})
    val logoSize=(size*0.64f).toInt();val inset=(size-logoSize)/2f;val rect=android.graphics.RectF(inset,inset,inset+logoSize,inset+logoSize)
    val mask=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    Canvas(mask).drawBitmap(original,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val colored=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    Canvas(colored).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{colorFilter=android.graphics.PorterDuffColorFilter(brandColor,android.graphics.PorterDuff.Mode.SRC_IN)})
    val glow=boxBlur(colored,8)
    canvas.save();canvas.clipPath(clip)
    canvas.drawBitmap(glow,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=170})
    canvas.drawBitmap(original,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    canvas.restore()
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeWidth=1.25f;color=Color.argb(75,Color.red(brandColor),Color.green(brandColor),Color.blue(brandColor))})
    mask.recycle();colored.recycle();glow.recycle();return out.asImageBitmap()
}

/** Blanco Relieve: pure-white squircle, original brand artwork with restrained raised shadow. */
private fun whiteGlassIcon(original: Bitmap, brandColor: Int): ImageBitmap {
    val size=256;val out=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);val canvas=Canvas(out)
    val full=android.graphics.RectF(0f,0f,size.toFloat(),size.toFloat());val radius=size*0.225f
    val clip=Path().apply{addRoundRect(full,radius,radius,Path.Direction.CW)}
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE})
    val logoSize=(size*0.64f).toInt();val inset=(size-logoSize)/2f;val rect=android.graphics.RectF(inset,inset,inset+logoSize,inset+logoSize)
    val mask=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    Canvas(mask).drawBitmap(original,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    val shadow=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888)
    Canvas(shadow).drawBitmap(mask,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG).apply{colorFilter=android.graphics.PorterDuffColorFilter(darkenColor(brandColor,0.5f),android.graphics.PorterDuff.Mode.SRC_IN)})
    val blur=boxBlur(shadow,5)
    canvas.save();canvas.clipPath(clip)
    canvas.drawBitmap(blur,0f,2.5f,Paint(Paint.ANTI_ALIAS_FLAG).apply{alpha=62})
    canvas.drawBitmap(original,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{setShadowLayer(3f,0f,1.5f,Color.argb(40,0,0,0))})
    canvas.drawBitmap(original,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    canvas.restore()
    val edge=darkenColor(brandColor,0.78f)
    canvas.drawRoundRect(full,radius,radius,Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeWidth=1.25f;color=Color.argb(96,Color.red(edge),Color.green(edge),Color.blue(edge))})
    mask.recycle();shadow.recycle();blur.recycle();return out.asImageBitmap()
}
private fun darkenColor(color:Int,factor:Float):Int=Color.rgb((Color.red(color)*factor).toInt(),(Color.green(color)*factor).toInt(),(Color.blue(color)*factor).toInt())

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
private fun brandColorFor(seed:Long):Int = when(seed.toInt()) {
    "com.whatsapp".hashCode(), "com.whatsapp.w4b".hashCode() -> Color.rgb(0,205,95)
    "com.google.android.youtube".hashCode(), "com.google.android.apps.youtube.music".hashCode() -> Color.rgb(255,35,48)
    "com.google.android.apps.messaging".hashCode() -> Color.rgb(34,155,255)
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

/** Esmalte Azul: pristine white squircle, shared blue gradient inset, then a bold white native glyph. */
private fun enamelBlueIcon(original:Bitmap,seed:Long,chrome:Boolean):ImageBitmap {
    val size=128;val out=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);val canvas=Canvas(out)
    val full=android.graphics.RectF(0f,0f,size.toFloat(),size.toFloat());val outerRadius=size*0.29f
    canvas.drawRoundRect(full,outerRadius,outerRadius,Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE})
    val pad=size*0.16f;val pill=android.graphics.RectF(pad,pad,size-pad,size-pad);val pillRadius=size*0.20f
    val path=Path().apply{addRoundRect(pill,pillRadius,pillRadius,Path.Direction.CW)}
    canvas.save();canvas.clipPath(path)
    canvas.drawRoundRect(pill,pillRadius,pillRadius,Paint(Paint.ANTI_ALIAS_FLAG).apply{
        shader=android.graphics.LinearGradient(0f,pill.top,0f,pill.bottom,intArrayOf(enamelBlueTop,enamelBlueMid,enamelBlueBottom),floatArrayOf(0f,0.53f,1f),android.graphics.Shader.TileMode.CLAMP)
    })
    canvas.drawRoundRect(android.graphics.RectF(pill.left,pill.top,pill.right,pill.top+(pill.height()*0.35f)),pillRadius,pillRadius,Paint(Paint.ANTI_ALIAS_FLAG).apply{
        shader=android.graphics.LinearGradient(0f,pill.top,0f,pill.top+pill.height()*0.35f,intArrayOf(Color.argb(76,255,255,255),Color.argb(18,255,255,255),Color.TRANSPARENT),floatArrayOf(0f,0.55f,1f),android.graphics.Shader.TileMode.CLAMP)
    })
    val glyphSize=pill.width()*0.60f;val rect=android.graphics.RectF((size-glyphSize)/2f,(size-glyphSize)/2f,(size+glyphSize)/2f,(size+glyphSize)/2f)
    if(chrome){canvas.drawBitmap(original,null,rect,Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))}
    else drawEnamelGlyph(canvas,seed,rect,original)
    canvas.restore()
    canvas.drawRoundRect(full,outerRadius,outerRadius,Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE;strokeWidth=0.8f;color=Color.rgb(240,243,248)})
    return out.asImageBitmap()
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

fun fallbackThemedIcon(original: Bitmap, theme: IconTheme, seed: Long = 0L, preserveBrandColor: Boolean = false): ImageBitmap? {
    if (theme == IconTheme.ORIGINAL) return null
    val size = 128
    if (theme == IconTheme.GLASS_DARK) return runCatching { neonGlassIcon(original, brandColorFor(seed)) }.getOrNull()
    if (theme == IconTheme.GLASS_WHITE) return runCatching { whiteGlassIcon(original, brandColorFor(seed)) }.getOrNull()
    if (theme == IconTheme.ENAMEL_BLUE) return runCatching { enamelBlueIcon(original, seed, preserveBrandColor) }.getOrNull()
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
fun themedIconResource(theme: IconTheme, packageName: String): Int? = when (theme) {
    IconTheme.ORIGINAL -> null
    IconTheme.ENAMEL_BLUE -> null
    IconTheme.GLASS_WHITE -> null // Render each original logo on the shared saturated relief tile.
    IconTheme.GLASS_DARK -> null // Always render each original package logo through the neon template.
}
