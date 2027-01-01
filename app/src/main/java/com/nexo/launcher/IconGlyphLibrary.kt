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
    const val VERSION = 10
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
        fun round(r: RectF, radius: Float) = canvas.drawRoundRect(r, radius, radius, paint)
        fun arc(r: RectF, start: Float, sweep: Float, width: Float) {
            canvas.drawArc(r, start, sweep, false, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND })
        }
        val h = packageName.hashCode()
        when {
            h == "com.google.android.apps.photos".hashCode() -> {
                // Four separate, broad rounded blades with a clear hub and diagonal seams form the Photos pinwheel.
                repeat(4) { index ->
                    canvas.save(); canvas.rotate(index * 90f, c, c)
                    val petal = Path().apply {
                        moveTo(91f, 79f)
                        cubicTo(75f, 68f, 59f, 51f, 65f, 34f)
                        cubicTo(72f, 14f, 99f, 11f, 117f, 24f)
                        cubicTo(137f, 39f, 130f, 62f, 113f, 74f)
                        cubicTo(105f, 79f, 98f, 81f, 91f, 79f)
                        close()
                    }
                    canvas.drawPath(petal, paint)
                    canvas.restore()
                }
                clearCircle(c, c, 17f)
                val seam = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.TRANSPARENT; style = Paint.Style.STROKE; strokeWidth = 5f
                    strokeCap = Paint.Cap.ROUND; xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
                }
                repeat(4) { i ->
                    canvas.save(); canvas.rotate(45f + i * 90f, c, c)
                    canvas.drawLine(c, c - 17f, c, c - 61f, seam)
                    canvas.restore()
                }
            }
            h == "com.google.android.apps.youtube.music".hashCode() -> {
                // YouTube Music disc: preserve the outer rim and center, cut a clear ring between them,
                // then cut the play mark through both packs' monochrome silhouette.
                circle(c, c, 75f)
                clearArc(RectF(c - 55f, c - 55f, c + 55f, c + 55f), 0f, 360f, 9f)
                clearPath(Path().apply { moveTo(79f, 52f); lineTo(145f, c); lineTo(79f, 140f); close() })
            }
            h == "com.android.chrome".hashCode() || h == "com.google.android.chrome".hashCode() -> {
                // Chrome's three-lobed circular mark: remove a Y-shaped seam from a disk,
                // stopping at a separate outlined center so no spokes cross the hub.
                circle(c, c, 76f)
                clearCircle(c, c, 31f)
                val seam = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.TRANSPARENT; style = Paint.Style.STROKE; strokeWidth = 8f
                    strokeCap = Paint.Cap.ROUND; xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
                }
                canvas.drawLine(c, 22f, c, 65f, seam)
                canvas.drawLine(34f, 132f, 72f, 110f, seam)
                canvas.drawLine(158f, 132f, 120f, 110f, seam)
                circle(c, c, 27f); clearCircle(c, c, 17f)
            }
            h == "com.google.android.apps.maps".hashCode() -> { val pin = Path().apply { moveTo(c, 168f); cubicTo(102f, 129f, 52f, 91f, 52f, 68f); cubicTo(52f, 19f, 140f, 19f, 140f, 68f); cubicTo(140f, 94f, 97f, 137f, c, 168f); close() }; canvas.drawPath(pin, paint); clearCircle(c, 68f, 21f) }
            h == "com.google.android.apps.messaging".hashCode() -> { val b = Path().apply { addRoundRect(RectF(28f, 40f, 164f, 132f), 30f, 30f, Path.Direction.CW); moveTo(54f, 124f); lineTo(40f, 158f); lineTo(87f, 128f); close() }; canvas.drawPath(b, paint); listOf(64f, 96f, 128f).forEach { clearCircle(it, 86f, 6f) } }
            h == "com.google.android.youtube".hashCode() -> {
                round(RectF(26f, 52f, 166f, 140f), 26f)
                clearPath(Path().apply { moveTo(83f, 70f); lineTo(129f, 96f); lineTo(83f, 122f); close() })
            }
            h == "com.google.android.apps.docs".hashCode() -> {
                // Drive's three folded ribbon segments retain an open white triangular center.
                val top = Path().apply { moveTo(75f, 38f); lineTo(97f, 25f); lineTo(158f, 132f); lineTo(137f, 145f); close() }
                val left = Path().apply { moveTo(75f, 38f); lineTo(96f, 25f); lineTo(44f, 126f); lineTo(32f, 148f); lineTo(18f, 126f); close() }
                val base = Path().apply { moveTo(44f, 126f); lineTo(158f, 126f); lineTo(145f, 149f); lineTo(32f, 149f); close() }
                canvas.drawPath(top, paint); canvas.drawPath(left, paint); canvas.drawPath(base, paint)
            }
            h == "com.google.android.gm".hashCode() -> p(arrayOf(29f to 148f, 29f to 52f, 48f to 39f, 96f to 77f, 144f to 39f, 163f to 52f, 163f to 148f, 137f to 148f, 137f to 75f, 96f to 108f, 55f to 75f, 55f to 148f))
            h == "com.whatsapp".hashCode() || h == "com.whatsapp.w4b".hashCode() -> {
                // A clear chat-bubble ring and a separate, filled receiver keep the mark readable
                // in monochrome; the former cut-out arc accidentally made the whole bubble look spiral.
                val bubble = Path().apply {
                    addRoundRect(RectF(31f, 25f, 161f, 151f), 54f, 54f, Path.Direction.CW)
                    moveTo(61f, 137f); lineTo(35f, 168f); lineTo(88f, 150f); close()
                }
                canvas.drawPath(bubble, paint)
                clearCircle(96f, 88f, 45f)
                val handset = Path().apply {
                    moveTo(70f, 61f)
                    cubicTo(74f, 57f, 81f, 58f, 85f, 63f)
                    lineTo(96f, 77f); cubicTo(99f, 81f, 97f, 85f, 92f, 90f)
                    cubicTo(97f, 101f, 105f, 109f, 116f, 114f)
                    cubicTo(120f, 109f, 124f, 107f, 128f, 111f)
                    lineTo(140f, 121f); cubicTo(145f, 125f, 144f, 132f, 139f, 136f)
                    cubicTo(134f, 141f, 127f, 142f, 120f, 139f)
                    cubicTo(97f, 130f, 77f, 110f, 68f, 87f)
                    cubicTo(65f, 78f, 65f, 67f, 70f, 61f); close()
                }
                canvas.drawPath(handset, paint)
            }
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
            h == "com.google.android.apps.messaging".hashCode() || h == "com.samsung.android.messaging".hashCode() -> {
                val bubble = Path().apply { addRoundRect(RectF(25f, 35f, 167f, 139f), 31f, 31f, Path.Direction.CW); moveTo(53f, 131f); lineTo(41f, 163f); lineTo(84f, 138f); close() }
                canvas.drawPath(bubble, paint)
                listOf(66f, 96f, 126f).forEach { clearCircle(it, 87f, 7f) }
            }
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
            h == "com.spotify.music".hashCode() -> {
                // Spotify's three broad, separate signature waves, without the green disc.
                val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 13f
                    strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
                }
                fun wave(path: Path) { canvas.drawPath(path, wavePaint) }
                wave(Path().apply { moveTo(34f, 68f); cubicTo(70f, 43f, 126f, 48f, 160f, 70f) })
                wave(Path().apply { moveTo(44f, 96f); cubicTo(73f, 77f, 119f, 81f, 148f, 99f) })
                wave(Path().apply { moveTo(57f, 122f); cubicTo(80f, 109f, 113f, 111f, 135f, 125f) })
            }
            h == "com.google.android.calendar".hashCode() || h == "com.android.calendar".hashCode() -> { round(RectF(36f, 31f, 156f, 160f), 20f); clearCircle(68f, 39f, 7f); clearCircle(124f, 39f, 7f); val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.TRANSPARENT; textSize = 70f; typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }; canvas.drawText("31", c, 129f, text) }
            h == "com.google.android.dialer".hashCode() || h == "com.android.phone".hashCode() -> { val path = Path().apply { moveTo(55f, 32f); lineTo(77f, 53f); lineTo(65f, 72f); cubicTo(79f, 100f, 95f, 116f, 122f, 128f); lineTo(140f, 111f); lineTo(163f, 135f); lineTo(148f, 159f); cubicTo(112f, 165f, 33f, 91f, 39f, 52f); close() }; canvas.drawPath(path, paint) }
            h == "com.google.android.GoogleCamera".hashCode() || h == "com.android.camera2".hashCode() -> { round(RectF(30f, 51f, 162f, 145f), 21f); round(RectF(58f, 38f, 107f, 57f), 8f); clearCircle(c, 98f, 31f); circle(c, 98f, 16f) }
            h == "com.android.vending".hashCode() || h == "com.google.android.finsky".hashCode() -> { p(arrayOf(53f to 29f, 153f to 96f, 53f to 163f)); val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.TRANSPARENT; style = Paint.Style.STROKE; strokeWidth = 7f; xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }; canvas.drawLine(80f, 47f, 109f, 145f, cut); canvas.drawLine(57f, 96f, 135f, 96f, cut) }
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
            h == "com.pinterest".hashCode() -> { circle(c, c, 74f); val cutout = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.TRANSPARENT; textSize = 128f; typeface = android.graphics.Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR) }; canvas.drawText("P", c, 142f, cutout) }
            h == "com.netflix.mediaclient".hashCode() -> p(arrayOf(42f to 34f, 70f to 34f, 123f to 127f, 123f to 34f, 151f to 34f, 151f to 158f, 123f to 158f, 70f to 66f, 70f to 158f, 42f to 158f))
            packageName == "com.instagram.barcelona" -> {
                // Threads' spiral @-like glyph, drawn as a bold open path with a clear center.
                val mark = Path().apply {
                    moveTo(137f, 71f)
                    cubicTo(126f, 41f, 102f, 29f, 77f, 36f)
                    cubicTo(43f, 46f, 34f, 87f, 43f, 119f)
                    cubicTo(53f, 153f, 87f, 166f, 117f, 151f)
                    cubicTo(144f, 138f, 151f, 106f, 132f, 91f)
                    cubicTo(111f, 74f, 78f, 80f, 73f, 103f)
                    cubicTo(68f, 126f, 94f, 139f, 112f, 125f)
                    cubicTo(124f, 116f, 121f, 101f, 111f, 98f)
                }
                paint.style = Paint.Style.STROKE; paint.strokeWidth = 13f; paint.strokeCap = Paint.Cap.ROUND; paint.strokeJoin = Paint.Join.ROUND
                canvas.drawPath(mark, paint); paint.style = Paint.Style.FILL
            }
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
