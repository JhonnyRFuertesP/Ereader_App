package com.ereaderjf.data.repository

import com.ereaderjf.data.local.BookEntity
import com.ereaderjf.domain.model.Book

/**
 * Convierte la entidad de Room en el modelo de dominio.
 *
 * Las entidades no salen de `data/`: la UI solo conoce [Book].
 */
fun BookEntity.toDomain(): Book = Book(
    id = id,
    title = title,
    author = author,
    format = format,
    filePath = filePath,
    coverPath = coverPath,
    fileHash = fileHash,
    dateAdded = dateAdded,
    lastLocatorJson = lastLocatorJson,
    progress = progress,
    lastOpenedAt = lastOpenedAt,
)
