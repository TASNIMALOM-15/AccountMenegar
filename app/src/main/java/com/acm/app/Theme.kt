package com.acm.app

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class Prefs private constructor(c: Context) {
    private val sp = c.getSharedPreferences("accora", Context.MODE_PRIVATE)

    private var modeState by mutableIntStateOf(sp.getInt("mode", 0))
    val mode: Int get() = modeState

    private var accentState by mutableIntStateOf(sp.getInt("accent", 0))
    val accent: Int get() = accentState

    private var fontState by mutableIntStateOf(sp.getInt("font", 0))
    val font: Int get() = fontState

    private var lockState by mutableStateOf(sp.getBoolean("lock", false))
    val lock: Boolean get() = lockState

    private var secureState by mutableStateOf(sp.getBoolean("secure", false))
    val secure: Boolean get() = secureState

    private var startAddState by mutableStateOf(sp.getBoolean("startAdd", false))
    val startAdd: Boolean get() = startAddState

    private var quickAutoState by mutableStateOf(sp.getBoolean("quickAuto", true))
    val quickAuto: Boolean get() = quickAutoState

    val quick = mutableStateListOf<Long>().apply {
        addAll((sp.getString("quick", "") ?: "").split(",").mapNotNull { it.toLongOrNull() })
    }

    val icons = mutableStateMapOf<Long, String>().apply {
        (sp.getString("icons", "") ?: "").split(";").forEach { e ->
            val q = e.split(":")
            if (q.size == 2) q[0].toLongOrNull()?.let { put(it, q[1]) }
        }
    }

    private var reviewMonthsState by mutableIntStateOf(sp.getInt("reviewMonths", 0))
    val reviewMonths: Int get() = reviewMonthsState

    private var backupFreqState by mutableIntStateOf(sp.getInt("backupFreq", 0))
    val backupFreq: Int get() = backupFreqState

    private var backupUriState by mutableStateOf(sp.getString("backupUri", "") ?: "")
    val backupUri: String get() = backupUriState

    private var lastBackupState by mutableLongStateOf(sp.getLong("lastBackup", 0L))
    val lastBackup: Long get() = lastBackupState

    private var lastNotifyState by mutableLongStateOf(sp.getLong("lastNotify", 0L))
    val lastNotify: Long get() = lastNotifyState

    fun setReviewMonths(v: Int) {
        reviewMonthsState = v
        sp.edit().putInt("reviewMonths", v).apply()
    }

    fun setBackupFreq(v: Int) {
        backupFreqState = v
        sp.edit().putInt("backupFreq", v).apply()
    }

    fun setBackupUri(v: String) {
        backupUriState = v
        sp.edit().putString("backupUri", v).apply()
    }

    fun setLastBackup(v: Long) {
        lastBackupState = v
        sp.edit().putLong("lastBackup", v).apply()
    }

    fun setLastNotify(v: Long) {
        lastNotifyState = v
        sp.edit().putLong("lastNotify", v).apply()
    }

    fun setQuickAuto(v: Boolean) {
        quickAutoState = v
        sp.edit().putBoolean("quickAuto", v).apply()
    }

    fun setQuick(l: List<Long>) {
        quick.clear()
        quick.addAll(l)
        sp.edit().putString("quick", l.joinToString(",")).apply()
    }

    fun setIcon(id: Long, key: String?) {
        if (key == null) icons.remove(id) else icons[id] = key
        sp.edit().putString("icons", icons.entries.joinToString(";") { "${it.key}:${it.value}" }).apply()
    }

    fun setMode(v: Int) {
        modeState = v
        sp.edit().putInt("mode", v).apply()
    }

    fun setAccent(v: Int) {
        accentState = v
        sp.edit().putInt("accent", v).apply()
    }

    fun setFont(v: Int) {
        fontState = v
        sp.edit().putInt("font", v).apply()
    }

    fun setLock(v: Boolean) {
        lockState = v
        sp.edit().putBoolean("lock", v).apply()
    }

    fun setSecure(v: Boolean) {
        secureState = v
        sp.edit().putBoolean("secure", v).apply()
    }

    fun setStartAdd(v: Boolean) {
        startAddState = v
        sp.edit().putBoolean("startAdd", v).apply()
    }

    companion object {
        @Volatile private var inst: Prefs? = null

        fun get(c: Context): Prefs =
            inst ?: synchronized(this) {
                inst ?: Prefs(c.applicationContext).also { inst = it }
            }
    }
}
