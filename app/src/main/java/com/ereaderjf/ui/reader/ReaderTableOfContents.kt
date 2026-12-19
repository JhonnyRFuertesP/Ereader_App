package com.ereaderjf.ui.reader

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ereaderjf.R
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.domain.model.hasFixedPages
import com.ereaderjf.domain.model.Bookmark
import com.ereaderjf.domain.model.Highlight
import com.ereaderjf.domain.model.ReaderTheme
import com.ereaderjf.reader.toc.TocEntry
import com.ereaderjf.ui.theme.EreaderJFTheme
import kotlinx.coroutines.launch

/** Entradas que se dejan visibles por encima de la actual al abrir el índice. */
private const val SCROLL_CONTEXT_ITEMS = 2

/** A partir de este nivel ya no se sangra más, para que no se coma el ancho. */
private const val MAX_INDENT_LEVEL = 5

/** Pestañas del panel. "Resaltados" solo existe en EPUB. */
private enum class ReaderPanelTab(@StringRes val label: Int) {
    TOC(R.string.reader_toc),
    BOOKMARKS(R.string.reader_bookmarks),
    HIGHLIGHTS(R.string.reader_highlights),
}

/**
 * Panel de navegación, casi a pantalla completa (90 % del alto), con
 * pestañas Índice | Marcadores | Resaltados (esta última solo en EPUB: el
 * navigator PDF de Readium no permite resaltar).
 *
 * Al elegir un destino se avisa primero (para que el libro navegue ya) y
 * después se cierra el panel con su animación.
 *
 * El Snackbar de "Deshacer" vive DENTRO del panel: el panel es su propia
 * ventana y taparía un Snackbar del lector.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderTocSheet(
    format: BookFormat,
    /** EPUB, o PDF con el visor de androidx.pdf (el de Readium no resalta). */
    highlightsAvailable: Boolean,
    navigation: ReaderNavigationUiState,
    onDismiss: () -> Unit,
    onEntrySelected: (Int) -> Unit,
    onPageSelected: (Int) -> Unit,
    onBookmarkSelected: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onRestoreBookmark: (Bookmark) -> Unit,
    highlights: List<HighlightUiItem>,
    theme: ReaderTheme,
    highlightActions: HighlightActions,
) {
    val tabs = ReaderPanelTab.entries.filter { it != ReaderPanelTab.HIGHLIGHTS || highlightsAvailable }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(ReaderPanelTab.TOC) }

    val deletedMessage = stringResource(R.string.reader_bookmark_deleted)
    val highlightDeletedMessage = stringResource(R.string.reader_highlight_deleted)
    val undoLabel = stringResource(R.string.reader_undo)

    fun selectAndClose(select: () -> Unit) {
        select()
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    fun offerUndo(message: String, onUndo: () -> Unit) {
        scope.launch {
            // Un borrado nuevo sustituye al aviso anterior.
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onUndo()
        }
    }

    fun deleteWithUndo(bookmark: Bookmark) {
        onDeleteBookmark(bookmark)
        offerUndo(deletedMessage) { onRestoreBookmark(bookmark) }
    }

    fun deleteWithUndo(highlight: Highlight) {
        highlightActions.onDeleteFromList(highlight)
        offerUndo(highlightDeletedMessage) { highlightActions.onRestore(highlight) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Box(modifier = Modifier.fillMaxHeight(0.9f)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                PrimaryTabRow(selectedTabIndex = tabs.indexOf(tab).coerceAtLeast(0)) {
                    tabs.forEach { entry ->
                        Tab(
                            selected = entry == tab,
                            onClick = { tab = entry },
                            text = { Text(stringResource(entry.label)) },
                        )
                    }
                }
                when (tab) {
                    ReaderPanelTab.TOC -> ReaderTocContent(
                        format = format,
                        navigation = navigation,
                        onEntrySelected = { index -> selectAndClose { onEntrySelected(index) } },
                        onPageSelected = { page -> selectAndClose { onPageSelected(page) } },
                    )

                    ReaderPanelTab.BOOKMARKS -> BookmarkList(
                        bookmarks = navigation.bookmarks,
                        onSelected = { bookmark -> selectAndClose { onBookmarkSelected(bookmark) } },
                        onDelete = { bookmark -> deleteWithUndo(bookmark) },
                    )

                    ReaderPanelTab.HIGHLIGHTS -> HighlightList(
                        highlights = highlights,
                        theme = theme,
                        onSelected = { highlight -> selectAndClose { highlightActions.onSelected(highlight) } },
                        onDelete = { highlight -> deleteWithUndo(highlight) },
                    )
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * Contenido del panel, separado del sheet para poder verlo en `@Preview`.
 *
 * - Con índice: lista con sangría por nivel y la entrada actual resaltada.
 * - Sin índice: el mensaje y, en PDF, una lista de páginas como alternativa.
 */
@Composable
private fun ReaderTocContent(
    format: BookFormat,
    navigation: ReaderNavigationUiState,
    onEntrySelected: (Int) -> Unit,
    onPageSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        when {
            navigation.entries.isNotEmpty() -> TocList(
                entries = navigation.entries,
                currentIndex = navigation.currentIndex,
                onEntrySelected = onEntrySelected,
            )

            else -> {
                Text(
                    text = stringResource(R.string.reader_toc_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
                if (format.hasFixedPages && navigation.pageCount > 0) {
                    HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                    Text(
                        text = stringResource(R.string.reader_toc_pages),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                    )
                    PageList(
                        pageCount = navigation.pageCount,
                        currentPage = navigation.page,
                        onPageSelected = onPageSelected,
                    )
                }
            }
        }
    }
}

/**
 * `initialFirstVisibleItemIndex`: la lista se abre ya desplazada hasta la
 * entrada actual (con un par de entradas de contexto encima), sin animación.
 * Como el panel se crea cada vez que se abre, siempre parte de la posición
 * del momento.
 */
@Composable
private fun TocList(
    entries: List<TocEntry>,
    currentIndex: Int?,
    onEntrySelected: (Int) -> Unit,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = ((currentIndex ?: 0) - SCROLL_CONTEXT_ITEMS).coerceAtLeast(0),
    )
    LazyColumn(state = listState) {
        itemsIndexed(entries) { index, entry ->
            TocRow(
                text = entry.title ?: stringResource(R.string.reader_toc_untitled),
                level = entry.level,
                isCurrent = index == currentIndex,
                onClick = { onEntrySelected(index) },
            )
        }
    }
}

@Composable
private fun PageList(
    pageCount: Int,
    currentPage: Int?,
    onPageSelected: (Int) -> Unit,
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = ((currentPage ?: 1) - 1 - SCROLL_CONTEXT_ITEMS).coerceAtLeast(0),
    )
    // Solo se componen las filas visibles: un PDF de 1000 páginas no cuesta más.
    LazyColumn(state = listState) {
        items(count = pageCount) { index ->
            val page = index + 1
            TocRow(
                text = stringResource(R.string.reader_page, page),
                level = 0,
                isCurrent = page == currentPage,
                onClick = { onPageSelected(page) },
            )
        }
    }
}

@Composable
private fun TocRow(
    text: String,
    level: Int,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val indent = 24.dp + 16.dp * level.coerceAtMost(MAX_INDENT_LEVEL)
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
        color = if (isCurrent) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isCurrent) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            // `selected` hace que TalkBack anuncie cuál es el capítulo actual.
            .semantics { selected = isCurrent }
            .clickable(onClick = onClick)
            .padding(start = indent, end = 24.dp, top = 12.dp, bottom = 12.dp),
    )
}

// --- Previews con datos falsos -------------------------------------------------

@Preview(showBackground = true)
@Composable
private fun TocPreview() {
    EreaderJFTheme(dynamicColor = false) {
        Surface {
            ReaderTocContent(
                format = BookFormat.EPUB,
                navigation = ReaderNavigationUiState(
                    entries = listOf(
                        TocEntry("Portadilla", "portadilla.xhtml", 0),
                        TocEntry("Primera parte", "parte1.xhtml", 0),
                        TocEntry("Capítulo 1", "cap1.xhtml", 1),
                        TocEntry("1.1 El comienzo", "cap1.xhtml#s1", 2),
                        TocEntry("Capítulo 2", "cap2.xhtml", 1),
                        TocEntry(null, "cap3.xhtml", 1),
                    ),
                    currentIndex = 3,
                ),
                onEntrySelected = {},
                onPageSelected = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PdfWithoutTocPreview() {
    EreaderJFTheme(dynamicColor = false) {
        Surface {
            ReaderTocContent(
                format = BookFormat.PDF,
                navigation = ReaderNavigationUiState(page = 3, pageCount = 12),
                onEntrySelected = {},
                onPageSelected = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TocSepiaPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.SEPIA) {
        Surface {
            ReaderTocContent(
                format = BookFormat.EPUB,
                navigation = ReaderNavigationUiState(
                    entries = listOf(
                        TocEntry("Capítulo 1", "cap1.xhtml", 0),
                        TocEntry("Capítulo 2", "cap2.xhtml", 0),
                        TocEntry("2.1 La tormenta", "cap2.xhtml#s1", 1),
                    ),
                    currentIndex = 1,
                ),
                onEntrySelected = {},
                onPageSelected = {},
            )
        }
    }
}
