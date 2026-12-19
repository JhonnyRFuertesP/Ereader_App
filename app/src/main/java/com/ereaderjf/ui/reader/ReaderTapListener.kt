package com.ereaderjf.ui.reader

import org.readium.r2.navigator.VisualNavigator
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.shared.ExperimentalReadiumApi

/**
 * Tamaño de cada borde lateral: un tercio del ancho, sin mínimo en píxeles.
 * Son los mismos valores que recibe `DirectionalNavigationAdapter`.
 */
const val EDGE_THRESHOLD_PERCENT: Double = 1.0 / 3
const val MINIMUM_EDGE_SIZE: Double = 0.0

/**
 * ¿El toque cae en el tercio central? Los límites cuentan como centro.
 *
 * Se calcula con las mismas expresiones que `DirectionalNavigationAdapter`
 * (`max(mínimo, porcentaje * ancho)` y `ancho - borde`): así, en el punto
 * exacto de un límite, los dos dan el mismo `Double` y, como este listener se
 * registra primero, gana el centro y no se pasa página.
 */
fun isCenterTap(x: Double, width: Double): Boolean {
    val edgeSize = maxOf(MINIMUM_EDGE_SIZE, EDGE_THRESHOLD_PERCENT * width)
    return x in edgeSize..(width - edgeSize)
}

/** Qué hace un toque en un cómic. */
enum class ComicTapAction { PREVIOUS, TOGGLE_CONTROLS, NEXT }

/**
 * Tercio central → mostrar/ocultar controles (mismos límites que en EPUB,
 * [isCenterTap]). Bordes → pasar página: de izquierda a derecha el borde
 * derecho avanza; leyendo de derecha a izquierda (manga), el izquierdo.
 */
fun comicTapAction(x: Double, width: Double, rightToLeft: Boolean): ComicTapAction {
    if (isCenterTap(x, width)) return ComicTapAction.TOGGLE_CONTROLS
    val onRightEdge = x > width / 2
    return if (onRightEdge != rightToLeft) ComicTapAction.NEXT else ComicTapAction.PREVIOUS
}

/**
 * ¿Este toque muestra u oculta los controles?
 *
 * En desplazamiento continuo los bordes no pasan página, así que cualquier
 * toque sirve; en paginado, solo el tercio central (los bordes pasan página).
 */
fun shouldToggleControls(x: Double, width: Double, isContinuousScroll: Boolean): Boolean =
    isContinuousScroll || isCenterTap(x, width)

/**
 * Muestra u oculta los controles al tocar la página (ver [shouldToggleControls]).
 *
 * Devuelve `true` cuando lo atiende, y Readium deja de pasar el toque a los
 * siguientes listeners (el de cambio de página).
 *
 * @param isContinuousScroll se consulta en cada toque, porque el modo de
 *        lectura puede cambiar en vivo desde los ajustes.
 */
@OptIn(ExperimentalReadiumApi::class)
class CenterTapListener(
    private val navigator: VisualNavigator,
    private val isContinuousScroll: () -> Boolean,
    private val onToggle: () -> Unit,
) : InputListener {

    override fun onTap(event: TapEvent): Boolean {
        val width = navigator.publicationView.width.toDouble()
        if (!shouldToggleControls(event.point.x.toDouble(), width, isContinuousScroll())) return false
        onToggle()
        return true
    }
}
