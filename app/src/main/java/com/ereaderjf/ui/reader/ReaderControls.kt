package com.ereaderjf.ui.reader

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ereaderjf.R
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTheme
import com.ereaderjf.ui.theme.EreaderJFTheme

/**
 * Controles superpuestos al libro: barra superior, panel de ajustes y panel
 * del índice.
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
    settings: ReaderSettings,
    navigation: ReaderNavigationUiState,
    onBack: () -> Unit,
    onDecreaseFontSize: () -> Unit,
    onIncreaseFontSize: () -> Unit,
    onThemeSelected: (ReaderTheme) -> Unit,
    onPdfScrollAxisSelected: (PdfScrollAxis) -> Unit,
    onTocEntrySelected: (Int) -> Unit,
    onPageSelected: (Int) -> Unit,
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
            onOpenToc = { showToc = true },
            onOpenSettings = { showSettings = true },
        )
    }

    if (showToc) {
        ReaderTocSheet(
            format = format,
            navigation = navigation,
            onDismiss = { showToc = false },
            onEntrySelected = onTocEntrySelected,
            onPageSelected = onPageSelected,
        )
    }

    if (showSettings) {
        ReaderSettingsSheet(
            format = format,
            settings = settings,
            onDismiss = { showSettings = false },
            onDecreaseFontSize = onDecreaseFontSize,
            onIncreaseFontSize = onIncreaseFontSize,
            onThemeSelected = onThemeSelected,
            onPdfScrollAxisSelected = onPdfScrollAxisSelected,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    format: BookFormat,
    settings: ReaderSettings,
    onDismiss: () -> Unit,
    onDecreaseFontSize: () -> Unit,
    onIncreaseFontSize: () -> Unit,
    onThemeSelected: (ReaderTheme) -> Unit,
    onPdfScrollAxisSelected: (PdfScrollAxis) -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        ReaderSettingsContent(
            format = format,
            settings = settings,
            onDecreaseFontSize = onDecreaseFontSize,
            onIncreaseFontSize = onIncreaseFontSize,
            onThemeSelected = onThemeSelected,
            onPdfScrollAxisSelected = onPdfScrollAxisSelected,
        )
    }
}

/**
 * Contenido del panel, separado del `ModalBottomSheet` para poder verlo en
 * `@Preview` (el sheet se abre en una ventana aparte y no sale en la preview).
 */
@Composable
private fun ReaderSettingsContent(
    format: BookFormat,
    settings: ReaderSettings,
    onDecreaseFontSize: () -> Unit,
    onIncreaseFontSize: () -> Unit,
    onThemeSelected: (ReaderTheme) -> Unit,
    onPdfScrollAxisSelected: (PdfScrollAxis) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        when (format) {
            BookFormat.EPUB -> {
                SectionTitle(R.string.reader_font_size)
                FontSizeRow(
                    settings = settings,
                    onDecrease = onDecreaseFontSize,
                    onIncrease = onIncreaseFontSize,
                )
                SectionTitle(R.string.reader_theme)
                ThemeRow(selected = settings.theme, onSelected = onThemeSelected)
            }

            BookFormat.PDF -> {
                SectionTitle(R.string.reader_pdf_scroll)
                PdfScrollAxisRow(
                    selected = settings.pdfScrollAxis,
                    onSelected = onPdfScrollAxisSelected,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
private fun FontSizeRow(
    settings: ReaderSettings,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    val decreaseDescription = stringResource(R.string.reader_font_decrease)
    val increaseDescription = stringResource(R.string.reader_font_increase)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Se deshabilitan en los límites para que se vea que no hay más pasos.
        OutlinedButton(
            onClick = onDecrease,
            enabled = settings.canDecreaseFontSize,
            modifier = Modifier.semantics { contentDescription = decreaseDescription },
        ) {
            Text(stringResource(R.string.reader_font_decrease_label))
        }
        Text(
            text = stringResource(R.string.reader_font_size_value, settings.fontSizePercent),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 72.dp),
        )
        OutlinedButton(
            onClick = onIncrease,
            enabled = settings.canIncreaseFontSize,
            modifier = Modifier.semantics { contentDescription = increaseDescription },
        ) {
            Text(stringResource(R.string.reader_font_increase_label))
        }
    }
}

@Composable
private fun ThemeRow(
    selected: ReaderTheme,
    onSelected: (ReaderTheme) -> Unit,
) {
    // selectableGroup + Role.RadioButton: TalkBack lo anuncia como "1 de 3".
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        ReaderTheme.entries.forEach { theme ->
            ThemeSwatch(
                theme = theme,
                selected = theme == selected,
                onClick = { onSelected(theme) },
            )
        }
    }
}

@Composable
private fun ThemeSwatch(
    theme: ReaderTheme,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = theme.palette()
    val borderColor =
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .border(width = if (selected) 3.dp else 1.dp, color = borderColor, shape = CircleShape)
                .padding(4.dp)
                .background(color = Color(palette.background), shape = CircleShape),
        ) {
            Text(
                text = stringResource(R.string.reader_theme_sample),
                color = Color(palette.content),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(theme.labelRes()),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@StringRes
private fun ReaderTheme.labelRes(): Int = when (this) {
    ReaderTheme.LIGHT -> R.string.reader_theme_light
    ReaderTheme.SEPIA -> R.string.reader_theme_sepia
    ReaderTheme.DARK -> R.string.reader_theme_dark
}

@Composable
private fun PdfScrollAxisRow(
    selected: PdfScrollAxis,
    onSelected: (PdfScrollAxis) -> Unit,
) {
    val axes = PdfScrollAxis.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        axes.forEachIndexed { index, axis ->
            SegmentedButton(
                selected = axis == selected,
                onClick = { onSelected(axis) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = axes.size),
            ) {
                Text(
                    stringResource(
                        when (axis) {
                            PdfScrollAxis.VERTICAL -> R.string.reader_pdf_scroll_vertical
                            PdfScrollAxis.HORIZONTAL -> R.string.reader_pdf_scroll_horizontal
                        },
                    ),
                )
            }
        }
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
            onOpenToc = {},
            onOpenSettings = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun EpubSettingsPreview() {
    EreaderJFTheme(dynamicColor = false) {
        Surface {
            ReaderSettingsContent(
                format = BookFormat.EPUB,
                settings = ReaderSettings(fontSize = 1.125, theme = ReaderTheme.SEPIA),
                onDecreaseFontSize = {},
                onIncreaseFontSize = {},
                onThemeSelected = {},
                onPdfScrollAxisSelected = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PdfSettingsPreview() {
    EreaderJFTheme(dynamicColor = false) {
        Surface {
            ReaderSettingsContent(
                format = BookFormat.PDF,
                settings = ReaderSettings(pdfScrollAxis = PdfScrollAxis.HORIZONTAL),
                onDecreaseFontSize = {},
                onIncreaseFontSize = {},
                onThemeSelected = {},
                onPdfScrollAxisSelected = {},
            )
        }
    }
}
