package com.ereaderjf.domain.model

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
    /** Desplazamiento suave (EPUB en modo continuo). */
    SMOOTH_SCROLL,

    /** Pasar de página cada N segundos (EPUB paginado y PDF). */
    PAGE_INTERVAL;

    companion object {
        /**
         * PDF siempre por páginas: el visor de PDF no avisa del cambio de
         * página si se desplaza por código, así que la posición no se
         * actualizaría. [isScrollingEpub] es el estado real del navigator
         * (`overflow.scroll`), que también cubre el texto vertical.
         */
        fun from(isPdf: Boolean, isScrollingEpub: Boolean): AutoAdvanceMode =
            if (!isPdf && isScrollingEpub) SMOOTH_SCROLL else PAGE_INTERVAL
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
