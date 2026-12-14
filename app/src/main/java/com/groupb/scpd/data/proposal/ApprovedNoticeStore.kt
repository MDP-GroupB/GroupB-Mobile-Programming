package com.groupb.scpd.data.proposal

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

// One DataStore file for the whole app, created at the top level (Storage lecture).
private val Context.approvedNoticeStore: DataStore<Preferences> by preferencesDataStore(name = "approved_notices")

/**
 * Remembers which approved events the manager has already seen the "Event approved" pop-up for,
 * so it appears once per event. An interface, so ViewModel tests can use the in-memory version.
 */
interface ApprovedNoticeStore {
    suspend fun seen(): Set<String>
    suspend fun markSeen(eventId: String)
}

/** Kept on the phone in DataStore, separately for each account. */
class DataStoreApprovedNoticeStore(
    context: Context,
    private val currentUserId: () -> String?,
) : ApprovedNoticeStore {
    private val store = context.applicationContext.approvedNoticeStore
    private fun key(uid: String) = stringSetPreferencesKey("approved_seen_$uid")

    override suspend fun seen(): Set<String> {
        val uid = currentUserId() ?: return emptySet()
        return store.data.first()[key(uid)] ?: emptySet()
    }

    override suspend fun markSeen(eventId: String) {
        val uid = currentUserId() ?: return
        store.edit { it[key(uid)] = (it[key(uid)] ?: emptySet()) + eventId }
    }
}

/** In memory only: the default for tests. */
class InMemoryApprovedNoticeStore : ApprovedNoticeStore {
    private val ids = mutableSetOf<String>()
    override suspend fun seen(): Set<String> = ids.toSet()
    override suspend fun markSeen(eventId: String) { ids += eventId }
}