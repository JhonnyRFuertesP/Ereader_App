package com.ereaderjf.ui.library

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ereaderjf.R
import com.ereaderjf.domain.model.Book
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.reader.progressToPercent
import com.ereaderjf.ui.theme.EreaderJFTheme
import java.io.File

/**
 * Pantalla temporal de biblioteca.
 *
 * El selector de archivos vive aquí porque es UI, no lógica: el composable
 * solo emite la Uri elegida y el ViewModel hace el resto.
 */
@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onImportBook: (Uri) -> Unit,
    onOpenBook: (Long) -> Unit,
    onErrorShown: () -> Unit,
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
            launcher.launch(arrayOf("application/epub+zip", "application/pdf"))
        },
        onOpenBook = onOpenBook,
        onErrorShown = onErrorShown,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryContent(
    uiState: LibraryUiState,
    onImportClick: () -> Unit,
    onOpenBook: (Long) -> Unit,
    onErrorShown: () -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = uiState.errorMessageRes?.let { stringResource(it) }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            onErrorShown()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.library_title)) })
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            Button(
                onClick = onImportClick,
                enabled = !uiState.isImporting,
                modifier = Modifier.padding(16.dp),
            ) {
                if (uiState.isImporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.importing_book))
                } else {
                    Text(stringResource(R.string.import_book))
                }
            }

            if (uiState.isOpeningBook) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.opening_book),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (uiState.books.isEmpty() && !uiState.isImporting) {
                EmptyLibrary(modifier = Modifier.weight(1f))
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(uiState.books, key = { it.id }) { book ->
                        BookRow(
                            book = book,
                            enabled = !uiState.isOpeningBook,
                            onClick = { onOpenBook(book.id) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.empty_library),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(32.dp),
        )
    }
}

@Composable
private fun BookRow(
    book: Book,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = book.coverPath?.let(::File),
            contentDescription = stringResource(R.string.cover_of, book.title),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 56.dp, height = 80.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = book.author.ifEmpty { stringResource(R.string.unknown_author) },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = book.format.label(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.reading_progress, progressToPercent(book.progress)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BookFormat.label(): String = when (this) {
    BookFormat.EPUB -> stringResource(R.string.format_epub)
    BookFormat.PDF -> stringResource(R.string.format_pdf)
}

@Preview(showBackground = true)
@Composable
private fun LibraryContentPreview() {
    EreaderJFTheme {
        LibraryContent(
            uiState = LibraryUiState(
                books = listOf(
                    Book(
                        id = 1,
                        title = "El nombre del viento",
                        author = "Patrick Rothfuss",
                        format = BookFormat.EPUB,
                        filePath = "",
                        coverPath = null,
                        fileHash = "hash-1",
                        dateAdded = 0,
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
                ),
            ),
            onImportClick = {},
            onOpenBook = {},
            onErrorShown = {},
        )
    }
}
