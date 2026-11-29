package com.ereaderjf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ereaderjf.ui.library.LibraryScreen
import com.ereaderjf.ui.library.LibraryViewModel
import com.ereaderjf.ui.reader.ReaderActivity
import com.ereaderjf.ui.theme.EreaderJFTheme

class MainActivity : ComponentActivity() {

    private val viewModel: LibraryViewModel by viewModels {
        val container = (application as EreaderApplication).container
        LibraryViewModel.factory(
            repository = container.bookRepository,
            readerRepository = container.readerRepository,
            libraryPreferences = container.libraryPreferencesRepository,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EreaderJFTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                // El ViewModel abre la publicación y deja aquí el id cuando
                // todo ha ido bien; la Activity solo navega.
                LaunchedEffect(uiState.bookToOpen) {
                    val bookId = uiState.bookToOpen ?: return@LaunchedEffect
                    startActivity(ReaderActivity.intent(this@MainActivity, bookId))
                    viewModel.consumeBookToOpen()
                }

                LibraryScreen(
                    uiState = uiState,
                    onImportBook = viewModel::importBook,
                    onOpenBook = viewModel::openBook,
                    onSortOrderSelected = viewModel::setSortOrder,
                    onDeleteRequested = viewModel::requestDelete,
                    onDeleteConfirmed = viewModel::confirmDelete,
                    onDeleteCancelled = viewModel::cancelDelete,
                    onMessageShown = viewModel::consumeMessage,
                )
            }
        }
    }
}
