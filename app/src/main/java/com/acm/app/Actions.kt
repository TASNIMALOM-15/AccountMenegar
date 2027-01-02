package com.acm.app

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* Saved views, work queues, organising and email migration. */

fun AppVM.focusOn(label: String, ids: List<Long>) {
    focus = Focus(label, ids.toHashSet())
    query = ""
    selected.clear()
    screen = ""
}

fun AppVM.clearActivity() {
    viewModelScope.launch {
        dao.clearLogs()
        withContext(Dispatchers.IO) { History.clear(filesRoot()) }
        revertible = emptySet()
    }
}

/** Sets the platform and files the account under it. */
fun AppVM.setPlatform(ids: Collection<Long>, platform: String, label: String) {
    val l = ids.toList()
    val p = platform.trim()
    if (p.isEmpty()) return
    viewModelScope.launch {
        mutate(label, l) {
            val t = System.currentTimeMillis()
            l.forEach {
                dao.deleteValues(it, PLATFORM_CARD)
                dao.insertValues(listOf(FieldValue(accountId = it, cardId = PLATFORM_CARD, value = p)))
                dao.touch(it, t)
            }
            alignTypes(l)
        }
    }
}

fun AppVM.saveView(name: String): String? {
    val n = name.trim()
    if (n.isEmpty()) return "Name is required"
    val def = Meta.encodeView(query, sortMode, groupMode)
    viewModelScope.launch { dao.insertPreset(FilterPreset(name = n, definition = def)) }
    return null
}

fun AppVM.applyView(v: SavedView) {
    query = v.query
    sortMode = v.sort.coerceIn(0, SORTS.lastIndex)
    groupMode = v.group.coerceIn(0, GROUPS.lastIndex)
}

/** Creates a work queue over [ids] and opens it. */
fun AppVM.createTask(name: String, note: String, ids: List<Long>): String? {
    val n = name.trim()
    if (n.isEmpty()) return "Name is required"
    if (ids.isEmpty()) return "No accounts to work on"
    val def = Meta.encodeTask(note.trim(), ids.distinct(), emptyList(), emptyList())
    viewModelScope.launch {
        taskId = dao.insertPreset(FilterPreset(name = n, definition = def))
        selected.clear()
        openId = 0L
        screen = "work"
        log("New task: $n (${ids.size})")
    }
    return null
}

/** state: 1 done, 2 skipped, 0 back to waiting */
fun AppVM.markTask(taskId: Long, accountId: Long, state: Int) {
    viewModelScope.launch {
        // one transaction, so quick taps never overwrite each other
        db.withTransaction {
            val p = dao.presetsOnce().firstOrNull { it.id == taskId }
            val t = p?.let { Meta.task(it) }
            if (p != null && t != null) {
                val done = LinkedHashSet(t.done)
                val skip = LinkedHashSet(t.skipped)
                done.remove(accountId)
                skip.remove(accountId)
                if (state == 1) done.add(accountId)
                if (state == 2) skip.add(accountId)
                dao.updatePreset(p.copy(definition = Meta.encodeTask(t.note, t.ids, done, skip)))
                if (state == 1) dao.markReviewed(listOf(accountId), System.currentTimeMillis())
            }
        }
    }
}

fun AppVM.resetTaskSkips(taskId: Long) {
    viewModelScope.launch {
        db.withTransaction {
            val p = dao.presetsOnce().firstOrNull { it.id == taskId }
            val t = p?.let { Meta.task(it) }
            if (p != null && t != null) dao.updatePreset(p.copy(definition = Meta.encodeTask(t.note, t.ids, t.done, emptyList())))
        }
    }
}

fun AppVM.setReminder(ids: Collection<Long>, date: String, note: String) {
    val l = ids.toList()
    viewModelScope.launch {
        mutate(if (date.isBlank()) "Clear reminder" else "Set reminder", l) {
            val t = System.currentTimeMillis()
            l.forEach { id ->
                dao.deleteValues(id, REMIND_CARD)
                dao.deleteValues(id, REMIND_NOTE_CARD)
                if (date.isNotBlank()) {
                    val rows = mutableListOf(FieldValue(accountId = id, cardId = REMIND_CARD, value = date.trim()))
                    if (note.isNotBlank()) rows.add(FieldValue(accountId = id, cardId = REMIND_NOTE_CARD, value = note.trim()))
                    dao.insertValues(rows)
                }
                dao.touch(id, t)
            }
        }
    }
}

/**
 * Renames or removes (new = "") a tag, folder or platform on every account that has it,
 * including archived ones.
 */
fun AppVM.renameEverywhere(card: Long, old: String, new: String) {
    viewModelScope.launch {
        val all = dao.valuesOfCard(card)
        val ids = all.filter { it.value.trim().equals(old, true) }.map { it.accountId }.distinct()
        val label = if (new.isBlank()) "Remove \"$old\"" else "Rename \"$old\" to \"${new.trim()}\""
        mutate(label, ids) {
            val t = System.currentTimeMillis()
            ids.forEach { id ->
                val cur = dao.valuesFor(id, card).map { it.value }
                val next = if (card == TAG_CARD) Analysis.renameTag(cur, old, new)
                else cur.mapNotNull { if (it.trim().equals(old, true)) new.trim().ifEmpty { null } else it }
                dao.deleteValues(id, card)
                dao.insertValues(next.mapIndexed { i, v -> FieldValue(accountId = id, cardId = card, value = v, position = i) })
                dao.touch(id, t)
            }
        }
    }
}

/** Moves every login and every recovery entry from one email to another, as one undo step. */
fun AppVM.migrateEmail(old: String, new: String, done: (Int, Int) -> Unit) {
    val from = old.trim().lowercase()
    val to = new.trim()
    if (from.isEmpty() || !to.contains('@')) return
    viewModelScope.launch {
        val logins = index.value.filter { it.email == from }.map { it.id }
        val recoveryCards = allCards.value.filter { it.name.contains("recovery", true) }.map { it.id }.toHashSet()
        val hits = values.value.filter { it.cardId in recoveryCards && it.value.trim().equals(from, true) }
        val recoveryIds = hits.map { it.accountId }.distinct()
        mutate("Move email to $to", (logins + recoveryIds).distinct()) {
            val t = System.currentTimeMillis()
            logins.forEach { dao.setEmail(it, to, t) }
            hits.map { it.accountId to it.cardId }.distinct().forEach { (a, c) ->
                val next = dao.valuesFor(a, c).map { if (it.value.trim().equals(from, true)) to else it.value }.distinct()
                dao.deleteValues(a, c)
                dao.insertValues(next.mapIndexed { i, v -> FieldValue(accountId = a, cardId = c, value = v, position = i) })
                dao.touch(a, t)
            }
        }
        done(logins.size, recoveryIds.size)
    }
}
