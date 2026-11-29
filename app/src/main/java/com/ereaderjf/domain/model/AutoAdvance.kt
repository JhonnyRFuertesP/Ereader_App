package com.ereaderjf.domain.model

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow

/**
 * Avance automático: velocidad, modo y cuándo pausar. Todo puro y con tests;
 * el lector solo ejecuta lo que esto decide.
 */
object AutoAdvanceSpeed {
    const val MIN = 1
    const val MAX = 10
    const val DEFAULT = 4

    /** Nivel guardado → nivel válido (fuera de rango se acota a 1..10). */
    fun normalize(level: Int): Int = level.coerceIn(MIN, MAX)

    /**
     * EPUB continuo: píxeles CSS por segundo (en el WebView ≈ dp/s).
     * Geométrica de 8 px/s (nivel 1) a 60 px/s (nivel 10), para que cada
     * paso se note igual en los dos extremos.
     */
    fun scrollPixelsPerSecond(level: Int): Double =
        geometric(level, from = 8.0, to = 60.0)

    /**
     * EPUB paginado y PDF: segundos por página, de 60 s (nivel 1) a 6 s
     * (nivel 10). Más nivel = más rápido = menos segundos.
     */
    fun secondsPerPage(level: Int): Double =
        geometric(level, from = 60.0, to = 6.0)

    /**
     * EPUB continuo, al llegar al final de un capítulo: cuánto esperar antes
     * de pasar al siguiente. Cuando el scroll toca fondo, la última pantalla
     * aún no se ha leído; se espera lo que se tardaría en recorrerla a la
     * velocidad elegida, entre 1 y 60 s.
     */
    fun endOfChapterDwellMs(viewportHeightPx: Double, pixelsPerSecond: Double): Long {
        if (!viewportHeightPx.isFinite() || viewportHeightPx <= 0 || pixelsPerSecond <= 0) return MIN_DWELL_MS
        return (viewportHeightPx / pixelsPerSecond * 1000).toLong().coerceIn(MIN_DWELL_MS, MAX_DWELL_MS)
    }

    private const val MIN_DWELL_MS = 1_000L
    private const val MAX_DWELL_MS = 60_000L

    private fun geometric(level: Int, from: Double, to: Double): Double {
        val t = (normalize(level) - MIN).toDouble() / (MAX - MIN)
        return from * (to / from).pow(t)
    }
}

/** Cómo avanza el libro. */
enum class AutoAdvanceMode {
    /** Desplazamiento suave (EPUB en modo continuo), con un bucle JS. */
    SMOOTH_SCROLL,

    /** Desplazamiento suave de un PDF con eje vertical, moviendo su visor. */
    PDF_SMOOTH_SCROLL,

    /** Pasar de página cada N segundos (EPUB paginado y PDF horizontal). */
    PAGE_INTERVAL;

    companion object {
        /**
         * [isScrollingEpub] es el estado real del navigator EPUB
         * (`overflow.scroll`), que también cubre el texto vertical.
         * [isVerticalPdf]: el visor de PDF está en eje vertical; en horizontal
         * ajusta a página completa y se avanza por páginas. Si en el momento
         * no se puede usar el visor (no se encuentra), quien llama pasa
         * `false` y se cae al modo por páginas.
         */
        fun from(isPdf: Boolean, isScrollingEpub: Boolean, isVerticalPdf: Boolean = false): AutoAdvanceMode =
            when {
                isPdf && isVerticalPdf -> PDF_SMOOTH_SCROLL
                !isPdf && isScrollingEpub -> SMOOTH_SCROLL
                else -> PAGE_INTERVAL
            }
    }
}

/** Lo que puede pasar mientras se lee con (o sin) avance automático. */
enum class AutoAdvanceEvent {
    PLAY_PRESSED,
    PAUSE_PRESSED,
    TAP,
    DRAG,
    PANEL_OPENED,
    SELECTION_STARTED,
    LEFT_READER,
    REACHED_END,
}

/**
 * Resultado de un evento.
 *
 * @param isPlaying nuevo estado.
 * @param consumeTap el toque no debe seguir (ni pasar página ni nada más).
 * @param showControls mostrar la barra (para ver el botón de reanudar).
 * @param hideControls ocultar la barra (al empezar, para ver el texto).
 * @param saveNow guardar la posición ya (al pausar).
 */
data class AutoAdvanceTransition(
    val isPlaying: Boolean,
    val consumeTap: Boolean = false,
    val showControls: Boolean = false,
    val hideControls: Boolean = false,
    val saveNow: Boolean = false,
)

/**
 * Máquina de estados del avance. Solo [AutoAdvanceEvent.PLAY_PRESSED]
 * reanuda; cualquier otro evento pausa si estaba avanzando, y no hace nada si
 * ya estaba en pausa (en pausa un toque es un toque normal).
 */
