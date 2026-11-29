package com.ereaderjf.ui.reader

import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import com.ereaderjf.R

/** Acciones del menú de selección de texto (solo EPUB). */
enum class SelectionAction(val itemId: Int) {
    HIGHLIGHT(1),
    COPY(2),
    SHARE(3),
}

/**
 * Menú que aparece al seleccionar texto en el EPUB.
 *
 * ⚠️ Readium 3.1.2 SUSTITUYE el menú del WebView por este (no lo amplía), así
 * que "Copiar" y "Compartir" del sistema desaparecen: por eso los añadimos
 * nosotros. La acción en sí (leer la selección, guardar, copiar, compartir)
 * la hace la Activity en [onAction], que tiene el navigator y el Context.
 */
class SelectionActionModeCallback(
    private val onAction: (SelectionAction, ActionMode) -> Unit,
    /** Se empezó a seleccionar texto (el avance automático se pausa). */
    private val onSelectionStarted: () -> Unit,
) : ActionMode.Callback {

    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        onSelectionStarted()
        menu.add(Menu.NONE, SelectionAction.HIGHLIGHT.itemId, 0, R.string.reader_selection_highlight)
        menu.add(Menu.NONE, SelectionAction.COPY.itemId, 1, R.string.reader_selection_copy)
        menu.add(Menu.NONE, SelectionAction.SHARE.itemId, 2, R.string.reader_selection_share)
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        val action = SelectionAction.entries.firstOrNull { it.itemId == item.itemId } ?: return false
        onAction(action, mode)
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) = Unit
}
