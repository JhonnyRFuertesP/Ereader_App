package com.ereaderjf.ui.reader

import android.content.res.AssetManager
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.ereaderjf.domain.model.ReaderFontFamily
import java.io.IOException

/**
 * Archivos de las fuentes de accesibilidad que trae el AAR de Readium 3.1.2.
 *
 * ⚠️ Son rutas internas de Readium: si una versión futura las mueve, la muestra
 * del panel cae a la fuente normal (ver [previewFontFamilies]) en vez de
 * fallar. El libro no depende de esto: ahí las declara la propia Readium.
 */
private val READIUM_FONT_ASSETS = mapOf(
    ReaderFontFamily.OPEN_DYSLEXIC to "readium/fonts/OpenDyslexic-Regular.otf",
    ReaderFontFamily.ACCESSIBLE_DFA to "readium/readium-css/fonts/AccessibleDfA.otf",
    ReaderFontFamily.IA_WRITER_DUOSPACE to "readium/readium-css/fonts/iAWriterDuospace-Regular.ttf",
)

/**
 * Fuente de Compose con la que se escribe cada opción en el panel de ajustes,
 * para que el usuario vea cómo es antes de elegirla.
 *
 * Se llama una vez desde la Activity (es quien tiene `assets`). Comprobar que
 * el archivo existe antes de usarlo importa: Compose lanzaría una excepción
 * al dibujar un texto con una fuente que no se puede cargar.
 */
fun previewFontFamilies(assets: AssetManager): Map<ReaderFontFamily, FontFamily> =
    ReaderFontFamily.entries.associateWith { family ->
        when (family) {
            ReaderFontFamily.ORIGINAL -> FontFamily.Default
            ReaderFontFamily.SERIF -> FontFamily.Serif
            ReaderFontFamily.SANS_SERIF -> FontFamily.SansSerif
            else -> READIUM_FONT_ASSETS[family]
                ?.takeIf { assets.exists(it) }
                ?.let { path -> FontFamily(Font(path, assets)) }
                ?: FontFamily.Default
        }
    }

private fun AssetManager.exists(path: String): Boolean =
    try {
        open(path).close()
        true
    } catch (e: IOException) {
        false
    }
