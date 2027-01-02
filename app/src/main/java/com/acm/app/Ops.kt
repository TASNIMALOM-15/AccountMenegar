package com.acm.app

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.launch

/* Large-scale data operations. Every one of them is a single undo step. */

private suspend fun AppVM.put(id: Long, card: Long, value: String) {
    dao.deleteValues(id, card)
    if (value.isNotBlank()) dao.insertValues(listOf(FieldValue(accountId = id, cardId = card, value = value.trim())))
}

fun AppVM.setMeta(ids: Collection<Long>, card: Long, value: String, label: String) {
    val l = ids.toList()
    viewModelScope.launch {
        mutate(label, l) {
            val t = System.currentTimeMillis()
            l.forEach { put(it, card, value); dao.touch(it, t) }
        }
    }
}

fun AppVM.setNotes(id: Long, notes: String) {
    viewModelScope.launch { mutate("Edit notes", listOf(id)) { dao.setNotes(id, notes.trim(), System.currentTimeMillis()) } }
}

fun AppVM.setType(ids: Collection<Long>, typeId: Long) {
    val l = ids.toList()
    viewModelScope.launch {
        mutate("Move ${l.size} accounts", l) { l.chunked(900).forEach { dao.setTypeChunk(it, typeId, System.currentTimeMillis()) } }
    }
}

/** Inserts accounts under their platform; rows that already exist (same platform and login) are skipped. */
fun AppVM.addRows(rows: List<ImportRow>, fallbackPlatform: String, label: String, done: (Int, Int) -> Unit) {
    fun key(platform: String, name: String, email: String) =
        platform.lowercase() + "|" + (if (email.isNotBlank()) email.trim().lowercase() else "n:" + name.trim().lowercase())
    viewModelScope.launch {
        var added = 0
        val ch = db.withTransaction {
            val have = index.value.map { key(it.platform, it.a.name, it.email) }.toHashSet()
            val types = HashMap<String, Long>()
            val now = System.currentTimeMillis()
            val ids = ArrayList<Long>()
            val emails = ArrayList<String>()
            val phones = ArrayList<String>()
            for (r in rows) {
                val platform = r.extra[PLATFORM_CARD].orEmpty().ifBlank { fallbackPlatform.ifBlank { "Other" } }
                if (!have.add(key(if (platform == "Other") r.name else platform, r.name, r.email))) continue
                val type = types[platform.lowercase()] ?: typeFor(platform).also { types[platform.lowercase()] = it }
                val id = dao.insertAccount(Account(typeId = type, name = r.name.trim(), email = r.email.trim(),
                    purpose = r.purpose.trim(), notes = r.notes.trim(), createdAt = now, updatedAt = now))
                val v = ArrayList<FieldValue>()
                r.extra.forEach { (c, s) -> if (c != PLATFORM_CARD && s.isNotBlank()) v.add(FieldValue(accountId = id, cardId = c, value = s.trim())) }
                if (platform != "Other") v.add(FieldValue(accountId = id, cardId = PLATFORM_CARD, value = platform))
                r.tags.forEachIndexed { i, t -> v.add(FieldValue(accountId = id, cardId = TAG_CARD, value = t, position = i)) }
                if (v.isNotEmpty()) dao.insertValues(v)
                emails.add(r.email)
                if (looksLikePhone(r.email)) phones.add(r.email)
                r.extra[PHONE_CARD]?.let { phones.add(it) }
                ids.add(id)
            }
            rememberContacts(emails, phones)
            added = ids.size
            if (ids.isEmpty()) null else Change("$label ($added)", ids.associateWith { AccState(null, emptyList()) }, snap(ids))
        }
        ch?.let { push(it) }
        done(added, rows.size - added)
    }
}

fun AppVM.duplicateAccount(r: Rec) {
    viewModelScope.launch {
        val ch = db.withTransaction {
            val now = System.currentTimeMillis()
            val id = dao.insertAccount(r.a.copy(id = 0, name = r.a.name + " (copy)", createdAt = now, updatedAt = now,
                useCount = 0, lastUsedAt = 0, reviewedAt = 0))
            val vals = dao.valuesByIds(listOf(r.id)).map { it.copy(id = 0, accountId = id) }
            dao.insertValues(vals)
            Change("Duplicate ${r.a.name}", mapOf(id to AccState(null, emptyList())), snap(listOf(id)))
        }
        push(ch)
    }
}

/**
 * Keeps the most recently updated account of each group, fills its empty fields from the others,
 * unions tags and links, repoints incoming links, then removes the rest.
 */
