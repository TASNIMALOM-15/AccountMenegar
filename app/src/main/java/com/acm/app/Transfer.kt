package com.acm.app

/* CSV/TSV import and export, pattern generation and data cleanup. Pure Kotlin. */

data class ImportRow(
    val name: String, val email: String = "", val purpose: String = "", val notes: String = "",
    val tags: List<String> = emptyList(), val extra: Map<Long, String> = emptyMap()
)

object Csv {
    fun parse(text: String): List<List<String>> {
        val s = text.removePrefix("\uFEFF")
        if (s.isBlank()) return emptyList()
        val first = s.lineSequence().first { it.isNotBlank() }
        val sep = if (first.count { it == '\t' } > 0) '\t' else if (first.count { it == ';' } > first.count { it == ',' }) ';' else ','
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var q = false
        var i = 0
        fun endCell() { row.add(cell.toString().trim()); cell.clear() }
        fun endRow() { endCell(); if (row.any { it.isNotEmpty() }) rows.add(row); row = ArrayList() }
        while (i < s.length) {
            val c = s[i]
            if (q) {
                if (c == '"') { if (i + 1 < s.length && s[i + 1] == '"') { cell.append('"'); i++ } else q = false }
                else cell.append(c)
            } else if (c == '"' && cell.isBlank()) { cell.clear(); q = true }
            else if (c == sep) endCell()
            else if (c == '\n') endRow()
            else if (c != '\r') cell.append(c)
            i++
        }
        endRow()
        return rows
    }

    private fun escape(v: String): String {
        // a leading = + - @ would be run as a formula by spreadsheet apps
        val safe = if (v.isNotEmpty() && v[0] in "=+-@") "'$v" else v
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun write(rows: List<List<String>>): String = rows.joinToString("\r\n") { r -> r.joinToString(",") { escape(it) } }

    private val HEADERS = mapOf(
        "name" to "name", "title" to "name", "account" to "name", "account name" to "name",
        "email" to "email", "e-mail" to "email", "mail" to "email",
        "username" to "user", "user" to "user", "login" to "user", "login_username" to "user",
        "url" to "url", "website" to "url", "login_uri" to "url", "web site" to "url",
        "purpose" to "purpose", "note" to "notes", "notes" to "notes", "comment" to "notes",
        "tags" to "tags", "tag" to "tags", "folder" to "folder", "group" to "folder", "grouping" to "folder",
        "platform" to "platform", "service" to "platform", "phone" to "phone", "mobile" to "phone",
        "status" to "status", "expiry" to "expiry", "expires" to "expiry", "cost" to "cost",
        "password" to "skip", "login_password" to "skip", "pass" to "skip", "login_totp" to "skip", "totpauth" to "skip"
    )

    class Parsed(val rows: List<ImportRow>, val skippedSecrets: Boolean)

    /** Understands header rows (including browser/password-manager exports) and bare "name, email, purpose, tags" lines. */
    fun read(text: String): Parsed {
        val t = parse(text)
        if (t.isEmpty()) return Parsed(emptyList(), false)
        val head = t[0].map { HEADERS[it.lowercase()] }
        val hasHead = head.count { it != null } >= 2 || (t[0].size == 1 && head[0] != null)
        var secrets = false
        val out = ArrayList<ImportRow>()
        for (r in if (hasHead) t.drop(1) else t) {
            val m = HashMap<String, String>()
            if (hasHead) head.forEachIndexed { i, k ->
                val v = r.getOrElse(i) { "" }
                if (k == "skip") { if (v.isNotEmpty()) secrets = true }
                else if (k != null && v.isNotEmpty() && m[k] == null) m[k] = v
            } else if (r.size == 1 && '@' in r[0]) {
                m["email"] = r[0]
            } else {
                m["name"] = r.getOrElse(0) { "" }
                m["email"] = r.getOrElse(1) { "" }
                m["purpose"] = r.getOrElse(2) { "" }
                m["tags"] = r.drop(3).filter { it.isNotEmpty() }.joinToString(",")
            }
            var email = m["email"].orEmpty()
            var user = m["user"].orEmpty()
            if (email.isEmpty() && '@' in user) { email = user; user = "" }
            val url = m["url"].orEmpty()
            var platform = m["platform"].orEmpty()
            if (platform.isEmpty() && url.isNotEmpty()) platform = Catalog.fromUrl(url)
            var name = m["name"].orEmpty()
            if (name.isEmpty()) name = platform.ifEmpty { if ('@' in email) email.substringBefore('@') else user }
            if (name.isEmpty()) continue
            if (platform.isEmpty()) platform = Catalog.exact(name) ?: ""
            val extra = HashMap<Long, String>()
            fun put(id: Long, v: String?) { if (!v.isNullOrEmpty()) extra[id] = v }
            put(PLATFORM_CARD, platform); put(USER_CARD, user); put(URL_CARD, url); put(FOLDER_CARD, m["folder"])
            put(PHONE_CARD, m["phone"]); put(EXPIRY_CARD, m["expiry"]); put(COST_CARD, m["cost"])
            put(STATUS_CARD, STATUSES.firstOrNull { it.equals(m["status"], true) })
            val tags = m["tags"].orEmpty().split(',', '|').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
            out.add(ImportRow(name, email, m["purpose"].orEmpty(), m["notes"].orEmpty(), tags, extra))
        }
        return Parsed(out, secrets)
    }

    fun export(recs: List<Rec>): String {
        val head = listOf("name", "platform", "type", "email", "username", "phone", "url", "purpose", "folder", "status",
            "priority", "expiry", "cost", "tags", "notes")
        return write(listOf(head) + recs.map { r ->
            listOf(r.a.name, r.platform, r.typeName, r.a.email, r.x(USER_CARD), r.x(PHONE_CARD), r.x(URL_CARD), r.a.purpose,
                r.folder, r.status, r.priority, r.x(EXPIRY_CARD), r.x(COST_CARD), r.tags.joinToString("|"), r.a.notes)
        })
    }
}

object Generate {
    /** {n} = running number, {nn}/{nnn}/{nnnn} = zero padded. */
    fun fill(pattern: String, n: Int): String = pattern
        .replace("{nnnn}", n.toString().padStart(4, '0')).replace("{nnn}", n.toString().padStart(3, '0'))
        .replace("{nn}", n.toString().padStart(2, '0')).replace("{n}", n.toString())

    fun series(name: String, email: String, start: Int, count: Int): List<Pair<String, String>> =
        (0 until count.coerceIn(0, 2000)).map { fill(name, start + it) to fill(email, start + it) }
}

object Cleaner {
    private val TYPOS = mapOf(
        "gmial.com" to "gmail.com", "gmai.com" to "gmail.com", "gamil.com" to "gmail.com", "gmail.co" to "gmail.com",
        "gnail.com" to "gmail.com", "gmail.con" to "gmail.com", "hotmial.com" to "hotmail.com", "hotmail.con" to "hotmail.com",
        "yaho.com" to "yahoo.com", "yahoo.con" to "yahoo.com", "outlok.com" to "outlook.com", "outlook.con" to "outlook.com"
    )

    fun email(e: String): String {
        val t = e.trim().replace(" ", "").lowercase()
        val at = t.lastIndexOf('@')
        if (at < 0) return e.trim()
        val d = t.substring(at + 1)
        return t.substring(0, at + 1) + (TYPOS[d] ?: d)
    }
}
