package com.ereaderjf.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ereaderjf.R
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
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom),
    ) {
        ReaderProgressContent(navigation)
    }
}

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
        ReaderProgressBar(visible = controlsVisible, navigation = navigation)
    }
}

/**
 * `navigationBarsPadding()` deja el texto por encima de la barra de
 * navegación del sistema (gestos o botones), mientras el fondo de la
 * `Surface` la cubre igualmente.
 */
@Composable
private fun ReaderProgressContent(navigation: ReaderNavigationUiState) {
    val progressText = progressText(navigation)

    Surface(shadowElevation = 3.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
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
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PdfProgressPreview() {
    EreaderJFTheme(dynamicColor = false) {
        ReaderProgressContent(
            ReaderNavigationUiState(chapterTitle = "Introducción", percent = 4, page = 12, pageCount = 300),
        )
    }
}
