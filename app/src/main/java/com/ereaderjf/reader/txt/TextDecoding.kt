package com.ereaderjf.reader.txt

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/**
 * Bytes de un TXT → texto, con saltos de línea normalizados a `\n`.
 *
 * Orden: marca BOM (UTF-8 / UTF-16) → UTF-16 sin BOM ([guessUtf16]; va antes
 * porque el UTF-16 de texto latino también es UTF-8 "válido": los bytes 0 lo
 * son) → UTF-8 estricto (si decodifica sin errores, casi seguro que lo es) →
 * Windows-1252, que acepta cualquier byte y es la codificación típica de los
 * TXT antiguos en español.
 *
 * (El detector de ICU, `CharsetDetector`, no está en la API pública de Android.)
 */
fun decodeText(bytes: ByteArray): String {
    val decoded = decodeWithBom(bytes)
        ?: guessUtf16(bytes)?.let { charset -> String(bytes, charset) }
        ?: decodeStrictUtf8(bytes)
        ?: String(bytes, Charset.forName("windows-1252"))
    return decoded.replace("\r\n", "\n").replace('\r', '\n')
}

private fun decodeWithBom(bytes: ByteArray): String? {
    fun startsWith(vararg prefix: Int) =
        bytes.size >= prefix.size && prefix.indices.all { bytes[it] == prefix[it].toByte() }

    return when {
        startsWith(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        startsWith(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        startsWith(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> null
    }
}

private fun decodeStrictUtf8(bytes: ByteArray): String? = try {
    Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
} catch (e: CharacterCodingException) {
    null
}

/**
 * UTF-16 sin BOM: el texto latino tiene un byte 0 en casi todas las
 * posiciones pares (big endian) o impares (little endian). Se mira una
 * muestra del principio; hace falta que al menos un tercio de esas
 * posiciones sean 0 (en un texto de 8 bits casi nunca hay ceros).
 */
internal fun guessUtf16(bytes: ByteArray): Charset? {
    val sample = bytes.size.coerceAtMost(UTF16_SAMPLE_BYTES) and 1.inv()
    if (sample < 2) return null
    var zerosEven = 0
    var zerosOdd = 0
    for (i in 0 until sample) {
        if (bytes[i] == 0.toByte()) if (i % 2 == 0) zerosEven++ else zerosOdd++
    }
    val pairs = sample / 2
    return when {
        zerosOdd * 3 >= pairs && zerosOdd > zerosEven * 4 -> Charsets.UTF_16LE
        zerosEven * 3 >= pairs && zerosEven > zerosOdd * 4 -> Charsets.UTF_16BE
        else -> null
    }
}

private const val UTF16_SAMPLE_BYTES = 4096
