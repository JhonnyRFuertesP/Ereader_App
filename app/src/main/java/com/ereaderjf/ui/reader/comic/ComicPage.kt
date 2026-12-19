package com.ereaderjf.ui.reader.comic

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ereaderjf.R
import com.ereaderjf.ui.reader.isCenterTap
import kotlin.math.roundToInt

/** Imagen de una página: cargando, lista (bytes) o fallida. */
sealed interface ComicPageImage {
    data object Loading : ComicPageImage
    class Loaded(val bytes: ByteArray, val cacheKey: String) : ComicPageImage
    data object Failed : ComicPageImage
}

/**
 * Una página del cómic con zoom propio (sin librerías):
 * - pellizco con dos dedos, centrado en los dedos (1×–[MAX_ZOOM]);
 * - doble toque (solo en el tercio central, o en cualquier sitio con zoom):
 *   [DOUBLE_TAP_ZOOM] en el punto tocado, o vuelta a 1×;
 * - con zoom, un dedo mueve la imagen (dentro de sus bordes) y el pager no
 *   pasa página ([onZoomChanged] avisa para bloquearlo).
 *
 * A 1× un solo dedo no se consume: el deslizamiento es del pager.
 * [onTap] recibe la `x` del toque y el ancho de la página.
 */
@Composable
fun ComicPage(
    image: ComicPageImage,
    isCurrent: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onTap: (x: Float, width: Float) -> Unit,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    // Los detectores de gestos se crean una vez: leen siempre la lambda actual.
    val currentOnZoomChanged by rememberUpdatedState(onZoomChanged)
    val currentOnTap by rememberUpdatedState(onTap)

    fun update(newScale: Float, newOffset: Offset) {
        scale = newScale.coerceIn(1f, MAX_ZOOM)
        offset = clampOffset(newOffset, scale, size)
        currentOnZoomChanged(scale > 1f)
    }

    // Al salir de la página se quita el zoom: al volver se ve entera.
    LaunchedEffect(isCurrent) {
        if (!isCurrent && scale > 1f) update(1f, Offset.Zero)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // Toques propios en vez de `detectTapGestures`: ese espera siempre
                // un posible doble toque, así que dos toques rápidos en un borde
                // hacían zoom en vez de pasar dos páginas. Aquí en los bordes (a 1×)
                // el toque actúa al instante; el doble toque solo existe en el
                // centro o con zoom.
                awaitEachGesture {
                    awaitFirstDown()
                    // `null` si el dedo se desplazó (lo usa el pager o el zoom).
                    val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                    val tap = up.position
                    val width = size.width.toFloat()
                    if (scale <= 1f && !isCenterTap(tap.x.toDouble(), width.toDouble())) {
                        up.consume()
                        currentOnTap(tap.x, width)
                        return@awaitEachGesture
                    }
                    val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                        awaitFirstDown()
                    }
                    if (second == null) {
                        currentOnTap(tap.x, width)
                        return@awaitEachGesture
                    }
                    val secondUp = waitForUpOrCancellation() ?: return@awaitEachGesture
                    secondUp.consume()
                    if (scale > 1f) {
                        update(1f, Offset.Zero)
                    } else {
                        // El punto tocado queda donde estaba (origen en el centro).
                        val fromCenter = secondUp.position - Offset(size.width / 2f, size.height / 2f)
                        update(DOUBLE_TAP_ZOOM, fromCenter * (1 - DOUBLE_TAP_ZOOM))
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    // Con zoom y un dedo, mover solo cuando el gesto supera el umbral
                    // de arrastre: un temblor no debe anular un toque.
                    var panning = false
                    var moved = Offset.Zero
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        // Al levantar el último dedo no hay centro: no se calcula nada
                        // (antes daba NaN y la imagen dejaba de pintarse).
                        if (pressed.isEmpty()) break
                        val pinching = pressed.size > 1
                        if (!pinching && scale <= 1f) continue
                        val pan = event.calculatePan()
                        if (!pinching && !panning) {
                            moved += pan
                            if (moved.getDistance() <= viewConfiguration.touchSlop) continue
                            panning = true
                        }
                        val centroid = event.calculateCentroid(useCurrent = true)
                        if (!centroid.isSpecified) continue
                        val newScale = (scale * event.calculateZoom()).coerceIn(1f, MAX_ZOOM)
                        // Zoom alrededor de los dedos: ese punto no se mueve.
                        val fromCenter = centroid - Offset(size.width / 2f, size.height / 2f)
                        val newOffset = fromCenter - (fromCenter - offset) * (newScale / scale) + pan
                        update(newScale, newOffset)
                        pressed.forEach { if (it.positionChanged()) it.consume() }
                    } while (true)
                }
            },
    ) {
        size = IntSize(constraints.maxWidth, constraints.maxHeight)
        when (image) {
            ComicPageImage.Loading -> Unit

            ComicPageImage.Failed -> Text(
                text = stringResource(R.string.comic_page_error),
                color = textColor,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )

            is ComicPageImage.Loaded -> {
                // Se decodifica al doble de la pantalla: el zoom no se ve
                // borroso enseguida y una página enorme no llena la memoria.
                val request = ImageRequest.Builder(LocalContext.current)
                    .data(image.bytes)
                    .memoryCacheKey(image.cacheKey)
                    .size(
                        (constraints.maxWidth * DECODE_FACTOR).roundToInt().coerceAtLeast(1),
                        (constraints.maxHeight * DECODE_FACTOR).roundToInt().coerceAtLeast(1),
                    )
                    .build()
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            },
                    )
                }
            }
        }
    }
}

/**
 * Con el origen en el centro, a escala `s` el contenido sobresale
 * `(s - 1) * lado / 2` por cada borde: el desplazamiento no puede pasar de ahí
 * (no se ve fondo vacío al mover una página ampliada).
 */
internal fun clampOffset(offset: Offset, scale: Float, size: IntSize): Offset {
    if (scale <= 1f || offset.x.isNaN() || offset.y.isNaN()) return Offset.Zero
    val maxX = (scale - 1) * size.width / 2f
    val maxY = (scale - 1) * size.height / 2f
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}

private const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val DECODE_FACTOR = 2f
