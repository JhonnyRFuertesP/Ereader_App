package com.ereaderjf.ui.reader.pdfx

import android.os.Build
import android.os.ext.SdkExtensions

/**
 * ¿Puede este teléfono usar el visor PDF de Jetpack (androidx.pdf)?
 *
 * La guía oficial pide Android 12 (API 31) y la extensión de SDK de S nivel 13.
 * No usa ningún tipo de androidx.pdf: la Activity puede llamarlo en cualquier
 * versión de Android sin cargar esas clases.
 */
object PdfxCompatibility {
    const val MIN_SDK = Build.VERSION_CODES.S
    const val MIN_EXTENSION_S = 13

    /** Lógica pura (con tests). [extensionS] es `null` si no se puede consultar. */
    fun isSupported(sdkInt: Int, extensionS: Int?): Boolean =
        sdkInt >= MIN_SDK && (extensionS ?: 0) >= MIN_EXTENSION_S

    /**
     * Nivel de la extensión de SDK de S en este teléfono, o `null` antes de
     * Android 12 (la extensión de S no existe ahí y consultarla no tiene sentido).
     */
    fun currentExtensionS(): Int? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S)
        } else {
            null
        }

    fun isDeviceSupported(): Boolean = isSupported(Build.VERSION.SDK_INT, currentExtensionS())
}
