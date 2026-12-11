package com.groupb.scpd.ui.proposal

import com.groupb.scpd.data.proposal.EpfPdfExporter
import com.groupb.scpd.domain.proposal.EpfBlock
import java.io.IOException

/** EpfPdfExporter for tests: remembers what would have been written instead of making a real PDF. */
class FakeEpfPdfExporter : EpfPdfExporter {
    var fail = false                                          // set true to pretend the file could not be written
    val exported = mutableListOf<Pair<List<EpfBlock>, String>>()   // the blocks and target of each export
    val discarded = mutableListOf<String>()                         // targets deleted after a failed export

    override suspend fun export(blocks: List<EpfBlock>, target: String) {
        if (fail) throw IOException("Could not write")
        exported += blocks to target
    }

    override suspend fun discard(target: String) {
        discarded += target
    }
}