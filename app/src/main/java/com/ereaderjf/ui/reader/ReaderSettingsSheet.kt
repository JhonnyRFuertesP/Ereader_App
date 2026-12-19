package com.ereaderjf.ui.reader

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ereaderjf.R
import com.ereaderjf.domain.model.ComicReadingDirection
import com.ereaderjf.domain.model.BookFormat
import com.ereaderjf.domain.model.EpubReadingMode
import com.ereaderjf.domain.model.PageMargins
import com.ereaderjf.domain.model.PdfScrollAxis
import com.ereaderjf.domain.model.ReaderFontFamily
import com.ereaderjf.domain.model.ReaderSettings
import com.ereaderjf.domain.model.ReaderTextAlign
import com.ereaderjf.domain.model.ReaderTheme

/**
 * Eventos del panel de ajustes, agrupados para no pasar más de una docena de
 * parámetros sueltos por cada composable. La Activity los conecta con el
 * ViewModel. Todo cambio, salvo el tema, es solo para el libro abierto.
 */
class ReaderSettingsActions(
    val onDecreaseFontSize: () -> Unit,
    val onIncreaseFontSize: () -> Unit,
    val onFontFamilySelected: (ReaderFontFamily) -> Unit,
    val onDecreaseLineHeight: () -> Unit,
    val onIncreaseLineHeight: () -> Unit,
    val onOriginalLineHeight: () -> Unit,
    val onTextAlignSelected: (ReaderTextAlign) -> Unit,
    val onPageMarginsSelected: (PageMargins) -> Unit,
    val onReadingModeSelected: (EpubReadingMode) -> Unit,
    val onThemeSelected: (ReaderTheme) -> Unit,
    val onPdfScrollAxisSelected: (PdfScrollAxis) -> Unit,
    /** Interruptor "Aplicar tema a este PDF" (ajuste del libro). */
    val onPdfApplyThemeChanged: (Boolean) -> Unit,
    /** Dirección de lectura del cómic (ajuste del libro). */
    val onComicReadingDirectionSelected: (ComicReadingDirection) -> Unit,
    /** "Valores originales": Texto y Página por defecto, solo en este libro. */
    val onRestoreOriginal: () -> Unit,
    /** Copia los ajustes del libro a los generales (ya confirmado). */
    val onApplyToAll: () -> Unit,
    /** Borra los ajustes propios del libro (ya confirmado). */
    val onUseGeneral: () -> Unit,
) {
    companion object {
        /** Para las previews: no hace nada. */
        val None = ReaderSettingsActions({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }
}

/** Acción que espera confirmación en el diálogo. */
private enum class PendingConfirmation { USE_GENERAL, APPLY_TO_ALL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    format: BookFormat,
    /** El visor de androidx.pdf solo desplaza en vertical: sin selector de eje. */
    showPdfScrollAxis: Boolean,
    /** EPUB de diseño fijo: Readium ignora texto, página y modo continuo; solo el tema. */
    isFixedLayout: Boolean,
    settings: ReaderSettings,
    usesBookSettings: Boolean,
    fontPreviews: Map<ReaderFontFamily, FontFamily>,
    actions: ReaderSettingsActions,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        ReaderSettingsContent(
            format = format,
            showPdfScrollAxis = showPdfScrollAxis,
            isFixedLayout = isFixedLayout,
            settings = settings,
            usesBookSettings = usesBookSettings,
            fontPreviews = fontPreviews,
            actions = actions,
        )
    }
}

/**
 * Contenido del panel, separado del `ModalBottomSheet` para poder verlo en
 * `@Preview` (el sheet se abre en una ventana aparte y no sale en la preview).
 *
 * `verticalScroll`: con todas las secciones del EPUB no cabe en un móvil.
 */
@Composable
private fun ReaderSettingsContent(
    format: BookFormat,
    showPdfScrollAxis: Boolean = true,
    isFixedLayout: Boolean = false,
    settings: ReaderSettings,
    usesBookSettings: Boolean,
    fontPreviews: Map<ReaderFontFamily, FontFamily>,
    actions: ReaderSettingsActions,
) {
    // Estado de UI puro: qué diálogo está abierto (sobrevive a una rotación).
    var pending by rememberSaveable { mutableStateOf<PendingConfirmation?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Diseño fijo: solo el tema, que es global; no hay nada propio del
        // libro que aplicar a todos ni que restablecer.
        if (!isFixedLayout) {
            SettingsScope(
                usesBookSettings = usesBookSettings,
                onUseGeneral = { pending = PendingConfirmation.USE_GENERAL },
                onApplyToAll = { pending = PendingConfirmation.APPLY_TO_ALL },
            )
        }

        when (format) {
            BookFormat.EPUB -> if (isFixedLayout) {
                Text(
                    text = stringResource(R.string.reader_fixed_layout_info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SectionHeader(R.string.reader_theme)
                ThemeRow(selected = settings.theme, onSelected = actions.onThemeSelected)
            } else {
                EpubSettings(settings, fontPreviews, actions)
            }

            BookFormat.CBZ -> {
                SettingLabel(R.string.reader_comic_direction)
                ChoiceRow(
                    options = ComicReadingDirection.entries,
                    selected = settings.comicReadingDirection,
                    labelRes = { it.labelRes() },
                    onSelected = actions.onComicReadingDirectionSelected,
                )
                // --- Tema (global): fondo detrás de las páginas ---
                SectionDivider()
                SectionHeader(R.string.reader_theme)
                ThemeRow(selected = settings.theme, onSelected = actions.onThemeSelected)
            }

            BookFormat.PDF -> {
                if (showPdfScrollAxis) {
                    SettingLabel(R.string.reader_pdf_scroll)
                    ChoiceRow(
                        options = PdfScrollAxis.entries,
                        selected = settings.pdfScrollAxis,
                        labelRes = { it.labelRes() },
                        onSelected = actions.onPdfScrollAxisSelected,
                    )
                }
                // --- Tema (global, igual que en EPUB) ---
                SectionDivider()
                SectionHeader(R.string.reader_theme)
                ThemeRow(selected = settings.theme, onSelected = actions.onThemeSelected)
                PdfApplyThemeRow(
                    checked = settings.pdfApplyTheme,
                    onCheckedChange = actions.onPdfApplyThemeChanged,
                )
                if (!settings.pdfApplyTheme) {
                    // El tema sigue cambiando para los controles y el resto de libros.
                    Text(
                        text = stringResource(R.string.reader_pdf_theme_not_applied),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    pending?.let { confirmation ->
        ConfirmationDialog(
            confirmation = confirmation,
            onConfirm = {
                pending = null
                when (confirmation) {
                    PendingConfirmation.USE_GENERAL -> actions.onUseGeneral()
                    PendingConfirmation.APPLY_TO_ALL -> actions.onApplyToAll()
                }
            },
            onDismiss = { pending = null },
        )
    }
}

@Composable
private fun EpubSettings(
    settings: ReaderSettings,
    fontPreviews: Map<ReaderFontFamily, FontFamily>,
    actions: ReaderSettingsActions,
) {
    // --- Texto ---
    SectionHeader(R.string.reader_section_text)

    SettingLabel(R.string.reader_font_size)
    StepperRow(
        value = stringResource(R.string.reader_font_size_value, settings.fontSizePercent),
        decreaseLabel = stringResource(R.string.reader_font_decrease_label),
        increaseLabel = stringResource(R.string.reader_font_increase_label),
        decreaseDescription = stringResource(R.string.reader_font_decrease),
        increaseDescription = stringResource(R.string.reader_font_increase),
        canDecrease = settings.canDecreaseFontSize,
        canIncrease = settings.canIncreaseFontSize,
        onDecrease = actions.onDecreaseFontSize,
        onIncrease = actions.onIncreaseFontSize,
    )

    SettingLabel(R.string.reader_font_family)
    FontFamilyRow(
        selected = settings.fontFamily,
        fontPreviews = fontPreviews,
        onSelected = actions.onFontFamilySelected,
    )

    SettingLabel(R.string.reader_line_height)
    LineHeightRow(settings = settings, actions = actions)

    SettingLabel(R.string.reader_text_align)
    ChoiceRow(
        options = ReaderTextAlign.entries,
        selected = settings.textAlign,
        labelRes = { it.labelRes() },
        onSelected = actions.onTextAlignSelected,
    )

    // --- Página ---
    SectionDivider()
    SectionHeader(R.string.reader_section_page)

    SettingLabel(R.string.reader_page_margins)
    ChoiceRow(
        options = PageMargins.entries,
        selected = settings.pageMargins,
        labelRes = { it.labelRes() },
        onSelected = actions.onPageMarginsSelected,
    )

    SettingLabel(R.string.reader_reading_mode)
    ChoiceRow(
        options = EpubReadingMode.entries,
        selected = settings.readingMode,
        labelRes = { it.labelRes() },
        onSelected = actions.onReadingModeSelected,
    )
    if (settings.readingMode == EpubReadingMode.SCROLL) {
        // En Readium el modo continuo va capítulo a capítulo: se avisa de cómo
        // pasar al siguiente para que no parezca que el libro se acaba.
        Text(
            text = stringResource(R.string.reader_mode_scroll_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    // "Valores originales" va al final de Página (y no tras Tema) porque solo
    // afecta a Texto y Página. Siempre actúa sobre este libro; deshabilitado
    // si ya está todo en los valores originales.
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.reader_restore_original_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = actions.onRestoreOriginal,
            enabled = settings != settings.resetEpub(),
        ) {
            Text(stringResource(R.string.reader_restore_original))
        }
    }

    // --- Tema ---
    SectionDivider()
    SectionHeader(R.string.reader_theme)
    ThemeRow(selected = settings.theme, onSelected = actions.onThemeSelected)
}

// --- Ajustes generales / de este libro -------------------------------------------

/**
 * Indicador de qué ajustes usa el libro. Con ajustes propios, además, las
 * dos acciones para salir de ellos (cada una pide confirmación antes).
 * "Aplicar a todos" no se muestra con los generales: ya serían iguales.
 */
@Composable
private fun SettingsScope(
    usesBookSettings: Boolean,
    onUseGeneral: () -> Unit,
    onApplyToAll: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(
                    if (usesBookSettings) R.string.reader_scope_book_title else R.string.reader_scope_general_title,
                ),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(
                    if (usesBookSettings) R.string.reader_scope_book_body else R.string.reader_scope_general_body,
                ),
                style = MaterialTheme.typography.bodySmall,
            )
            if (usesBookSettings) {
                Spacer(Modifier.height(4.dp))
                // Uno debajo de otro: lado a lado no caben en un móvil estrecho.
                OutlinedButton(onClick = onUseGeneral, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.reader_use_general))
                }
                OutlinedButton(onClick = onApplyToAll, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.reader_apply_to_all))
                }
            }
        }
    }
}

@Composable
private fun ConfirmationDialog(
    confirmation: PendingConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val (title, body, confirm) = when (confirmation) {
        PendingConfirmation.USE_GENERAL -> Triple(
            R.string.reader_use_general_confirm_title,
            R.string.reader_use_general_confirm_body,
            R.string.reader_use_general_confirm,
        )
        PendingConfirmation.APPLY_TO_ALL -> Triple(
            R.string.reader_apply_to_all_confirm_title,
            R.string.reader_apply_to_all_confirm_body,
            R.string.reader_apply_to_all_confirm,
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(body)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.reader_cancel)) } },
    )
}

