package com.ereaderjf.reader

import com.ereaderjf.reader.toc.ReaderLocation
import com.ereaderjf.reader.toc.pageFromFragment
import java.util.Locale

/**
 * Anclas del visor PDF de androidx.pdf guardadas DENTRO del `Locator` de
 * Readium (en `locations.otherLocations`), para no necesitar migración y que
 * el visor de Readium siga entendiendo la página si se vuelve a él.
 *
 * Coordenadas en puntos PDF de cada página (como `PdfPoint` / `PdfRect` de
 * androidx.pdf); páginas desde 0. Texto con `Locale.ROOT` (punto decimal).
 * Todo puro, con tests.
 */
object PdfAnchorKeys {
    /** Punto exacto visible ("página,x,y"): volver a la misma línea, no solo a la página. */
    const val POINT = "ereaderPdfPoint"

    /** Rectángulos de un resaltado ("p,l,t,r,b;p,l,t,r,b;…"). */
    const val AREAS = "ereaderPdfAreas"
}

data class PdfAnchorPoint(val pageIndex: Int, val x: Float, val y: Float)

data class PdfArea(
    val pageIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    /** ¿El punto está dentro (con [tolerance] puntos de margen, para dedos)? */
    fun contains(pageIndex: Int, x: Float, y: Float, tolerance: Float = 0f): Boolean =
        pageIndex == this.pageIndex &&
            x >= left - tolerance && x <= right + tolerance &&
            y >= top - tolerance && y <= bottom + tolerance
}

fun encodePdfPoint(point: PdfAnchorPoint): String =
    listOf(point.pageIndex.toString(), point.x.format(), point.y.format()).joinToString(",")

/** `null` si falta o está mal formado. */
fun decodePdfPoint(value: Any?): PdfAnchorPoint? {
    val parts = (value as? String)?.split(",") ?: return null
    if (parts.size != 3) return null
    val page = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return null
    val x = parts[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
    val y = parts[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
    return PdfAnchorPoint(page, x, y)
}

fun encodePdfAreas(areas: List<PdfArea>): String =
    areas.joinToString(";") { area ->
        listOf(area.pageIndex.toString(), area.left.format(), area.top.format(), area.right.format(), area.bottom.format())
            .joinToString(",")
    }

/** Los rectángulos legibles; los mal formados se ignoran. */
fun decodePdfAreas(value: Any?): List<PdfArea> {
    val text = value as? String ?: return emptyList()
    return text.split(";").mapNotNull { chunk ->
        val parts = chunk.split(",")
        if (parts.size != 5) return@mapNotNull null
        val page = parts[0].toIntOrNull()?.takeIf { it >= 0 } ?: return@mapNotNull null
        val numbers = parts.drop(1).map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return@mapNotNull null }
        PdfArea(page, numbers[0], numbers[1], numbers[2], numbers[3])
    }
}

/**
 * Página (desde 0) de una posición de PDF: `position` de Readium (desde 1) o
 * el fragmento `#page=N`. `null` si no se sabe.
 */
fun pdfPageIndex(location: ReaderLocation): Int? {
    val page = location.position ?: location.fragments.firstNotNullOfOrNull(::pageFromFragment) ?: return null
    return (page - 1).takeIf { it >= 0 }
}

/**
 * Resaltado tocado en (página, x, y), o `null`. Si se solapan varios, gana el
 * último de la lista (el que se pintó encima).
 */
fun <T> highlightAt(
    pageIndex: Int,
    x: Float,
    y: Float,
    items: List<T>,
    tolerance: Float = TAP_TOLERANCE_POINTS,
    areas: (T) -> List<PdfArea>,
): T? = items.lastOrNull { item -> areas(item).any { it.contains(pageIndex, x, y, tolerance) } }

/** Margen para acertar con el dedo (puntos PDF ≈ 1/72 de pulgada). */
const val TAP_TOLERANCE_POINTS: Float = 4f

private fun Float.format(): String = String.format(Locale.ROOT, "%.2f", this)
