package com.acm.app

/* Derived, read-only view over all accounts. Pure Kotlin so it stays fast and testable. */

// Pseudo-card ids: extra attributes stored in field_values, so backup and undo cover them without a DB migration.
const val PLATFORM_CARD = -3L
const val FAV_CARD = -4L
const val FOLDER_CARD = -5L
const val STATUS_CARD = -6L
const val PRIORITY_CARD = -7L
const val EXPIRY_CARD = -8L
const val USER_CARD = -9L
const val PHONE_CARD = -10L
const val URL_CARD = -11L
const val COST_CARD = -12L
/** Time (ms) an account was moved to Trash. Trashed accounts are also archived. */
const val TRASH_CARD = -13L
const val REMIND_CARD = -14L
const val REMIND_NOTE_CARD = -15L

val STATUSES = listOf("Active", "Pending", "Locked", "Suspended", "Abandoned", "Delete later")
val PRIORITIES = listOf("Normal", "High", "Critical", "Low")

/** Types whose name says nothing about the platform; the account name is used instead. */
private val GENERIC_TYPES = setOf("other", "cloud storage", "banking", "gaming", "social", "email", "work", "shopping", "finance", "general")

class Rec(
    val a: Account, val typeName: String, val platform: String, val category: String,
    private val extra: Map<Long, List<String>>, val tags: List<String>,
    val health: Int?, val gaps: List<String>, val recovery: List<String>, val phones: List<String>,
    val expiryIn: Long?
) {
    val id: Long get() = a.id
    fun x(card: Long): String = extra[card]?.firstOrNull() ?: ""
    val fav: Boolean get() = x(FAV_CARD) == "1"
    val folder: String get() = x(FOLDER_CARD)
    val status: String get() = x(STATUS_CARD).ifEmpty { "Active" }
    val priority: String get() = x(PRIORITY_CARD).ifEmpty { "Normal" }
    val email: String = a.email.trim().lowercase()
    /** Lower-cased text of every non-sensitive value, for plain search. */
    var haystack: String = ""
    var duplicate: Boolean = false
    var stale: Boolean = false
    var remindIn: Long? = null
    val nameKey: String = a.name.trim().lowercase()
    val domain: String get() = email.substringAfter('@', "")
    val remindDue: Boolean get() = remindIn.let { it != null && it <= 0 }
    val remindNote: String get() = x(REMIND_NOTE_CARD)
    val weak: Boolean get() = health != null && health < 50
    val expiring: Boolean get() = expiryIn != null && expiryIn <= 30
}

