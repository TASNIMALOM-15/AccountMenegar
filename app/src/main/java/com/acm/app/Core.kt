package com.acm.app

/* Rules shared by the screens and the database code. Pure Kotlin, tested off-device. */

/** Fields that apply to every platform are stored with this type id. */
const val COMMON_TYPE = 0L

/** The active fields of one platform: its own, plus common ones it does not already define. */
fun cardsFor(typeId: Long, cards: Collection<InputCard>): List<InputCard> {
    val own = cards.filter { it.typeId == typeId && typeId != COMMON_TYPE }
    val names = own.map { it.name.lowercase() }.toHashSet()
    val common = cards.filter { it.typeId == COMMON_TYPE && it.name.lowercase() !in names }
    return (own.filter { !it.archived }.sortedBy { it.sortOrder }) + common.filter { !it.archived }.sortedBy { it.sortOrder }
}

fun looksLikePhone(s: String): Boolean =
    s.isNotBlank() && s.all { it.isDigit() || it in "+-() " } && s.count { it.isDigit() } >= 6

/** The mailbox account behind [email], which new logins using that email are linked to. */
fun linkTarget(recs: List<Rec>, email: String, chosen: List<String>): Rec? {
    val key = email.trim().lowercase()
    if (!key.contains('@')) return null
    val mail = listOf("google", "gmail", "microsoft", "outlook", "yahoo", "proton", "protonmail", "icloud", "apple", "zoho", "yandex")
    val skip = chosen.map { it.lowercase() }.toHashSet()
    return recs.firstOrNull { it.email == key && it.platform.lowercase() in mail && it.platform.lowercase() !in skip }
}

/** One email address or phone number and everything that depends on it. */
class Contact(val value: String, val savedId: Long?, val logins: List<Rec>, val recovery: List<Rec>) {
    val platforms: List<String> get() = logins.map { it.platform }.distinctBy { it.lowercase() }.sorted()
    val uses: Int get() = (logins + recovery).distinctBy { it.id }.size
}

object Contacts {
    fun key(value: String, phone: Boolean): String = if (phone) normalizePhone(value) else value.trim().lowercase()

    /** Saved entries merged with every email or number already used by an account, busiest first. */
    fun build(recs: List<Rec>, saved: List<Pair<Long, String>>, phone: Boolean): List<Contact> {
        val logins = HashMap<String, MutableList<Rec>>()
        val recovery = HashMap<String, MutableList<Rec>>()
        recs.forEach { r ->
            if (phone) {
                val login = if (looksLikePhone(r.a.email)) normalizePhone(r.a.email) else ""
                if (login.isNotEmpty()) logins.getOrPut(login) { ArrayList() }.add(r)
                r.phones.filter { it != login }.forEach { recovery.getOrPut(it) { ArrayList() }.add(r) }
            } else {
                if (r.email.contains('@')) logins.getOrPut(r.email) { ArrayList() }.add(r)
                r.recovery.forEach { recovery.getOrPut(it) { ArrayList() }.add(r) }
            }
        }
        val ids = saved.associate { key(it.second, phone) to it.first }
        return (logins.keys + recovery.keys + ids.keys).filter { it.isNotEmpty() }
            .map { Contact(it, ids[it], logins[it].orEmpty(), recovery[it].orEmpty()) }
            .sortedWith(compareByDescending<Contact> { it.uses }.thenBy { it.value })
    }
}

/*
 * Reverting one old change without throwing away anything done after it: only the parts that change
 * touched are put back, and only if nobody has edited them since.
 */
object Revert {
    class Result(val account: Account, val values: List<FieldValue>, val changed: Boolean, val conflicts: Int)

    private fun <T> pick(before: T, after: T, now: T, conflict: () -> Unit): T {
        if (before == after || now == before) return now
        if (now == after) return before
        conflict()
        return now
    }

    fun edit(before: AccState, after: AccState, now: AccState): Result? {
        val b = before.account ?: return null
        val a = after.account ?: return null
        val n = now.account ?: return null
        var conflicts = 0
        val bad = { conflicts++; Unit }
        val account = n.copy(
            typeId = pick(b.typeId, a.typeId, n.typeId, bad), name = pick(b.name, a.name, n.name, bad),
            email = pick(b.email, a.email, n.email, bad), purpose = pick(b.purpose, a.purpose, n.purpose, bad),
            notes = pick(b.notes, a.notes, n.notes, bad), archived = pick(b.archived, a.archived, n.archived, bad),
            reviewedAt = pick(b.reviewedAt, a.reviewedAt, n.reviewedAt, bad)
        )
        fun lists(s: AccState) = s.values.sortedBy { it.position }.groupBy({ it.cardId }, { it.value })
        val bv = lists(before)
        val av = lists(after)
        val nv = lists(now)
        val result = LinkedHashMap<Long, List<String>>()
        (nv.keys + bv.keys + av.keys).forEach { card ->
            val x = bv[card].orEmpty()
            val y = av[card].orEmpty()
            val z = nv[card].orEmpty()
            result[card] = if ((card == TAG_CARD || card == LINK_CARD) && x != y && z != y) {
                // lists can be reverted item by item: drop what was added, bring back what was removed
                (z.filter { it !in (y - x.toSet()) } + (x - y.toSet())).distinct()
            } else pick(x, y, z, bad)
        }
        val values = result.flatMap { (card, l) ->
            l.mapIndexed { i, v -> FieldValue(accountId = n.id, cardId = card, value = v, position = i) }
        }
        val changed = account != n || result.filterValues { it.isNotEmpty() } != nv
        return Result(account, values, changed, conflicts)
    }
}

