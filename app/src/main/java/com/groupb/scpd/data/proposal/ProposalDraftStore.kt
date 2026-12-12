package com.groupb.scpd.data.proposal

import com.groupb.scpd.domain.proposal.ProposalDraft
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Autosaves an unfinished proposal form on the phone (Storage lecture: DraftStore),
 * so nothing is lost if the user goes offline or the app is closed while typing.
 * One small JSON file per proposal, in the app's private files folder.
 */
class ProposalDraftStore(
    private val folder: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,   // injected, so tests control threading
) {
    // ignoreUnknownKeys: a draft saved by an older version of the app still loads.
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()   // one file operation at a time, so fast typing can't race on the temp file

    private fun clubFolder(clubId: String): File {
        val safeClubId = clubId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")
        require(safeClubId.isNotEmpty()) { "clubId cannot be blank" }
        return File(folder, safeClubId)
    }

    private fun fileFor(clubId: String, id: String) = File(clubFolder(clubId), "proposal_$id.json")

    /** Saves the form under its club folder. Writes a temp file first, then swaps it in atomically. */
    suspend fun save(clubId: String, id: String, draft: ProposalDraft): Unit = withContext(io) {
        mutex.withLock {
            val dir = clubFolder(clubId)
            dir.mkdirs()
            val temp = File(dir, "proposal_$id.json.tmp")
            temp.writeText(json.encodeToString(ProposalDraft.serializer(), draft))
            Files.move(
                temp.toPath(), fileFor(clubId, id).toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE,
            )
        }
    }

    /** Reads the saved form for this club, or null if there is none (or the file is damaged). */
    suspend fun load(clubId: String, id: String): ProposalDraft? = withContext(io) {
        mutex.withLock {
            val file = fileFor(clubId, id)
            if (!file.exists()) return@withLock null
            runCatching { json.decodeFromString(ProposalDraft.serializer(), file.readText()) }.getOrNull()
        }
    }

    /** Deletes the saved form for this club, e.g. after it is submitted. */
    suspend fun clear(clubId: String, id: String) = withContext(io) {
        mutex.withLock {
            fileFor(clubId, id).delete()
            Unit
        }
    }

    /** The ids of every unfinished form saved on this phone for this club only. */
    suspend fun savedIds(clubId: String): List<String> = withContext(io) {
        mutex.withLock {
            clubFolder(clubId).listFiles().orEmpty()
                .map { it.name }
                .filter { it.startsWith("proposal_") && it.endsWith(".json") }
                .map { it.removePrefix("proposal_").removeSuffix(".json") }
        }
    }
}