package com.ereaderjf.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ereaderjf.R
import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.domain.model.Highlight
import com.ereaderjf.ui.theme.EreaderJFTheme

/**
 * Barra inferior con el capítulo actual y el progreso. Aparece y desaparece
 * junto con la barra superior.
 *
 * `expandVertically(expandFrom = Bottom)`: crece desde el borde de abajo, que
 * es donde está anclada, igual que la superior crece desde arriba.
 */
@Composable
fun ReaderProgressBar(
    visible: Boolean,
    navigation: ReaderNavigationUiState,
    autoAdvance: AutoAdvanceUiState?,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
    ) {
        ReaderProgressContent(navigation, autoAdvance)
    }
}

/**
 * Estado y eventos del avance automático para la barra inferior.
 *
 * @param speed nivel 1..10 (ajuste general).
 */
class AutoAdvanceUiState(
    val isPlaying: Boolean,
    val speed: Int,
    val onTogglePlay: () -> Unit,
    val onSlower: () -> Unit,
    val onFaster: () -> Unit,
)

/**
 * Zona inferior del lector: el Snackbar de "Deshacer" al borrar un resaltado
 * desde su editor, y debajo la barra de progreso.
 *
 * El editor se cierra al borrar, por eso el aviso sale aquí y no en él. Este
 * `ComposeView` es `wrap_content`: sin aviso ni controles mide 0 y no roba
 * toques al libro; mientras se ve el aviso, solo ocupa su franja.
 */
@Composable
fun ReaderBottomArea(
    controlsVisible: Boolean,
    navigation: ReaderNavigationUiState,
    autoAdvance: AutoAdvanceUiState,
    highlightPendingUndo: Highlight?,
    onUndoHighlight: (Highlight) -> Unit,
    onUndoShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = stringResource(R.string.reader_highlight_deleted)
    val undoLabel = stringResource(R.string.reader_undo)

    LaunchedEffect(highlightPendingUndo) {
        val deleted = highlightPendingUndo ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) onUndoHighlight(deleted)
        onUndoShown()
    }

    Column {
        // Con la barra oculta, el aviso se aparta él solo de la barra de
        // navegación del sistema; con la barra visible ya lo hace ella.
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = if (controlsVisible) Modifier else Modifier.navigationBarsPadding(),
        )
        ReaderProgressBar(visible = controlsVisible, navigation = navigation, autoAdvance = autoAdvance)
    }
}

/**
 * `navigationBarsPadding()` deja el texto por encima de la barra de
 * navegación del sistema (gestos o botones), mientras el fondo de la
 * `Surface` la cubre igualmente.
 */
@Composable
private fun ReaderProgressContent(
    navigation: ReaderNavigationUiState,
    autoAdvance: AutoAdvanceUiState?,
) {
    val progressText = progressText(navigation)

    Surface(shadowElevation = 3.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                navigation.chapterTitle?.let { title ->
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                progressText?.let { text ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            autoAdvance?.let { AutoAdvanceControls(it) }
        }
    }
}

/**
 * `[−] 4 [+] [▶]`. La velocidad se puede cambiar también en pausa; si está
 * avanzando, el cambio se aplica al momento.
 */
@Composable
private fun AutoAdvanceControls(state: AutoAdvanceUiState) {
    val speedDescription = stringResource(R.string.reader_auto_speed_description, state.speed)
    val slowerDescription = stringResource(R.string.reader_auto_slower)
    val fasterDescription = stringResource(R.string.reader_auto_faster)
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(
            onClick = state.onSlower,
            enabled = state.speed > AutoAdvanceSpeed.MIN,
            modifier = Modifier.semantics { contentDescription = slowerDescription },
        ) {
            Text(stringResource(R.string.reader_step_decrease_label))
        }
        Text(
            text = stringResource(R.string.reader_auto_speed_value, state.speed),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { contentDescription = speedDescription },
        )
        TextButton(
            onClick = state.onFaster,
            enabled = state.speed < AutoAdvanceSpeed.MAX,
            modifier = Modifier.semantics { contentDescription = fasterDescription },
        ) {
            Text(stringResource(R.string.reader_step_increase_label))
        }
        IconButton(onClick = state.onTogglePlay) {
            Icon(
                painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                contentDescription = stringResource(
                    if (state.isPlaying) R.string.reader_auto_pause else R.string.reader_auto_play,
                ),
            )
        }
    }
}

/**
 * EPUB: "42 %". PDF: "Página 12 de 300 · 4 %" (o "Página 12" mientras no se
 * conoce el total). `null` si Readium no da ni página ni porcentaje.
 */
@Composable
private fun progressText(navigation: ReaderNavigationUiState): String? {
    val pageText = navigation.page?.let { page ->
        if (navigation.pageCount > 0) {
            stringResource(R.string.reader_page_of, page, navigation.pageCount)
        } else {
            stringResource(R.string.reader_page, page)
        }
    }
    val percentText = navigation.percent?.let { stringResource(R.string.reading_progress, it) }

    return when {
        pageText != null && percentText != null ->
            stringResource(R.string.reader_page_and_percent, pageText, percentText)

        else -> pageText ?: percentText
    }
}

// --- Previews con datos falsos -------------------------------------------------

@Preview(showBackground = true)
@Composable
private fun EpubProgressPreview() {
    EreaderJFTheme(dynamicColor = false) {
        ReaderProgressContent(
            ReaderNavigationUiState(chapterTitle = "Capítulo 3. El viaje", percent = 42),
            previewAutoAdvance(isPlaying = false),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PdfProgressPreview() {
    EreaderJFTheme(dynamicColor = false) {
        ReaderProgressContent(
            ReaderNavigationUiState(chapterTitle = "Introducción", percent = 4, page = 12, pageCount = 300),
            previewAutoAdvance(isPlaying = true),
        )
    }
}

private fun previewAutoAdvance(isPlaying: Boolean) = AutoAdvanceUiState(
    isPlaying = isPlaying,
    speed = AutoAdvanceSpeed.DEFAULT,
    onTogglePlay = {},
    onSlower = {},
    onFaster = {},
)
