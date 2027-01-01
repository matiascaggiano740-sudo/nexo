package com.nexo.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.LruCache

/** Shared, package-specific monochrome glyph source used by every procedural icon pack. */
internal object IconGlyphLibrary {
    const val VERSION = 11
    const val SIZE = 192
    private const val LOGICAL_SIZE = 1000
    private const val PAD = 22f
    private val cache = object : LruCache<String, Bitmap>(4 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val knownPackages = setOf(
        "com.google.android.apps.photos", "com.google.android.apps.youtube.music", "com.android.chrome", "com.google.android.chrome",
        "com.google.android.apps.maps", "com.google.android.apps.messaging", "com.google.android.youtube", "com.google.android.apps.docs",
        "com.google.android.gm", "com.whatsapp", "com.whatsapp.w4b", "com.instagram.android", "org.telegram.messenger",
        "com.spotify.music", "com.google.android.calendar", "com.android.calendar", "com.google.android.dialer", "com.android.phone",
        "com.google.android.GoogleCamera", "com.android.camera2", "com.android.vending", "com.google.android.finsky",
        "com.twitter.android", "com.x.android", "com.twitter.android.lite", "com.instagram.android.lite",
        "com.google.android.apps.tachyon", "com.facebook.orca", "com.facebook.katana", "com.badoo.mobile",
        "com.google.android.apps.messaging", "com.samsung.android.messaging", "com.zhiliaoapp.musically", "com.pinterest", "com.netflix.mediaclient",
        "com.instagram.barcelona", "com.linktree", "link.tree", "com.linktr.ee", "com.google.android.apps.docs.editors.docs",
        "com.google.android.apps.docs.editors.sheets", "com.google.android.apps.docs.editors.slides"
    )

    fun clearCache() { cache.evictAll() }

    fun cacheDiagnostics(): String = "${cache.size()}kb/${cache.snapshot().size}entries"

    fun hasOwnGlyph(packageName: String): Boolean = packageName in knownPackages
    fun hasOwnGlyph(packageHash: Int): Boolean = knownPackages.any { it.hashCode() == packageHash }

    /** Preserve package-specific paths for the existing seed-based renderer API. */
    fun glyph(original: Bitmap, packageHash: Int): Bitmap = glyph(original, knownPackages.firstOrNull { it.hashCode() == packageHash } ?: "seed:$packageHash")

    /** Returns a cached 192px alpha silhouette. Unknown packages use their unique source alpha, never a category glyph. */
    fun glyph(original: Bitmap, packageName: String): Bitmap {
        val key = "glyph-v$VERSION:$packageName"
        cache.get(key)?.takeUnless { it.isRecycled }?.let { return it }
        // All vector geometry is defined in one 1000×1000 logical coordinate space.
        // Downsample exactly once to the shared 192×192 cached glyph bitmap.
        val logical = Bitmap.createBitmap(LOGICAL_SIZE, LOGICAL_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(logical)
        canvas.scale(LOGICAL_SIZE / SIZE.toFloat(), LOGICAL_SIZE / SIZE.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val c = SIZE / 2f
        val box = RectF(PAD, PAD, SIZE - PAD, SIZE - PAD)
        fun p(points: Array<Pair<Float, Float>>, closePath: Boolean = true, stroke: Float = 0f) {
            val path = Path().apply {
                moveTo(points[0].first, points[0].second)
                for (i in 1 until points.size) lineTo(points[i].first, points[i].second)
                if (closePath) close()
            }
            paint.style = if (stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
            paint.strokeWidth = stroke
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        }
        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.TRANSPARENT
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        }
        fun clearPath(path: Path) { canvas.drawPath(path, clearPaint) }
        fun clearCircle(x: Float, y: Float, r: Float) { canvas.drawCircle(x, y, r, clearPaint) }
        fun clearArc(r: RectF, start: Float, sweep: Float, width: Float) {
            canvas.drawArc(r, start, sweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.TRANSPARENT; style = Paint.Style.STROKE; strokeWidth = width
                strokeCap = Paint.Cap.ROUND; xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
            })
        }
        fun circle(x: Float, y: Float, r: Float) = canvas.drawCircle(x, y, r, paint)
        fun drawBrand24(data: String) {
            val brandPath = androidx.core.graphics.PathParser.createPathFromPathData(data) ?: error("Invalid authored brand path")
            canvas.save(); canvas.translate(PAD, PAD); canvas.scale((SIZE - PAD * 2f) / 24f, (SIZE - PAD * 2f) / 24f); canvas.drawPath(brandPath, paint); canvas.restore()
        }
        fun round(r: RectF, radius: Float) = canvas.drawRoundRect(r, radius, radius, paint)
        fun arc(r: RectF, start: Float, sweep: Float, width: Float) {
            canvas.drawArc(r, start, sweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND })
        }
        val h = packageName.hashCode()
        when {
            h == "com.google.android.apps.photos".hashCode() -> drawBrand24("M12.678 16.672c0 2.175.002 4.565-.001 6.494-.001.576-.244.814-.817.833-7.045.078-8.927-7.871-4.468-11.334-1.95.016-4.019.007-5.986.007-1.351 0-1.414-.01-1.405-1.351.258-6.583 7.946-8.275 11.323-3.936L11.308.928c-.001-.695.212-.906.906-.925 6.409-.187 9.16 7.308 4.426 11.326l6.131.002c1.097 0 1.241.105 1.228 1.217-.223 6.723-7.802 8.376-11.321 4.124zm.002-15.284l-.003 9.972c6.56-.465 6.598-9.532.003-9.972zm-1.36 21.224l-.001-9.97c-6.927.598-6.29 9.726.002 9.97zM1.4 11.315l9.95.008c-.527-6.829-9.762-6.367-9.95-.008zm11.238 1.365c.682 6.875 9.67 6.284 9.977.01z")
            h == "com.google.android.apps.youtube.music".hashCode() -> drawBrand24("M12 0C5.376 0 0 5.376 0 12s5.376 12 12 12 12-5.376 12-12S18.624 0 12 0zm0 19.104c-3.924 0-7.104-3.18-7.104-7.104S8.076 4.896 12 4.896s7.104 3.18 7.104 7.104-3.18 7.104-7.104 7.104zm0-13.332c-3.432 0-6.228 2.796-6.228 6.228S8.568 18.228 12 18.228s6.228-2.796 6.228-6.228S15.432 5.772 12 5.772zM9.684 15.54V8.46L15.816 12l-6.132 3.54z")
            h == "com.android.chrome".hashCode() || h == "com.google.android.chrome".hashCode() -> drawBrand24("M12 0C8.21 0 4.831 1.757 2.632 4.501l3.953 6.848A5.454 5.454 0 0 1 12 6.545h10.691A12 12 0 0 0 12 0zM1.931 5.47A11.943 11.943 0 0 0 0 12c0 6.012 4.42 10.991 10.189 11.864l3.953-6.847a5.45 5.45 0 0 1-6.865-2.29zm13.342 2.166a5.446 5.446 0 0 1 1.45 7.09l.002.001h-.002l-5.344 9.257c.206.01.413.016.621.016 6.627 0 12-5.373 12-12 0-1.54-.29-3.011-.818-4.364zM12 16.364a4.364 4.364 0 1 1 0-8.728 4.364 4.364 0 0 1 0 8.728Z")
            h == "com.google.android.apps.maps".hashCode() -> { val pin = Path().apply { moveTo(c, 168f); cubicTo(102f, 129f, 52f, 91f, 52f, 68f); cubicTo(52f, 19f, 140f, 19f, 140f, 68f); cubicTo(140f, 94f, 97f, 137f, c, 168f); close() }; canvas.drawPath(pin, paint); clearCircle(c, 68f, 21f) }
            h == "com.google.android.youtube".hashCode() -> {
                round(RectF(26f, 52f, 166f, 140f), 26f)
                clearPath(Path().apply { moveTo(83f, 70f); lineTo(129f, 96f); lineTo(83f, 122f); close() })
            }
            h == "com.google.android.youtube".hashCode() -> drawBrand24("M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814zM9.545 15.568V8.432L15.818 12l-6.273 3.568z")
            h == "com.google.android.apps.docs".hashCode() -> {
                // Drive's three folded ribbon segments retain an open white triangular center.
                val top = Path().apply { moveTo(75f, 38f); lineTo(97f, 25f); lineTo(158f, 132f); lineTo(137f, 145f); close() }
                val left = Path().apply { moveTo(75f, 38f); lineTo(96f, 25f); lineTo(44f, 126f); lineTo(32f, 148f); lineTo(18f, 126f); close() }
                val base = Path().apply { moveTo(44f, 126f); lineTo(158f, 126f); lineTo(145f, 149f); lineTo(32f, 149f); close() }
                canvas.drawPath(top, paint); canvas.drawPath(left, paint); canvas.drawPath(base, paint)
            }
            h == "com.google.android.gm".hashCode() -> p(arrayOf(29f to 148f, 29f to 52f, 48f to 39f, 96f to 77f, 144f to 39f, 163f to 52f, 163f to 148f, 137f to 148f, 137f to 75f, 96f to 108f, 55f to 75f, 55f to 148f))
            h == "com.whatsapp".hashCode() || h == "com.whatsapp.w4b".hashCode() -> drawBrand24("M17.472 14.382c-.297-.149-1.758-.867-2.03-.967-.273-.099-.471-.148-.67.15-.197.297-.767.966-.94 1.164-.173.199-.347.223-.644.075-.297-.15-1.255-.463-2.39-1.475-.883-.788-1.48-1.761-1.653-2.059-.173-.297-.018-.458.13-.606.134-.133.298-.347.446-.52.149-.174.198-.298.298-.497.099-.198.05-.371-.025-.52-.075-.149-.669-1.612-.916-2.207-.242-.579-.487-.5-.669-.51-.173-.008-.371-.01-.57-.01-.198 0-.52.074-.792.372-.272.297-1.04 1.016-1.04 2.479 0 1.462 1.065 2.875 1.213 3.074.149.198 2.096 3.2 5.077 4.487.709.306 1.262.489 1.694.625.712.227 1.36.195 1.871.118.571-.085 1.758-.719 2.006-1.413.248-.694.248-1.289.173-1.413-.074-.124-.272-.198-.57-.347m-5.421 7.403h-.004a9.87 9.87 0 01-5.031-1.378l-.361-.214-3.741.982.998-3.648-.235-.374a9.86 9.86 0 01-1.51-5.26c.001-5.45 4.436-9.884 9.888-9.884 2.64 0 5.122 1.03 6.988 2.898a9.825 9.825 0 012.893 6.994c-.003 5.45-4.437 9.884-9.885 9.884m8.413-18.297A11.815 11.815 0 0012.05 0C5.495 0 .16 5.335.157 11.892c0 2.096.547 4.142 1.588 5.945L.057 24l6.305-1.654a11.882 11.882 0 005.683 1.448h.005c6.554 0 11.89-5.335 11.893-11.893a11.821 11.821 0 00-3.48-8.413Z")
            h == "com.instagram.android".hashCode() || h == "com.instagram.android.lite".hashCode() -> {
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 14f
                round(RectF(30f, 30f, 162f, 162f), 38f); circle(c, c, 35f); circle(132f, 60f, 8f)
                paint.style = Paint.Style.FILL
            }
            h == "com.badoo.mobile".hashCode() -> {
                // Badoo's friendly heart silhouette, authored as a recognizable white brand mark.
                val heart = Path().apply { moveTo(c, 151f); cubicTo(141f, 115f, 166f, 91f, 160f, 67f); cubicTo(153f, 39f, 119f, 38f, c, 67f); cubicTo(73f, 38f, 39f, 39f, 32f, 67f); cubicTo(26f, 91f, 51f, 115f, c, 151f); close() }
                canvas.drawPath(heart, paint)
            }
            h == "com.google.android.apps.tachyon".hashCode() -> {
                // Meet camera: rounded video body with a distinct right-side lens.
                round(RectF(25f, 48f, 130f, 145f), 23f)
                p(arrayOf(124f to 75f, 166f to 51f, 166f to 142f, 124f to 118f))
                clearPath(Path().apply { addRoundRect(RectF(46f, 68f, 111f, 125f), 10f, 10f, Path.Direction.CW) })
            }
            h == "com.facebook.orca".hashCode() -> {
                // Messenger bubble and lightning bolt, separate from Facebook's f mark.
                val bubble = Path().apply { addRoundRect(RectF(24f, 28f, 168f, 143f), 54f, 54f, Path.Direction.CW); moveTo(49f, 131f); lineTo(40f, 166f); lineTo(81f, 142f); close() }
                canvas.drawPath(bubble, paint)
                clearPath(Path().apply { moveTo(105f, 52f); lineTo(72f, 99f); lineTo(96f, 99f); lineTo(83f, 123f); lineTo(125f, 76f); lineTo(100f, 76f); close() })
            }
            h == "com.facebook.katana".hashCode() -> {
                val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 154f; typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD); textAlign = Paint.Align.CENTER }
                canvas.drawText("f", c + 2f, 153f, text)
            }
            h == "com.google.android.apps.messaging".hashCode() || h == "com.samsung.android.messaging".hashCode() -> drawBrand24("M12 0A12 12 0 0 0 0 12a12 12 0 0 0 12 12 12 12 0 0 0 12-12A12 12 0 0 0 12 0zM4.911 7.089h11.456a2.197 2.197 0 0 1 2.165 2.19v5.863a2.213 2.213 0 0 1-2.177 2.178H8.04c-1.174 0-2.04-.99-2.04-2.178v-4.639L4.503 7.905c-.31-.42-.05-.816.408-.816zm3.415 2.19c-.347 0-.68.21-.68.544 0 .334.333.544.68.544h7.905c.346 0 .68-.21.68-.544 0-.334-.334-.545-.68-.545zm0 2.177c-.347 0-.68.21-.68.544 0 .334.333.544.68.544h7.905c.346 0 .68-.21.68-.544 0-.334-.334-.544-.68-.544zm-.013 2.19c-.346 0-.68.21-.68.544 0 .334.334.544.68.544h5.728c.347 0 .68-.21.68-.544 0-.334-.333-.545-.68-.545z")
            h == "com.google.android.apps.messaging".hashCode() || h == "com.samsung.android.messaging".hashCode() -> drawBrand24("M12 0A12 12 0 0 0 0 12a12 12 0 0 0 12 12 12 12 0 0 0 12-12A12 12 0 0 0 12 0zM4.911 7.089h11.456a2.197 2.197 0 0 1 2.165 2.19v5.863a2.213 2.213 0 0 1-2.177 2.178H8.04c-1.174 0-2.04-.99-2.04-2.178v-4.639L4.503 7.905c-.31-.42-.05-.816.408-.816zm3.415 2.19c-.347 0-.68.21-.68.544 0 .334.333.544.68.544h7.905c.346 0 .68-.21.68-.544 0-.334-.334-.545-.68-.545zm0 2.177c-.347 0-.68.21-.68.544 0 .334.333.544.68.544h7.905c.346 0 .68-.21.68-.544 0-.334-.334-.544-.68-.544zm-.013 2.19c-.346 0-.68.21-.68.544 0 .334.334.544.68.544h5.728c.347 0 .68-.21.68-.544 0-.334-.333-.545-.68-.545z")
            h == "org.telegram.messenger".hashCode() -> {
                // Telegram is the standalone paper plane, never a paper plane punched from a disc.
                val plane = Path().apply {
                    moveTo(20f, 91f); lineTo(171f, 27f); lineTo(137f, 168f)
                    lineTo(96f, 126f); lineTo(70f, 157f); lineTo(69f, 111f); close()
                }
                canvas.drawPath(plane, paint)
                val fold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.TRANSPARENT; style = Paint.Style.STROKE; strokeWidth = 5f
                    strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                    xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
                }
                canvas.drawLine(69f, 111f, 144f, 50f, fold)
                canvas.drawLine(96f, 126f, 111f, 101f, fold)
            }
            h == "com.spotify.music".hashCode() -> drawBrand24("M12 0C5.4 0 0 5.4 0 12s5.4 12 12 12 12-5.4 12-12S18.66 0 12 0zm5.521 17.34c-.24.359-.66.48-1.021.24-2.82-1.74-6.36-2.101-10.561-1.141-.418.122-.779-.179-.899-.539-.12-.421.18-.78.54-.9 4.56-1.021 8.52-.6 11.64 1.32.42.18.479.659.301 1.02zm1.44-3.3c-.301.42-.841.6-1.262.3-3.239-1.98-8.159-2.58-11.939-1.38-.479.12-1.02-.12-1.14-.6-.12-.48.12-1.021.6-1.141C9.6 9.9 15 10.561 18.72 12.84c.361.181.54.78.241 1.2zm.12-3.36C15.24 8.4 8.82 8.16 5.16 9.301c-.6.179-1.2-.181-1.38-.721-.18-.601.18-1.2.72-1.381 4.26-1.26 11.28-1.02 15.721 1.621.539.3.719 1.02.419 1.56-.299.421-1.02.599-1.559.3z")
            h == "com.google.android.calendar".hashCode() || h == "com.android.calendar".hashCode() -> { round(RectF(36f, 31f, 156f, 160f), 20f); clearCircle(68f, 39f, 7f); clearCircle(124f, 39f, 7f); val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.TRANSPARENT; textSize = 70f; typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }; canvas.drawText("31", c, 129f, text) }
            h == "com.google.android.dialer".hashCode() || h == "com.android.phone".hashCode() -> { val path = Path().apply { moveTo(55f, 32f); lineTo(77f, 53f); lineTo(65f, 72f); cubicTo(79f, 100f, 95f, 116f, 122f, 128f); lineTo(140f, 111f); lineTo(163f, 135f); lineTo(148f, 159f); cubicTo(112f, 165f, 33f, 91f, 39f, 52f); close() }; canvas.drawPath(path, paint) }
            h == "com.google.android.GoogleCamera".hashCode() || h == "com.android.camera2".hashCode() -> { round(RectF(30f, 51f, 162f, 145f), 21f); round(RectF(58f, 38f, 107f, 57f), 8f); clearCircle(c, 98f, 31f); circle(c, 98f, 16f) }
            h == "com.android.vending".hashCode() || h == "com.google.android.finsky".hashCode() -> drawBrand24("M22.018 13.298l-3.919 2.218-3.515-3.493 3.543-3.521 3.891 2.202a1.49 1.49 0 0 1 0 2.594zM1.337.924a1.486 1.486 0 0 0-.112.568v21.017c0 .217.045.419.124.6l11.155-11.087L1.337.924zm12.207 10.065l3.258-3.238L3.45.195a1.466 1.466 0 0 0-.946-.179l11.04 10.973zm0 2.067l-11 10.933c.298.036.612-.016.906-.183l13.324-7.54-3.23-3.21z")
            h == "com.twitter.android".hashCode() || h == "com.x.android".hashCode() || h == "com.twitter.android.lite".hashCode() -> {
                // X's tapered, asymmetric wordmark silhouette; not two generic crossing strokes.
                fun sx(x: Float) = 25f + (x - 1.25f) * 5.9f
                fun sy(y: Float) = 28f + (y - 2.25f) * 5.9f
                val mark = Path().apply {
                    moveTo(sx(18.244f), sy(2.25f)); lineTo(sx(21.552f), sy(2.25f))
                    lineTo(sx(14.325f), sy(10.51f)); lineTo(sx(22.827f), sy(21.75f))
                    lineTo(sx(16.17f), sy(21.75f)); lineTo(sx(10.956f), sy(14.933f))
                    lineTo(sx(4.989f), sy(21.75f)); lineTo(sx(1.681f), sy(21.75f))
                    lineTo(sx(9.411f), sy(12.915f)); lineTo(sx(1.254f), sy(2.25f))
                    lineTo(sx(8.08f), sy(2.25f)); lineTo(sx(12.793f), sy(8.481f)); close()
                }
                canvas.drawPath(mark, paint)
            }
            h == "com.zhiliaoapp.musically".hashCode() -> { val note = Path().apply { moveTo(106f, 31f); lineTo(134f, 31f); cubicTo(136f, 51f, 147f, 63f, 166f, 67f); lineTo(166f, 94f); cubicTo(150f, 92f, 137f, 86f, 127f, 77f); lineTo(127f, 125f); cubicTo(127f, 172f, 54f, 177f, 45f, 136f); cubicTo(35f, 92f, 84f, 76f, 105f, 91f); lineTo(105f, 119f); cubicTo(81f, 104f, 66f, 117f, 71f, 135f); cubicTo(77f, 155f, 104f, 147f, 104f, 129f); close() }; canvas.drawPath(note, paint) }
            h == "com.pinterest".hashCode() -> drawBrand24("M12.017 0C5.396 0 .029 5.367.029 11.987c0 5.079 3.158 9.417 7.618 11.162-.105-.949-.199-2.403.041-3.439.219-.937 1.406-5.957 1.406-5.957s-.359-.72-.359-1.781c0-1.663.967-2.911 2.168-2.911 1.024 0 1.518.769 1.518 1.688 0 1.029-.653 2.567-.992 3.992-.285 1.193.6 2.165 1.775 2.165 2.128 0 3.768-2.245 3.768-5.487 0-2.861-2.063-4.869-5.008-4.869-3.41 0-5.409 2.562-5.409 5.199 0 1.033.394 2.143.889 2.741.099.12.112.225.085.345-.09.375-.293 1.199-.334 1.363-.053.225-.172.271-.401.165-1.495-.69-2.433-2.878-2.433-4.646 0-3.776 2.748-7.252 7.92-7.252 4.158 0 7.392 2.967 7.392 6.923 0 4.135-2.607 7.462-6.233 7.462-1.214 0-2.354-.629-2.758-1.379l-.749 2.848c-.269 1.045-1.004 2.352-1.498 3.146 1.123.345 2.306.535 3.55.535 6.607 0 11.985-5.365 11.985-11.987C23.97 5.39 18.592.026 11.985.026L12.017 0z")
            h == "com.netflix.mediaclient".hashCode() -> p(arrayOf(42f to 34f, 70f to 34f, 123f to 127f, 123f to 34f, 151f to 34f, 151f to 158f, 123f to 158f, 70f to 66f, 70f to 158f, 42f to 158f))
            packageName == "com.instagram.barcelona" -> drawBrand24("M18.263 11.097c-.03-3.486-1.92-5.586-5.111-5.586-2.13 0-3.922.963-4.863 2.499l2.062 1.438c.535-.843 1.272-1.543 2.628-1.543 1.528 0 2.318.85 2.544 2.431a15 15 0 0 0-2.236-.173c-4.125 0-6.068 1.867-6.068 4.336s1.943 3.99 4.804 3.99c3.139 0 5.013-2.115 5.781-4.735.798.361 1.348 1.204 1.348 2.47 0 3.387-3.907 5.232-7.22 5.232-4.885 0-8.077-3.207-8.077-8.424 0-6.392 4.223-10.487 9.9-10.487 3.808 0 5.69 1.671 6.97 3.914l2.108-1.475C21.44 2.078 18.331 0 13.663 0 6.227 0 1.168 5.277 1.168 12.934c0 7 4.953 11.066 10.856 11.066 4.878 0 9.809-2.846 9.809-7.716 0-2.545-1.46-4.231-3.569-5.187m-6.33 4.855c-1.077 0-2.026-.512-2.026-1.453 0-1.483 1.822-1.934 3.606-1.934.678 0 1.34.045 1.927.173-.422 1.927-1.671 3.215-3.508 3.214Z")
            packageName in setOf("com.linktree", "link.tree", "com.linktr.ee") -> {
                // Linktree: a central stem and three connected circular nodes; the linked circles
                // remain recognizable in monochrome and do not include a square app tile.
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 13f; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
                canvas.drawLine(c, 62f, c, 142f, paint)
                canvas.drawLine(57f, 82f, c, 60f, paint); canvas.drawLine(c, 60f, 135f, 82f, paint)
                canvas.drawLine(68f, 121f, c, 102f, paint); canvas.drawLine(c, 102f, 124f, 121f, paint)
                paint.style = Paint.Style.FILL
                circle(c, 49f, 15f); circle(48f, 85f, 15f); circle(144f, 85f, 15f); circle(64f, 128f, 14f); circle(128f, 128f, 14f); circle(c, 151f, 15f)
                clearCircle(c, 49f, 6f); clearCircle(48f, 85f, 6f); clearCircle(144f, 85f, 6f); clearCircle(64f, 128f, 5f); clearCircle(128f, 128f, 5f); clearCircle(c, 151f, 6f)
            }
            else -> {
                val src = IntArray(original.width * original.height); original.getPixels(src, 0, original.width, 0, 0, original.width, original.height)
                var left = original.width; var top = original.height; var right = -1; var bottom = -1
                src.forEachIndexed { i, px -> if (Color.alpha(px) > 24) { val x = i % original.width; val y = i / original.width; if (x < left) left = x; if (x > right) right = x; if (y < top) top = y; if (y > bottom) bottom = y } }
                if (right < left || bottom < top) {
                    val letter = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { color = Color.WHITE; textSize = 122f; typeface = android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD); textAlign = Paint.Align.CENTER }
                    val initial = packageName.substringAfterLast('.').firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                    val metrics = letter.fontMetrics
                    canvas.drawText(initial, c, c - (metrics.ascent + metrics.descent) / 2f, letter)
                } else {
                    val crop = Bitmap.createBitmap(original, left, top, right - left + 1, bottom - top + 1)
                    val mask = Bitmap.createBitmap(crop.width, crop.height, Bitmap.Config.ARGB_8888)
                    val alpha = IntArray(crop.width * crop.height); crop.getPixels(alpha, 0, crop.width, 0, 0, crop.width, crop.height)
                    for (i in alpha.indices) alpha[i] = Color.argb(Color.alpha(alpha[i]), 255, 255, 255)
                    mask.setPixels(alpha, 0, crop.width, 0, 0, crop.width, crop.height)
                    val sourceWidth = crop.width.toFloat()
                    val sourceHeight = crop.height.toFloat()
                    val scale = minOf(box.width() / sourceWidth, box.height() / sourceHeight)
                    val fittedWidth = sourceWidth * scale
                    val fittedHeight = sourceHeight * scale
                    val fitted = RectF(
                        c - fittedWidth / 2f, c - fittedHeight / 2f,
                        c + fittedWidth / 2f, c + fittedHeight / 2f
                    )
                    canvas.drawBitmap(mask, null, fitted, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    mask.recycle(); crop.recycle()
                }
            }
        }
        val result = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        Canvas(result).drawBitmap(logical, null, RectF(0f, 0f, SIZE.toFloat(), SIZE.toFloat()), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        logical.recycle()
        cache.put(key, result)
        return result
    }
}
