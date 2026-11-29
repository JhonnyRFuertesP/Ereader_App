package com.ereaderjf.data.repository

import com.ereaderjf.data.local.HighlightEntity
import com.ereaderjf.domain.model.Highlight
import com.ereaderjf.domain.model.HighlightColor
import com.ereaderjf.domain.model.normalizeNote

/** Color desconocido → amarillo; nota vacía o solo espacios → sin nota. */
fun HighlightEntity.toDomain(): Highlight = Highlight(
    id = id,
    bookId = bookId,
    locatorJson = locatorJson,
    color = HighlightColor.fromName(color),
    note = normalizeNote(note),
    createdAt = createdAt,
)

/** Conserva el `id`: así "Deshacer" vuelve a insertar el mismo resaltado. */
fun Highlight.toEntity(): HighlightEntity = HighlightEntity(
    id = id,
    bookId = bookId,
    locatorJson = locatorJson,
    color = color.name,
    note = normalizeNote(note),
    createdAt = createdAt,
)
