package com.acm.app

import org.json.JSONArray
import org.json.JSONObject

data class BackupData(val types: List<AccountType>, val cards: List<InputCard>, val accounts: List<Account>,
                      val values: List<FieldValue>, val presets: List<FilterPreset>)

object Backup {
    private fun JSONArray.objs() = (0 until length()).map { getJSONObject(it) }

    fun encode(t: List<AccountType>, c: List<InputCard>, a: List<Account>, v: List<FieldValue>, p: List<FilterPreset>): String =
        JSONObject().put("app", "accora").put("v", 1)
            .put("types", JSONArray(t.map { JSONObject().put("id", it.id).put("name", it.name).put("sort", it.sortOrder).put("arch", it.archived) }))
            .put("cards", JSONArray(c.map {
                JSONObject().put("id", it.id).put("typeId", it.typeId).put("name", it.name).put("type", it.inputType)
                    .put("def", it.defaultValue).put("req", it.required).put("multi", it.multiple).put("opts", it.options)
                    .put("filt", it.filterable).put("sens", it.sensitive).put("sort", it.sortOrder).put("arch", it.archived).put("scored", it.scored)
            }))
            .put("accounts", JSONArray(a.map {
                JSONObject().put("id", it.id).put("typeId", it.typeId).put("name", it.name).put("email", it.email)
                    .put("purpose", it.purpose).put("notes", it.notes).put("created", it.createdAt).put("updated", it.updatedAt)
                    .put("arch", it.archived).put("use", it.useCount).put("last", it.lastUsedAt).put("reviewed", it.reviewedAt)
            }))
            .put("values", JSONArray(v.map { JSONObject().put("id", it.id).put("a", it.accountId).put("c", it.cardId).put("v", it.value).put("p", it.position) }))
            .put("presets", JSONArray(p.map { JSONObject().put("id", it.id).put("name", it.name).put("def", it.definition) }))
            .toString()

    fun decode(s: String): BackupData {
        val j = JSONObject(s)
        require(j.optString("app") == "accora") { "Not an Accora backup" }
        return BackupData(
            j.getJSONArray("types").objs().map { AccountType(it.getLong("id"), it.getString("name"), it.optInt("sort"), it.optBoolean("arch")) },
            j.getJSONArray("cards").objs().map {
                InputCard(id = it.getLong("id"), typeId = it.getLong("typeId"), name = it.getString("name"), inputType = it.getString("type"),
                    defaultValue = it.optString("def"), required = it.optBoolean("req"), multiple = it.optBoolean("multi"),
                    options = it.optString("opts"), filterable = it.optBoolean("filt", true), sensitive = it.optBoolean("sens"),
                    sortOrder = it.optInt("sort"), archived = it.optBoolean("arch"), scored = it.optBoolean("scored"))
            },
            j.getJSONArray("accounts").objs().map {
                Account(id = it.getLong("id"), typeId = it.getLong("typeId"), name = it.getString("name"), email = it.optString("email"),
                    purpose = it.optString("purpose"), notes = it.optString("notes"), createdAt = it.getLong("created"),
                    updatedAt = it.getLong("updated"), archived = it.optBoolean("arch"), useCount = it.optInt("use"), lastUsedAt = it.optLong("last"), reviewedAt = it.optLong("reviewed"))
            },
            j.getJSONArray("values").objs().map { FieldValue(it.getLong("id"), it.getLong("a"), it.getLong("c"), it.getString("v"), it.optInt("p")) },
            j.getJSONArray("presets").objs().map { FilterPreset(it.getLong("id"), it.getString("name"), it.getString("def")) }
        )
    }
}
