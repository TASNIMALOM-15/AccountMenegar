package com.acm.app

import org.json.JSONArray
import org.json.JSONObject

/** field: "type" | "name" | "email" | "purpose" | "card:<cardId>"; op: on off missing has is contains gt lt */
data class Cond(val field: String, val op: String, val value: String = "")

val OP_LABEL = mapOf("on" to "is On", "off" to "is Off", "missing" to "is missing", "has" to "has value",
    "is" to "=", "contains" to "contains", "gt" to ">", "lt" to "<")

const val TAG_CARD = -1L   // pseudo-card id: account tags (stored in field_values)
const val LINK_CARD = -2L  // pseudo-card id: linked account ids

fun isScoreName(n: String): Boolean {
    val s = n.lowercase()
    return listOf("2fa", "two-factor", "two factor", "authenticator", "backup", "recovery", "hint", "passkey", "security key").any { it in s }
}

fun lastTouch(a: Account) = maxOf(a.reviewedAt, a.updatedAt, a.createdAt)

/** Returns (score 0-100, names of missing items) or null if the type has no scored cards. */
fun health(a: Account, cards: Map<Long, InputCard>, vals: Map<Pair<Long, Long>, List<String>>): Pair<Int, List<String>>? {
    val sc = cardsFor(a.typeId, cards.values).filter { it.scored }
    if (sc.isEmpty()) return null
    val gaps = sc.filter { c ->
        val v = vals[a.id to c.id].orEmpty()
        if (c.inputType == "TOGGLE") !v.contains("1") else v.isEmpty()
    }.map { it.name }
    return ((sc.size - gaps.size) * 100 / sc.size) to gaps
}

fun appendTag(cur: String, t: String): String { val c = cur.trim().trimEnd(',').trim(); return if (c.isEmpty()) t else "$c, $t" }

object FilterEngine {
    fun matches(a: Account, conds: List<Cond>, all: Boolean, cards: Map<Long, InputCard>,
                vals: Map<Pair<Long, Long>, List<String>>): Boolean {
        if (conds.isEmpty()) return true
        val r = conds.map { test(a, it, cards, vals) }
        return if (all) r.all { it } else r.any { it }
    }

    private fun test(a: Account, c: Cond, cards: Map<Long, InputCard>, vals: Map<Pair<Long, Long>, List<String>>): Boolean =
        when {
            c.field == "type" -> a.typeId.toString() == c.value
            c.field == "name" -> text(a.name, c)
            c.field == "email" -> text(a.email, c)
            c.field == "purpose" -> text(a.purpose, c)
            c.field == "platform" || c.field == "folder" || c.field == "status" -> {
                val cid = when (c.field) { "platform" -> PLATFORM_CARD; "folder" -> FOLDER_CARD; else -> STATUS_CARD }
                var s = vals[a.id to cid]?.firstOrNull() ?: ""
                if (s.isEmpty() && c.field == "status") s = "Active"
                text(s, c)
            }
            c.field == "tag" -> {
                val vs = vals[a.id to TAG_CARD] ?: emptyList()
                when (c.op) {
                    "has" -> vs.isNotEmpty(); "missing" -> vs.isEmpty()
                    "is" -> vs.any { it.equals(c.value, true) }; "contains" -> vs.any { it.contains(c.value, true) }
                    else -> false
                }
            }
            c.field == "score" -> {
                val s = health(a, cards, vals)?.first; val n = c.value.toIntOrNull()
                if (s == null || n == null) false else if (c.op == "lt") s < n else if (c.op == "gt") s > n else false
            }
            c.field == "stale" -> { val n = c.value.toLongOrNull(); n != null && System.currentTimeMillis() - lastTouch(a) > n * 86_400_000L }
            c.field.startsWith("card:") -> {
                val card = cards[c.field.substring(5).toLongOrNull()]
                if (card == null || (card.typeId != a.typeId && card.typeId != COMMON_TYPE)) false else {
                    val vs = vals[a.id to card.id] ?: emptyList()
                    val n = c.value.toDoubleOrNull()
                    when (c.op) {
                        "on" -> vs.any { it == "1" }
                        "off" -> vs.none { it == "1" }
                        "missing" -> vs.isEmpty()
                        "has" -> vs.isNotEmpty()
                        "is" -> vs.any { it.equals(c.value, true) }
                        "contains" -> vs.any { it.contains(c.value, true) }
                        "gt" -> n != null && vs.any { (it.toDoubleOrNull() ?: Double.NaN) > n }
                        "lt" -> n != null && vs.any { (it.toDoubleOrNull() ?: Double.NaN) < n }
                        else -> false
                    }
                }
            }
            else -> false
        }

    private fun text(s: String, c: Cond) = when (c.op) {
        "has" -> s.isNotBlank(); "missing" -> s.isBlank()
        "is" -> s.equals(c.value, true); "contains" -> s.contains(c.value, true)
        else -> false
    }
}

object FilterCodec {
    fun encode(l: List<Cond>, all: Boolean): String = JSONObject().put("all", all).put("c", JSONArray().apply {
        l.forEach { put(JSONObject().put("f", it.field).put("o", it.op).put("v", it.value)) }
    }).toString()

    fun decode(s: String): Pair<List<Cond>, Boolean> {
        val j = JSONObject(s); val a = j.getJSONArray("c")
        return (0 until a.length()).map { a.getJSONObject(it).let { o -> Cond(o.getString("f"), o.getString("o"), o.getString("v")) } } to j.getBoolean("all")
    }
}
