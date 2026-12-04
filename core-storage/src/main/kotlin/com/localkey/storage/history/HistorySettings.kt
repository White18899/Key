package com.localkey.storage.history

import android.content.Context
import android.content.SharedPreferences

interface HistorySettings {
    fun isTypeEnabled(type: HistoryEntryType): Boolean
    fun setTypeEnabled(type: HistoryEntryType, enabled: Boolean)
    fun getTtlMs(type: HistoryEntryType): Long
    fun setTtlMs(type: HistoryEntryType, ttlMs: Long)
    fun isNgramLearningEnabled(): Boolean
    fun setNgramLearningEnabled(enabled: Boolean)
}

class InMemoryHistorySettings : HistorySettings {
    private val enabledMap = mutableMapOf<HistoryEntryType, Boolean>()
    private val ttlMap = mutableMapOf<HistoryEntryType, Long>()
    private var ngramEnabled = true

    override fun isTypeEnabled(type: HistoryEntryType): Boolean =
        enabledMap[type] ?: type.defaultEnabled

    override fun setTypeEnabled(type: HistoryEntryType, enabled: Boolean) {
        enabledMap[type] = enabled
    }

    override fun getTtlMs(type: HistoryEntryType): Long =
        ttlMap[type] ?: type.defaultTtlMs

    override fun setTtlMs(type: HistoryEntryType, ttlMs: Long) {
        ttlMap[type] = ttlMs
    }

    override fun isNgramLearningEnabled(): Boolean = ngramEnabled

    override fun setNgramLearningEnabled(enabled: Boolean) {
        ngramEnabled = enabled
    }
}

class SharedPrefsHistorySettings(context: Context) : HistorySettings {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun isTypeEnabled(type: HistoryEntryType): Boolean =
        prefs.getBoolean("enabled_${type.name}", type.defaultEnabled)

    override fun setTypeEnabled(type: HistoryEntryType, enabled: Boolean) {
        prefs.edit().putBoolean("enabled_${type.name}", enabled).apply()
    }

    override fun getTtlMs(type: HistoryEntryType): Long =
        prefs.getLong("ttl_${type.name}", type.defaultTtlMs)

    override fun setTtlMs(type: HistoryEntryType, ttlMs: Long) {
        prefs.edit().putLong("ttl_${type.name}", ttlMs).apply()
    }

    override fun isNgramLearningEnabled(): Boolean =
        prefs.getBoolean("enabled_ngram_stats", true)

    override fun setNgramLearningEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("enabled_ngram_stats", enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "localkey_history_prefs"
    }
}