/**
 * Interruptor del tema en PDF. Toda la fila es pulsable (`toggleable`) y el
 * `Switch` no tiene su propio `onCheckedChange`, así TalkBack lo anuncia como
 * un solo control.
 */
@Composable
private fun PdfApplyThemeRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Switch),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.reader_pdf_apply_theme),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.reader_pdf_apply_theme_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

// --- Piezas comunes -------------------------------------------------------------

@Composable
private fun SectionHeader(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
}

@Composable
private fun SettingLabel(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleSmall,
    )
}

/**
 * Fila "[−]  valor  [+]". Los botones se deshabilitan en los límites para que
 * se vea que no hay más pasos.
 */
@Composable
private fun StepperRow(
    value: String,
    decreaseLabel: String,
    increaseLabel: String,
    decreaseDescription: String,
    increaseDescription: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onDecrease,
            enabled = canDecrease,
            modifier = Modifier.semantics { contentDescription = decreaseDescription },
        ) {
            Text(decreaseLabel)
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 72.dp),
        )
        OutlinedButton(
            onClick = onIncrease,
            enabled = canIncrease,
            modifier = Modifier.semantics { contentDescription = increaseDescription },
        ) {
            Text(increaseLabel)
        }
    }
}

/** Botones segmentados de una sola opción, para cualquier enum. */
@Composable
private fun <T> ChoiceRow(
    options: List<T>,
    selected: T,
    labelRes: (T) -> Int,
    onSelected: (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelected(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
            ) {
                Text(text = stringResource(labelRes(option)), textAlign = TextAlign.Center)
            }
        }
    }
}

