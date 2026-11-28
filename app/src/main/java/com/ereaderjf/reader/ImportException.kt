package com.ereaderjf.reader

import org.readium.r2.shared.util.Error as ReadiumError

/**
 * Motivos de fallo de una importación.
 *
 * La UI traduce cada motivo a un texto de `strings.xml`; así el importador no
 * conoce recursos ni textos visibles.
 */
enum class ImportErrorReason {
    DUPLICATE,
    UNSUPPORTED_FORMAT,
    COPY_FAILED,
    OPEN_FAILED,
    COVER_FAILED,
    SAVE_FAILED,
    UNKNOWN,
}

/**
 * `readiumError` se guarda aparte porque los errores de Readium no heredan de
 * [Throwable]; así no perdemos el detalle técnico al depurar.
 */
class ImportException(
    val reason: ImportErrorReason,
    message: String,
    cause: Throwable? = null,
    val readiumError: ReadiumError? = null,
) : Exception(message, cause)
