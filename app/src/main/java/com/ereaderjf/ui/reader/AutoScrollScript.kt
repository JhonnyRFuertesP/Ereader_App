package com.ereaderjf.ui.reader

import java.util.Locale

/**
 * JavaScript del desplazamiento suave (EPUB continuo). Se inyecta con
 * `EpubNavigatorFragment.evaluateJavascript` en el capítulo visible.
 *
 * - El avance se calcula con el tiempo REAL entre fotogramas (`dt` de
 *   `requestAnimationFrame`), no suponiendo 60 fps.
 * - A velocidades bajas el avance por fotograma es < 1 px (nivel 1 ≈ 0,13 px
 *   a 60 fps) y `scrollBy` lo redondearía a 0: se acumula la fracción en
 *   `carry` y solo se desplaza cuando suma ≥ 1 px.
 * - `dt` se limita a 100 ms: si el WebView estuvo parado (pestaña oculta,
 *   pausa del sistema), al volver no da un salto.
 * - Avanza [MOVE_MS] y descansa [REST_MS]: Readium solo publica la posición
 *   (`currentLocator`) cuando el scroll lleva 100 ms quieto; sin descansos,
 *   la barra inferior, el capítulo y el guardado no se actualizarían nunca.
 */
const val AUTO_SCROLL_MOVE_MS = 1_500
const val AUTO_SCROLL_REST_MS = 200

/**
 * Script que arranca (o reinicia) el bucle a [pixelsPerSecond] px CSS/s.
 * El número se escribe con punto decimal (`Locale.ROOT`): con el idioma del
 * teléfono en español saldría "8,5" y el JavaScript sería inválido.
 */
fun autoScrollStartScript(pixelsPerSecond: Double): String {
    val speed = String.format(Locale.ROOT, "%.3f", pixelsPerSecond)
    return """
        (function () {
          var previous = window.__ereaderAutoScroll;
          if (previous) previous.stop();
          var speed = $speed;
          var moveMs = $AUTO_SCROLL_MOVE_MS, restMs = $AUTO_SCROLL_REST_MS;
          var running = true, last = null, phase = 0, carry = 0;
          var scroller = document.scrollingElement || document.documentElement;
          function atEnd() {
            return scroller.scrollTop + window.innerHeight >= scroller.scrollHeight - 2;
          }
          function frame(time) {
            if (!running) return;
            if (last === null) last = time;
            var dt = Math.min(time - last, 100);
            last = time;
            phase += dt;
            if (phase <= moveMs) {
              carry += speed * dt / 1000;
              var whole = Math.floor(carry);
              if (whole >= 1) {
                window.scrollBy(0, whole);
                carry -= whole;
              }
            } else if (phase >= moveMs + restMs) {
              phase = 0;
            }
            window.requestAnimationFrame(frame);
          }
          window.requestAnimationFrame(frame);
          window.__ereaderAutoScroll = { stop: function () { running = false; }, atEnd: atEnd };
          return true;
        })();
    """.trimIndent()
}

/** Para el bucle (si lo hay). */
const val AUTO_SCROLL_STOP_SCRIPT =
    "(function () { if (window.__ereaderAutoScroll) window.__ereaderAutoScroll.stop(); return true; })();"

/**
 * Si el capítulo visible está al final, devuelve la altura visible en px CSS
 * (para calcular cuánto esperar con la última pantalla); si no, `-1`.
 */
const val AUTO_SCROLL_AT_END_SCRIPT =
    "(function () { var s = document.scrollingElement || document.documentElement; " +
        "return (s.scrollTop + window.innerHeight >= s.scrollHeight - 2) ? window.innerHeight : -1; })();"
