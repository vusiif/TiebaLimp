package com.huanchengfly.tieba.post

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.huanchengfly.tieba.post.utils.AppCoroutines
import com.huanchengfly.tieba.post.utils.PreferenceSnapshotCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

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
                        dataStore.edit { it[key] = newVal }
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
    dataStoreScope.launch {
        edit {
            if (value == null) {
                it.remove(stringPreferencesKey(key))
            } else {
                it[stringPreferencesKey(key)] = value
            }
        }
    }
}

fun DataStore<Preferences>.putBoolean(key: String, value: Boolean) {
    dataStoreScope.launch {
        edit {
            it[booleanPreferencesKey(key)] = value
        }
    }
}

fun DataStore<Preferences>.putInt(key: String, value: Int) {
    dataStoreScope.launch {
        edit {
            it[intPreferencesKey(key)] = value
        }
    }
}

private inline fun <T> DataStore<Preferences>.readPreference(
    key: Preferences.Key<T>,
    defaultValue: T
): T {
    val snapshot = PreferenceSnapshotCoordinator.getSnapshot(this)
    if (snapshot != null) {
        return snapshot[key] ?: defaultValue
    }
    var resultValue = defaultValue
    runBlocking {
        data.first {
            resultValue = it[key] ?: resultValue
            true
        }
    }
    return resultValue
}

fun DataStore<Preferences>.getInt(key: String, defaultValue: Int): Int =
    readPreference(intPreferencesKey(key), defaultValue)

fun DataStore<Preferences>.getString(key: String): String? {
    val prefKey = stringPreferencesKey(key)
    val snapshot = PreferenceSnapshotCoordinator.getSnapshot(this)
    if (snapshot != null) {
        return snapshot[prefKey]
    }
    var resultValue: String? = null
    runBlocking {
        data.first {
            resultValue = it[prefKey]
            true
        }
    }
    return resultValue
}

fun DataStore<Preferences>.getString(key: String, defaultValue: String): String =
    readPreference(stringPreferencesKey(key), defaultValue)

fun DataStore<Preferences>.getStringSet(
    key: String,
    defaultValues: MutableSet<String>? = null
): MutableSet<String>? {
    val prefKey = stringSetPreferencesKey(key)
    val snapshot = PreferenceSnapshotCoordinator.getSnapshot(this)
    if (snapshot != null) {
        return snapshot[prefKey]?.toMutableSet() ?: defaultValues
    }
    var resultValue = defaultValues
    runBlocking {
        data.first {
            resultValue = it[prefKey]?.toMutableSet() ?: resultValue
            true
        }
    }
    return resultValue
}

fun DataStore<Preferences>.getBoolean(key: String, defaultValue: Boolean): Boolean =
    readPreference(booleanPreferencesKey(key), defaultValue)

fun DataStore<Preferences>.getFloat(key: String, defaultValue: Float): Float =
    readPreference(floatPreferencesKey(key), defaultValue)

fun DataStore<Preferences>.getLong(key: String, defaultValue: Long): Long =
    readPreference(longPreferencesKey(key), defaultValue)