package com.huanchengfly.tieba.post

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.huanchengfly.tieba.post.utils.AppCoroutines
import com.huanchengfly.tieba.post.utils.PreferenceSnapshotCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

private val dataStoreScope = AppCoroutines.createSupervisedScope(Dispatchers.IO)

object DataStoreConst {
    const val DATA_STORE_NAME = "app_preferences"
}

private val dataStoreInstance by lazy(mode = LazyThreadSafetyMode.SYNCHRONIZED) {
    preferencesDataStore(
        name = DataStoreConst.DATA_STORE_NAME,
        produceMigrations = { context ->
            listOf(
                SharedPreferencesMigration(context, "settings"),
                object : DataMigration<Preferences> {
                    override suspend fun cleanUp() {}

                    override suspend fun migrate(currentData: Preferences): Preferences {
                        return currentData.toMutablePreferences().apply {
                            set(stringPreferencesKey("dark_theme"), "grey_dark")
                        }.toPreferences()
                    }

                    override suspend fun shouldMigrate(currentData: Preferences): Boolean {
                        return currentData[stringPreferencesKey("dark_theme")] == "dark"
                    }
                }
            )
        }
    )
}

val Context.dataStore: DataStore<Preferences> by dataStoreInstance

@Composable
fun <T> rememberPreferenceAsMutableState(
    key: Preferences.Key<T>,
    defaultValue: T
): MutableState<T> {
    val dataStore = LocalContext.current.dataStore
    val persistedValue by rememberPreferenceAsState(key, defaultValue)
    val state = remember { mutableStateOf(defaultValue) }

    LaunchedEffect(persistedValue) {
        state.value = persistedValue
    }

    return remember(key, dataStore) {
        object : MutableState<T> {
            override var value: T
                get() = state.value
                set(newVal) {
                    state.value = newVal
                    PreferenceSnapshotCoordinator.updateSnapshot(dataStore) { it[key] = newVal }
                    dataStoreScope.launch {
                        PreferenceSnapshotCoordinator.getWriteMutex(dataStore).withLock {
                            dataStore.edit { it[key] = newVal }
                        }
                    }
                }

            override fun component1(): T = value
            override fun component2(): (T) -> Unit = { value = it }
        }
    }
}

@Composable
fun <T> rememberPreferenceAsState(
    key: Preferences.Key<T>,
    defaultValue: T
): State<T> {
    val dataStore = LocalContext.current.dataStore
    val preferenceFlow = remember(dataStore, key, defaultValue) {
        dataStore.data
            .map { it[key] ?: defaultValue }
            .distinctUntilChanged()
    }
    return preferenceFlow.collectAsStateWithLifecycle(initialValue = defaultValue)
}

@SuppressLint("FlowOperatorInvokedInComposition")
@Composable
fun <T> DataStore<Preferences>.collectPreferenceAsState(
    key: Preferences.Key<T>,
    defaultValue: T
): State<T> {
    return data.map { it[key] ?: defaultValue }.collectAsStateWithLifecycle(initialValue = defaultValue)
}

fun DataStore<Preferences>.putString(key: String, value: String? = null) {
    val prefKey = stringPreferencesKey(key)
    PreferenceSnapshotCoordinator.updateSnapshot(this) {
        if (value == null) it.remove(prefKey) else it[prefKey] = value
    }
    dataStoreScope.launch {
        PreferenceSnapshotCoordinator.getWriteMutex(this@putString).withLock {
            edit {
                if (value == null) {
                    it.remove(prefKey)
                } else {
                    it[prefKey] = value
                }
            }
        }
    }
}

fun DataStore<Preferences>.putBoolean(key: String, value: Boolean) {
    val prefKey = booleanPreferencesKey(key)
    PreferenceSnapshotCoordinator.updateSnapshot(this) {
        it[prefKey] = value
    }
    dataStoreScope.launch {
        PreferenceSnapshotCoordinator.getWriteMutex(this@putBoolean).withLock {
            edit {
                it[prefKey] = value
            }
        }
    }
}

fun DataStore<Preferences>.putInt(key: String, value: Int) {
    val prefKey = intPreferencesKey(key)
    PreferenceSnapshotCoordinator.updateSnapshot(this) {
        it[prefKey] = value
    }
    dataStoreScope.launch {
        PreferenceSnapshotCoordinator.getWriteMutex(this@putInt).withLock {
            edit {
                it[prefKey] = value
            }
        }
    }
}

private fun <T> DataStore<Preferences>.readPreference(
    key: Preferences.Key<T>,
    defaultValue: T
): T {
    val snapshot = PreferenceSnapshotCoordinator.getOrLoadSnapshot(this, dataStoreScope)
    return snapshot[key] ?: defaultValue
}

fun DataStore<Preferences>.getInt(key: String, defaultValue: Int): Int =
    readPreference(intPreferencesKey(key), defaultValue)

fun DataStore<Preferences>.getString(key: String): String? {
    val prefKey = stringPreferencesKey(key)
    return PreferenceSnapshotCoordinator.getOrLoadSnapshot(this, dataStoreScope)[prefKey]
}

fun DataStore<Preferences>.getString(key: String, defaultValue: String): String =
    readPreference(stringPreferencesKey(key), defaultValue)

fun DataStore<Preferences>.getStringSet(
    key: String,
    defaultValues: MutableSet<String>? = null
): MutableSet<String>? {
    val prefKey = stringSetPreferencesKey(key)
    val snapshot = PreferenceSnapshotCoordinator.getOrLoadSnapshot(this, dataStoreScope)
    return snapshot[prefKey]?.toMutableSet() ?: defaultValues
}

fun DataStore<Preferences>.getBoolean(key: String, defaultValue: Boolean): Boolean =
    readPreference(booleanPreferencesKey(key), defaultValue)

fun DataStore<Preferences>.getFloat(key: String, defaultValue: Float): Float =
    readPreference(floatPreferencesKey(key), defaultValue)

fun DataStore<Preferences>.getLong(key: String, defaultValue: Long): Long =
    readPreference(longPreferencesKey(key), defaultValue)