fun AppVM.merge(groups: List<List<Long>>) {
    val involved = groups.flatten().toSet()
    if (involved.isEmpty()) return
    viewModelScope.launch {
        val linkers = values.value.filter { it.cardId == LINK_CARD && it.value.toLongOrNull() in involved }.map { it.accountId }
        val all = (involved + linkers).toList()
        mutate("Merge ${groups.size} duplicate groups", all) {
            val now = System.currentTimeMillis()
            for (g in groups) {
                val accs = dao.accountsByIds(g).sortedByDescending { it.updatedAt }
                if (accs.size < 2) continue
                val keep = accs[0]
                val rest = accs.drop(1)
                val gone = rest.map { it.id }
                val vals = dao.valuesByIds(accs.map { it.id }).groupBy { it.accountId }
                val merged = LinkedHashMap<Long, List<String>>()
                for (a in accs) {
                    vals[a.id].orEmpty().sortedBy { it.position }.groupBy({ it.cardId }, { it.value }).forEach { (c, v) ->
                        val cur = merged[c]
                        if (cur == null) merged[c] = v
                        else if (c == TAG_CARD || c == LINK_CARD) merged[c] = (cur + v).distinct()
                    }
                }
                merged[LINK_CARD]?.let { l -> merged[LINK_CARD] = l.filter { s -> s.toLongOrNull() !in g } }
                dao.deleteValuesFor(listOf(keep.id))
                dao.insertValues(merged.flatMap { (c, v) ->
                    v.mapIndexed { i, s -> FieldValue(accountId = keep.id, cardId = c, value = s, position = i) }
                })
                fun first(f: (Account) -> String) = accs.map(f).firstOrNull { it.isNotBlank() } ?: ""
                dao.updateAccount(keep.copy(email = first { it.email }, purpose = first { it.purpose },
                    notes = accs.map { it.notes }.filter { it.isNotBlank() }.distinct().joinToString("\n"),
                    useCount = accs.sumOf { it.useCount }, updatedAt = now))
                linkers.filter { it !in gone }.distinct().forEach { from ->
                    val cur = dao.valuesFor(from, LINK_CARD)
                    if (cur.any { it.value.toLongOrNull() in gone }) {
                        val next = cur.map { if (it.value.toLongOrNull() in gone) keep.id.toString() else it.value }
                            .distinct().filter { it != from.toString() }
                        dao.deleteValues(from, LINK_CARD)
                        dao.insertValues(next.mapIndexed { i, s -> FieldValue(accountId = from, cardId = LINK_CARD, value = s, position = i) })
                    }
                }
                toTrash(gone)
            }
        }
        selected.clear()
    }
}

fun AppVM.cleanEmails(done: (Int) -> Unit) {
    val fix = accounts.value.mapNotNull { a -> Cleaner.email(a.email).let { if (it != a.email) a.id to it else null } }
    viewModelScope.launch {
        mutate("Clean emails", fix.map { it.first }) {
            val t = System.currentTimeMillis()
            fix.forEach { dao.setEmail(it.first, it.second, t) }
        }
        done(fix.size)
    }
}

/** Replaces one recovery email or phone with another in every recovery/phone field. */
fun AppVM.replaceContact(old: String, new: String, phone: Boolean, done: (Int) -> Unit) {
    fun same(s: String) = if (phone) normalizePhone(s) == normalizePhone(old) else s.trim().equals(old.trim(), true)
    val contactCards = allCards.value.filter { it.name.contains("recovery", true) }.map { it.id }.toSet() + PHONE_CARD
    val hits = values.value.filter { it.cardId in contactCards && same(it.value) }
    val ids = hits.map { it.accountId }.distinct()
    viewModelScope.launch {
        mutate("Replace ${if (phone) "phone" else "recovery email"}", ids) {
            val t = System.currentTimeMillis()
            hits.groupBy { it.accountId to it.cardId }.keys.forEach { (a, c) ->
                val next = dao.valuesFor(a, c).map { if (same(it.value)) new.trim() else it.value }.filter { it.isNotEmpty() }.distinct()
                dao.deleteValues(a, c)
                dao.insertValues(next.mapIndexed { i, s -> FieldValue(accountId = a, cardId = c, value = s, position = i) })
                dao.touch(a, t)
            }
        }
        done(ids.size)
    }
}

/** field: name | email | purpose | notes */
fun AppVM.findReplace(field: String, find: String, with: String, done: (Int) -> Unit) {
    if (find.isEmpty()) return
    fun get(a: Account) = when (field) { "name" -> a.name; "email" -> a.email; "purpose" -> a.purpose; else -> a.notes }
    val ids = accounts.value.filter { get(it).contains(find, true) }.map { it.id }
    viewModelScope.launch {
        var n = 0
        mutate("Find & replace in $field", ids) {
            val t = System.currentTimeMillis()
            dao.accountsByIds(ids).forEach { a ->
                val v = get(a).replace(find, with, true)
                if (field == "name" && v.isBlank()) return@forEach
                n++
                dao.updateAccount(when (field) {
                    "name" -> a.copy(name = v, updatedAt = t); "email" -> a.copy(email = v, updatedAt = t)
                    "purpose" -> a.copy(purpose = v, updatedAt = t); else -> a.copy(notes = v, updatedAt = t)
                })
            }
        }
        done(n)
    }
}
