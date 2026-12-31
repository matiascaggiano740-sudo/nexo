404: Not Foun
    @Test fun darkAdaptiveAndLegacyMarksShareCenteredOpticalScaleAndInstalledBrandAppsRender() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val blue = android.graphics.Color.rgb(32, 120, 230)
        val foreground = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        Canvas(foreground).drawCircle(64f, 64f, 38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blue })
        val adaptive = android.graphics.drawable.AdaptiveIconDrawable(
            ColorDrawable(android.graphics.Color.MAGENTA), BitmapDrawable(context.resources, foreground)
        )
        val adaptiveOut = renderEmbeddedPackIcon(context, adaptive, EmbeddedIconStyle.DARK_GLASS,
            "org.test.adaptive.scale", "Adaptive").asAndroidBitmap()
        val legacyBitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        Canvas(legacyBitmap).drawCircle(64f, 64f, 38f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blue })
        val legacyOut = renderEmbeddedPackIcon(context, BitmapDrawable(context.resources, legacyBitmap),
            EmbeddedIconStyle.DARK_GLASS, "org.test.legacy.scale", "Legacy").asAndroidBitmap()
        fun coloredBounds(bitmap: Bitmap): android.graphics.Rect {
            var l=bitmap.width; var t=bitmap.height; var r=-1; var b=-1
            for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
                val px=bitmap.getPixel(x,y)
                if (android.graphics.Color.blue(px)>150 && android.graphics.Color.red(px)<100 && android.graphics.Color.green(px)>70) {
                    l=minOf(l,x); t=minOf(t,y); r=maxOf(r,x); b=maxOf(b,y)
                }
            }
            assertTrue("colored OEM mark survives render",r>=l && b>=t)
            return android.graphics.Rect(l,t,r+1,b+1)
        }
        val a=coloredBounds(adaptiveOut); val l=coloredBounds(legacyOut)
        assertTrue("adaptive and old icon optical widths agree: $a / $l",kotlin.math.abs(a.width()-l.width())<=2)
        assertTrue("adaptive and old icon optical heights agree: $a / $l",kotlin.math.abs(a.height()-l.height())<=2)
        assertTrue("adaptive mark centered",kotlin.math.abs(a.centerX()-96)<=2 && kotlin.math.abs(a.centerY()-96)<=2)
        assertTrue("legacy mark centered",kotlin.math.abs(l.centerX()-96)<=2 && kotlin.math.abs(l.centerY()-96)<=2)
        adaptiveOut.recycle(); legacyOut.recycle(); foreground.recycle(); legacyBitmap.recycle()

        val packages=listOf(
            "com.whatsapp","com.spotify.music","com.android.chrome","com.google.android.chrome",
            "com.instagram.android","com.google.android.apps.photos","com.google.android.apps.maps",
            "com.google.android.gm","com.pinterest","com.google.android.youtube","com.zhiliaoapp.musically"
        )
        var installed=0
        packages.distinct().forEach { pkg ->
            val drawable=runCatching { context.packageManager.getApplicationIcon(pkg) }.getOrNull() ?: return@forEach
            val out=renderEmbeddedPackIcon(context,drawable,EmbeddedIconStyle.DARK_GLASS,pkg,pkg).asAndroidBitmap()
            assertEquals("$pkg dark output width",192,out.width); assertEquals("$pkg dark output height",192,out.height)
            assertTrue("$pkg keeps visible pixels",(0 until out.height).sumOf { y -> (0 until out.width).count { x -> android.graphics.Color.alpha(out.getPixel(x,y))>0 } } > 30_000)
            out.recycle(); installed++
        }
        assertTrue("emulator exposes some real app icon drawables for brand smoke tests",installed>=3)
    }
d