package com.ereaderjf.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ereaderjf.R
import com.ereaderjf.domain.model.Book
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.domain.model.LibrarySortOrder
import com.ereaderjf.reader.progressToPercent
import com.ereaderjf.ui.theme.EreaderJFTheme
import java.io.File

/**
 * Biblioteca: cuadrícula de portadas con progreso, orden y borrado.
 *
 * El selector de archivos vive aquí porque es UI, no lógica: el composable
 * solo emite la Uri elegida y el ViewModel hace el resto.
 */
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onImportBook: (Uri) -> Unit,
    onOpenBook: (Long) -> Unit,
    onSortOrderSelected: (LibrarySortOrder) -> Unit,
    onDeleteRequested: (Book) -> Unit,
    onDeleteConfirmed: () -> Unit,
    onDeleteCancelled: () -> Unit,
    onMessageShown: () -> Unit,
) {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportBook(uri)
        }
    }

    LibraryContent(
        uiState = uiState,
        onImportClick = {
            // El CBZ no tiene un MIME fijo: según la app de archivos llega como
            // comicbook, x-cbz, zip u octet-stream. El importador comprueba el
            // contenido de verdad, así que se aceptan todos.
            launcher.launch(
                arrayOf(
                    "application/epub+zip",
                    "application/pdf",
                    "application/vnd.comicbook+zip",
                    "application/x-cbz",
                    "application/zip",
                    "application/octet-stream",
                    // TXT: se convierte a EPUB al importar.
                    "text/plain",
                ),
            )
        },
        onOpenBook = onOpenBook,
        onSortOrderSelected = onSortOrderSelected,
        onDeleteRequested = onDeleteRequested,
        onDeleteConfirmed = onDeleteConfirmed,
        onDeleteCancelled = onDeleteCancelled,
        onMessageShown = onMessageShown,
    )
}

@Composable
private fun LibraryContent(
    uiState: LibraryUiState,
    onImportClick: () -> Unit,
    onOpenBook: (Long) -> Unit,
    onSortOrderSelected: (LibrarySortOrder) -> Unit,
    onDeleteRequested: (Book) -> Unit,
    onDeleteConfirmed: () -> Unit,
    onDeleteCancelled: () -> Unit,
    onMessageShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = uiState.messageRes?.let { stringResource(it) }

    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onMessageShown()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            LibraryTopBar(
                sortOrder = uiState.sortOrder,
                onSortOrderSelected = onSortOrderSelected,
            )
        },
        floatingActionButton = {
            ImportButton(isImporting = uiState.isImporting, onClick = onImportClick)
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            when {
                // Hasta la primera lectura de Room no se pinta nada, para no
                // enseñar un instante el estado vacío con libros guardados.
                !uiState.isLoaded -> Unit

                uiState.books.isEmpty() -> EmptyLibrary(modifier = Modifier.fillMaxSize())

                else -> BookGrid(
                    books = uiState.books,
                    enabled = !uiState.isOpeningBook,
                    onOpenBook = onOpenBook,
                    onLongPress = onDeleteRequested,
                )
            }

            if (uiState.isOpeningBook) {
                val openingDescription = stringResource(R.string.opening_book)
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = openingDescription },
                )
            }
        }
    }

    uiState.bookPendingDeletion?.let { book ->
        DeleteBookDialog(
            book = book,
            onConfirm = onDeleteConfirmed,
            onDismiss = onDeleteCancelled,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(
    sortOrder: LibrarySortOrder,
    onSortOrderSelected: (LibrarySortOrder) -> Unit,
) {
    // Abrir/cerrar el menú es estado de UI puro: no hace falta en el ViewModel.
    var menuExpanded by rememberSaveable { mutableStateOf(false) }

    TopAppBar(
        title = { Text(stringResource(R.string.app_name)) },
        actions = {
            // El Box hace que el menú se despliegue anclado al botón.
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sort),
                        contentDescription = stringResource(R.string.library_sort),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    LibrarySortOrder.entries.forEach { order ->
                        DropdownMenuItem(
                            text = { Text(stringResource(order.labelRes())) },
                            leadingIcon = {
                                // onClick = null: el clic lo atiende la fila entera.
                                RadioButton(selected = order == sortOrder, onClick = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onSortOrderSelected(order)
                            },
                        )
                    }
                }
            }
        },
    )
}

@StringRes
private fun LibrarySortOrder.labelRes(): Int = when (this) {
    LibrarySortOrder.RECENTLY_READ -> R.string.sort_recently_read
    LibrarySortOrder.RECENTLY_ADDED -> R.string.sort_recently_added
    LibrarySortOrder.TITLE -> R.string.sort_title
}

/**
 * El FAB no tiene `enabled`: mientras importa se ignoran los toques (el
 * ViewModel también lo protege) y se muestra el indicador de carga.
 */
@Composable
private fun ImportButton(isImporting: Boolean, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = { if (!isImporting) onClick() },
        icon = {
            if (isImporting) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            } else {
                Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
            }
        },
        text = {
            Text(stringResource(if (isImporting) R.string.importing_book else R.string.import_book))
        },
    )
}

