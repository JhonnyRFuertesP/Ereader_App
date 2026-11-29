package com.ereaderjf.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ereaderjf.R
import com.ereaderjf.domain.model.Bookmark
import com.ereaderjf.domain.model.ReaderTheme
import java.text.DateFormat
import java.util.Date

/**
 * Pestaña "Marcadores": ordenados por posición en el libro (ya vienen así del
 * ViewModel), con capítulo, porcentaje y fecha. El de la página actual sale
 * resaltado y la lista se abre desplazada hasta él.
 *
 * Borrar: deslizando o con la papelera. El panel muestra después un Snackbar
 * con "Deshacer" (eso lo gestiona quien llama a [onDelete]).
 */
@Composable
fun BookmarkList(
    bookmarks: List<BookmarkUiItem>,
    onSelected: (Bookmark) -> Unit,
    onDelete: (Bookmark) -> Unit,
) {
    if (bookmarks.isEmpty()) {
        Text(
            text = stringResource(R.string.reader_bookmarks_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        )
        return
    }

    val currentIndex = bookmarks.indexOfFirst { it.isOnCurrentPage }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (currentIndex - 1).coerceAtLeast(0),
    )
    // Formato de fecha corto según el idioma del teléfono ("29 nov 2026").
    val dateFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }

    LazyColumn(state = listState) {
        // key = id: al borrar y deshacer, la fila vuelve con un estado de
        // deslizamiento nuevo (no se queda "deslizada").
        items(bookmarks, key = { it.bookmark.id }) { item ->
            SwipeToDelete(onDelete = { onDelete(item.bookmark) }) {
                BookmarkRow(
                    item = item,
                    date = dateFormat.format(Date(item.bookmark.createdAt)),
                    onClick = { onSelected(item.bookmark) },
                    onDelete = { onDelete(item.bookmark) },
                )
            }
        }
    }
}

/**
 * Deslizar en cualquier dirección borra. Se reacciona al estado ya asentado
 * (`currentValue`), así un deslizamiento a medias que vuelve atrás no borra.
 */
@Composable
internal fun SwipeToDelete(
    onDelete: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state = rememberSwipeToDismissBoxState()
    LaunchedEffect(state.currentValue) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) onDelete()
    }
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            Box(
                contentAlignment = Alignment.CenterEnd,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 24.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) {
        // Fondo opaco: sin él, el rojo de detrás se vería a través de la fila.
        Surface { content() }
    }
}

@Composable
private fun BookmarkRow(
    item: BookmarkUiItem,
    date: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val title = item.bookmark.chapterTitle ?: stringResource(R.string.reader_toc_untitled)
    val details = item.percent?.let { percent ->
        stringResource(
            R.string.reader_bookmark_details,
            stringResource(R.string.reading_progress, percent),
            date,
        )
    } ?: date

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (item.isOnCurrentPage) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
            )
            // `selected`: TalkBack anuncia cuál es el de la página actual.
            .semantics { selected = item.isOnCurrentPage }
            .clickable(onClick = onClick)
            .padding(start = 24.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (item.isOnCurrentPage) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (item.isOnCurrentPage) {
                    stringResource(R.string.reader_bookmark_details, details, stringResource(R.string.reader_bookmark_current_page))
                } else {
                    details
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.reader_bookmark_delete),
            )
        }
    }
}

// --- Previews con datos falsos -------------------------------------------------

private fun previewBookmark(id: Long, title: String?, progression: Double?) = Bookmark(
    id = id,
    bookId = 1,
    locatorJson = "{}",
    chapterTitle = title,
    progression = progression,
    createdAt = 1_796_000_000_000,
)

@Preview(showBackground = true)
@Composable
private fun BookmarkListPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.SEPIA) {
        Surface {
            BookmarkList(
                bookmarks = listOf(
                    BookmarkUiItem(previewBookmark(1, "Capítulo 1. El comienzo", 0.04), percent = 4, isOnCurrentPage = false),
                    BookmarkUiItem(previewBookmark(2, "Capítulo 7. La tormenta", 0.42), percent = 42, isOnCurrentPage = true),
                    BookmarkUiItem(previewBookmark(3, null, null), percent = null, isOnCurrentPage = false),
                ),
                onSelected = {},
                onDelete = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun BookmarkListEmptyPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.LIGHT) {
        Surface {
            BookmarkList(bookmarks = emptyList(), onSelected = {}, onDelete = {})
        }
    }
}
