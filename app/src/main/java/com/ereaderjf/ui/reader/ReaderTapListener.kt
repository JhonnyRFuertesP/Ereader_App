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

/**
 * Muestra u oculta los controles al tocar el centro de la página.
 *
 * Devuelve `true` cuando lo atiende, y Readium deja de pasar el toque a los
 * siguientes listeners (el de cambio de página).
 */
@OptIn(ExperimentalReadiumApi::class)
class CenterTapListener(
    private val navigator: VisualNavigator,
    private val onCenterTap: () -> Unit,
) : InputListener {

    override fun onTap(event: TapEvent): Boolean {
        val width = navigator.publicationView.width.toDouble()
        if (!isCenterTap(event.point.x.toDouble(), width)) return false
        onCenterTap()
        return true
    }
}
