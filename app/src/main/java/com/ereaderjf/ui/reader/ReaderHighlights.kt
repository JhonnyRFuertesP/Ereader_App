package com.ereaderjf.ui.reader

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ereaderjf.R
import com.ereaderjf.domain.model.Highlight
import com.ereaderjf.domain.model.HighlightColor
import com.ereaderjf.domain.model.ReaderTheme
import com.ereaderjf.domain.model.normalizeNote

/**
 * Eventos de los resaltados (editor y pestaña), agrupados como
 * [ReaderSettingsActions]. La Activity los conecta con el ViewModel.
 */
class HighlightActions(
    /** Saltar a un resaltado desde la pestaña del panel. */
    val onSelected: (Highlight) -> Unit,
    val onColorSelected: (Highlight, HighlightColor) -> Unit,
    val onSaveNote: (Highlight, String?) -> Unit,
    /** Borrar desde el editor: el "Deshacer" sale en el lector. */
    val onDeleteFromEditor: (Highlight) -> Unit,
    /** Borrar desde el panel: el "Deshacer" lo muestra el propio panel. */
    val onDeleteFromList: (Highlight) -> Unit,
    val onRestore: (Highlight) -> Unit,
    val onDismissEditor: () -> Unit,
)

// --- Editor de un resaltado ------------------------------------------------------

/**
 * Se abre al tocar un resaltado en el libro: cambiar color, añadir o editar la
 * nota y borrar. El color se aplica al momento; la nota, al pulsar Guardar
 * (así no se escribe en Room con cada letra).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HighlightEditorSheet(
    item: HighlightUiItem,
    theme: ReaderTheme,
    onColorSelected: (HighlightColor) -> Unit,
    onSaveNote: (String?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        HighlightEditorContent(
            item = item,
            theme = theme,
            onColorSelected = onColorSelected,
            onSaveNote = onSaveNote,
            onDelete = onDelete,
        )
    }
}

@Composable
private fun HighlightEditorContent(
    item: HighlightUiItem,
    theme: ReaderTheme,
    onColorSelected: (HighlightColor) -> Unit,
    onSaveNote: (String?) -> Unit,
    onDelete: () -> Unit,
) {
    // Borrador de la nota, recordado por resaltado (y al girar la pantalla).
    var noteDraft by rememberSaveable(item.highlight.id) { mutableStateOf(item.highlight.note.orEmpty()) }
    val noteChanged = normalizeNote(noteDraft) != item.highlight.note

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            // imePadding: el teclado no tapa el campo de la nota.
            .imePadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.reader_highlight_text, item.text),
            style = MaterialTheme.typography.bodyLarge,
            fontStyle = FontStyle.Italic,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        item.chapterTitle?.let { chapter ->
            Text(
                text = chapter,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Text(stringResource(R.string.reader_highlight_color), style = MaterialTheme.typography.titleSmall)
        HighlightColorRow(selected = item.highlight.color, theme = theme, onSelected = onColorSelected)

        Text(stringResource(R.string.reader_highlight_note), style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = noteDraft,
            onValueChange = { noteDraft = it },
            minLines = 2,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onDelete) {
                Text(
                    text = stringResource(R.string.reader_highlight_delete),
                    color = MaterialTheme.colorScheme.error,
                )
            }
            TextButton(onClick = { onSaveNote(noteDraft) }, enabled = noteChanged) {
                Text(stringResource(R.string.reader_highlight_note_save))
            }
        }
    }
}

/**
 * Muestras de color con el mismo tinte que se pinta en el libro con el tema
 * actual, para que lo que se elige sea lo que se ve.
 */
@Composable
private fun HighlightColorRow(
    selected: HighlightColor,
    theme: ReaderTheme,
    onSelected: (HighlightColor) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        HighlightColor.entries.forEach { color ->
            val isSelected = color == selected
            val label = stringResource(color.labelRes())
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = label }
                    .selectable(selected = isSelected, onClick = { onSelected(color) }, role = Role.RadioButton)
                    .border(
                        width = if (isSelected) 3.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    )
                    .padding(5.dp)
                    .background(Color(highlightTint(color, theme)), CircleShape),
            )
        }
    }
}

@StringRes
private fun HighlightColor.labelRes(): Int = when (this) {
    HighlightColor.YELLOW -> R.string.reader_highlight_color_yellow
    HighlightColor.GREEN -> R.string.reader_highlight_color_green
    HighlightColor.BLUE -> R.string.reader_highlight_color_blue
    HighlightColor.PINK -> R.string.reader_highlight_color_pink
}

// --- Pestaña "Resaltados" --------------------------------------------------------

/**
 * Lista de resaltados (ya ordenados por posición): texto recortado, color,
 * nota si la hay y capítulo. Tocar salta ahí; borrar como los marcadores
 * (deslizando o con la papelera; el panel ofrece "Deshacer").
 */
@Composable
fun HighlightList(
    highlights: List<HighlightUiItem>,
    theme: ReaderTheme,
    onSelected: (Highlight) -> Unit,
    onDelete: (Highlight) -> Unit,
) {
    if (highlights.isEmpty()) {
        Text(
            text = stringResource(R.string.reader_highlights_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        )
        return
    }

    LazyColumn {
        items(highlights, key = { it.highlight.id }) { item ->
            SwipeToDelete(onDelete = { onDelete(item.highlight) }) {
                HighlightRow(
                    item = item,
                    theme = theme,
                    onClick = { onSelected(item.highlight) },
                    onDelete = { onDelete(item.highlight) },
                )
            }
        }
    }
}

@Composable
private fun HighlightRow(
    item: HighlightUiItem,
    theme: ReaderTheme,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
        // Barra de color a la izquierda, como un subrayado lateral.
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 40.dp)
                .background(Color(highlightTint(item.highlight.color, theme)), CircleShape),
        )
        Spacer(Modifier.size(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.reader_highlight_text, item.text),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            item.highlight.note?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = item.chapterTitle ?: stringResource(R.string.reader_toc_untitled),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.reader_highlight_delete),
            )
        }
    }
}

// --- Previews con datos falsos -------------------------------------------------

private fun previewHighlight(id: Long, color: HighlightColor, note: String?) = HighlightUiItem(
    highlight = Highlight(
        id = id,
        bookId = 1,
        locatorJson = "{}",
        color = color,
        note = note,
        createdAt = 0,
    ),
    text = highlightPreviewText(
        "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, no ha mucho tiempo que vivía un hidalgo",
    ),
    chapterTitle = "Capítulo primero",
)

@Preview(showBackground = true)
@Composable
private fun HighlightEditorPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.DARK) {
        Surface {
            HighlightEditorContent(
                item = previewHighlight(1, HighlightColor.GREEN, "Releer"),
                theme = ReaderTheme.DARK,
                onColorSelected = {},
                onSaveNote = {},
                onDelete = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HighlightListPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.SEPIA) {
        Surface {
            HighlightList(
                highlights = listOf(
                    previewHighlight(1, HighlightColor.YELLOW, null),
                    previewHighlight(2, HighlightColor.PINK, "Frase favorita"),
                ),
                theme = ReaderTheme.SEPIA,
                onSelected = {},
                onDelete = {},
            )
        }
    }
}