fun autoAdvanceTransition(isPlaying: Boolean, event: AutoAdvanceEvent): AutoAdvanceTransition =
    when {
        event == AutoAdvanceEvent.PLAY_PRESSED ->
            AutoAdvanceTransition(isPlaying = true, hideControls = true)

        !isPlaying ->
            AutoAdvanceTransition(isPlaying = false)

        // Avanzando: el toque solo pausa y muestra la barra.
        event == AutoAdvanceEvent.TAP ->
            AutoAdvanceTransition(isPlaying = false, consumeTap = true, showControls = true, saveNow = true)

        else ->
            AutoAdvanceTransition(isPlaying = false, saveNow = true)
    }

/**
 * Guardado de posición. En pausa, el `debounce` de siempre (se guarda cuando
 * la posición deja de cambiar 1 s). Avanzando, la posición cambia
 * continuamente y el debounce no dispararía nunca (o lo haría en cada página
 * rápida): se muestrea como mucho una vez cada 15 s, y además se guarda al
 * pausar ([AutoAdvanceTransition.saveNow]).
 */
object PositionSavePolicy {
    const val DEBOUNCE_MS: Long = 1_000
    const val SAMPLE_WHILE_PLAYING_MS: Long = 15_000
}

// --- PDF vertical: desplazamiento suave (por fotograma) --------------------------

/**
 * Píxeles enteros que mover en este fotograma y fracción que queda.
 *
 * Mismo criterio que el bucle JS del EPUB: se usa el tiempo REAL entre
 * fotogramas ([dtMs], limitado a [MAX_FRAME_MS] para no dar un salto tras una
 * pausa del sistema) y se acumula la fracción en [carry], moviendo solo
 * píxeles enteros (a velocidad baja el avance por fotograma es < 1 px).
 */
data class ScrollStep(val pixels: Int, val carry: Double)

const val MAX_FRAME_MS: Double = 100.0

fun scrollStep(carry: Double, pixelsPerSecond: Double, dtMs: Double): ScrollStep {
    val dt = if (dtMs.isFinite()) dtMs.coerceIn(0.0, MAX_FRAME_MS) else 0.0
    val total = carry + pixelsPerSecond.coerceAtLeast(0.0) * dt / 1000
    val whole = floor(total).toInt()
    return ScrollStep(pixels = whole, carry = total - whole)
}

object PdfSmoothScrollPolicy {
    /**
     * Cada cuánto se fija la posición en el visor (`setPositionOffset`): eso
     * recalcula la página actual (Readium se entera) y carga las zonas nuevas
     * de la página (`loadPages`). No hace falta en cada fotograma.
     */
    const val PAGE_UPDATE_INTERVAL_MS: Long = 250

    /**
     * `positionOffset` (0..1, el visor lo limita) que indica el final. Exacto
     * a propósito: un umbral como 0,999 es relativo al documento y, en un PDF
     * de millones de píxeles, pararía casi una página antes. La señal
     * principal es que el visor no se pueda mover (ver [pdfScrollEnded]).
     */
    const val END_POSITION_OFFSET: Float = 1f
}

/**
 * ¿Se llegó al final del documento? Sí si se pidió avanzar y el visor no se
 * movió (`moveTo` se queda en el tope), o si la posición relativa es 1.
 */
fun pdfScrollEnded(offsetBeforePx: Double, offsetAfterPx: Double, requestedPx: Int, positionOffset: Float): Boolean =
    positionOffset >= PdfSmoothScrollPolicy.END_POSITION_OFFSET ||
        (requestedPx > 0 && abs(offsetAfterPx - offsetBeforePx) < 0.5)

/**
 * Margen para [movedByUser]. El desplazamiento del visor es un `Float` en
 * píxeles y, al fijarlo con `setPositionOffset`, pasa además por una fracción
 * `Float` del documento: en documentos muy largos (millones de px) el redondeo
 * ya mueve varios píxeles por sí solo. El margen crece con la magnitud
 * (`Float` tiene ~7 cifras: error relativo ~1e-7; se deja 1e-6 de holgura) y
 * nunca baja de 3 px.
 */
fun movedByUserTolerancePx(expectedOffsetPx: Double): Double = 3.0 + abs(expectedOffsetPx) * 1e-6

/**
 * ¿El documento se movió por algo que no fuimos nosotros (dedo, pellizco)?
 * Se compara al empezar cada fotograma la posición real con la que dejamos
 * en el anterior.
 */
fun movedByUser(expectedOffsetPx: Double, actualOffsetPx: Double): Boolean =
    abs(actualOffsetPx - expectedOffsetPx) > movedByUserTolerancePx(expectedOffsetPx)