// --- Ajustes concretos ----------------------------------------------------------

/**
 * Cada opción se escribe con su propia fuente. Fila desplazable en
 * horizontal: seis opciones no caben a lo ancho de un móvil.
 */
@Composable
private fun FontFamilyRow(
    selected: ReaderFontFamily,
    fontPreviews: Map<ReaderFontFamily, FontFamily>,
    onSelected: (ReaderFontFamily) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReaderFontFamily.entries.forEach { family ->
            FilterChip(
                selected = family == selected,
                onClick = { onSelected(family) },
                label = {
                    Text(
                        text = stringResource(family.labelRes()),
                        fontFamily = fontPreviews[family] ?: FontFamily.Default,
                    )
                },
            )
        }
    }
}

/**
 * "Original" como chip y, al lado, el paso a paso. En "Original" el valor se
 * muestra como "—" (no sabemos el interlineado exacto que usa el libro).
 */
@Composable
private fun LineHeightRow(
    settings: ReaderSettings,
    actions: ReaderSettingsActions,
) {
    val lineHeight = settings.lineHeight
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FilterChip(
            selected = lineHeight == null,
            onClick = actions.onOriginalLineHeight,
            label = { Text(stringResource(R.string.reader_original)) },
        )
        StepperRow(
            value = if (lineHeight == null) {
                stringResource(R.string.reader_line_height_original_value)
            } else {
                stringResource(R.string.reader_line_height_value, lineHeight)
            },
            decreaseLabel = stringResource(R.string.reader_step_decrease_label),
            increaseLabel = stringResource(R.string.reader_step_increase_label),
            decreaseDescription = stringResource(R.string.reader_line_height_decrease),
            increaseDescription = stringResource(R.string.reader_line_height_increase),
            canDecrease = settings.canDecreaseLineHeight,
            canIncrease = settings.canIncreaseLineHeight,
            onDecrease = actions.onDecreaseLineHeight,
            onIncrease = actions.onIncreaseLineHeight,
            modifier = Modifier.weight(1f),
        )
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

// --- Textos de cada opción ------------------------------------------------------

@StringRes
private fun ReaderTheme.labelRes(): Int = when (this) {
    ReaderTheme.LIGHT -> R.string.reader_theme_light
    ReaderTheme.SEPIA -> R.string.reader_theme_sepia
    ReaderTheme.DARK -> R.string.reader_theme_dark
}

@StringRes
private fun PdfScrollAxis.labelRes(): Int = when (this) {
    PdfScrollAxis.VERTICAL -> R.string.reader_pdf_scroll_vertical
    PdfScrollAxis.HORIZONTAL -> R.string.reader_pdf_scroll_horizontal
}

@StringRes
private fun ReaderFontFamily.labelRes(): Int = when (this) {
    ReaderFontFamily.ORIGINAL -> R.string.reader_original
    ReaderFontFamily.SERIF -> R.string.reader_font_serif
    ReaderFontFamily.SANS_SERIF -> R.string.reader_font_sans_serif
    ReaderFontFamily.OPEN_DYSLEXIC -> R.string.reader_font_open_dyslexic
    ReaderFontFamily.ACCESSIBLE_DFA -> R.string.reader_font_accessible_dfa
    ReaderFontFamily.IA_WRITER_DUOSPACE -> R.string.reader_font_ia_writer_duospace
}

@StringRes
private fun ReaderTextAlign.labelRes(): Int = when (this) {
    ReaderTextAlign.ORIGINAL -> R.string.reader_original
    ReaderTextAlign.START -> R.string.reader_text_align_start
    ReaderTextAlign.JUSTIFY -> R.string.reader_text_align_justify
}

@StringRes
private fun PageMargins.labelRes(): Int = when (this) {
    PageMargins.NARROW -> R.string.reader_margins_narrow
    PageMargins.NORMAL -> R.string.reader_margins_normal
    PageMargins.WIDE -> R.string.reader_margins_wide
    PageMargins.EXTRA_WIDE -> R.string.reader_margins_extra_wide
}

@StringRes
private fun ComicReadingDirection.labelRes(): Int = when (this) {
    ComicReadingDirection.LEFT_TO_RIGHT -> R.string.reader_comic_direction_ltr
    ComicReadingDirection.RIGHT_TO_LEFT -> R.string.reader_comic_direction_rtl
}

@StringRes
private fun EpubReadingMode.labelRes(): Int = when (this) {
    EpubReadingMode.PAGINATED -> R.string.reader_mode_paginated
    EpubReadingMode.SCROLL -> R.string.reader_mode_scroll
}

// --- Previews con datos falsos -------------------------------------------------

/** En la preview no hay `assets` de Readium: se usan las fuentes genéricas. */
private val previewFonts = mapOf(
    ReaderFontFamily.SERIF to FontFamily.Serif,
    ReaderFontFamily.SANS_SERIF to FontFamily.SansSerif,
)

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun EpubSettingsPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.LIGHT) {
        Surface {
            ReaderSettingsContent(
                format = BookFormat.EPUB,
                settings = ReaderSettings(
                    fontSize = 1.125,
                    fontFamily = ReaderFontFamily.SERIF,
                    lineHeight = 1.6,
                    textAlign = ReaderTextAlign.JUSTIFY,
                    readingMode = EpubReadingMode.SCROLL,
                ),
                usesBookSettings = true,
                fontPreviews = previewFonts,
                actions = ReaderSettingsActions.None,
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun EpubSettingsSepiaDefaultsPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.SEPIA) {
        Surface {
            ReaderSettingsContent(
                format = BookFormat.EPUB,
                settings = ReaderSettings(theme = ReaderTheme.SEPIA),
                usesBookSettings = false,
                fontPreviews = previewFonts,
                actions = ReaderSettingsActions.None,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PdfSettingsPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.LIGHT) {
        Surface {
            ReaderSettingsContent(
                format = BookFormat.PDF,
                settings = ReaderSettings(pdfScrollAxis = PdfScrollAxis.HORIZONTAL),
                usesBookSettings = true,
                fontPreviews = emptyMap(),
                actions = ReaderSettingsActions.None,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun FixedLayoutSettingsPreview() {
    ReaderControlsTheme(readerTheme = ReaderTheme.SEPIA) {
        Surface {
            ReaderSettingsContent(
                format = BookFormat.EPUB,
                isFixedLayout = true,
                settings = ReaderSettings(theme = ReaderTheme.SEPIA),
                usesBookSettings = false,
                fontPreviews = emptyMap(),
                actions = ReaderSettingsActions.None,
            )
        }
    }
}
