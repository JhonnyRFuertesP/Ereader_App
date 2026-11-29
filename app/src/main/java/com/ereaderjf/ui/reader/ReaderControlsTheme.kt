package com.ereaderjf.ui.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.ereaderjf.domain.model.ReaderTheme
import com.ereaderjf.ui.theme.EreaderJFTheme
import com.ereaderjf.ui.theme.Typography

/**
 * Tema de los controles del lector (barras, ajustes e índice), según el tema
 * de lectura:
 * - Claro / oscuro: el tema normal de la app (con color dinámico si hay).
 * - Sepia: un esquema cálido propio, para que los paneles no se vean blancos
 *   y fríos sobre una página sepia.
 *
 * Es un tema aparte (y no un parámetro nuevo de `EreaderJFTheme`) porque el
 * sepia solo tiene sentido en el lector; la biblioteca no cambia.
 */
@Composable
fun ReaderControlsTheme(
    readerTheme: ReaderTheme,
    content: @Composable () -> Unit,
) {
    when (readerTheme) {
        ReaderTheme.LIGHT -> EreaderJFTheme(darkTheme = false, content = content)
        ReaderTheme.DARK -> EreaderJFTheme(darkTheme = true, content = content)
        ReaderTheme.SEPIA -> MaterialTheme(
            colorScheme = SepiaColorScheme,
            typography = Typography,
            content = content,
        )
    }
}

/**
 * Fondo y texto son los mismos de la página sepia ([ReaderTheme.palette]), así
 * barra, panel y libro casan. El resto son marrones derivados de ellos.
 * Contraste WCAG comprobado: todos los textos ≥ 4.5:1 sobre sus fondos
 * (texto principal sobre fondo ≈ 7.3:1).
 *
 * Los `surfaceContainer*` son los fondos de componentes concretos: el panel
 * inferior usa `surfaceContainerLow` y los menús `surfaceContainer`.
 */
private val SepiaPalette = ReaderTheme.SEPIA.palette()
private val SepiaBackground = Color(SepiaPalette.background) // #F4E8D0
private val SepiaContent = Color(SepiaPalette.content) // #5B4636

private val SepiaColorScheme = lightColorScheme(
    primary = Color(0xFF7C5230),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFEBD3AE),
    onPrimaryContainer = Color(0xFF3F2A16),
    secondary = Color(0xFF6E5846),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6CFA8),
    onSecondaryContainer = Color(0xFF3F2E1F),
    background = SepiaBackground,
    onBackground = SepiaContent,
    surface = SepiaBackground,
    onSurface = SepiaContent,
    surfaceVariant = Color(0xFFE6D5B8),
    onSurfaceVariant = Color(0xFF6E5846),
    surfaceTint = Color(0xFF7C5230),
    outline = Color(0xFF9C8670),
    outlineVariant = Color(0xFFD6C3A3),
    surfaceContainerLowest = Color(0xFFFAF3E4),
    surfaceContainerLow = Color(0xFFEFE1C6),
    surfaceContainer = Color(0xFFECDCBE),
    surfaceContainerHigh = Color(0xFFE8D6B5),
    surfaceContainerHighest = Color(0xFFE2CFAC),
    inverseSurface = SepiaContent,
    inverseOnSurface = SepiaBackground,
)
