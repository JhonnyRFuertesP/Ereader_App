package com.ereaderjf.domain.model

/**
 * Ajustes con los que se lee un libro.
 *
 * - Sin ajustes propios ([book] == `null`): los generales tal cual.
 * - Con ajustes propios: los del libro COMPLETOS. Un "Original" (`null` o
 *   `ORIGINAL`) en el libro es "Original", nunca "lo que diga el general".
 * - El tema viene siempre del general: es global a propósito.
 *
 * El campo `theme` de [book] se ignora (no se guarda por libro).
 */
fun effectiveReaderSettings(general: ReaderSettings, book: ReaderSettings?): ReaderSettings =
    book?.copy(theme = general.theme) ?: general

/**
 * "Aplicar a todos los libros": los generales pasan a ser los del libro, salvo
 * el tema, que se queda como estaba en los generales.
 */
fun generalAfterApplyToAll(general: ReaderSettings, book: ReaderSettings): ReaderSettings =
    book.copy(theme = general.theme)
