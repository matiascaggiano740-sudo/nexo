package com.nexo.launcher

import android.content.Context
import android.app.WallpaperManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Temas: selector de vista previa grande y acciones de aplicación.
 */
internal val LocalNexoThemeTokens = staticCompositionLocalOf { NexoTema.ORIGINAL.tokens }

internal data class NexoTemaCardModel(
    val tema: NexoTema,
    val nombre: String,
    val packTitulo: String,
    val aplicado: Boolean
)

internal fun nexoTemaCardModels(selectedThemeId: String?): List<NexoTemaCardModel> =
    NexoTema.orden.map { tema ->
        val packTitulo = when (tema.iconPack) {
            IconTheme.ORIGINAL -> "Sistema"
            IconTheme.GLASS_WHITE -> "Vidrio Blanco"
            IconTheme.GLASS_DARK -> "Vidrio Negro"
            IconTheme.ENAMEL_BLUE -> "Esmalte Azul"
            IconTheme.AZUL_MARINO -> "Azul Marino"
            IconTheme.CREMA_MARINO -> "Crema Marino"
        }
        NexoTemaCardModel(tema, tema.titulo, packTitulo, tema.id == selectedThemeId)
    }

internal fun nexoTemaColor(argb: Long): Color = Color(argb.toInt())

/** Vista real del usuario para la mini y la gran vista previa. Solo se lee. */
internal data class NexoTemaPreviewData(
    val pages: List<List<String>>,
    val currentPage: Int,
    val folders: List<Pair<String, List<String>>>,
    val dockTokens: List<String>,
    val quoteVisible: Boolean,
    val widgetPlacements: List<HomeWidgetPlacement>
)

internal fun readNexoTemaPreviewData(
    context: Context,
    activity: MainActivity?,
    currentPage: Int,
    quoteVisible: Boolean,
    cellHeightDp: Float
): NexoTemaPreviewData {
    val prefs = context.getSharedPreferences("nexo_home", Context.MODE_PRIVATE)
    val rawPages = prefs.getString("pages", null)
    val pages = if (rawPages.isNullOrBlank()) emptyList()
        else rawPages.split("~").map { page -> page.split("|").map { it.ifBlank { "-" } } }
    val safePage = currentPage.coerceIn(0, (pages.lastIndex).coerceAtLeast(0))
    val dockTokens = prefs.getString("dock_packages", null)
        ?.takeIf { it.isNotBlank() }?.split("|")?.filter { it.isNotBlank() } ?: emptyList()
    val folders = runCatching {
        val raw = prefs.getString("user_folders", "[]") ?: "[]"
        val array = org.json.JSONArray(raw)
        (0 until array.length()).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val name = obj.optString("name").trim()
            val pkgs = obj.optJSONArray("packages") ?: org.json.JSONArray()
            val values = (0 until pkgs.length()).mapNotNull { pkgs.optString(it).takeIf { v -> v.isNotBlank() } }
            if (name.isBlank() || values.isEmpty()) return@mapNotNull null
            Pair(name, values)
        }
        .filterNotNull()
    }
    val reserved = runCatching { LauncherActivity.getLastGoodSnapshot(context).third ?: null }.getOrNull()
    val safePage = currentPage.coerceIn(0, (pages.lastIndex).coerceAtLeast(0))
    val pagesForPreview = if (pages.isEmpty()) listOf(listOf("-one", "-one", "-one"))
        else pages.map { page -> page.map {
            when (it) { "-one" -> null; "settings" -> null; else -> it }
        }.filterNotNull().ifEmpty { listOf("-one") }
        }
    val freeCells = Rectangle(0, 0, HOME_COLSUMNS, HOME_ROWS).cells.toList()
    val reservedCells = mutableListOfElements<Cell>()
    val specs = activity.hostedWidgetIds
        .filter { activity.hostedWidgetPages[it] == safePage && activity.isWidgetProviderBound(it) }
        .map { id ->
            HomeWidgetSpec(
                id,
                activity.widgetColumnSpan(id),
                widgetRowsForHeight(activity.widgetHeightDp(id), cellHeightDp),
                activity.hostedWidgetCells(id)
            )
        }
    HomeGrid.placeWidgets(specs, quoteVisible = quoteVisible && safePage == 0, reservedCells = reserved)
    return NexoTemaPreviewData(pagesForPreview, currentPage.coerceIn(0, (pagesForPreview.lastIndex).coerceAtLeast(0)), folders, dockTokens, quoteVisible, specs.map { placement })
    }

@Composable
internal fun NexoTemasSection(
    selectedThemeId: String,
    previewApps: List<AppItem>,
    onOpenPreview: (NexoTema) -> Unit
) {
    val ctx = LocalContext.current
    val effectiveThemeId = NexoTemasStore.selectedThemeId(ctx)
    val models = remember(effectiveThemeId) { nexoTemaCardModels(effectiveThemeId) { }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
        Text(
            localizedUiText("Temas"),
            color = Color(0xFFF3EE44), style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        Text(
            localizedUiText("Tocá un tema para ver cómo quedaría tu inicio y tu cajÃn."),
            color = Color(0xFFBDB4A7), style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
        Column(
            Modifier.fillMaxWidth().testTag("nexo-temas-grid").padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            models.chunked(2).forEach { rowModels ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowModels.forEach { model ->
                        LargeTemaCard(model, previewApps, onOpenPreview)
                    }
                }
            }
        }
    }
}
