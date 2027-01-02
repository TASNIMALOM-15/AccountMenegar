package com.acm.app

/* Whole-vault analysis. Pure Kotlin, so it can be tested away from a phone. */

/** level: 2 = act now, 1 = should fix, 0 = tidy up */
class Issue(val key: String, val level: Int, val title: String, val why: String, val action: String, val ids: List<Long>)

object Audit {
    private const val SHARED_RECOVERY_LIMIT = 5

    fun run(recs: List<Rec>): List<Issue> {
        val out = ArrayList<Issue>()
        fun add(key: String, level: Int, title: String, why: String, action: String, list: List<Rec>) {
            if (list.isNotEmpty()) out.add(Issue(key, level, title, why, action, list.map { it.id }))
        }
        val logins = recs.filter { it.email.contains('@') }.map { it.email }.toHashSet()
        val recoveredBy = HashMap<String, Int>()
        recs.forEach { r -> r.recovery.forEach { recoveredBy[it] = (recoveredBy[it] ?: 0) + 1 } }
        val hubs = recoveredBy.filter { it.value >= SHARED_RECOVERY_LIMIT }.keys

        add("expired", 2, "Expired", "The expiry or renewal date has passed.", "Renew, then set the new date",
            recs.filter { (it.expiryIn ?: 1L) < 0 })
        add("due", 2, "Reminders due", "You asked to be reminded about these.", "Do the task, then clear the reminder",
            recs.filter { it.remindDue })
        add("locked", 2, "Locked or suspended", "You cannot use these until they are recovered.", "Recover the account",
            recs.filter { it.status == "Locked" || it.status == "Suspended" })
        add("critical_weak", 2, "Important but weak", "High priority accounts with a low security score.", "Turn on the missing protection",
            recs.filter { it.weak && (it.priority == "Critical" || it.priority == "High") })
        add("hub", 2, "Unprotected master emails", "These mailboxes recover many accounts but have no recovery of their own.", "Add recovery to the mailbox",
            recs.filter { it.email in hubs && it.recovery.isEmpty() && it.phones.isEmpty() })
        add("expiring", 1, "Expiring within 30 days", "Renew before access is lost.", "Renew",
            recs.filter { it.expiryIn.let { d -> d != null && d in 0..30 } })
        add("norecovery", 1, "No way to recover", "No recovery email or phone is recorded.", "Add recovery details",
            recs.filter { it.recovery.isEmpty() && it.phones.isEmpty() })
        add("self", 1, "Recovers to itself", "The recovery email is the same as the login, so it cannot help.", "Use a different recovery email",
            recs.filter { it.email.isNotEmpty() && it.email in it.recovery })
        add("outside", 1, "Recovery mailbox not tracked", "The recovery email is not the login of any account here.", "Add that mailbox as an account",
            recs.filter { r -> r.recovery.any { it !in logins } })
        add("weak", 1, "Weak security", "Less than half of the security checks are done.", "Complete the missing items",
            recs.filter { it.weak && it.priority != "Critical" && it.priority != "High" })
        add("duplicate", 1, "Duplicates", "Same platform and same login more than once.", "Merge them in Tools",
            recs.filter { it.duplicate })
        add("typo", 1, "Email looks mistyped", "A common domain typo, extra space or capital letter.", "Run Clean emails in Tools",
            recs.filter { Cleaner.email(it.a.email) != it.a.email || (it.a.email.contains('@') && !it.a.email.substringAfter('@').contains('.')) })
        add("nologin", 0, "No email or username", "You cannot tell how to sign in.", "Add the login",
            recs.filter { it.email.isEmpty() && it.x(USER_CARD).isEmpty() && it.phones.isEmpty() })
        add("stale", 0, "Not checked for 6 months", "Details may be out of date.", "Open, verify, mark reviewed",
            recs.filter { it.stale })
        add("cleanup", 0, "Waiting to be deleted", "Marked Delete later or Abandoned.", "Delete or restore them",
            recs.filter { it.status == "Delete later" || it.status == "Abandoned" })
        return out.sortedByDescending { it.level }
    }

    /**
     * 0..100 for the whole vault: each account loses points for its own worst problem level.
     * Tidy-up items barely count, urgent ones count fully.
     */
    fun score(recs: List<Rec>, issues: List<Issue>): Int {
        if (recs.isEmpty()) return 100
        val worst = HashMap<Long, Int>()
        issues.forEach { i -> i.ids.forEach { worst[it] = maxOf(worst[it] ?: 0, i.level) } }
        var lost = 0
        for (level in worst.values) lost += if (level == 2) 100 else if (level == 1) 50 else 10
        return (100 - lost / recs.size).coerceIn(0, 100)
    }
}

