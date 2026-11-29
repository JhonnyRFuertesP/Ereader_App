package com.ereaderjf.data.repository

import com.ereaderjf.data.local.BookmarkEntity
import com.ereaderjf.domain.model.Bookmark

/**
 * `progression` se acota a 0..1 al leer (un valor raro no debe mostrar
 * "250 %"); NaN se lee como `null`.
 */
fun BookmarkEntity.toDomain(): Bookmark = Bookmark(
    id = id,
    bookId = bookId,
    locatorJson = locatorJson,
    chapterTitle = chapterTitle?.trim()?.takeIf { it.isNotEmpty() },
    progression = progression?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0),
    createdAt = createdAt,
)

/** Conserva el `id`: así "Deshacer" vuelve a insertar el mismo marcador. */
fun Bookmark.toEntity(): BookmarkEntity = BookmarkEntity(
    id = id,
    bookId = bookId,
    locatorJson = locatorJson,
    chapterTitle = chapterTitle,
    progression = progression,
    createdAt = createdAt,
)
