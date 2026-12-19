package com.ereaderjf.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ereaderjf.R
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.domain.model.Bookmark
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.ui.theme.EreaderJFTheme

/**
 * Controles superpuestos al libro: barra superior, panel de ajustes
 * (`ReaderSettingsSheet.kt`) y panel del índice (`ReaderTableOfContents.kt`).
 *
 * Es un composable sin estado de negocio: recibe el estado y emite eventos.
 * Lo único que recuerda es qué panel está abierto, que es estado de UI puro
 * (`rememberSaveable` lo conserva al rotar).
 */
@Composable
fun ReaderControls(
    visible: Boolean,
    title: String?,
    format: BookFormat,
    /** PDF con el visor de androidx.pdf: resaltados en PDF y sin selector de eje. */
    usesPdfxViewer: Boolean,
    /** EPUB de diseño fijo: el panel de ajustes solo muestra el tema. */
    isFixedLayout: Boolean,
    settings: ReaderSettings,
    usesBookSettings: Boolean,
    fontPreviews: Map<ReaderFontFamily, FontFamily>,
    settingsActions: ReaderSettingsActions,
    navigation: ReaderNavigationUiState,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onTocEntrySelected: (Int) -> Unit,
    onPageSelected: (Int) -> Unit,
    onBookmarkSelected: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit,
    onRestoreBookmark: (Bookmark) -> Unit,
    highlights: List<HighlightUiItem>,
    selectedHighlight: HighlightUiItem?,
    highlightActions: HighlightActions,
    /** Se abrió el índice o los ajustes (el avance automático se pausa). */
    onPanelOpened: () -> Unit,
) {
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showToc by rememberSaveable { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        ReaderTopBar(
            title = title,
            onBack = onBack,
            isBookmarked = navigation.currentPageBookmarked,
            onToggleBookmark = onToggleBookmark,
            onOpenToc = {
                onPanelOpened()
                showToc = true
            },
            onOpenSettings = {
                onPanelOpened()
                showSettings = true
            },
        )
    }

    if (showToc) {
        ReaderTocSheet(
            format = format,
            highlightsAvailable = format == BookFormat.EPUB || usesPdfxViewer,
            navigation = navigation,
            onDismiss = { showToc = false },
            onEntrySelected = onTocEntrySelected,
            onPageSelected = onPageSelected,
            onBookmarkSelected = onBookmarkSelected,
            onDeleteBookmark = onDeleteBookmark,
            onRestoreBookmark = onRestoreBookmark,
            highlights = highlights,
            theme = settings.theme,
            highlightActions = highlightActions,
        )
    }

    // Editor del resaltado tocado en el libro. No depende de que la barra
    // esté visible: se abre en cuanto el ViewModel tiene uno seleccionado.
    selectedHighlight?.let { item ->
        HighlightEditorSheet(
            item = item,
            theme = settings.theme,
            onColorSelected = { color -> highlightActions.onColorSelected(item.highlight, color) },
            onSaveNote = { note -> highlightActions.onSaveNote(item.highlight, note) },
            onDelete = { highlightActions.onDeleteFromEditor(item.highlight) },
            onDismiss = highlightActions.onDismissEditor,
        )
    }

    if (showSettings) {
        ReaderSettingsSheet(
            format = format,
            showPdfScrollAxis = !usesPdfxViewer,
            isFixedLayout = isFixedLayout,
            settings = settings,
            usesBookSettings = usesBookSettings,
            fontPreviews = fontPreviews,
            actions = settingsActions,
            onDismiss = { showSettings = false },
        )
    }
}

/**
 * `TopAppBar` ya aplica por defecto los insets de la barra de estado (es el
 * equivalente a `statusBarsPadding`), así que el título no queda debajo de la
 * hora ni de la batería y el fondo de la barra cubre también esa franja.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    title: String?,
    onBack: () -> Unit,
    isBookmarked: Boolean,
    onToggleBookmark: () -> Unit,
    onOpenToc: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Surface(shadowElevation = 3.dp) {
        TopAppBar(
            title = {
                Text(
                    text = title.orEmpty(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.reader_back),
                    )
                }
            },
            actions = {
                // Relleno si la página actual ya tiene marcador; pulsar añade o quita.
                IconButton(onClick = onToggleBookmark) {
                    Icon(
                        painter = painterResource(
                            if (isBookmarked) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border,
                        ),
                        contentDescription = stringResource(
                            if (isBookmarked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add,
                        ),
                    )
                }
                IconButton(onClick = onOpenToc) {
                    Icon(
                        painter = painterResource(R.drawable.ic_toc),
                        contentDescription = stringResource(R.string.reader_toc),
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tune),
                        contentDescription = stringResource(R.string.reader_settings),
                    )
                }
            },
        )
    }
}

// --- Previews con datos falsos -------------------------------------------------

@Preview(showBackground = true)
@Composable
private fun ReaderTopBarPreview() {
    EreaderJFTheme(dynamicColor = false) {
        ReaderTopBar(
            title = "Don Quijote de la Mancha",
            onBack = {},
            isBookmarked = true,
            onToggleBookmark = {},
            onOpenToc = {},
            onOpenSettings = {},
        )
    }
}
