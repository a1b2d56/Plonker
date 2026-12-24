package com.music.bitchord.auth

import android.content.SharedPreferences
import android.content.SharedPreferences.OnSharedPreferenceChangeListener
import java.util.WeakHashMap

/**
 * Process-local storage for a device that cannot currently open its Keystore.
 * A previous version's fallback can still be read and signed out of. Only
 * removals reach that file, so a later migration cannot resurrect an old value.
 */
internal class SessionPreferences(private val legacy: SharedPreferences) : SharedPreferences {
    private val values = legacy.all.toMutableMap()
    private val listeners = WeakHashMap<OnSharedPreferenceChangeListener, Unit>()

    @Synchronized
    override fun getAll(): MutableMap<String, *> = values.toMutableMap()

    @Synchronized
    override fun contains(key: String?) = values.containsKey(key)

    @Synchronized
    private fun get(key: String?) = values[key]

    override fun getString(key: String?, defValue: String?) = get(key) as? String ?: defValue
    override fun getLong(key: String?, defValue: Long) = get(key) as? Long ?: defValue
    override fun getInt(key: String?, defValue: Int) = get(key) as? Int ?: defValue
    override fun getBoolean(key: String?, defValue: Boolean) = get(key) as? Boolean ?: defValue
    override fun getFloat(key: String?, defValue: Float) = get(key) as? Float ?: defValue
    override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
        (get(key) as? Set<*>)?.filterIsInstance<String>()?.toMutableSet() ?: defValues

    @Synchronized
    override fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener?) {
        if (listener != null) listeners[listener] = Unit
    }

    @Synchronized
    override fun unregisterOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener?) {
        listeners.remove(listener)
    }

    override fun edit(): SharedPreferences.Editor = Editor()

    private inner class Editor : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private var reset = false

        private fun put(key: String?, value: Any?): SharedPreferences.Editor = also {
            if (key != null) pending[key] = value
        }

        override fun putString(key: String?, value: String?) = put(key, value)
        override fun putStringSet(key: String?, values: MutableSet<String>?) = put(key, values?.toSet())
        override fun putLong(key: String?, value: Long) = put(key, value)
        override fun putInt(key: String?, value: Int) = put(key, value)
        override fun putBoolean(key: String?, value: Boolean) = put(key, value)
        override fun putFloat(key: String?, value: Float) = put(key, value)
        override fun remove(key: String?) = put(key, null)
        override fun clear(): SharedPreferences.Editor = also { reset = true }

        override fun apply() {
            val changed = mutableSetOf<String>()
            val observers = synchronized(this@SessionPreferences) {
                if (reset) {
                    changed.addAll(values.keys)
                    values.clear()
                }
                for ((key, value) in pending) {
                    if (values[key] == value) continue
                    if (value == null) values.remove(key) else values[key] = value
                    changed.add(key)
                }
                pending.clear()
                reset = false
                val retired = changed.filter(legacy::contains)
                if (retired.isNotEmpty()) {
                    val removals = legacy.edit()
                    retired.forEach(removals::remove)
                    removals.apply()
                }
                listeners.keys.toList()
            }
            for (observer in observers) {
                for (key in changed) observer.onSharedPreferenceChanged(this@SessionPreferences, key)
            }
        }

        override fun commit(): Boolean {
            apply()
            // A caller migrating an old credential must keep its only durable copy.
            return false
        }
    }
}
