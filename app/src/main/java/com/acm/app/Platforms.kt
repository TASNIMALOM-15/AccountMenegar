package com.acm.app

import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import kotlinx.coroutines.launch
import org.json.JSONObject

/* A platform is the account type. Types are created on demand, and saved emails/numbers live beside them. */

/** Id of the type for [platform], creating or un-hiding it when needed. */
internal suspend fun AppVM.typeFor(platform: String): Long {
    val name = platform.trim().ifEmpty { "Other" }
    val all = dao.typesOnce()
    val hit = all.firstOrNull { it.name.equals(name, true) }
    val id = if (hit != null) {
        if (hit.archived) dao.updateType(hit.copy(archived = false))
        hit.id
    } else dao.insertType(AccountType(name = name, sortOrder = (all.maxOfOrNull { it.sortOrder } ?: 0) + 1))
    if (dao.cardsOnce().none { it.typeId == id }) addSuggested(id, name)
    return id
}

/** Adds the starting fields of [platform] that it does not have yet. */
private suspend fun AppVM.addSuggested(type: Long, platform: String) {
    val mine = dao.cardsOnce().filter { it.typeId == type }
    val have = mine.map { it.name.lowercase() }.toHashSet()
    var order = (mine.maxOfOrNull { it.sortOrder } ?: -1) + 1
    Fields.suggested(Catalog.category(platform)).filter { it.name.lowercase() !in have }.forEach {
        dao.insertCard(InputCard(typeId = type, name = it.name, inputType = it.type, multiple = it.multiple,
            sensitive = it.sensitive, scored = isScoreName(it.name), sortOrder = order++))
    }
}

/** Makes a platform ready for use, so its fields exist before anything is typed. */
fun AppVM.preparePlatform(platform: String, done: (Long) -> Unit = {}) {
    if (platform.isBlank()) return
    viewModelScope.launch {
        var id = 0L
        db.withTransaction { id = typeFor(platform) }
        done(id)
    }
}

/**
 * Moves accounts under the type named after their platform. An account that has data in fields
 * belonging to its old type stays where it is, so nothing disappears from view.
 */
internal suspend fun AppVM.alignTypes(ids: List<Long>) {
    if (ids.isEmpty()) return
    val cards = dao.cardsOnce()
    val accounts = dao.accountsByIds(ids)
    val values = dao.valuesByIds(ids).groupBy { it.accountId }
    val moves = HashMap<String, MutableList<Long>>()
    val typeNames = dao.typesOnce().associate { it.id to it.name }
    accounts.forEach { a ->
        val mine = values[a.id].orEmpty()
        val platform = mine.firstOrNull { it.cardId == PLATFORM_CARD }?.value?.trim().orEmpty()
        if (platform.isEmpty() || typeNames[a.typeId].equals(platform, true)) return@forEach
        val own = cards.filter { it.typeId == a.typeId }.map { it.id }.toHashSet()
        if (mine.none { it.cardId in own && it.value != "0" }) moves.getOrPut(platform) { ArrayList() }.add(a.id)
    }
    moves.forEach { (platform, list) ->
        val type = typeFor(platform)
        list.chunked(900).forEach { dao.refileChunk(it, type) }
    }
}

/**
 * Gives each platform its own copy of any field that used to be shared by all of them, keeping the data.
 * Returns true when there was something to convert.
 */