/** Days since 1970-01-01 for a yyyy-MM-dd string, or null. */
fun epochDay(s: String): Long? {
    val p = s.trim().split("-")
    if (p.size != 3) return null
    val y = p[0].toIntOrNull() ?: return null
    val m = p[1].toIntOrNull() ?: return null
    val d = p[2].toIntOrNull() ?: return null
    if (y < 1970 || y > 2200 || m !in 1..12 || d !in 1..31) return null
    val yy = if (m <= 2) y - 1 else y
    val era = yy / 400
    val yoe = yy - era * 400
    val mp = (m + 9) % 12
    val doy = (153 * mp + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146097L + doe - 719468L
}

object Indexer {
    fun build(
        accounts: List<Account>, types: List<AccountType>, cards: List<InputCard>, values: List<FieldValue>,
        now: Long, staleDays: Int
    ): List<Rec> {
        val typeName = types.associate { it.id to it.name }
        val byCard = cards.associateBy { it.id }
        val byAcc = values.groupBy { it.accountId }
        val scored = HashMap<Long, List<InputCard>>()
        val recCards = cards.filter { !it.archived && it.name.contains("recovery", true) }
        val mailIds = recCards.filter { it.inputType == "EMAIL" || it.name.contains("mail", true) }.map { it.id }.toSet()
        val phoneIds = recCards.filter { it.name.contains("mobile", true) || it.name.contains("phone", true) || it.name.contains("number", true) }
            .map { it.id }.toSet()
        val today = epochDay(dateAfter(0, now)) ?: (now / 86_400_000L)
        val out = accounts.map { a ->
            val vals = byAcc[a.id].orEmpty().sortedBy { it.position }.groupBy({ it.cardId }, { it.value })
            val tn = typeName[a.typeId] ?: ""
            val platform = vals[PLATFORM_CARD]?.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: (if (tn.isBlank() || tn.lowercase() in GENERIC_TYPES) a.name else tn)
            val sc = scored.getOrPut(a.typeId) { cardsFor(a.typeId, cards).filter { it.scored } }
            val gaps = sc.filter { c ->
                val v = vals[c.id].orEmpty()
                if (c.inputType == "TOGGLE") !v.contains("1") else v.isEmpty()
            }.map { it.name }
            val recovery = mailIds.flatMap { vals[it].orEmpty() }.map { it.trim().lowercase() }.filter { it.contains('@') }.distinct()
            val phones = (phoneIds.flatMap { vals[it].orEmpty() } + vals[PHONE_CARD].orEmpty())
                .map { normalizePhone(it) }.filter { it.length >= 6 }.distinct()
            val expiry = vals[EXPIRY_CARD]?.firstOrNull()?.let { epochDay(it) }?.let { it - today }
            val r = Rec(a, tn, platform, Catalog.category(platform) ?: tn.ifBlank { "Other" }, vals,
                vals[TAG_CARD].orEmpty(), if (sc.isEmpty()) null else (sc.size - gaps.size) * 100 / sc.size,
                gaps, recovery, phones, expiry)
            val text = StringBuilder()
            text.append(a.name).append('\n').append(a.email).append('\n').append(a.purpose).append('\n')
                .append(a.notes).append('\n').append(platform).append('\n').append(tn)
            vals.forEach { (cid, v) ->
                if (cid != LINK_CARD && cid != FAV_CARD && cid != TRASH_CARD && byCard[cid]?.sensitive != true) v.forEach { text.append('\n').append(it) }
            }
            r.haystack = text.toString().lowercase()
            r.stale = now - lastTouch(a) > staleDays * 86_400_000L
            r.remindIn = vals[REMIND_CARD]?.firstOrNull()?.let { epochDay(it) }?.let { it - today }
            r
        }
        duplicates(out).forEach { g -> g.forEach { it.duplicate = true } }
        return out
    }

    /** Same platform and same login (email, else username, else account name). */
    fun duplicates(recs: List<Rec>): List<List<Rec>> =
        recs.groupBy { r ->
            val login = r.email.ifEmpty { r.x(USER_CARD).trim().lowercase() }
            val who = if (login.isEmpty()) "n:" + r.a.name.trim().lowercase() else "l:$login"
            r.platform.lowercase() + "|" + who
        }.values.filter { it.size > 1 }
}

fun normalizePhone(s: String): String {
    val d = s.filter { it.isDigit() }
    return if (d.length == 13 && d.startsWith("880")) "0" + d.substring(3) else d
}

/* ---------- Search: words, "phrases", key:value, is:flag, -negation ---------- */
object Search {
    fun tokens(q: String): List<String> {
        val out = ArrayList<String>()
        val b = StringBuilder()
        var quoted = false
        for (c in q) {
            if (c == '"') quoted = !quoted
            else if (c.isWhitespace() && !quoted) { if (b.isNotEmpty()) out.add(b.toString()); b.clear() }
            else b.append(c)
        }
        if (b.isNotEmpty()) out.add(b.toString())
        return out
    }

    fun filter(recs: List<Rec>, q: String): List<Rec> {
        val t = tokens(q.lowercase())
        if (t.isEmpty()) return recs
        return recs.filter { r ->
            t.all { raw ->
                val neg = raw.length > 1 && raw.startsWith("-")
                matches(r, if (neg) raw.substring(1) else raw) != neg
            }
        }
    }

    private fun matches(r: Rec, t: String): Boolean {
        val i = t.indexOf(':')
        if (i <= 0) return r.haystack.contains(t)
        val key = t.substring(0, i)
        val v = t.substring(i + 1)
        return when (key) {
            "name" -> r.a.name.lowercase().contains(v)
            "email" -> r.email.contains(v)
            "platform", "p" -> r.platform.lowercase().contains(v)
            "type" -> r.typeName.lowercase().contains(v)
            "cat", "category" -> r.category.lowercase().contains(v)
            "folder" -> r.folder.lowercase().contains(v)
            "tag" -> r.tags.any { it.lowercase().contains(v) }
            "status" -> r.status.lowercase().contains(v)
            "priority" -> r.priority.lowercase().contains(v)
            "purpose" -> r.a.purpose.lowercase().contains(v)
            "note" -> r.a.notes.lowercase().contains(v)
            "phone" -> r.phones.any { it.contains(v) }
            "recovery" -> r.recovery.any { it.contains(v) }
            "domain" -> r.domain.contains(v)
            "user" -> r.x(USER_CARD).lowercase().contains(v)
            "added" -> v.toLongOrNull().let { it != null && System.currentTimeMillis() - r.a.createdAt <= it * 86_400_000L }
            "has" -> when (v) {
                "notes" -> r.a.notes.isNotBlank()
                "phone" -> r.phones.isNotEmpty()
                "email" -> r.email.isNotEmpty()
                "tag" -> r.tags.isNotEmpty()
                "folder" -> r.folder.isNotEmpty()
                "link" -> r.x(LINK_CARD).isNotEmpty()
                "expiry" -> r.expiryIn != null
                "reminder" -> r.remindIn != null
                else -> false
            }
            "is" -> when (v) {
                "fav" -> r.fav
                "weak" -> r.weak
                "stale" -> r.stale
                "dup", "duplicate" -> r.duplicate
                "expiring" -> r.expiring
                "noemail" -> r.email.isEmpty()
                "norecovery" -> r.recovery.isEmpty() && r.phones.isEmpty()
                "critical" -> r.priority == "Critical"
                "due" -> r.remindDue
                "locked" -> r.status == "Locked" || r.status == "Suspended"
                "active" -> r.status == "Active"
                "used" -> r.a.useCount > 0
                else -> false
            }
            else -> r.haystack.contains(t)
        }
    }
}

val SORTS = listOf("Recently updated", "Name A-Z", "Name Z-A", "Newest", "Oldest", "Most used", "Weakest first", "Expiring first", "Priority", "Recently opened", "Email A-Z")
val GROUPS = listOf("No grouping", "Platform", "Category", "Type", "Email", "Folder", "Status", "Letter", "Email domain", "Health", "Month added")

fun sortRecs(l: List<Rec>, mode: Int): List<Rec> = when (mode) {
    1 -> l.sortedBy { it.nameKey }
    2 -> l.sortedByDescending { it.nameKey }
    3 -> l.sortedByDescending { it.a.createdAt }
    4 -> l.sortedBy { it.a.createdAt }
    5 -> l.sortedByDescending { it.a.useCount }
    6 -> l.sortedBy { it.health ?: 101 }
    7 -> l.sortedBy { it.expiryIn ?: Long.MAX_VALUE }
    8 -> l.sortedBy { listOf("Critical", "High", "Normal", "Low").indexOf(it.priority) }
    9 -> l.sortedByDescending { it.a.lastUsedAt }
    10 -> l.sortedBy { it.email.ifEmpty { "\uFFFF" } }
    else -> l.sortedByDescending { it.a.updatedAt }
}

fun groupKey(r: Rec, mode: Int): String = when (mode) {
    1 -> r.platform
    2 -> r.category
    3 -> r.typeName
    4 -> r.email.ifEmpty { "No email" }
    5 -> r.folder.ifEmpty { "No folder" }
    6 -> r.status
    7 -> r.a.name.trim().take(1).uppercase().ifEmpty { "#" }
    8 -> r.domain.ifEmpty { "No email" }
    9 -> r.health.let { if (it == null) "Not scored" else if (it < 50) "Weak" else if (it < 100) "Needs work" else "Strong" }
    10 -> monthKey(r.a.createdAt)
    else -> ""
}

/** Groups keep the incoming sort order inside; keys are case-insensitive. */
fun groupRecs(l: List<Rec>, mode: Int): List<Pair<String, List<Rec>>> {
    if (mode == 0) return listOf("" to l)
    val groups = l.groupBy { groupKey(it, mode).lowercase() }.values.map { groupKey(it[0], mode) to it }
    return when (mode) {
        7 -> groups.sortedBy { it.first }
        10 -> groups.sortedByDescending { it.first }
        else -> groups.sortedByDescending { it.second.size }
    }
}

/** "2026-03" in the device's time zone. */
fun monthKey(ms: Long): String {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = ms
    return "%04d-%02d".format(java.util.Locale.US, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1)
}

/** yyyy-MM-dd for "today plus [days]" in the device's time zone. */
fun dateAfter(days: Int, now: Long = System.currentTimeMillis()): String {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = now
    c.add(java.util.Calendar.DAY_OF_MONTH, days)
    return "%04d-%02d-%02d".format(java.util.Locale.US, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
}

/* ---------- Cross management ---------- */
class Identity(val email: String, val logins: List<Rec>, val recoveryFor: List<Rec>) {
    val platforms: Int get() = logins.map { it.platform.lowercase() }.distinct().size
}

object Cross {
    fun identities(recs: List<Rec>): List<Identity> {
        val logins = recs.filter { it.email.contains('@') }.groupBy { it.email }
        val rec = HashMap<String, MutableList<Rec>>()
        recs.forEach { r -> r.recovery.forEach { rec.getOrPut(it) { ArrayList() }.add(r) } }
        return (logins.keys + rec.keys).map { Identity(it, logins[it].orEmpty(), rec[it].orEmpty()) }
            .sortedByDescending { it.logins.size + it.recoveryFor.size }
    }

    /** Every account that is exposed if [email] is lost, following recovery chains. Value = chain depth. */
    fun impact(recs: List<Rec>, email: String): List<Pair<Rec, Int>> {
        val logins = recs.filter { it.email.isNotEmpty() }.groupBy { it.email }
        val rec = HashMap<String, MutableList<Rec>>()
        recs.forEach { r -> r.recovery.forEach { rec.getOrPut(it) { ArrayList() }.add(r) } }
        val hit = LinkedHashMap<Long, Pair<Rec, Int>>()
        val seen = hashSetOf(email.lowercase())
        var frontier = listOf(email.lowercase())
        var depth = 1
        while (frontier.isNotEmpty()) {
            val next = ArrayList<String>()
            frontier.forEach { e ->
                (logins[e].orEmpty() + rec[e].orEmpty()).forEach { r ->
                    if (r.id !in hit) hit[r.id] = r to depth
                    // losing the recovery address exposes that mailbox, and everything signed up with it
                    if (e in r.recovery && r.email.isNotEmpty() && seen.add(r.email)) next.add(r.email)
                }
            }
            frontier = next
            depth++
        }
        return hit.values.toList()
    }

    fun phones(recs: List<Rec>): List<Pair<String, List<Rec>>> {
        val m = HashMap<String, MutableList<Rec>>()
        recs.forEach { r -> r.phones.forEach { m.getOrPut(it) { ArrayList() }.add(r) } }
        return m.entries.map { it.key to it.value.toList() }.sortedByDescending { it.second.size }
    }

    /** Emails that have an account on [has] but none on [missing]. */
    fun gaps(recs: List<Rec>, has: String, missing: String): List<String> {
        val a = recs.filter { it.platform.equals(has, true) && it.email.isNotEmpty() }.map { it.email }.distinct()
        val b = recs.filter { it.platform.equals(missing, true) }.map { it.email }.toHashSet()
        return a.filter { it !in b }.sorted()
    }
}
