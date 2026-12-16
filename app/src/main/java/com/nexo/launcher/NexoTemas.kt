package com.nexo.launcher

import android.content.Context

/** Tokens ARGB exactos de la especificación de temas. Solo constantes enteras, sin APIs de Android. */
data class NexoThemeTokens(
    val accent: Long,
    val onAccent: Long,
    val drawer: Long,
    val drawerText: Long,
    val dock: Long,
    val headerPill: Long,
    val headerText: Long,
    val folder: Long,
    val folderBorder: Long,
    val settings: Long,
    val card: Long,
    val sliderTrack: Long,
    val sliderActive: Long,
    val sliderThumb: Long,
    val divider: Long,
    val primary: Long = 0L,
    val stripeLight: Long = 0L,
    val stripeMid: Long = 0L,
    val stripeDark: Long = 0L,
)

enum class NexoTema(val id: String, val titulo: String, val iconPack: IconTheme, val tokens: NexoThemeTokens) {
    ORIGINAL(
        "original", "NEXO Original", IconTheme.ORIGINAL,
        NexoThemeTokens(
            accent = 0xFFD6AE70, onAccent = 0xFF2B2118, drawer = 0xFF1E1712, drawerText = 0xFFF7EBD7,
            dock = 0xCC2A2018, headerPill = 0xB32A2018, headerText = 0xFFF7EBD7,
            folder = 0xB33A2C20, folderBorder = 0x33D6AE70, settings = 0xFF1E1712, card = 0xFF2C2119,
            sliderTrack = 0x66D6AE70, sliderActive = 0xFFD6AE70, sliderThumb = 0xFFD6AE70, divider = 0x33F7EBD7,
        )
    ),
    AMANECER(
        "amanecer", "Amanecer", IconTheme.GLASS_WHITE,
        NexoThemeTokens(
            accent = 0xFFC99A4A, onAccent = 0xFF2B2118, drawer = 0xFFFBF6EE, drawerText = 0xFF2B2118,
            dock = 0xB8FFFFFF, headerPill = 0xB8FFFFFF, headerText = 0xFF2B2118,
            folder = 0xA6FFFFFF, folderBorder = 0xFFE8DCC8, settings = 0xFFFBF6EE, card = 0xFFFFFFFF,
            sliderTrack = 0x66C99A4A, sliderActive = 0xFFC99A4A, sliderThumb = 0xFFD6AE70, divider = 0xFFE8DCC8,
        )
    ),
    NOCHE_CALIDA(
        "noche_calida", "Noche Calida", IconTheme.GLASS_DARK,
        NexoThemeTokens(
            accent = 0xFFD6AE70, onAccent = 0xFF2B2118, drawer = 0xFF14110F, drawerText = 0xFFF7EBD7,
            dock = 0xCC0E0C0A, headerPill = 0xB314110F, headerText = 0xFFF7EBD7,
            folder = 0xB31E1A16, folderBorder = 0x33D6AE70, settings = 0xFF14110F, card = 0xFF211B16,
            sliderTrack = 0x66D6AE70, sliderActive = 0xFFD6AE70, sliderThumb = 0xFFD6AE70, divider = 0x33F7EBD7,
        )
    ),
    ESMALTE(
        "esmalte", "Esmalte", IconTheme.ENAMEL_BLUE,
        NexoThemeTokens(
            accent = 0xFF2477D6, onAccent = 0xFFFFFFFF, drawer = 0xFFFDF8EF, drawerText = 0xFF1E3552,
            dock = 0xCC1E3A5F, headerPill = 0xE6FDF8EF, headerText = 0xFF1E3552,
            folder = 0xB3FFFFFF, folderBorder = 0xFFB9D2EE, settings = 0xFFFDF8EF, card = 0xFFFFFFFF,
            sliderTrack = 0x662477D6, sliderActive = 0xFF2477D6, sliderThumb = 0xFFD6AE70, divider = 0xFFDCE6F2,
        )
    ),
    MARINO_PROFUNDO(
        "marino_profundo", "Marino Profundo", IconTheme.AZUL_MARINO,
        NexoThemeTokens(
            primary = 0xFF2F4672, accent = 0xFFD6AE70, onAccent = 0xFF2B2118, drawer = 0xFFF7F1E6, drawerText = 0xFF22365A,
            dock = 0xE62F4672, headerPill = 0xE62F4672, headerText = 0xFFFDFAF3,
            folder = 0xB32F4672, folderBorder = 0x33FFFFFF, settings = 0xFFF7F1E6, card = 0xFFFDFAF3,
            sliderTrack = 0x662F4672, sliderActive = 0xFF2F4672, sliderThumb = 0xFFD6AE70, divider = 0xFFD8DEE9,
        )
    ),
    CREMA_MARINO(
        "crema_marino", "Crema Marino", IconTheme.CREMA_MARINO,
        NexoThemeTokens(
            accent = 0xFF2F4672, onAccent = 0xFFFDFAF3, drawer = 0xFFFDFAF3, drawerText = 0xFF22365A,
            dock = 0xD92F4672, headerPill = 0xE6FDFAF3, headerText = 0xFF22365A,
            folder = 0xB3FDFAF3, folderBorder = 0xFFC7D2E4, settings = 0xFFFDFAF3, card = 0xFFFFFFFF,
            sliderTrack = 0x662F4672, sliderActive = 0xFF2F4672, sliderThumb = 0xFFD6AE70, divider = 0xFFE3EAF3,
            stripeLight = 0xFF7FA6D9, stripeMid = 0xFF3E639F, stripeDark = 0xFF22365A,
        )
    );