internal suspend fun AppVM.splitCommonCards(): Boolean {
    val cards = dao.cardsOnce()
    val common = cards.filter { it.typeId == COMMON_TYPE }
    if (common.isEmpty()) return false
    val accounts = dao.accountsOnce()
    val typeOf = accounts.associate { it.id to it.typeId }
    val values = dao.valuesOnce()
    val own = cards.filter { it.typeId != COMMON_TYPE }.associateBy { it.typeId to it.name.lowercase() }.toMutableMap()
    val standard = setOf("2fa", "recovery email", "recovery mobile", "password hint")
    for (c in common) {
        val key = c.name.lowercase()
        suspend fun target(type: Long): InputCard {
            val hit = own[type to key]
            if (hit != null) {
                if (hit.archived) dao.updateCard(hit.copy(archived = false))
                return hit
            }
            val copy = c.copy(id = 0, typeId = type)
            return copy.copy(id = dao.insertCard(copy)).also { own[type to key] = it }
        }
        // a field the user made for everything is copied to every platform in use
        if (key !in standard) accounts.map { it.typeId }.distinct().forEach { target(it) }
        values.filter { it.cardId == c.id && it.value != "0" }.groupBy { it.accountId }.forEach { (account, list) ->
            val type = typeOf[account] ?: return@forEach
            val card = target(type)
            if (values.none { it.accountId == account && it.cardId == card.id && it.value != "0" }) {
                dao.deleteValues(account, card.id)
                dao.insertValues(list.map { it.copy(id = 0, cardId = card.id) })
            }
        }
        dao.deleteValuesOfCard(c.id)
        dao.deleteCard(c.id)
    }
    return true
}

/** Platforms in use always have fields; once, ones that only had the old single "2FA" get the full suggestion. */
internal suspend fun AppVM.completeFields(firstTime: Boolean) {
    val cards = dao.cardsOnce().groupBy { it.typeId }
    val used = dao.accountsOnce().map { it.typeId }.toHashSet()
    dao.typesOnce().forEach { t ->
        val mine = cards[t.id].orEmpty()
        val bare = mine.size == 1 && mine[0].name.equals("2FA", true)
        if ((mine.isEmpty() && t.id in used) || (firstTime && (bare || mine.isEmpty()))) addSuggested(t.id, t.name)
    }
}

/* ---------- saved emails and numbers ---------- */

private fun contactKind(p: FilterPreset): String =
    runCatching { JSONObject(p.definition).let { if (it.optString("kind") == "contact") it.optString("type") else "" } }.getOrDefault("")

fun savedContacts(presets: List<FilterPreset>, phone: Boolean): List<Pair<Long, String>> {
    val want = if (phone) "phone" else "email"
    return presets.filter { contactKind(it) == want }.map { it.id to it.name }
}

/** Remembers new emails and numbers; ones already saved are skipped. Returns how many were new. */
internal suspend fun AppVM.rememberContacts(emails: Collection<String>, phones: Collection<String>): Int {
    val presets = dao.presetsOnce()
    var added = 0
    for (phone in listOf(false, true)) {
        val have = savedContacts(presets, phone).map { Contacts.key(it.second, phone) }.toHashSet()
        val def = JSONObject().put("kind", "contact").put("type", if (phone) "phone" else "email").toString()
        for (raw in if (phone) phones else emails) {
            val key = Contacts.key(raw, phone)
            val valid = if (phone) looksLikePhone(raw) else key.contains('@') && !key.contains(' ')
            if (valid && have.add(key)) { dao.insertPreset(FilterPreset(name = key, definition = def)); added++ }
        }
    }
    return added
}

fun AppVM.addContacts(text: String, phone: Boolean, done: (Int) -> Unit) {
    val items = text.split('\n', ',', ';').map { it.trim() }.filter { it.isNotEmpty() }
    viewModelScope.launch {
        var n = 0
        db.withTransaction { n = rememberContacts(if (phone) emptyList() else items, if (phone) items else emptyList()) }
        done(n)
    }
}

fun AppVM.removeContact(savedId: Long) {
    viewModelScope.launch { dao.presetsOnce().firstOrNull { it.id == savedId }?.let { dao.deletePreset(it) } }
}

/** One account per platform for the same email or number, skipping platforms it already has. */
fun AppVM.createOnPlatforms(contact: Contact, phone: Boolean, platforms: List<String>, done: (Int, Int) -> Unit) {
    val rows = platforms.map { p ->
        val extra = hashMapOf(PLATFORM_CARD to p)
        if (phone) extra[PHONE_CARD] = contact.value
        ImportRow(p, contact.value, extra = extra)
    }
    addRows(rows, "", "Add ${contact.value}", done)
}
