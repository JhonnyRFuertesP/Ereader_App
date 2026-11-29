package com.ereaderjf.reader

import kotlin.math.roundToInt

/**
 * Convierte el progreso de lectura (0..1) en el porcentaje que ve el usuario.
 *
 * Room guarda un `Float` porque es lo que da `Locator.Locations.totalProgression`.
 * `roundToInt` lanza excepción con `NaN`, así que se descarta antes: un dato
 * corrupto debe mostrar "0 %", no tumbar la biblioteca.
 */
fun progressToPercent(progress: Float): Int {
    if (!progress.isFinite()) return 0
    return (progress * 100).roundToInt().coerceIn(0, 100)
}

/**
 * Igual que [progressToPercent] pero para el `Double?` que trae Readium.
 *
 * `totalProgression` es nulo en muchos locators (por ejemplo, si el EPUB no
 * tiene una tabla de posiciones completa), y en ese caso el avance es 0.
 */
fun totalProgressionToPercent(totalProgression: Double?): Int {
    if (totalProgression == null || !totalProgression.isFinite()) return 0
    return (totalProgression * 100).roundToInt().coerceIn(0, 100)
}

/**
 * Decodifica un JSON guardado en Room devolviendo `null` si está corrupto.
 *
 * La decodificación se recibe como parámetro a propósito: `org.json` es un
 * stub que lanza `Stub!` en los tests unitarios de la JVM, así que así podemos
 * probar el manejo de errores sin depender de Android.
 */
fun <T> decodeOrNull(json: String?, decode: (String) -> T?): T? {
    if (json.isNullOrBlank()) return null

    return try {
        decode(json)
    } catch (e: Exception) {
        null
    }
}
