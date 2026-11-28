package com.ereaderjf.reader

import android.content.Context
import org.readium.adapter.pdfium.document.PdfiumDocumentFactory
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

/**
 * Servicios de Readium creados una sola vez por proceso.
 *
 * `AssetRetriever` y `PublicationOpener` son caros de construir y no guardan
 * estado por libro, así que se comparten desde [com.ereaderjf.AppContainer].
 * `Streamer` está obsoleto en Readium 3.x: se usa el par
 * `AssetRetriever` + `PublicationOpener`.
 */
class ReadiumServices(context: Context) {

    private val appContext = context.applicationContext
    private val httpClient = DefaultHttpClient()

    val assetRetriever: AssetRetriever =
        AssetRetriever(appContext.contentResolver, httpClient)

    val publicationOpener: PublicationOpener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            context = appContext,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = PdfiumDocumentFactory(appContext),
        ),
    )
}
