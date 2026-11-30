package com.wa.beastclient.domain.settings

import android.content.SharedPreferences

/**
 * A small in-memory [SharedPreferences]. Settings export/import uses it to run the normal
 * save and load code against a plain map, without touching the real preference files.
 */
internal class MapBackedPreferences(
    initial: Map<String, Any?> = emptyMap()
) : SharedPreferences {

    private val values = LinkedHashMap<String, Any?>(initial)

    fun snapshot(): Map<String, Any?> = synchronized(values) { LinkedHashMap(values) }

    override fun getAll(): MutableMap<String, *> = LinkedHashMap(snapshot())

    override fun getString(key: String?, defValue: String?): String? =
        snapshot()[key] as? String ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (snapshot()[key] as? Set<String>)?.toMutableSet() ?: defValues

    override fun getInt(key: String?, defValue: Int): Int = snapshot()[key] as? Int ?: defValue

    override fun getLong(key: String?, defValue: Long): Long = snapshot()[key] as? Long ?: defValue

    override fun getFloat(key: String?, defValue: Float): Float = snapshot()[key] as? Float ?: defValue

    override fun getBoolean(key: String?, defValue: Boolean): Boolean = snapshot()[key] as? Boolean ?: defValue

    override fun contains(key: String?): Boolean = snapshot().containsKey(key)

    override fun edit(): SharedPreferences.Editor = MapEditor()

    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    private inner class MapEditor : SharedPreferences.Editor {
        private val pending = LinkedHashMap<String, Any?>()
        private val removals = LinkedHashSet<String>()
        private var clearAll = false

        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, values: MutableSet<String>?) = apply { pending[key] = values?.toSet() }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putLong(key: String, value: Long) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun remove(key: String) = apply { removals += key }
        override fun clear() = apply { clearAll = true }

        override fun commit(): Boolean {
            synchronized(values) {
                if (clearAll) values.clear()
                removals.forEach { values.remove(it) }
                pending.forEach { (k, v) -> if (v == null) values.remove(k) else values[k] = v }
            }
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
