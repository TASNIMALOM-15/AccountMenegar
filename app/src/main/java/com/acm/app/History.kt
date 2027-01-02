package com.acm.app

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/* Each change is also written to a small file, so it can be undone from Recent activity, even after a restart. */

object History {
    private const val KEEP = 300
    private const val MAX_BYTES = 40_000_000L

    private fun dir(root: File) = File(root, "history")
    private fun file(root: File, id: Long) = File(dir(root), "$id.json")

    private fun pack(states: Collection<AccState>): String =
        Backup.encode(emptyList(), emptyList(), states.mapNotNull { it.account }, states.flatMap { it.values }, emptyList())

    private fun unpack(s: String, ids: List<Long>): Map<Long, AccState> {
        val d = Backup.decode(s)
        val accounts = d.accounts.associateBy { it.id }
        val values = d.values.groupBy { it.accountId }
        return ids.associateWith { AccState(accounts[it], values[it].orEmpty()) }
    }

    fun ids(root: File): Set<Long> =
        dir(root).listFiles().orEmpty().mapNotNull { it.name.removeSuffix(".json").toLongOrNull() }.toSet()

    fun write(root: File, id: Long, c: Change) {
        dir(root).mkdirs()
        val j = JSONObject().put("ids", JSONArray(c.before.keys.toList()))
            .put("before", pack(c.before.values)).put("after", pack(c.after.values))
        file(root, id).writeText(j.toString())
        // newest first: keep a bounded number of entries and a bounded amount of storage
        var size = 0L
        ids(root).sortedDescending().forEachIndexed { i, x ->
            size += file(root, x).length()
            if (i >= KEEP || (i > 0 && size > MAX_BYTES)) file(root, x).delete()
        }
    }

    fun read(root: File, id: Long): Change? = runCatching {
        val j = JSONObject(file(root, id).readText())
        val a = j.getJSONArray("ids")
        val ids = (0 until a.length()).map { a.getLong(it) }
        Change("", unpack(j.getString("before"), ids), unpack(j.getString("after"), ids))
    }.getOrNull()

    /** Drops every snapshot that still holds one of these accounts. */
    fun forget(root: File, accounts: Set<Long>) {
        ids(root).forEach { id ->
            val a = runCatching { JSONObject(file(root, id).readText()).getJSONArray("ids") }.getOrNull() ?: return@forEach
            if ((0 until a.length()).any { a.getLong(it) in accounts }) file(root, id).delete()
        }
    }

    fun delete(root: File, id: Long) { file(root, id).delete() }
    fun clear(root: File) { dir(root).listFiles().orEmpty().forEach { it.delete() } }
}

/** Undoes one entry of the activity log. The undo is itself logged, so it can be undone too. */
fun AppVM.revert(log: ActivityLog) {
    viewModelScope.launch {
        val root = filesRoot()
        val change = withContext(Dispatchers.IO) { History.read(root, log.id) }
        if (change == null) { toastText = "This entry can no longer be undone"; return@launch }
        var conflicts = 0
        var touched = 0
        val ids = change.before.keys.toList()
        mutate("Reverted: ${log.text}", ids) {
            val now = snap(ids)
            val time = System.currentTimeMillis()
            val created = ArrayList<Long>()
            ids.forEach { id ->
                val before = change.before.getValue(id)
                val after = change.after.getValue(id)
                val current = now.getValue(id)
                if (before.account == null) {
                    // the change created this account: undoing it moves the account to Trash
                    val acc = current.account
                    if (acc != null && !acc.archived) created.add(id)
                } else {
                    val r = Revert.edit(before, after, current)
                    if (r != null) {
                        conflicts += r.conflicts
                        if (r.changed) {
                            dao.updateAccount(r.account.copy(updatedAt = time))
                            dao.deleteValuesFor(listOf(id))
                            dao.insertValues(r.values)
                            touched++
                        }
                    }
                }
            }
            if (created.isNotEmpty()) { toTrash(created); touched += created.size }
        }
        withContext(Dispatchers.IO) { History.delete(root, log.id) }
        revertible = withContext(Dispatchers.IO) { History.ids(root) }
        toastText = if (touched == 0) "Nothing to undo: it was changed again afterwards"
        else "Undone on $touched accounts" + if (conflicts > 0) " ($conflicts newer edits kept)" else ""
    }
}