/* Every platform has its own list of fields. These are only the starting suggestions; each list can be edited. */

class FieldSpec(val name: String, val type: String = "TEXT", val multiple: Boolean = false, val sensitive: Boolean = false)

object Fields {
    private val all = listOf(
        FieldSpec("2FA", "TOGGLE"), FieldSpec("Authenticator", "TOGGLE"), FieldSpec("Backup Code", "TOGGLE"),
        FieldSpec("Recovery Email", "EMAIL", true), FieldSpec("Recovery Mobile", "TEXT", true), FieldSpec("Password Hint"),
        FieldSpec("PIN Hint"), FieldSpec("Security Question"), FieldSpec("Account Number"), FieldSpec("Player ID"),
        FieldSpec("API Key", sensitive = true), FieldSpec("PUK Code", sensitive = true), FieldSpec("Plan"),
        FieldSpec("Free Storage (GB)", "NUMBER"), FieldSpec("Registration Number"), FieldSpec("Auto Forwarding", "TOGGLE")
    )
    val library: List<FieldSpec> get() = all

    fun suggested(category: String?): List<FieldSpec> {
        val names = when (category) {
            "Email", "Company" -> "2FA,Authenticator,Backup Code,Recovery Email,Recovery Mobile,Password Hint"
            "Social" -> "2FA,Backup Code,Recovery Email,Recovery Mobile"
            "Chat" -> "2FA,PIN Hint,Recovery Email"
            "Finance" -> "Account Number,PIN Hint,Recovery Mobile"
            "Cloud" -> "2FA,Recovery Email,Free Storage (GB)"
            "AI" -> "Plan,2FA"
            "Developer" -> "2FA,Backup Code,API Key"
            "Gaming" -> "Player ID,2FA,Recovery Email"
            "Video & music" -> "Plan,Password Hint"
            "Telecom" -> "PIN Hint,PUK Code"
            "Government" -> "Registration Number,Recovery Mobile"
            "Security & VPN" -> "Plan,2FA,Backup Code"
            "Hosting & domain" -> "2FA,Backup Code,Recovery Email"
            "Work" -> "2FA,Recovery Email"
            "Shopping" -> "Recovery Mobile,Password Hint"
            else -> "Password Hint,Recovery Email"
        }.split(",")
        return names.map { n -> all.first { it.name == n } }
    }
}

/** The stored text after tapping [option] in a dropdown or multi-select. */
fun toggleChoice(type: String, current: String, option: String): String {
    val picked = current.split(",").filter { it.isNotEmpty() }
    return if (type == "MULTI") (if (option in picked) picked - option else picked + option).joinToString(",")
    else if (option in picked) "" else option
}

/** What a platform is logged in with. */
class LoginWays(val email: Boolean, val phone: Boolean, val user: Boolean)

fun defaultLogin(platform: String, category: String?): LoginWays {
    val name = platform.lowercase()
    val phoneOnly = listOf("whatsapp", "whatsapp business", "telegram", "imo", "signal", "viber", "bkash", "nagad", "rocket",
        "upay", "tap", "surecash", "cellfin", "nexuspay", "mygp")
    return when {
        name in phoneOnly || category == "Telecom" -> LoginWays(false, true, false)
        name == "gmail" || category == "Email" -> LoginWays(true, false, false)
        else -> LoginWays(true, true, true)
    }
}

/** An example of what belongs in a field, so an empty box explains itself. */
fun fieldExample(name: String, type: String): String {
    val n = name.lowercase()
    return when {
        "recovery" in n && (type == "EMAIL" || "mail" in n) -> "backup@gmail.com"
        "recovery" in n -> "01712345678"
        "pin" in n && "hint" in n -> "the year I started school"
        "hint" in n -> "my first pet's name"
        "question" in n -> "First school? - Model School"
        "account number" in n -> "1234567890"
        "player" in n -> "5123456789"
        "api" in n -> "sk-1a2b3c..."
        "puk" in n -> "12345678"
        "plan" in n -> "Premium, monthly"
        "storage" in n -> "15"
        "registration" in n -> "REG-2027-00123"
        type == "NUMBER" -> "25"
        type == "EMAIL" -> "name@gmail.com"
        type == "URL" -> "example.com/login"
        type == "DATE" -> "2027-12-31"
        type == "LONGTEXT" -> "Any notes, on several lines"
        else -> "any short text"
    }
}
