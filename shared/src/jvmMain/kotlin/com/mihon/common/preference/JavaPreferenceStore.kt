package com.mihon.common.preference

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Base64
import java.util.prefs.Preferences

/**
 * Persistent JVM preference backend. The Android app uses DataStore; desktop uses the
 * per-user Java Preferences store so settings survive restarts without Android APIs.
 */
class JavaPreferenceStore(
    private val node: Preferences = Preferences.userRoot().node("CloudStream/WindowsDesktop/Settings"),
) : PreferenceStore {
    override fun getString(key: String, defaultValue: String): PreferenceData<String> =
        data(key, defaultValue, { node.get(key, null) }, { value -> if (value == null) node.remove(key) else node.put(key, value) })

    override fun getLong(key: String, defaultValue: Long): PreferenceData<Long> =
        data(key, defaultValue, { node.get(key, null)?.toLongOrNull() }, { value -> if (value == null) node.remove(key) else node.put(key, value.toString()) })

    override fun getInt(key: String, defaultValue: Int): PreferenceData<Int> =
        data(key, defaultValue, { node.get(key, null)?.toIntOrNull() }, { value -> if (value == null) node.remove(key) else node.put(key, value.toString()) })

    override fun getFloat(key: String, defaultValue: Float): PreferenceData<Float> =
        data(key, defaultValue, { node.get(key, null)?.toFloatOrNull() }, { value -> if (value == null) node.remove(key) else node.put(key, value.toString()) })

    override fun getBoolean(key: String, defaultValue: Boolean): PreferenceData<Boolean> =
        data(key, defaultValue, { node.get(key, null)?.toBooleanStrictOrNull() }, { value -> if (value == null) node.remove(key) else node.put(key, value.toString()) })

    override fun getStringSet(key: String, defaultValue: Set<String>): PreferenceData<Set<String>> =
        data(key, defaultValue, {
            node.get(key, null)?.let { raw ->
                if (raw.isEmpty()) emptySet()
                else raw.split(".").mapNotNull { encoded ->
                    runCatching { String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8) }.getOrNull()
                }.toSet()
            }
        }, { value ->
            if (value == null) node.remove(key)
            else node.put(key, value.joinToString(".") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray(Charsets.UTF_8)) })
        })

    override fun <T> getObjectFromString(
        key: String,
        defaultValue: T,
        serializer: (T) -> String,
        deserializer: (String) -> T,
    ): PreferenceData<T> = data(key, defaultValue, {
        node.get(key, null)?.let { runCatching { deserializer(it) }.getOrNull() }
    }, { value -> if (value == null) node.remove(key) else node.put(key, serializer(value)) })

    override fun <T> getObjectFromInt(
        key: String,
        defaultValue: T,
        serializer: (T) -> Int,
        deserializer: (Int) -> T,
    ): PreferenceData<T> = data(key, defaultValue, {
        node.get(key, null)?.toIntOrNull()?.let { runCatching { deserializer(it) }.getOrNull() }
    }, { value -> if (value == null) node.remove(key) else node.put(key, serializer(value).toString()) })

    override fun <T> getObjectSetFromStringSet(
        key: String,
        defaultValue: Set<T>,
        serializer: (T) -> String,
        deserializer: (String) -> T?,
    ): PreferenceData<Set<T>> = data(key, defaultValue, {
        node.get(key, null)?.let { stored ->
            if (stored.isEmpty()) emptySet()
            else stored.split(".").mapNotNull { encoded ->
                runCatching {
                    val raw = String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
                    deserializer(raw)
                }.getOrNull()
            }.toSet()
        }
    }, { value ->
        if (value == null) node.remove(key)
        else node.put(key, value.joinToString(".") {
            Base64.getUrlEncoder().withoutPadding().encodeToString(serializer(it).toByteArray(Charsets.UTF_8))
        })
    })

    override fun getAll(): Map<String, *> = runCatching {
        node.keys().associateWith { node.get(it, "") }
    }.getOrDefault(emptyMap())

    private fun <T> data(
        key: String,
        defaultValue: T,
        read: () -> T?,
        write: (T?) -> Unit,
    ): PreferenceData<T> = JavaPreferenceData(key, defaultValue, read, write)

    private class JavaPreferenceData<T>(
        private val preferenceKey: String,
        private val fallback: T,
        private val read: () -> T?,
        private val write: (T?) -> Unit,
    ) : PreferenceData<T> {
        private val state = MutableStateFlow(read() ?: fallback)

        override fun key(): String = preferenceKey
        override fun get(): T = state.value
        override fun set(value: T) {
            write(value)
            runCatching { Preferences.userRoot().node("CloudStream/WindowsDesktop/Settings").flush() }
            state.value = value
        }
        override fun isSet(): Boolean = read() != null
        override fun delete() {
            write(null)
            runCatching { Preferences.userRoot().node("CloudStream/WindowsDesktop/Settings").flush() }
            state.value = fallback
        }
        override fun defaultValue(): T = fallback
        override fun changes(): Flow<T> = state
        override fun stateIn(scope: CoroutineScope): StateFlow<T> = state
    }
}
