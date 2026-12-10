package com.groupb.scpd.data.proposal

import android.content.ContentResolver
import android.net.Uri
import com.groupb.scpd.domain.proposal.EpfBlock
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
}