    companion object {
        val orden: List<NexoTema> = listOf(ORIGINAL, AMANECER, NOCHE_CALIDA, ESMALTE, MARINO_PROFUNDO, CREMA_MARINO)
        fun porId(id: String?): NexoTema = orden.firstOrNull { it.id == id } ?: ORIGINAL
    }
}

/** Estado persistente de temas: selectedThemeId separado de selectedIconPackId. */
object NexoTemasStore {
    const val PREFS = "nexo_temas"
    const val KEY_THEME = "selectedThemeId"
    const val KEY_PACK = "selectedIconPackId"

    fun selectedTheme(context: Context): NexoTema {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_THEME, null)
        if (raw != null) return NexoTema.porId(raw)
        // Migración legada: solo si el almacén nuevo aún no tiene estado (ni tema ni pack).
        if (!prefs.contains(KEY_PACK)) {
            val legacyPack = context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).getString("theme", null)
            if (legacyPack != null) {
                val migrated = NexoTema.orden.firstOrNull { it.iconPack.key == legacyPack }?.id
                return NexoTema.porId(migrated)
            }
        }
        return NexoTema.ORIGINAL
    }

    fun selectedThemeId(context: Context): String = selectedTheme(context).id

    fun selectedIconPack(context: Context): IconTheme =
        IconTheme.fromKey(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PACK, null)
            ?: context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).getString("theme", null))

    /** Aplica el tema completo y el pack asociado en una sola escritura por almacén. */
    fun applyTheme(context: Context, tema: NexoTema): Boolean {
        val oldPack = selectedIconPack(context)
        val themeSaved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_THEME, tema.id).putString(KEY_PACK, tema.iconPack.key).commit()
        if (!themeSaved) return false
        val packSaved = context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).edit()
            .putString("theme", tema.iconPack.key).commit()
        if (!packSaved) return false
        if (oldPack != tema.iconPack) clearIconThemeCaches()
        return true
    }

    /** Aplica únicamente el pack; el tema explícito y sus tokens permanecen intactos. */
    fun applyIconPackOnly(context: Context, pack: IconTheme): Boolean {
        val oldPack = selectedIconPack(context)
        val currentThemeId = selectedThemeId(context)
        val themeSaved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_THEME, currentThemeId).putString(KEY_PACK, pack.key).commit()
        if (!themeSaved) return false
        val packSaved = context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).edit()
            .putString("theme", pack.key).commit()
        if (!packSaved) return false
        if (oldPack != pack) clearIconThemeCaches()
        return true
    }

    /** ID inválido o dañado cae a NEXO Original sin tocar layout, páginas, widgets ni configuración. */
    fun normalize(context: Context): NexoTema {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_THEME, null)
        val tema = NexoTema.porId(raw)
        if (raw != null && raw != tema.id) prefs.edit().putString(KEY_THEME, tema.id).commit()
        val storedPack = prefs.getString(KEY_PACK, null)
        if (storedPack == null || IconTheme.entries.none { it.key == storedPack }) {
            val legacyPack = context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).getString("theme", null)
            val safePack = legacyPack?.takeIf { key -> IconTheme.entries.any { it.key == key } } ?: tema.iconPack.key
            prefs.edit().putString(KEY_PACK, safePack).commit()
            context.getSharedPreferences("nexo_icon_settings", Context.MODE_PRIVATE).edit().putString("theme", safePack).commit()
        }
        return tema
    }
}
