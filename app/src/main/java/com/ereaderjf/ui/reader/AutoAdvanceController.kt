package com.ereaderjf.ui.reader

import com.ereaderjf.domain.model.AutoAdvanceSpeed
import com.ereaderjf.reader.isSamePage
import com.ereaderjf.reader.toc.toReaderLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ejecuta el avance automático sobre un [ReaderViewer]. No decide cuándo
 * empezar o pausar (eso es `autoAdvanceTransition`, puro): solo avanza
 * mientras su corrutina vive y avisa con [onReachedEnd] al llegar al final.
 *
 * Solo depende de [ReaderViewer]: sirve igual para Readium, androidx.pdf y el visor de cómics.
 * Vive en la Activity y se cancela con su `lifecycleScope`.
 */
class AutoAdvanceController(
    private val scope: CoroutineScope,
    private val viewer: ReaderViewer,
    private val onReachedEnd: () -> Unit,
    /** El usuario movió el contenido a mano mientras avanzaba (pausa como un arrastre). */
    private val onUserMoved: () -> Unit,
) {

    private var job: Job? = null
    private var activeScroller: SmoothScroller? = null

    /**
     * Empieza (o reinicia con otra velocidad). Al reiniciar NO se llama a
     * [SmoothScroller.stop]: en EPUB el script de parada podría llegar al
     * WebView después del de arranque y matar el bucle nuevo. No hace falta:
     * el de arranque ya para el anterior.
     */
    fun start(speed: Int) {
        job?.cancel()
        val scroller = viewer.smoothScroller()
        activeScroller = scroller
        job = scope.launch {
            if (scroller != null) smoothScroll(scroller, speed) else pageInterval(speed)
        }
    }

    /** Para el avance y la limpieza del desplazamiento suave (si lo había). */
    fun stop() {
        val wasRunning = job != null
        job?.cancel()
        job = null
        val scroller = activeScroller
        activeScroller = null
        if (wasRunning && scroller != null) {
            scope.launch { scroller.stop() }
        }
    }

    /**
     * Si el desplazamiento suave falla por algo que no esperamos (usa APIs de
     * librerías ajenas), se sigue avanzando por páginas en lugar de cerrar la app.
     */
    private suspend fun smoothScroll(scroller: SmoothScroller, speed: Int) {
        try {
            scroller.run(speed = speed, onUserMoved = onUserMoved, onReachedEnd = onReachedEnd)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RuntimeException) {
            pageInterval(speed)
        }
    }

    /**
     * Una página cada N segundos. Final del libro: `goForward()` devuelve
     * `false`, o la posición no cambió tras pasar página (el EPUB de Readium
     * devuelve siempre `true`).
     */
    private suspend fun pageInterval(speed: Int) {
        val intervalMs = (AutoAdvanceSpeed.secondsPerPage(speed) * 1000).toLong()
        var wait = intervalMs
        while (true) {
            delay(wait)
            val before = viewer.currentLocator.value.toReaderLocation()
            if (!viewer.goForward(animated = true)) {
                onReachedEnd()
                return
            }
            delay(PAGE_TURN_SETTLE_MS)
            val after = viewer.currentLocator.value.toReaderLocation()
            if (isSamePage(before, after, viewer.hasFixedPages)) {
                onReachedEnd()
                return
            }
            // La espera de comprobación ya cuenta como parte del intervalo.
            wait = (intervalMs - PAGE_TURN_SETTLE_MS).coerceAtLeast(0)
        }
    }

    private companion object {
        /**
         * Tiempo para que el giro de página termine y el visor publique la
         * posición nueva (Readium la publica 100 ms después de quedarse quieta).
         */
        const val PAGE_TURN_SETTLE_MS = 800L
    }
}