class Coverage(val platform: String, val accounts: Int, val have: List<String>, val missing: List<String>)

class Compare(val both: List<String>, val onlyA: List<String>, val onlyB: List<String>)

class Domain(val name: String, val emails: Int, val accounts: Int)

object Analysis {
    /** For each platform: which of your emails already have it, and which do not. */
    fun coverage(recs: List<Rec>): List<Coverage> {
        val emails = recs.filter { it.email.contains('@') }.map { it.email }.distinct().sorted()
        return recs.groupBy { it.platform.lowercase() }.values.map { g ->
            val have = g.map { it.email }.filter { it.contains('@') }.toHashSet()
            Coverage(g[0].platform, g.size, emails.filter { it in have }, emails.filter { it !in have })
        }.sortedByDescending { it.accounts }
    }

    fun compare(recs: List<Rec>, a: String, b: String): Compare {
        fun of(e: String) = recs.filter { it.email == e }.associate { it.platform.lowercase() to it.platform }
        val x = of(a)
        val y = of(b)
        return Compare(
            x.filterKeys { it in y }.values.sorted(),
            x.filterKeys { it !in y }.values.sorted(),
            y.filterKeys { it !in x }.values.sorted()
        )
    }

    fun domains(recs: List<Rec>): List<Domain> =
        recs.filter { it.domain.isNotEmpty() }.groupBy { it.domain }
            .map { (d, l) -> Domain(d, l.map { it.email }.distinct().size, l.size) }
            .sortedByDescending { it.accounts }

    /** Accounts added in each of the last [months] months, oldest first. */
    fun addedPerMonth(recs: List<Rec>, months: Int, now: Long): List<Pair<String, Int>> {
        val counts = recs.groupingBy { monthKey(it.a.createdAt) }.eachCount()
        val c = java.util.Calendar.getInstance()
        c.timeInMillis = now
        c.set(java.util.Calendar.DAY_OF_MONTH, 1)
        c.add(java.util.Calendar.MONTH, -(months - 1))
        return (0 until months).map {
            val k = monthKey(c.timeInMillis)
            c.add(java.util.Calendar.MONTH, 1)
            k to (counts[k] ?: 0)
        }
    }

    /** Recovery emails ranked by how many accounts they can unlock. */
    fun hubs(recs: List<Rec>): List<Pair<String, Int>> =
        tally(recs.flatMap { it.recovery }).map { it.first.lowercase() to it.second }

    /** Pairs of mailboxes that only recover each other: lose both and neither comes back. */
    fun loops(recs: List<Rec>): List<Pair<String, String>> {
        val by = HashMap<String, MutableSet<String>>()
        recs.filter { it.email.isNotEmpty() }.forEach { r -> by.getOrPut(r.email) { HashSet() }.addAll(r.recovery) }
        val out = ArrayList<Pair<String, String>>()
        by.forEach { (a, targets) ->
            targets.forEach { b -> if (a < b && by[b]?.contains(a) == true) out.add(a to b) }
        }
        return out.sortedBy { it.first }
    }

    /** Recovery emails that are not the login of any account. */
    fun untracked(recs: List<Rec>): List<Pair<String, Int>> {
        val logins = recs.map { it.email }.toHashSet()
        return hubs(recs).filter { it.first !in logins }
    }

    /** Values with counts, merged ignoring case, most used first. */
    fun tally(values: List<String>): List<Pair<String, Int>> =
        values.filter { it.isNotBlank() }.groupBy { it.trim().lowercase() }.values
            .map { it[0].trim() to it.size }.sortedByDescending { it.second }

    /** Replaces [old] with [new] (blank = remove) in a tag list, without creating repeats. */
    fun renameTag(tags: List<String>, old: String, new: String): List<String> =
        tags.mapNotNull { if (it.equals(old, true)) new.trim().removePrefix("#").ifEmpty { null } else it }
            .distinctBy { it.lowercase() }

    /** Text for the clipboard or a share sheet. mode: 0 emails, 1 logins, 2 full lines. */
    fun asText(recs: List<Rec>, mode: Int): String = when (mode) {
        0 -> recs.map { it.a.email.trim() }.filter { it.isNotEmpty() }.distinct().joinToString("\n")
        1 -> recs.joinToString("\n") { r -> r.a.email.ifEmpty { r.x(USER_CARD).ifEmpty { r.a.name } } }
        else -> recs.joinToString("\n") { r ->
            listOf(r.platform, r.a.name, r.a.email, r.x(USER_CARD), r.x(PHONE_CARD)).filter { it.isNotBlank() }.distinct().joinToString(" | ")
        }
    }
}
