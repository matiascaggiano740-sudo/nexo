package com.nexo.launcher

import android.util.Log
import android.util.Base64
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class HomePersonalizationSmokeTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    private val prefsToRestore = listOf("nexo_recovery", "nexo_icon_selector", "nexo_temas", "nexo_icon_settings")
    private var originalPreferences: Map<String, Map<String, Any?>> = emptyMap()
    private var hadOriginalIncident = false
    private var originalIncident: ByteArray? = null

    @Before
    fun capturePersistentStateBeforeTest() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        originalPreferences = prefsToRestore.associateWith { name ->
            ctx.getSharedPreferences(name, android.content.Context.MODE_PRIVATE).all.mapValues { (_, value) ->
                if (value is Set<*>) value.filterIsInstance<String>().toSet() else value
            }
        }
        val incident = java.io.File(ctx.filesDir, "nexo_last_crash.json")
        hadOriginalIncident = incident.exists()
        originalIncident = if (hadOriginalIncident) incident.readBytes() else null

        val recovery = ctx.getSharedPreferences("nexo_recovery", android.content.Context.MODE_PRIVATE)
        check(recovery.edit().clear().commit()) { "Failed to clear recovery preferences before test" }
        if (incident.exists()) check(incident.delete()) { "Failed to clear incident file before test" }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
    }

    @org.junit.After
    fun resetTransientActivityStateBetweenTests() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        instrumentation.runOnMainSync {
            val activity = composeRule.activity
            activity.currentFocus?.clearFocus()
            (activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)
                ?.hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
        prefsToRestore.forEach { name ->
            val editor = ctx.getSharedPreferences(name, android.content.Context.MODE_PRIVATE).edit().clear()
            originalPreferences[name].orEmpty().forEach { (key, value) ->
                when (value) {
                    is String -> editor.putString(key, value)
                    is Boolean -> editor.putBoolean(key, value)
                    is Int -> editor.putInt(key, value)
                    is Long -> editor.putLong(key, value)
                    is Float -> editor.putFloat(key, value)
                    is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                    null -> editor.remove(key)
                    else -> error("Unsupported SharedPreferences value for $name/$key: ${value::class.java.name}")
                }
            }
            check(editor.commit()) { "Failed to restore SharedPreferences: $name" }
        }
        val incident = java.io.File(ctx.filesDir, "nexo_last_crash.json")
        if (hadOriginalIncident) {
            incident.writeBytes(originalIncident ?: error("Incident snapshot is missing"))
            check(incident.readBytes().contentEquals(originalIncident!!)) { "Failed to restore incident file" }
        } else if (incident.exists()) {
            check(incident.delete()) { "Failed to remove test-created incident file" }
        }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
    }

    @Test fun selectorShowsPhoneOriginalAndThreeReferenceTreatments() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(8_000) { composeRule.onAllNodesWithTag("home-edit-overlay").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("edit-configure").performClick()
        composeRule.onNodeWithTag("configure-home-icons").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("unified-icon-entry-system", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val list = composeRule.onNodeWithTag("icon-pack-settings")
        val ids = listOf("system", "dark_glass_embedded", "white_glass", "enamel_blue_embedded")
        ids.forEach { id ->
            val tag = "unified-icon-entry-$id"
            list.performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag, useUnmergedTree = true).assertExists()
        }
        val expectedTitles = mapOf(
            "system" to "Original del teléfono",
            "dark_glass_embedded" to "Oscuro",
            "white_glass" to "Blanco",
            "enamel_blue_embedded" to "Tintado",
        )
        expectedTitles.forEach { (id, title) ->
            list.performScrollToNode(hasTestTag("icon-entry-title-$id"))
            composeRule.onNodeWithTag("icon-entry-title-$id").assertTextContains(title)
        }
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            val bytes = java.io.ByteArrayOutputStream().use { output -> bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, output); output.toByteArray() }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part -> Log.i("NexoIconSelectorCapture", "SELECTOR_$index:$part") }
        } finally { bitmap.recycle() }
        composeRule.onNodeWithTag("icon-entry-select-home-enamel_blue_embedded").performClick()
        composeRule.onNodeWithTag("icon-selector-apply-home").assertExists().assertIsEnabled().performClick()
        composeRule.waitUntil(5_000) {
            IconSelectorStore.selectedEmbeddedId(InstrumentationRegistry.getInstrumentation().targetContext) == "enamel_blue_embedded"
        }
        assertEquals("Applying Tintado persists its exact id", "enamel_blue_embedded", IconSelectorStore.selectedEmbeddedId(InstrumentationRegistry.getInstrumentation().targetContext))
    }

    @Test fun selectedEnamelWhiteAndDarkThemesCaptureAllSurfacesAndNeverFallBackToOriginal() {
        val homePrefs=composeRule.activity.getSharedPreferences("nexo_home", android.content.Context.MODE_PRIVATE)
        val oldPages=homePrefs.getString("pages",null);val oldPackages=homePrefs.getString("packages",null)
        val oldDock=homePrefs.getString("dock_packages",null);val oldPage=homePrefs.getInt("current_page",0)
        val oldRecents=homePrefs.getString(RECENT_APPS_PREFERENCE,null)
        val personalPrefs=composeRule.activity.getSharedPreferences("nexo_personalization", android.content.Context.MODE_PRIVATE)
        val oldPrimary=personalPrefs.getInt("primary_page",0)
        val selectorPrefs=composeRule.activity.getSharedPreferences("nexo_icon_selector", android.content.Context.MODE_PRIVATE)
        val oldSelector=HashMap(selectorPrefs.all)
        try {
            val desired=listOf(
                "com.google.android.apps.photos", "com.google.android.apps.youtube.music", "com.android.chrome", "com.google.android.apps.maps",
                "com.google.android.apps.messaging", "com.google.android.youtube", "com.google.android.apps.docs", "com.google.android.gm"
            )
            val missing=desired.filter { runCatching { composeRule.activity.packageManager.getApplicationInfo(it,0) }.isFailure }
            check(missing.isEmpty()) { "Theme screenshot emulator is missing required apps: ${missing.joinToString()}" }
            val glyphSource=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888)
            glyphSource.eraseColor(android.graphics.Color.TRANSPARENT)
            android.graphics.Canvas(glyphSource).drawCircle(32f,32f,23f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})
            val knownGlyphPackages=listOf("com.google.android.apps.photos","com.google.android.apps.youtube.music","com.android.chrome","com.google.android.apps.maps","com.google.android.apps.messaging","com.google.android.youtube","com.google.android.apps.docs","com.google.android.gm","com.whatsapp","com.instagram.android","org.telegram.messenger","com.spotify.music","com.google.android.calendar","com.google.android.dialer","com.google.android.GoogleCamera","com.android.vending","com.twitter.android","com.zhiliaoapp.musically","com.pinterest","com.netflix.mediaclient")
            knownGlyphPackages.forEach { pkg ->
                check(IconGlyphLibrary.hasOwnGlyph(pkg)) { "Shared glyph library lacks required brand path $pkg" }
                val glyph=IconGlyphLibrary.glyph(glyphSource,pkg)
                check(glyph.width==192&&glyph.height==192) { "$pkg glyph must render at 192px" }
                val pixels=IntArray(glyph.width*glyph.height);glyph.getPixels(pixels,0,glyph.width,0,0,glyph.width,glyph.height)
                check(pixels.any{android.graphics.Color.alpha(it)>20}) { "$pkg own glyph is empty" }
                check(IconGlyphLibrary.glyph(glyphSource,pkg)===glyph) { "$pkg glyph cache is not reused" }
                val themed=fallbackThemedIcon(glyphSource,IconTheme.GLASS_WHITE,pkg.hashCode().toLong())!!.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                check(themed.width==192&&themed.height==192) { "$pkg Blanco Relieve output dimensions are invalid" }
                val nonTransparent=IntArray(themed.width*themed.height);themed.getPixels(nonTransparent,0,themed.width,0,0,themed.width,themed.height)
                check(nonTransparent.count{android.graphics.Color.alpha(it)>0}>2_000) { "$pkg Blanco Relieve logo rendering is missing" }
                check(whiteGlassPixelContract(themed)) { "$pkg Blanco Relieve pixel contract failed: expected blue-white tile corner and a colored halo around its own glyph" }
                themed.recycle()
            }
            val unknownA="org.example.unknown.alpha";val unknownB="org.example.unknown.beta"
            val unknownCircle=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888).apply{android.graphics.Canvas(this).drawCircle(32f,32f,20f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.BLUE})}
            val unknownSquare=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888).apply{android.graphics.Canvas(this).drawRoundRect(10f,8f,54f,56f,3f,3f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.GREEN})}
            check(!IconGlyphLibrary.hasOwnGlyph(unknownA)&&!IconGlyphLibrary.hasOwnGlyph(unknownB)) { "Unknown fallback samples accidentally resolve to authored brand paths" }
            val fallbackA=IconGlyphLibrary.glyph(unknownCircle,unknownA);val fallbackB=IconGlyphLibrary.glyph(unknownSquare,unknownB)
            check(fallbackA!==fallbackB) { "Unknown applications must retain their own silhouette, not share a generic glyph" }
            check(IconGlyphLibrary.glyph(unknownCircle,unknownA)===fallbackA) { "Unknown glyph cache is not reused" }
            glyphSource.recycle();unknownCircle.recycle();unknownSquare.recycle()
            val installedApps=loadApps(composeRule.activity,IconTheme.ORIGINAL)
            val unknownPackages=installedApps.filter{!IconGlyphLibrary.hasOwnGlyph(it.pkg)&&it.pkg!=composeRule.activity.packageName}.take(2).map{it.pkg}
            check(unknownPackages.size==2) { "Need two installed apps without authored brand glyphs; found=${installedApps.filter{!IconGlyphLibrary.hasOwnGlyph(it.pkg)}.map{it.pkg}}" }
            val namedFallbacks=unknownPackages.map{pkg->installedApps.first{it.pkg==pkg}.let{"${it.label} ($pkg)"}}
            Log.i("NexoGlyphFallbackSamples","PACK_UNKNOWN_APPS=${namedFallbacks.joinToString("; ")}")
            val page=MutableList(HomeGrid.CELL_COUNT){"-"};(desired+unknownPackages).forEachIndexed{index,pkg->page[HomeGrid.HEADER_CELLS+index]=pkg}
            homePrefs.edit().putString("pages",listOf(page).joinToString("~"){it.joinToString("|")})
                .putString("packages",page.joinToString("|")).putString("dock_packages","")
                .putString(RECENT_APPS_PREFERENCE,desired.joinToString("|"))
                .putInt("current_page",0).commit()
            personalPrefs.edit().putInt("primary_page",0).commit()
            // A manual icon choice left by another test must not override the theme pack under test.
            IconSelectorStore.clearManualSelection(composeRule.activity)
            captureSelectedThemeScreenshot(IconTheme.ENAMEL_BLUE, "ENAMEL_BLUE", unknownPackages)
            captureSelectedThemeScreenshot(IconTheme.GLASS_WHITE, "GLASS_WHITE", unknownPackages)
            captureSelectedThemeScreenshot(IconTheme.GLASS_DARK, "GLASS_DARK", unknownPackages)
            val neonSample="com.google.android.gm"
            val neonSource=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888).apply{android.graphics.Canvas(this).drawCircle(32f,32f,23f,android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{color=android.graphics.Color.RED})}
            val neonBitmap=fallbackThemedIcon(neonSource,IconTheme.GLASS_DARK,neonSample.hashCode().toLong())!!.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            val neonMetrics=neonPixelDiagnostics(neonBitmap)
            Log.i("NexoNeonPixelContract",neonMetrics)
            check(neonPixelContract(neonBitmap)) { "Negro Neón pixel contract failed: $neonMetrics" }
            val enamelBitmap=fallbackThemedIcon(neonSource,IconTheme.ENAMEL_BLUE,"com.google.android.apps.maps".hashCode().toLong())!!.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            val enamelMetrics=enamelBluePixelDiagnostics(enamelBitmap)
            Log.i("NexoEnamelPixelContract",enamelMetrics)
            check(enamelBluePixelContract(enamelBitmap)) { "Esmalte Azul pixel contract failed: $enamelMetrics" }
            enamelBitmap.recycle();neonBitmap.recycle();neonSource.recycle()
        } finally {
            val edit=homePrefs.edit().putInt("current_page",oldPage)
            if(oldPages==null)edit.remove("pages") else edit.putString("pages",oldPages)
            if(oldPackages==null)edit.remove("packages") else edit.putString("packages",oldPackages)
            if(oldDock==null)edit.remove("dock_packages") else edit.putString("dock_packages",oldDock)
            if(oldRecents==null)edit.remove(RECENT_APPS_PREFERENCE) else edit.putString(RECENT_APPS_PREFERENCE,oldRecents)
            selectorPrefs.edit().clear().apply{oldSelector.forEach{(k,v)->when(v){is String->putString(k,v);is Set<*>->putStringSet(k,v.filterIsInstance<String>().toSet());is Int->putInt(k,v);is Long->putLong(k,v);is Boolean->putBoolean(k,v);is Float->putFloat(k,v)}}}.commit()
            edit.commit();personalPrefs.edit().putInt("primary_page",oldPrimary).commit();composeRule.activityRule.scenario.recreate();composeRule.waitForIdle()
        }
    }

    private fun captureSelectedThemeScreenshot(theme: IconTheme, tag: String, unknownPackages: List<String> = emptyList()) {
        val prefs = composeRule.activity.getSharedPreferences("nexo_icon_settings", android.content.Context.MODE_PRIVATE)
        val previousTheme = prefs.getString("theme", "original")
        prefs.edit().putString("theme", theme.key).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
        val activity = composeRule.activity
        val themedApps = loadApps(activity, theme)
        val requiredPackages=listOf(
            "com.google.android.apps.photos", "com.google.android.apps.youtube.music", "com.android.chrome", "com.google.android.apps.maps",
            "com.google.android.apps.messaging", "com.google.android.youtube", "com.google.android.apps.docs", "com.google.android.gm"
        )+unknownPackages
        val requiredApps=requiredPackages.map { pkg ->
            val app=themedApps.firstOrNull{it.pkg==pkg} ?: error("${theme.title}: missing $pkg from app drawer")
            check(app.usesThemeAsset || theme==IconTheme.ORIGINAL) { "${theme.title}: $pkg kept its untouched original" }
            if(theme==IconTheme.ENAMEL_BLUE) {
                val bitmap=app.icon.asAndroidBitmap();val center=bitmap.width/2
                if(pkg=="com.android.chrome" || pkg=="com.google.android.chrome") {
                    var colored=0
                    for(y in center-16..center+16 step 3)for(x in center-16..center+16 step 3){val c=bitmap.getPixel(x,y);if(maxOf(android.graphics.Color.red(c),android.graphics.Color.green(c),android.graphics.Color.blue(c))-minOf(android.graphics.Color.red(c),android.graphics.Color.green(c),android.graphics.Color.blue(c))>32)colored++}
                    check(colored>6) { "${theme.title}: Chrome must retain its multicolor native logo" }
                } else {
                    val corner=bitmap.getPixel(12,96)
                    check(android.graphics.Color.blue(corner)>android.graphics.Color.red(corner)*1.25f && android.graphics.Color.blue(corner)>android.graphics.Color.green(corner)*1.05f) { "${theme.title}: $pkg must use the deep-blue enamel tile" }
                    var blueTones=mutableSetOf<Int>()
                    for(y in center-55..center+55 step 2)for(x in center-55..center+55 step 2){
                        val c=bitmap.getPixel(x,y)
                        val red=android.graphics.Color.red(c);val green=android.graphics.Color.green(c);val blue=android.graphics.Color.blue(c)
                        if(android.graphics.Color.alpha(c)>160&&blue>red*1.25f&&blue>green*1.05f) {
                            val bucket=((red/10) shl 16) or ((green/10) shl 8) or (blue/10)
                            blueTones.add(bucket)
                        }
                    }
                    check(blueTones.size>=3) { "${theme.title}: $pkg enamel glyph must contain at least three vivid blue shades" }
                }
            }
            if(theme==IconTheme.GLASS_WHITE || theme==IconTheme.GLASS_DARK) {
                val bitmap=app.icon.asAndroidBitmap();var nonTile=0
                val center=bitmap.width/2
                for(y in center-bitmap.width/3 until center+bitmap.width/3 step 4)for(x in center-bitmap.width/3 until center+bitmap.width/3 step 4){
                    val c=bitmap.getPixel(x,y)
                    val tileLike=if(theme==IconTheme.GLASS_WHITE) android.graphics.Color.red(c)>242 && android.graphics.Color.green(c)>242 && android.graphics.Color.blue(c)>242
                        else android.graphics.Color.red(c)<22 && android.graphics.Color.green(c)<22 && android.graphics.Color.blue(c)<22
                    if(!tileLike)nonTile++
                }
                check(nonTile>24) { "${theme.title}: $pkg did not render a visible treated logo" }
            }
            app
        }
        check(themedApps.all { it.usesThemeAsset || theme == IconTheme.ORIGINAL }) { "${theme.title}: at least one app kept its original icon" }
        if (theme == IconTheme.GLASS_WHITE || theme == IconTheme.GLASS_DARK) {
            check(bundledIconAssets(theme).isEmpty()) { "${theme.title}: original logo must not be replaced with a generic bundled asset" }
            check(themedApps.all { themedIconResource(theme, it.pkg) == null }) { "${theme.title}: all icons must come from each installed app's original artwork" }
        }
        check(loadSystemDock(activity, theme).filterNotNull().all { it.usesThemeAsset || theme == IconTheme.ORIGINAL }) { "${theme.title}: a dock icon kept its original icon" }
        if (theme == IconTheme.GLASS_WHITE || theme == IconTheme.GLASS_DARK) {
            check(bundledIconAssets(theme).isEmpty()) { "${theme.title}: original logos must not be replaced with generic pack resources" }
            check(themedApps.all { themedIconResource(theme, it.pkg) == null }) { "${theme.title}: every app must use its own original artwork" }
        }
        fun dismissPixelLauncherAnrForCapture() {
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            fun anrDialogRoot(): android.view.accessibility.AccessibilityNodeInfo? = automation.windows.orEmpty().firstNotNullOfOrNull { window ->
                val root = window.root ?: return@firstNotNullOfOrNull null
                val labels = listOf("isn't responding", "is not responding", "no responde")
                if (labels.any { label -> root.findAccessibilityNodeInfosByText(label).orEmpty().isNotEmpty() }) root else null
            }
            repeat(3) {
                val root = anrDialogRoot() ?: return
                val close = root.findAccessibilityNodeInfosByText("Close app").orEmpty().firstOrNull()
                    ?: root.findAccessibilityNodeInfosByText("Cerrar aplicación").orEmpty().firstOrNull()
                if (close != null) close.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
                else automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                android.os.SystemClock.sleep(700)
                composeRule.waitForIdle()
            }
            check(anrDialogRoot() == null) { "System app ANR dialog still covers the real NEXO screen" }
        }
        fun logCapture(suffix: String) {
            dismissPixelLauncherAnrForCapture()
            val power=activity.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
            val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
            if(!power.isInteractive) automation.executeShellCommand("input keyevent KEYCODE_WAKEUP")
            val keyguard=activity.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
            if(keyguard.isKeyguardLocked) {
                val dismissed=java.util.concurrent.CountDownLatch(1)
                keyguard.requestDismissKeyguard(activity,object:android.app.KeyguardManager.KeyguardDismissCallback(){override fun onDismissSucceeded(){dismissed.countDown()};override fun onDismissCancelled(){dismissed.countDown()};override fun onDismissError(){dismissed.countDown()}})
                dismissed.await(3,java.util.concurrent.TimeUnit.SECONDS)
            }
            automation.executeShellCommand("wm dismiss-keyguard")
            composeRule.waitForIdle()
            check(!keyguard.isKeyguardLocked) { "Android keyguard still covers NEXO before capture" }
            composeRule.onNodeWithTag("home-surface").assertExists()
            val bitmap = automation.takeScreenshot()
            try {
                val bytes = java.io.ByteArrayOutputStream().use { output ->
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 50, output)
                    output.toByteArray()
                }
                Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part ->
                    Log.i("NexoIconThemeCapture", "${tag}_${suffix}_$index:$part")
                }
            } finally { bitmap.recycle() }
        }
        // Ensure the emulator is awake, keyguard dismissed, and NEXO resumed before capturing.
        val power=activity.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
        if(!power.isInteractive) automation.executeShellCommand("input keyevent KEYCODE_WAKEUP")
        val keyguard=activity.getSystemService(android.content.Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        if(keyguard.isKeyguardLocked) {
            val dismissed=java.util.concurrent.CountDownLatch(1)
            keyguard.requestDismissKeyguard(activity,object:android.app.KeyguardManager.KeyguardDismissCallback(){
                override fun onDismissSucceeded(){dismissed.countDown()}
                override fun onDismissCancelled(){dismissed.countDown()}
                override fun onDismissError(){dismissed.countDown()}
            })
            dismissed.await(3,java.util.concurrent.TimeUnit.SECONDS)
        }
        automation.executeShellCommand("wm dismiss-keyguard")
        android.os.SystemClock.sleep(500)
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
        check(!keyguard.isKeyguardLocked) { "Android keyguard still covers NEXO; refusing to capture a lockscreen as Home" }
        composeRule.onNodeWithTag("home-surface").assertExists()
        composeRule.onNodeWithTag("home-cell-grid").assertExists()
        if (theme == IconTheme.GLASS_WHITE || theme == IconTheme.GLASS_DARK) {
        }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().size >= requiredPackages.size }
        requiredApps.forEach { app -> composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText(app.label, substring=false).fetchSemanticsNodes().isNotEmpty() } }
        logCapture("HOME_DOCK")
        composeRule.onNodeWithTag("home-surface").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app-drawer-surface").assertExists()
        // The drawer is grouped and scrollable; capture the full viewport and verify every package is present in the rendered collection.
        requiredApps.forEach { app -> check(loadApps(activity,theme).any{it.pkg==app.pkg&&it.usesThemeAsset}) { "${theme.title}: missing ${app.pkg} from drawer data" } }
        logCapture("DRAWER_TOP")
        composeRule.onNodeWithTag("app-drawer-list").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        logCapture("DRAWER_SCROLL")
        check(loadApps(activity, theme).all { it.usesThemeAsset || theme == IconTheme.ORIGINAL }) { "${theme.title}: an app retained original artwork" }
        check(loadSystemDock(activity, theme).filterNotNull().all { it.usesThemeAsset || theme == IconTheme.ORIGINAL }) { "${theme.title}: a dock item retained original artwork" }
        prefs.edit().putString("theme", previousTheme).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
    }



    @Test fun settingsScreenshotShowsSegmentedControls() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings-content").assertExists()
        composeRule.onNodeWithTag("personalization-accent-dorado").assertExists()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            val bytes = java.io.ByteArrayOutputStream().use { output ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, output)
                output.toByteArray()
            }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part ->
                Log.i("NexoSettingsScreenshot", "SETTINGS_SCREEN_$index:$part")
            }
        } finally { bitmap.recycle() }
    }

    @Test fun homeHeaderStartsNearTopAndDockIsVisiblySeparatedFromHomeGrid() {
        composeRule.waitForIdle()
        val density = composeRule.activity.resources.displayMetrics.density
        val grid = composeRule.onNodeWithTag("home-cell-grid").fetchSemanticsNode().boundsInRoot
        val clock = composeRule.onNodeWithTag("home-clock").fetchSemanticsNode().boundsInRoot
        val dock = composeRule.onNodeWithTag("dock-container").fetchSemanticsNode().boundsInRoot
        assertTrue("Home header must not inherit the large edit-only top reservation", clock.top - grid.top <= 12f * density)
        assertTrue("Dock needs a visible gap after the home grid", dock.top - grid.bottom >= 16f * density)
    }

    @Test fun startupShowsLiveHomeRatherThanRecoveryOrBlankSurface() {
        composeRule.waitForIdle()
        val tree = composeRule.onRoot(useUnmergedTree = true).printToString()
        tree.chunked(1_500).forEachIndexed { index, part -> Log.i("NexoPersonalizationSmoke", "TREE_${index}_OF_${(tree.length + 1499) / 1500}:$part") }
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            val bytes = java.io.ByteArrayOutputStream().use { output ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 55, output)
                output.toByteArray()
            }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part ->
                Log.i("NexoPersonalizationSmoke", "SCREEN_${index}:$part")
            }
        } finally { bitmap.recycle() }
        composeRule.onNodeWithTag("home-surface").assertExists()
        composeRule.onNodeWithTag("home-clock").assertExists()
        composeRule.onNodeWithTag("home-cell-grid").assertExists()
    }
    private fun logPagerCapture(tag: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            val bytes = java.io.ByteArrayOutputStream().use { output -> bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, output); output.toByteArray() }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part ->
                Log.i("NexoPagerSettleCapture", "${tag}_$index:$part")
            }
        } finally { bitmap.recycle() }
    }

    @Test fun slowAndFastPageSwipesSettleWithoutOvershoot() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", android.content.Context.MODE_PRIVATE)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalPage = prefs.getInt("current_page", 0)
        try {
            val apps = composeRule.activity.packageManager
                .queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct()
            check(apps.size >= 2)
            val pages = listOf(
                MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = apps[0] },
                MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = apps[1] }
            )
            prefs.edit().putString("pages", pages.joinToString("~") { it.joinToString("|") })
                .putString("packages", pages.first().joinToString("|")).putInt("current_page", 0).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeLeft(startX = right * 0.88f, endX = left + width * 0.48f, durationMillis = 700) }
            composeRule.waitUntil(5_000) { prefs.getInt("current_page", -1) == 1 }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(500)
            assertEquals("slow swipe settles on the destination page", 1, prefs.getInt("current_page", -1))
            composeRule.onNodeWithTag("home-surface").assertExists()
            logPagerCapture("SLOW")
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeRight(startX = left + width * 0.85f, endX = right - width * 0.05f, durationMillis = 100) }
            composeRule.waitUntil(5_000) { prefs.getInt("current_page", -1) == 0 }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(500)
            assertEquals("fast flick settles on the destination page", 0, prefs.getInt("current_page", -1))
            composeRule.onNodeWithTag("home-surface").assertExists()
            logPagerCapture("FAST")
        } finally {
            runCatching { composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() } }
            val editor = prefs.edit()
            if (originalPages == null) editor.remove("pages") else editor.putString("pages", originalPages)
            if (originalPackages == null) editor.remove("packages") else editor.putString("packages", originalPackages)
            editor.putInt("current_page", originalPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    private fun captureHomePage(page: Int) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            val bytes = java.io.ByteArrayOutputStream().use { output -> bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, output); output.toByteArray() }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part ->
                Log.i("NexoHomeNoSearchCapture", "PAGE_${page}_$index:$part")
            }
        } finally { bitmap.recycle() }
    }

    @Test fun homePagesHaveNoSearchPillAndSwipeUpStillOpensDrawer() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", android.content.Context.MODE_PRIVATE)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalPage = prefs.getInt("current_page", 0)
        try {
            val apps = composeRule.activity.packageManager
                .queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct()
            check(apps.size >= 2)
            val pages = listOf(
                MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = apps[0] },
                MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = apps[1] }
            )
            prefs.edit().putString("pages", pages.joinToString("~") { it.joinToString("|") })
                .putString("packages", pages.first().joinToString("|")).putInt("current_page", 0).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onAllNodesWithText("Buscar").assertCountEquals(0)
            captureHomePage(1)
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeLeft(durationMillis = 250) }
            composeRule.waitUntil(5_000) { prefs.getInt("current_page", -1) == 1 }
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText("Buscar").assertCountEquals(0)
            captureHomePage(2)
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeUp() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("drawer-search-field").assertExists()
        } finally {
            val editor = prefs.edit()
            if (originalPages == null) editor.remove("pages") else editor.putString("pages", originalPages)
            if (originalPackages == null) editor.remove("packages") else editor.putString("packages", originalPackages)
            editor.putInt("current_page", originalPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    private fun screenshotDock(tag: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("input tap 280 1360").close()
        android.os.SystemClock.sleep(800)
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            val bytes = java.io.ByteArrayOutputStream().use { output -> bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, output); output.toByteArray() }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part -> Log.i("NexoDockCapture", "${tag}_$index:$part") }
        } finally { bitmap.recycle() }
    }

    private fun configureDockForCapture(packages: List<String>) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("wm dismiss-keyguard").close()
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", android.content.Context.MODE_PRIVATE)
        val layout = packages + List(6 - packages.size) { "-" }
        prefs.edit().putString("dock_packages", layout.joinToString("|")).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() &&
                packages.all { pkg -> composeRule.onAllNodesWithTag("dock-app-$pkg", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        }
        val rects = packages.map { pkg -> composeRule.onNodeWithTag("dock-app-$pkg", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
        assertEquals(packages.size, rects.size)
        packages.forEach { pkg -> composeRule.onAllNodesWithTag("dock-app-$pkg-label", useUnmergedTree = true).assertCountEquals(0) }
        composeRule.onNodeWithTag("home-surface").assertExists()
        composeRule.onNodeWithTag("home-cell-grid").assertExists()
        val bar = composeRule.onNodeWithTag("dock-container").fetchSemanticsNode().boundsInRoot
        assertTrue("${packages.size} dock apps must be centered in the full bar", kotlin.math.abs((rects.first().left + rects.last().right) / 2f - bar.center.x) < 4f)
        rects.zipWithNext().forEach { (a, b) -> assertTrue("Dock items must not overlap", a.right <= b.left + 1f) }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(450)
        android.os.SystemClock.sleep(1_200)
        screenshotDock("COUNT_${packages.size}")
    }

    @Test fun dockCentersActualContentsAndAcceptsFifthDraggedApp() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", android.content.Context.MODE_PRIVATE)
        val originalDock = prefs.getString("dock_packages", null)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalPage = prefs.getInt("current_page", 0)
        try {
            val launchable = loadApps(composeRule.activity, IconTheme.ORIGINAL)
                .map { it.pkg }.filter { it != composeRule.activity.packageName }.distinct()
            check(launchable.size >= 6) { "Need six launchable packages for dock counts and fifth-app drag" }
            val singleDockPackage = launchable.firstOrNull { it == "com.android.chrome" } ?: launchable.first()
            configureDockForCapture(listOf(singleDockPackage))
            configureDockForCapture(launchable.take(4))

            val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = launchable[4] }
            prefs.edit().putString("pages", page.joinToString("|"))
                .putString("packages", page.joinToString("|"))
                .putString("dock_packages", (launchable.take(4) + List(2) { "-" }).joinToString("|"))
                .putInt("current_page", 0).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.waitForIdle()
            val source = composeRule.onNodeWithTag("home-page-app").fetchSemanticsNode().boundsInRoot
            val targetNode = composeRule.onNodeWithTag("dock-app-${launchable[0]}", useUnmergedTree = true)
            val target = targetNode.fetchSemanticsNode().boundsInRoot.center
            InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("rm -f /sdcard/nexo-dock-drag.mp4").close()
            val recorder = Thread {
                InstrumentationRegistry.getInstrumentation().uiAutomation
                    .executeShellCommand("screenrecord --time-limit 8 --bit-rate 900000 /sdcard/nexo-dock-drag.mp4").close()
            }.apply { name = "nexo-dock-screenrecord"; start() }
            android.os.SystemClock.sleep(700)
            composeRule.onNodeWithTag("home-page-app").performTouchInput {
                val origin = source.center - source.topLeft
                val destination = target - source.topLeft
                down(origin); advanceEventTime(700)
                for (step in 1..16) moveTo(origin + (destination - origin) * (step / 16f), 40)
                up()
            }
            composeRule.waitUntil(8_000) {
                prefs.getString("dock_packages", "")?.split("|")?.count { it.isNotBlank() && it != "-" } == 5
            }
            val resulting = prefs.getString("dock_packages", "")!!.split("|").filter { it.isNotBlank() && it != "-" }
            assertEquals(5, resulting.size)
            assertTrue(launchable[4] in resulting)
            composeRule.waitForIdle()
            val rects = resulting.map { pkg -> composeRule.onNodeWithTag("dock-app-$pkg", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
            val bar = composeRule.onNodeWithTag("dock-container").fetchSemanticsNode().boundsInRoot
            assertTrue("Five dock apps must occupy a centered row", kotlin.math.abs((rects.first().left + rects.last().right) / 2f - bar.center.x) < 4f)
            composeRule.onNodeWithTag("finish-home-edit").performClick()
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(450)
            composeRule.onNodeWithTag("home-surface").assertExists()
            screenshotDock("COUNT_5_AFTER_DRAG")
            recorder.join(10_000)
            check(!recorder.isAlive) { "Dock screen recording did not finish" }
            val videoMeta = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("ls -l /sdcard/nexo-dock-drag.mp4")
            val videoMetaText = java.io.FileInputStream(videoMeta.fileDescriptor).bufferedReader().use { it.readText() }
            Log.i("NexoDockDragVideo", "FILE:$videoMetaText")
            videoMeta.close()
            val videoPipe = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("base64 /sdcard/nexo-dock-drag.mp4")
            val videoText = java.io.FileInputStream(videoPipe.fileDescriptor).bufferedReader().use { it.readText() }
            check(videoText.contains("AAAA")) { "Recorded dock drag video was empty" }
            videoText.filterNot { it.isWhitespace() }.chunked(1_000).forEachIndexed { index, part -> Log.i("NexoDockDragVideo", "MP4_$index:$part") }
            videoPipe.close()
        } finally {
            val edit = prefs.edit()
            if (originalDock == null) edit.remove("dock_packages") else edit.putString("dock_packages", originalDock)
            if (originalPages == null) edit.remove("pages") else edit.putString("pages", originalPages)
            if (originalPackages == null) edit.remove("packages") else edit.putString("packages", originalPackages)
            edit.putInt("current_page", originalPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }


    @Test fun pageAdminShowsPortraitThumbnailsAndBottomToolbar() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(8_000) { composeRule.onAllNodesWithTag("home-edit-overlay").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("edit-configure").performClick()
        composeRule.waitUntil(8_000) { composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("configure-home-pages").performClick()
        composeRule.waitUntil(8_000) { composeRule.onAllNodesWithTag("home-page-admin-carousel").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("home-page-admin-carousel").assertExists()
        composeRule.onNodeWithTag("page-preview-0").assertExists()
        composeRule.onNodeWithTag("poco-edit-toolbar").assertExists()
        listOf("edit-wallpaper", "edit-effects", "edit-widgets", "edit-configure", "open-nexo-settings").forEach { composeRule.onNodeWithTag(it).assertExists() }
        val preview = composeRule.onNodeWithTag("page-preview-0").fetchSemanticsNode().boundsInRoot
        val toolbar = composeRule.onNodeWithTag("poco-edit-toolbar").fetchSemanticsNode().boundsInRoot
        assertTrue("page thumbnail must preserve portrait aspect", preview.height > preview.width * 1.7f)
        assertTrue("toolbar stays below, not over, the page thumbnail", toolbar.top >= preview.bottom)
        composeRule.onNodeWithTag("home-page-admin-carousel").performScrollToNode(hasTestTag("add-home-page-card"))
        composeRule.onNodeWithTag("add-home-page-card").assertExists()
        composeRule.onNodeWithTag("finish-home-edit").performClick()
        composeRule.onNodeWithTag("home-surface").assertExists()
    }

    @Test fun pageAdminAddAndDeleteConfirmCancelPreserveOtherPagesAndDeleteContentsOnlyOnConfirm() {
        val homePrefs=composeRule.activity.getSharedPreferences("nexo_home", android.content.Context.MODE_PRIVATE)
        val widgetPrefs=composeRule.activity.getSharedPreferences("nexo_widgets", android.content.Context.MODE_PRIVATE)
        val personalPrefs=composeRule.activity.getSharedPreferences("nexo_personalization", android.content.Context.MODE_PRIVATE)
        val oldPages=homePrefs.getString("pages",null);val oldPackages=homePrefs.getString("packages",null);val oldCurrent=homePrefs.getInt("current_page",0)
        val oldPrimary=personalPrefs.getInt("primary_page",0)
        val first=MutableList(HomeGrid.CELL_COUNT){"-"}.apply{this[8]="app.keep.first"}
        val second=MutableList(HomeGrid.CELL_COUNT){"-"}.apply{this[8]="app.delete.me";this[9]="folder:Test"}
        homePrefs.edit().putString("pages",listOf(first,second).joinToString("~"){it.joinToString("|")}).putString("packages",first.joinToString("|")).putInt("current_page",0).commit()
        personalPrefs.edit().putInt("primary_page",0).commit()
        try {
            composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle()
            composeRule.onNodeWithTag("home-clock").performTouchInput{longClick()}
            composeRule.waitUntil(8_000){composeRule.onAllNodesWithTag("home-edit-overlay").fetchSemanticsNodes().isNotEmpty()}
            composeRule.onNodeWithTag("edit-configure").performClick()
            composeRule.waitUntil(8_000){composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isNotEmpty()}
            composeRule.onNodeWithTag("configure-home-pages").performClick()
            composeRule.waitUntil(8_000){composeRule.onAllNodesWithTag("delete-home-page-1").fetchSemanticsNodes().isNotEmpty()}
            composeRule.onNodeWithTag("home-page-admin-carousel").performScrollToNode(hasTestTag("delete-home-page-1"))
            val before=homePrefs.getString("pages","")
            composeRule.onNodeWithTag("delete-home-page-1").performClick()
            composeRule.waitUntil(5_000){composeRule.onAllNodesWithTag("cancel-delete-home-page").fetchSemanticsNodes().isNotEmpty()}
            composeRule.onNodeWithTag("cancel-delete-home-page").performClick()
            composeRule.waitUntil(5_000){composeRule.onAllNodesWithTag("delete-home-page-1").fetchSemanticsNodes().isNotEmpty()}
            assertEquals("cancel leaves all pages unchanged",before,homePrefs.getString("pages",""))
            composeRule.onNodeWithTag("home-page-admin-carousel").performScrollToNode(hasTestTag("delete-home-page-1"))
            composeRule.onNodeWithTag("delete-home-page-1").performClick()
            composeRule.waitUntil(5_000){composeRule.onAllNodesWithTag("confirm-delete-home-page").fetchSemanticsNodes().isNotEmpty()}
            composeRule.onNodeWithTag("confirm-delete-home-page").performClick()
            composeRule.waitUntil(5_000){homePrefs.getString("pages","")?.contains("~")==false}
            val remaining=homePrefs.getString("pages","").orEmpty()
            assertTrue("other page content remains",remaining.contains("app.keep.first"))
            assertTrue("deleted page apps are removed",!remaining.contains("app.delete.me"))
            composeRule.onNodeWithTag("page-preview-0").assertExists()
            composeRule.onNodeWithTag("finish-home-edit").performClick()
            composeRule.activityRule.scenario.recreate();composeRule.waitForIdle()
            assertTrue("page deletion persists after recreate",homePrefs.getString("pages","")?.contains("~")==false)
        } finally {
            val editor=homePrefs.edit().putInt("current_page",oldCurrent)
            if(oldPages==null)editor.remove("pages") else editor.putString("pages",oldPages)
            if(oldPackages==null)editor.remove("packages") else editor.putString("packages",oldPackages)
            editor.commit();personalPrefs.edit().putInt("primary_page",oldPrimary).commit()
            composeRule.activityRule.scenario.recreate();composeRule.waitForIdle()
        }
    }


}
