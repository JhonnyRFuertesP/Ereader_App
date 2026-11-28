package com.ereaderjf

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ereaderjf.ui.library.LibraryScreen
import com.ereaderjf.ui.library.LibraryViewModel
import com.ereaderjf.ui.theme.EreaderJFTheme

class MainActivity : ComponentActivity() {

    private val viewModel: LibraryViewModel by viewModels {
        LibraryViewModel.factory(
            (application as EreaderApplication).container.bookRepository,
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EreaderJFTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()

                LibraryScreen(
                    uiState = uiState,
                    onImportBook = viewModel::importBook,
                    onErrorShown = viewModel::consumeError,
                )
            }
        }
    }
}
