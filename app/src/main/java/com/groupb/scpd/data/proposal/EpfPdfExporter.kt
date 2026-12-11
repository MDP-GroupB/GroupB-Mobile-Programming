package com.groupb.scpd.data.proposal

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.groupb.scpd.domain.proposal.EpfBlock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Saves the EPF as a PDF where the user chose. An interface, so ViewModel tests can use a fake. */
interface EpfPdfExporter {
    /**
     * `target` is the content:// address that CreateDocument returned, as text.
     * Text instead of android.net.Uri, so the ViewModel's JVM unit tests can pass any address.
     */
    suspend fun export(blocks: List<EpfBlock>, target: String)

    /**
     * Deletes the file at `target`. The save screen creates the file as soon as the manager taps Save,
     * so if the export then fails, this removes the empty (0 B) file instead of leaving a broken PDF.
     */
    suspend fun discard(target: String)
}

/**
 * Writes through openOutputStream on Dispatchers.IO, as in the Storage lecture's
 * "Saving a receipt with CreateDocument" example. The app needs no storage permission:
 * the user picked the file in the system's save screen, which grants access to that one file.
 */
class AndroidEpfPdfExporter(
    private val resolver: ContentResolver,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : EpfPdfExporter {
    override suspend fun export(blocks: List<EpfBlock>, target: String) = withContext(io) {
        val out = resolver.openOutputStream(Uri.parse(target))
            ?: throw IOException("Could not open the file to save the PDF.")
        out.use { EpfPdfWriter.write(blocks, it) }
    }

    override suspend fun discard(target: String) = withContext(io) {
        try {
            DocumentsContract.deleteDocument(resolver, Uri.parse(target))
        } catch (e: CancellationException) {
            throw e   // let coroutine cancellation pass through, as in the ViewModel
        } catch (e: Exception) {
            // The folder may not allow deleting; the empty file then stays, which is harmless.
        }
        Unit
    }
}