package com.acm.app

import org.json.JSONArray
import org.json.JSONObject

/*
 * Saved views and work queues live in the filter_presets table (so backups carry them and no
 * database migration is needed). A "kind" key tells them apart from advanced-filter presets.
 */

class Task(val id: Long, val name: String, val note: String, val ids: List<Long>, val done: Set<Long>, val skipped: Set<Long>)

class SavedView(val id: Long, val name: String, val query: String, val sort: Int, val group: Int)

object Meta {
    private fun parse(p: FilterPreset): JSONObject? = runCatching { JSONObject(p.definition) }.getOrNull()

    fun kind(p: FilterPreset): String = parse(p)?.optString("kind").orEmpty()

    private fun longs(a: JSONArray?): List<Long> = if (a == null) emptyList() else (0 until a.length()).map { a.getLong(it) }

    fun task(p: FilterPreset): Task? {
        val j = parse(p) ?: return null
        if (j.optString("kind") != "task") return null
        return Task(p.id, p.name, j.optString("note"), longs(j.optJSONArray("ids")),
            longs(j.optJSONArray("done")).toHashSet(), longs(j.optJSONArray("skip")).toHashSet())
    }

    fun encodeTask(note: String, ids: List<Long>, done: Collection<Long>, skipped: Collection<Long>): String =
        JSONObject().put("kind", "task").put("note", note).put("ids", JSONArray(ids))
            .put("done", JSONArray(done.toList())).put("skip", JSONArray(skipped.toList())).toString()

    fun view(p: FilterPreset): SavedView? {
        val j = parse(p) ?: return null
        if (j.optString("kind") != "view") return null
        return SavedView(p.id, p.name, j.optString("q"), j.optInt("sort"), j.optInt("group"))
    }

    fun encodeView(query: String, sort: Int, group: Int): String =
        JSONObject().put("kind", "view").put("q", query).put("sort", sort).put("group", group).toString()
}