/**
 * Cuadrícula adaptativa: tantas columnas de al menos 110 dp como quepan, así
 * se ve bien en móvil, en horizontal y en tablet sin código específico.
 */
@Composable
private fun BookGrid(
    books: List<Book>,
    enabled: Boolean,
    onOpenBook: (Long) -> Unit,
    onLongPress: (Book) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 110.dp),
        // Espacio abajo para que el FAB no tape la última fila.
        contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(books, key = { it.id }) { book ->
            BookCell(
                book = book,
                enabled = enabled,
                onClick = { onOpenBook(book.id) },
                onLongClick = { onLongPress(book) },
            )
        }
    }
}

/**
 * `combinedClickable` ya hace vibrar el teléfono en la pulsación larga.
 * `onLongClickLabel` es lo que TalkBack anuncia como acción alternativa.
 */
@Composable
private fun BookCell(
    book: Book,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val percent = progressToPercent(book.progress)
    val progressDescription = stringResource(R.string.reading_progress, percent)

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = stringResource(R.string.delete_book_confirm),
            )
            .padding(4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(6.dp)),
        ) {
            BookCover(book)
            val badge = when (book.format) {
                BookFormat.EPUB -> null
                BookFormat.PDF -> R.string.format_pdf
                BookFormat.CBZ -> R.string.format_cbz
            }
            if (badge != null) {
                FormatBadge(
                    text = stringResource(badge),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        // gapSize 0 y sin indicador final: una línea fina y limpia.
        LinearProgressIndicator(
            progress = { percent / 100f },
            gapSize = 0.dp,
            drawStopIndicator = {},
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .semantics { contentDescription = progressDescription },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = book.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Portada con Coil, o el recuadro de color si no hay portada o no carga
 * (por ejemplo, si el archivo de la portada se perdió).
 *
 * La imagen es decorativa (`contentDescription = null`): el título ya está
 * escrito debajo y TalkBack lo leería dos veces.
 */
@Composable
private fun BookCover(book: Book) {
    var loadFailed by remember(book.coverPath) { mutableStateOf(false) }

    if (book.coverPath == null || loadFailed) {
        PlaceholderCover(title = book.title)
    } else {
        AsyncImage(
            model = File(book.coverPath),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onError = { loadFailed = true },
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
    }
}

@Composable
private fun PlaceholderCover(title: String) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(placeholderCoverColor(title)))
            .padding(10.dp),
    ) {
        Text(
            text = title,
            color = Color(PLACEHOLDER_CONTENT_COLOR),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun FormatBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shape = RoundedCornerShape(4.dp),
        modifier = modifier,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_library_empty),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(120.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.empty_library_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.empty_library),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DeleteBookDialog(
    book: Book,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_book_title)) },
        text = { Text(stringResource(R.string.delete_book_message, book.title)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.delete_book_confirm),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.delete_book_cancel))
            }
        },
    )
}

// --- Previews con datos falsos -------------------------------------------------

private val previewBooks = listOf(
    Book(
        id = 1,
        title = "El nombre del viento",
        author = "Patrick Rothfuss",
        format = BookFormat.EPUB,
        filePath = "",
        coverPath = null,
        fileHash = "hash-1",
        dateAdded = 0,
        progress = 0.42f,
    ),
    Book(
        id = 2,
        title = "Novela ligera v01",
        author = "",
        format = BookFormat.PDF,
        filePath = "",
        coverPath = null,
        fileHash = "hash-2",
        dateAdded = 0,
    ),
    Book(
        id = 3,
        title = "Cien años de soledad",
        author = "Gabriel García Márquez",
        format = BookFormat.EPUB,
        filePath = "",
        coverPath = null,
        fileHash = "hash-3",
        dateAdded = 0,
        progress = 1f,
    ),
)

@Preview(showBackground = true)
@Composable
private fun LibraryGridPreview() {
    EreaderJFTheme(dynamicColor = false) {
        LibraryContent(
            uiState = LibraryUiState(books = previewBooks, isLoaded = true),
            onImportClick = {},
            onOpenBook = {},
            onSortOrderSelected = {},
            onDeleteRequested = {},
            onDeleteConfirmed = {},
            onDeleteCancelled = {},
            onMessageShown = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun LibraryEmptyPreview() {
    EreaderJFTheme(dynamicColor = false) {
        LibraryContent(
            uiState = LibraryUiState(isLoaded = true),
            onImportClick = {},
            onOpenBook = {},
            onSortOrderSelected = {},
            onDeleteRequested = {},
            onDeleteConfirmed = {},
            onDeleteCancelled = {},
            onMessageShown = {},
        )
    }
}

@Preview
@Composable
private fun DeleteBookDialogPreview() {
    EreaderJFTheme(dynamicColor = false) {
        DeleteBookDialog(book = previewBooks.first(), onConfirm = {}, onDismiss = {})
    }
}
