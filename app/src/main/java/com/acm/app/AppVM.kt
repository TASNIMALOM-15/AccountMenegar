package com.acm.app

import android.app.Application
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class AppVM(app: Application) : AndroidViewModel(app) {
    internal val db = AppDb.get(app)
    internal val dao = db.dao()
    private fun <T> Flow<T>.st(i: T) = stateIn(viewModelScope, SharingStarted.Eagerly, i)

    val types = dao.types().st(emptyList())
    val allTypes = dao.allTypes().st(emptyList())
    val cards = dao.cards().st(emptyList())
    val allCards = dao.allCards().st(emptyList())
    val accounts = dao.accounts().st(emptyList())
    val values = dao.values().st(emptyList())
    val purposes = dao.purposes().st(emptyList())
    val presets = dao.presets().st(emptyList())
    val prefs = Prefs.get(app)
    val archived = dao.archivedAccounts().st(emptyList())
    /** Everything the screens need about each account, rebuilt off the main thread when data changes. */
    val index: StateFlow<List<Rec>> = combine(dao.accounts(), dao.allTypes(), dao.allCards(), dao.values()) { a, t, c, v ->
        Indexer.build(a, t, c, v, System.currentTimeMillis(), 180)
    }.flowOn(Dispatchers.Default).st(emptyList())

    /* Screen state that must survive moving between tabs */
    var query by mutableStateOf("")
    var groupMode by mutableIntStateOf(0)
    var sortMode by mutableIntStateOf(0)
    var openId by mutableLongStateOf(0L)
    /** Extra attributes being typed in Quick Add, keyed by pseudo-card id. */
    val extra = mutableStateMapOf<Long, String>()

    var message by mutableStateOf<String?>(null)
    /** Full-screen page opened above the tabs: "", "audit", "work", "organize", "activity". */
    var screen by mutableStateOf("")
    var taskId by mutableLongStateOf(0L)
    /** The list the open account was picked from, for previous / next. */
    var browse by mutableStateOf<List<Long>>(emptyList())
    /** Set after a change worth offering "Undo" for. */
    var notice by mutableStateOf<Notice?>(null)
    var addedCount by mutableIntStateOf(0)
    /** A fixed set of accounts the Accounts screen is limited to, e.g. one Action Center item. */
    var focus by mutableStateOf<Focus?>(null)
    var lastAdded by mutableLongStateOf(0L)
    val logs = dao.recentLogs().st(emptyList())
    val allLogs = dao.allLogs().st(emptyList())
    val conds = mutableStateListOf<Cond>()
    var matchAll by mutableStateOf(true)

    var typeId by mutableLongStateOf(0L)
    var name by mutableStateOf("")
    var email by mutableStateOf("")
    var purpose by mutableStateOf("")
    var error by mutableStateOf<String?>(null)
    var savedTick by mutableIntStateOf(0)
    var tags by mutableStateOf("")
    var linkAuto by mutableStateOf(true)
    var contactOpen by mutableStateOf("")
    /** Which Home card the "All" page is showing. */
    var allKind by mutableIntStateOf(0)
    /** Platform whose fields the Fields screen is showing. */
    var fieldsFor by mutableLongStateOf(0L)
    var contactPhone by mutableStateOf(false)
    var requestAdd by mutableStateOf(false)
    val fields = mutableStateMapOf<Long, String>()

    init {
        viewModelScope.launch {
            Seed.run(dao)
            var converted = false
            db.withTransaction {
                alignTypes(dao.accountsOnce().map { it.id })
                converted = splitCommonCards()
                completeFields(!prefs.fieldsReady)
                val used = dao.accountsOnce().filter { !it.archived }
                val recoveryIds = dao.cardsOnce().filter { it.name.contains("recovery", true) }.map { it.id }.toHashSet()
                val vals = dao.valuesOnce()
                val logins = used.map { it.email.trim() }
                rememberContacts(logins + vals.filter { it.cardId in recoveryIds && it.value.contains('@') }.map { it.value },
                    logins.filter { looksLikePhone(it) } +
                        vals.filter { (it.cardId in recoveryIds || it.cardId == PHONE_CARD) && looksLikePhone(it.value) }.map { it.value })
            }
            prefs.putFieldsReady()
            // snapshots made before a conversion point at fields that no longer exist
            if (converted) withContext(Dispatchers.IO) { History.clear(filesRoot()) }
            revertible = withContext(Dispatchers.IO) { History.ids(filesRoot()) }
            purgeOldTrash()
            dao.trimLogs()
            val first = types.first { it.isNotEmpty() }
            if (typeId == 0L) typeId = first.first().id
        }
    }

    fun selectType(id: Long) { typeId = id; fields.clear() }

    /** Platforms picked in Quick Add; each one becomes its own account. */
    val platforms = mutableStateListOf<String>()
    var toastText by mutableStateOf<String?>(null)
    var revertible by mutableStateOf<Set<Long>>(emptySet())
    internal fun filesRoot() = getApplication<Application>().filesDir

    private val emailRe = Regex("^\\S+@\\S+\\.\\S+$")
    private val dateRe = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    internal fun valid(c: InputCard, v: String) = when (c.inputType) {
        "NUMBER" -> v.toDoubleOrNull() != null
        "EMAIL" -> emailRe.matches(v)
        "DATE" -> dateRe.matches(v)
        "URL" -> v.contains(".")
        else -> true
    }

    // ---------- Quick add ----------
    private class Pending(val platform: String, val rows: List<Pair<Long, List<String>>>)

    fun save() {
        val chosen = platforms.toList().ifEmpty { listOf(name.trim()) }.filter { it.isNotBlank() }
        if (chosen.isEmpty()) { error = "Pick a platform or type an account name"; return }
        val attrs = extra.filter { it.key != PLATFORM_CARD && it.value.isNotBlank() }
        val expiryText = attrs[EXPIRY_CARD]
        if (expiryText != null && epochDay(expiryText) == null) { error = "Expiry date must be YYYY-MM-DD"; return }
        val snapshot = fields.toMap()
        val all = allCards.value
        val pending = ArrayList<Pending>()
        for (platform in chosen) {
            val type = allTypes.value.firstOrNull { it.name.equals(platform, true) }?.id ?: -1L
            val rows = ArrayList<Pair<Long, List<String>>>()
            for (c in cardsFor(type, all)) {
                val raw = snapshot[c.id] ?: if (c.inputType == "TOGGLE") c.defaultValue.ifEmpty { "0" } else c.defaultValue
                val multi = c.multiple || c.inputType == "MULTI"
                val parts = (if (multi) raw.split(",") else listOf(raw)).map { it.trim() }.filter { it.isNotEmpty() }
                if (c.required && parts.isEmpty()) { error = "$platform: ${c.name} is required"; return }
                if (parts.any { !valid(c, it) }) { error = "${c.name}: invalid value"; return }
                rows += c.id to parts
            }
            pending += Pending(platform, rows)
        }
        error = null
        val typedName = name.trim()
        val login = email.trim()
        val phone = attrs[PHONE_CARD].orEmpty().trim()
        val why = purpose.trim()
        val tagParts = tags.split(",").map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        val recoveryEmails = ArrayList<String>()
        val recoveryPhones = ArrayList<String>()
        pending.forEach { p ->
            p.rows.forEach { (cid, v) ->
                val card = all.firstOrNull { it.id == cid }
                if (card != null && card.name.contains("recovery", true)) {
                    recoveryEmails.addAll(v.filter { it.contains('@') })
                    recoveryPhones.addAll(v.filter { looksLikePhone(it) })
                }
            }
        }
        val ways = chosen.associateWith { loginWays(presets.value, it) }
        val link = if (linkAuto && ways.values.any { it.email }) linkTarget(index.value, login, chosen)?.id else null
        val userName = attrs[USER_CARD].orEmpty().trim()
        viewModelScope.launch {
            val created = ArrayList<Long>()
            val ch = db.withTransaction {
                val now = System.currentTimeMillis()
                for (p in pending) {
                    val type = typeFor(p.platform)
                    // each platform keeps only the kinds of login it uses
                    val w = ways.getValue(p.platform)
                    val main = if (w.email) login.ifEmpty { if (w.phone) "" else userName }
                        else if (w.phone) phone.ifEmpty { if (w.user) userName else "" } else userName
                    val id = dao.insertAccount(Account(typeId = type, name = typedName.ifEmpty { p.platform }, email = main,
                        purpose = why, createdAt = now, updatedAt = now))
                    val v = ArrayList<FieldValue>()
                    p.rows.forEach { (cid, parts) ->
                        parts.forEachIndexed { i, s -> v += FieldValue(accountId = id, cardId = cid, value = s, position = i) }
                    }
                    v += FieldValue(accountId = id, cardId = PLATFORM_CARD, value = p.platform)
                    tagParts.forEachIndexed { i, t -> v += FieldValue(accountId = id, cardId = TAG_CARD, value = t, position = i) }
                    attrs.forEach { (cid, s) ->
                        if ((cid != PHONE_CARD || w.phone) && (cid != USER_CARD || w.user))
                            v += FieldValue(accountId = id, cardId = cid, value = s.trim())
                    }
                    link?.let { v += FieldValue(accountId = id, cardId = LINK_CARD, value = it.toString()) }
                    dao.insertValues(v)
                    created.add(id)
                }
                rememberContacts((if (ways.values.any { it.email }) listOf(login) else emptyList()) + recoveryEmails,
                    (if (looksLikePhone(login)) listOf(login) else emptyList()) + listOf(phone) + recoveryPhones)
                val label = if (pending.size == 1) "Add ${typedName.ifEmpty { pending[0].platform }}" else "Add ${pending.size} accounts for $login"
                Change(label, created.associateWith { AccState(null, emptyList()) }, snap(created))
            }
            push(ch)
            addedCount += created.size
            lastAdded = created.lastOrNull() ?: 0L
            name = ""; platforms.clear()
            if (!prefs.keepAfterAdd) {
                email = ""; purpose = ""; tags = ""; fields.clear(); extra.clear()
            }
            savedTick++
        }
    }

    // ---------- Tags, links, review, templates ----------
    fun setTags(aId: Long, raw: String): String? {
        val parts = raw.split(",").map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }
        viewModelScope.launch {
            mutate("Edit tags", listOf(aId)) {
                dao.deleteValues(aId, TAG_CARD)
                dao.insertValues(parts.mapIndexed { i, p -> FieldValue(accountId = aId, cardId = TAG_CARD, value = p, position = i) })
                dao.touch(aId, System.currentTimeMillis())
            }
        }
        return null
    }

    fun addLink(aId: Long, target: Long) {
        if (aId == target) return
        viewModelScope.launch {
            mutate("Link accounts", listOf(aId)) {
                val cur = dao.valuesFor(aId, LINK_CARD)
                if (cur.none { it.value == target.toString() })
                    dao.insertValues(listOf(FieldValue(accountId = aId, cardId = LINK_CARD, value = target.toString(), position = cur.size)))
            }
        }
    }

    fun removeLink(aId: Long, target: Long) {
        viewModelScope.launch {
            mutate("Unlink accounts", listOf(aId)) {
                val keep = dao.valuesFor(aId, LINK_CARD).filter { it.value != target.toString() }
                dao.deleteValues(aId, LINK_CARD)
                dao.insertValues(keep.mapIndexed { i, v -> v.copy(id = 0, position = i) })
            }
        }
    }

    fun markReviewed(ids: Collection<Long>) {
        val l = ids.toList()
        viewModelScope.launch { mutate("Mark reviewed", l) { dao.markReviewed(l, System.currentTimeMillis()) } }
    }

    private suspend fun copyCardsInternal(from: Long, to: Long) {
        val all = dao.cardsOnce()
        val have = all.filter { it.typeId == to }.map { it.name.lowercase() }.toSet()
        var o = (all.filter { it.typeId == to }.maxOfOrNull { it.sortOrder } ?: -1) + 1
        all.filter { it.typeId == from && !it.archived }.sortedBy { it.sortOrder }.filter { it.name.lowercase() !in have }
            .forEach { dao.insertCard(it.copy(id = 0, typeId = to, sortOrder = o++)) }
    }

    fun copyCards(from: Long, to: Long) { viewModelScope.launch { copyCardsInternal(from, to) } }

    fun prefillShared(text: String) {
        val t = text.trim(); if (t.isEmpty()) return
        val m = Regex("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+").find(t)
        if (m != null) {
            email = m.value
            if (name.isBlank()) name = m.value.substringAfter('@').substringBefore('.').replaceFirstChar { it.uppercase() }
        } else if (t.startsWith("http")) {
            val host = t.substringAfter("://").substringBefore('/').removePrefix("www.")
            if (name.isBlank()) name = host.substringBefore('.').replaceFirstChar { it.uppercase() }
        } else if (name.isBlank()) name = t.take(60)
        if (platforms.isEmpty() && t.startsWith("http")) Catalog.fromUrl(t).ifEmpty { null }?.let { platforms.add(it) }
    }

    // ---------- Archive, backup ----------
    fun restoreAccounts(ids: List<Long>) {
        viewModelScope.launch {
            mutate("Restore ${ids.size} accounts", ids) {
                ids.forEach { dao.deleteValues(it, TRASH_CARD) }
                dao.setArchived(ids, false, System.currentTimeMillis())
            }
        }
    }

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            message = try {
                val s = Backup.encode(dao.typesOnce(), dao.cardsOnce(), dao.accountsOnce(), dao.valuesOnce(), dao.presetsOnce())
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(s.toByteArray()) }
                }
                prefs.putLastExport(System.currentTimeMillis())
                "Exported ${s.length / 1024} KB"
            } catch (e: Exception) { "Export failed: ${e.message}" }
        }
    }

    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            message = try {
                val txt = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                }
                val d = Backup.decode(txt)
                db.withTransaction {
                    dao.clearValues(); dao.clearAccounts(); dao.clearCards(); dao.clearTypes(); dao.clearPresets()
                    dao.insertTypes(d.types); dao.insertCards(d.cards); dao.insertAccounts(d.accounts)
                    dao.insertValues(d.values); dao.insertPresets(d.presets)
                    splitCommonCards()
                    completeFields(false)
                }
                // saved activity snapshots belong to the data that was just replaced
                dao.clearLogs()
                withContext(Dispatchers.IO) { History.clear(filesRoot()) }
                revertible = emptySet()
                platforms.clear()
                undoStack.clear(); redoStack.clear(); labels()
                conds.clear(); selected.clear(); fields.clear()
                focus = null; browse = emptyList(); openId = 0L; taskId = 0L; lastAdded = 0L; notice = null
                typeId = d.types.firstOrNull { !it.archived }?.id ?: 0
                "Imported ${d.accounts.size} accounts"
            } catch (e: Exception) { "Import failed: ${e.message}" }
        }
    }

    // ---------- Undo / redo (snapshot based) ----------
    private val undoStack = ArrayDeque<Change>()
    private val redoStack = ArrayDeque<Change>()
    var undoLabel by mutableStateOf<String?>(null)
    var redoLabel by mutableStateOf<String?>(null)
    val selected = mutableStateListOf<Long>()

    fun toggleSel(id: Long) { if (!selected.remove(id)) selected.add(id) }

    private fun labels() { undoLabel = undoStack.lastOrNull()?.label; redoLabel = redoStack.lastOrNull()?.label }
    internal fun push(c: Change) {
        undoStack.addLast(c)
        // bound memory: large bulk edits keep fewer steps
        while (undoStack.size > 1 && (undoStack.size > 50 || undoStack.sumOf { it.before.size } > 25_000)) undoStack.removeFirst()
        redoStack.clear(); labels(); record(c)
        val big = c.before.size > 1 || c.label.startsWith("Move to Trash") || c.label.startsWith("Archive")
        notice = if (big) Notice(c.label, (notice?.id ?: 0) + 1) else null
    }

    private fun record(c: Change) {
        viewModelScope.launch {
            val id = dao.insertLog(ActivityLog(ts = System.currentTimeMillis(), text = c.label))
            withContext(Dispatchers.IO) { runCatching { History.write(filesRoot(), id, c) } }
            revertible = withContext(Dispatchers.IO) { History.ids(filesRoot()) }
        }
    }

    internal fun log(t: String) { viewModelScope.launch { dao.insertLog(ActivityLog(ts = System.currentTimeMillis(), text = t)) } }
    fun markUsed(id: Long) { viewModelScope.launch { dao.markUsed(id, System.currentTimeMillis()) } }

    internal suspend fun snap(ids: Collection<Long>): Map<Long, AccState> {
        val l = ids.toList()
        val acc = dao.accountsByIds(l).associateBy { it.id }
        val v = dao.valuesByIds(l).groupBy { it.accountId }
        return l.associateWith { AccState(acc[it], v[it] ?: emptyList()) }
    }

    private suspend fun restore(s: Map<Long, AccState>) {
        val gone = s.filter { it.value.account == null }.keys.toList()
        if (gone.isNotEmpty()) dao.deleteAccounts(gone)
        val kept = s.filter { it.value.account != null }
        kept.values.forEach { dao.upsertAccount(it.account!!) }
        if (kept.isNotEmpty()) dao.deleteValuesFor(kept.keys.toList())
        dao.insertValues(kept.values.flatMap { it.values })
    }

    internal suspend fun mutate(label: String, ids: Collection<Long>, block: suspend () -> Unit) {
        if (ids.isEmpty()) return
        val ch = db.withTransaction {
            val b = snap(ids); block(); val a = snap(ids)
            if (b != a) Change(label, b, a) else null
        }
        ch?.let { push(it) }
    }

    fun replaceEmail(ids: List<Long>, email: String) {
        if (email.isBlank()) return
        viewModelScope.launch {
            mutate("Change email", ids) { val t = System.currentTimeMillis(); ids.forEach { dao.setEmail(it, email.trim(), t) } }
        }
    }

    fun importLines(typeId: Long, text: String, done: (Int) -> Unit) {
        val have = accounts.value.filter { it.typeId == typeId }.map { it.name.lowercase() to it.email.lowercase() }.toHashSet()
        val rows = text.lines().map { l -> l.split(',', '\t').map { it.trim() } }
            .filter { it[0].isNotEmpty() && have.add(it[0].lowercase() to it.getOrElse(1) { "" }.lowercase()) }
        viewModelScope.launch {
            val ch = db.withTransaction {
                val now = System.currentTimeMillis()
                val ids = rows.map { r ->
                    val id = dao.insertAccount(Account(typeId = typeId, name = r[0], email = r.getOrElse(1) { "" },
                        purpose = r.getOrElse(2) { "" }, createdAt = now, updatedAt = now))
                    dao.insertValues(r.drop(3).filter { it.isNotEmpty() }.distinct()
                        .mapIndexed { i, t -> FieldValue(accountId = id, cardId = TAG_CARD, value = t, position = i) })
                    id
                }
                if (ids.isEmpty()) null else Change("Import ${ids.size} accounts", ids.associateWith { AccState(null, emptyList()) }, snap(ids))
            }
            ch?.let { push(it) }
            done(rows.size)
        }
    }

    fun undo() { viewModelScope.launch {
        val c = undoStack.removeLastOrNull() ?: return@launch
        notice = null
        db.withTransaction { restore(c.before) }
        redoStack.addLast(c); labels(); log("Undo: ${c.label}")
    } }

    fun redo() { viewModelScope.launch {
        val c = redoStack.removeLastOrNull() ?: return@launch
        notice = null
        db.withTransaction { restore(c.after) }
        undoStack.addLast(c); labels(); log("Redo: ${c.label}")
    } }

    // ---------- Bulk edit ----------
    fun bulkSet(ids: Collection<Long>, field: String, raw: String, append: Boolean, clear: Boolean = false): String? {
        val idl = ids.toList()
        if (field == "purpose") {
            val v = if (clear) "" else raw.trim()
            viewModelScope.launch {
                mutate("Bulk purpose", idl) {
                    dao.accountsByIds(idl).forEach { dao.updateBasics(it.id, it.name, it.email, v, System.currentTimeMillis()) }
                }
            }
            return null
        }
        if (field == "tags") {
            val parts = if (clear) emptyList() else raw.split(",").map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }
            if (!clear && parts.isEmpty()) return "Enter a tag"
            viewModelScope.launch {
                mutate("Bulk tags", idl) {
                    idl.forEach { id ->
                        val old = if (append) dao.valuesFor(id, TAG_CARD).map { it.value } else emptyList()
                        val merged = (old + parts).distinctBy { it.lowercase() }
                        dao.deleteValues(id, TAG_CARD)
                        dao.insertValues(merged.mapIndexed { i, p -> FieldValue(accountId = id, cardId = TAG_CARD, value = p, position = i) })
                        dao.touch(id, System.currentTimeMillis())
                    }
                }
            }
            return null
        }
        val c = allCards.value.firstOrNull { "card:${it.id}" == field } ?: return "Select a field"
        val multi = c.multiple || c.inputType == "MULTI"
        val parts = if (clear) emptyList() else (if (multi) raw.split(",") else listOf(raw)).map { it.trim() }.filter { it.isNotEmpty() }
        if (!clear && parts.isEmpty()) return "Enter a value"
        if (parts.any { !valid(c, it) }) return "Invalid value"
        viewModelScope.launch {
            val target = dao.accountsByIds(idl).filter { it.typeId == c.typeId || c.typeId == COMMON_TYPE }.map { it.id }
            mutate("Bulk ${c.name}", target) {
                target.forEach { id ->
                    val old = if (append) dao.valuesFor(id, c.id).map { it.value } else emptyList()
                    val merged = (old + parts).distinct()
                    dao.deleteValues(id, c.id)
                    dao.insertValues(merged.mapIndexed { i, p -> FieldValue(accountId = id, cardId = c.id, value = p, position = i) })
                    dao.touch(id, System.currentTimeMillis())
                }
            }
        }
        return null
    }

    fun bulkArchive(ids: Collection<Long>) {
        val l = ids.toList(); selected.clear()
        viewModelScope.launch { mutate("Archive ${l.size} accounts", l) { dao.setArchived(l, true, System.currentTimeMillis()) } }
    }

    /** Everything "deleted" goes to Trash first and can be restored for 30 days. */
    fun bulkDelete(ids: Collection<Long>) {
        val l = ids.toList(); selected.clear()
        viewModelScope.launch { mutate("Move to Trash (${l.size})", l) { toTrash(l) } }
    }

    internal suspend fun toTrash(l: List<Long>) {
        val t = System.currentTimeMillis()
        l.forEach { id ->
            dao.deleteValues(id, TRASH_CARD)
            dao.insertValues(listOf(FieldValue(accountId = id, cardId = TRASH_CARD, value = t.toString())))
        }
        dao.setArchived(l, true, t)
    }

    /** Permanent. Also clears these accounts out of the undo history. */
    fun deleteForever(ids: Collection<Long>) {
        val l = ids.toList()
        if (l.isEmpty()) return
        viewModelScope.launch {
            db.withTransaction { dao.deleteValuesFor(l); dao.deleteAccounts(l) }
            forget(l.toHashSet())
            withContext(Dispatchers.IO) { History.forget(filesRoot(), l.toHashSet()) }
            revertible = withContext(Dispatchers.IO) { History.ids(filesRoot()) }
            log("Deleted forever (${l.size})")
        }
    }

    private fun forget(ids: Set<Long>) {
        undoStack.removeAll { c -> c.before.keys.any { it in ids } }
        redoStack.removeAll { c -> c.before.keys.any { it in ids } }
        notice = null
        labels()
    }

    private suspend fun purgeOldTrash() {
        val limit = System.currentTimeMillis() - TRASH_DAYS * 86_400_000L
        val old = dao.valuesOfCard(TRASH_CARD).filter { (it.value.toLongOrNull() ?: 0L) < limit }.map { it.accountId }
        if (old.isEmpty()) return
        db.withTransaction { dao.deleteValuesFor(old); dao.deleteAccounts(old) }
        withContext(Dispatchers.IO) { History.forget(filesRoot(), old.toHashSet()) }
    }

    // ---------- Filters & inline edit ----------
    fun setValues(aId: Long, c: InputCard, raw: String): String? {
        val multi = c.multiple || c.inputType == "MULTI"
        val parts = (if (multi) raw.split(",") else listOf(raw)).map { it.trim() }.filter { it.isNotEmpty() }
        if (c.required && parts.isEmpty()) return "${c.name} is required"
        if (parts.any { !valid(c, it) }) return "Invalid value"
        viewModelScope.launch {
            mutate("Edit ${c.name}", listOf(aId)) {
                dao.deleteValues(aId, c.id)
                dao.insertValues(parts.mapIndexed { i, p -> FieldValue(accountId = aId, cardId = c.id, value = p, position = i) })
                dao.touch(aId, System.currentTimeMillis())
            }
        }
        return null
    }

    fun updateBasics(a: Account, field: String, v: String): String? {
        val t = v.trim()
        if (field == "name" && t.isEmpty()) return "Name is required"
        viewModelScope.launch {
            mutate("Edit $field", listOf(a.id)) {
                val cur = dao.accountsByIds(listOf(a.id)).firstOrNull() ?: return@mutate
                dao.updateBasics(cur.id, if (field == "name") t else cur.name, if (field == "email") t else cur.email,
                    if (field == "purpose") t else cur.purpose, System.currentTimeMillis())
            }
        }
        return null
    }

    fun savePreset(n: String): String? {
        val t = n.trim()
        if (t.isEmpty()) return "Name is required"
        if (conds.isEmpty()) return "Add at least one condition"
        val def = FilterCodec.encode(conds.toList(), matchAll)
        viewModelScope.launch { dao.insertPreset(FilterPreset(name = t, definition = def)) }
        return null
    }

    fun applyPreset(p: FilterPreset) {
        val (l, all) = FilterCodec.decode(p.definition)
        conds.clear(); conds.addAll(l); matchAll = all
    }

    fun deletePreset(p: FilterPreset) { viewModelScope.launch { dao.deletePreset(p) } }

    // ---------- Account types ----------
    private fun <T> moved(l: List<T>, i: Int, d: Int): List<T>? {
        if (i < 0 || i + d !in l.indices) return null
        return l.toMutableList().also { it.add(i + d, it.removeAt(i)) }
    }

    private fun typeNameError(n: String, selfId: Long): String? = when {
        n.isBlank() -> "Name is required"
        allTypes.value.any { it.id != selfId && it.name.equals(n, true) } -> "This account type already exists"
        else -> null
    }

    fun addType(raw: String, copyFrom: Long? = null): String? {
        val n = raw.trim()
        typeNameError(n, 0)?.let { return it }
        viewModelScope.launch {
            val id = dao.insertType(AccountType(name = n, sortOrder = (allTypes.value.maxOfOrNull { it.sortOrder } ?: 0) + 1))
            if (copyFrom != null) copyCardsInternal(copyFrom, id)
            selectType(id)
        }
        return null
    }

    fun renameType(t: AccountType, raw: String): String? {
        val n = raw.trim()
        typeNameError(n, t.id)?.let { return it }
        viewModelScope.launch { dao.updateType(t.copy(name = n)) }
        return null
    }

    fun setTypeArchived(t: AccountType, archived: Boolean) {
        viewModelScope.launch {
            dao.updateType(t.copy(archived = archived))
            if (archived && typeId == t.id) selectType(types.value.firstOrNull { it.id != t.id }?.id ?: 0)
        }
    }

    fun moveType(t: AccountType, d: Int) {
        viewModelScope.launch {
            val l = types.value
            moved(l, l.indexOfFirst { it.id == t.id }, d)?.forEachIndexed { i, x -> dao.updateType(x.copy(sortOrder = i)) }
        }
    }

    fun reorderTypes(ids: List<Long>) {
        viewModelScope.launch { ids.forEachIndexed { i, id -> allTypes.value.firstOrNull { it.id == id }?.let { dao.updateType(it.copy(sortOrder = i)) } } }
    }

    fun reorderCards(ids: List<Long>) {
        viewModelScope.launch { ids.forEachIndexed { i, id -> allCards.value.firstOrNull { it.id == id }?.let { dao.updateCard(it.copy(sortOrder = i)) } } }
    }

    // ---------- Input cards ----------
    fun saveCard(c: InputCard): String? {
        val n = c.name.trim()
        if (n.isEmpty()) return "Card name is required"
        if (allCards.value.any { it.typeId == c.typeId && it.id != c.id && it.name.equals(n, true) })
            return "A card with this name already exists"
        val opts = c.options.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if ((c.inputType == "DROPDOWN" || c.inputType == "MULTI") && opts.size < 2) return "Add at least 2 options (comma separated)"
        val fixed = c.copy(name = n, options = opts.joinToString(","))
        viewModelScope.launch {
            if (c.id == 0L) {
                val max = allCards.value.filter { it.typeId == c.typeId }.maxOfOrNull { it.sortOrder } ?: -1
                dao.insertCard(fixed.copy(sortOrder = max + 1))
            } else dao.updateCard(fixed)
        }
        return null
    }

    fun setCardArchived(c: InputCard, archived: Boolean) {
        viewModelScope.launch { dao.updateCard(c.copy(archived = archived)) }
    }

    fun moveCard(c: InputCard, d: Int) {
        viewModelScope.launch {
            val l = cards.value.filter { it.typeId == c.typeId }
            moved(l, l.indexOfFirst { it.id == c.id }, d)?.forEachIndexed { i, x -> dao.updateCard(x.copy(sortOrder = i)) }
        }
    }
}

data class AccState(val account: Account?, val values: List<FieldValue>)
data class Focus(val label: String, val ids: Set<Long>)

class Change(val label: String, val before: Map<Long, AccState>, val after: Map<Long, AccState>)
data class Notice(val text: String, val id: Int)
const val TRASH_DAYS = 30
