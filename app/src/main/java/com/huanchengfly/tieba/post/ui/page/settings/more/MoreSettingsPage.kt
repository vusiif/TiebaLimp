package com.huanchengfly.tieba.post.ui.page.settings.more

import android.content.ComponentCallbacks2
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.huanchengfly.tieba.post.BuildConfig
import com.huanchengfly.tieba.post.R
import com.huanchengfly.tieba.post.components.ClipBoardLinkDetector
import com.huanchengfly.tieba.post.components.OAIDGetter
import com.huanchengfly.tieba.post.dataStore
import com.huanchengfly.tieba.post.ui.common.prefs.PrefsScreen
import com.huanchengfly.tieba.post.ui.common.prefs.dependNot
import com.huanchengfly.tieba.post.ui.common.prefs.widgets.SwitchPref
import com.huanchengfly.tieba.post.ui.common.prefs.widgets.TextPref
import com.huanchengfly.tieba.post.ui.page.destinations.AboutPageDestination
import com.huanchengfly.tieba.post.ui.page.settings.LeadingIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.AvatarIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.BackNavigationIcon
import com.huanchengfly.tieba.post.ui.widgets.compose.LocalSnackbarHostState
import com.huanchengfly.tieba.post.ui.widgets.compose.MyScaffold
import com.huanchengfly.tieba.post.ui.widgets.compose.Sizes
import com.huanchengfly.tieba.post.ui.widgets.compose.TitleCentredToolbar
import com.huanchengfly.tieba.post.utils.AppDatabaseManager
import com.huanchengfly.tieba.post.utils.AppMemoryManager
import com.huanchengfly.tieba.post.utils.AppPreferencesUtils
import com.huanchengfly.tieba.post.utils.DatabaseMaintenanceCoordinator
import com.huanchengfly.tieba.post.utils.DatabaseStats
import com.huanchengfly.tieba.post.utils.ImageCacheUtil
import com.huanchengfly.tieba.post.utils.appPreferences
import com.ramcosta.composedestinations.annotation.Destination
import com.ramcosta.composedestinations.annotation.RootGraph
import com.ramcosta.composedestinations.navigation.DestinationsNavigator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Destination<RootGraph>
@Composable
fun MoreSettingsPage(
    navigator: DestinationsNavigator,
) {
    val coroutineScope = rememberCoroutineScope()
    MyScaffold(
        backgroundColor = Color.Transparent,
        topBar = {
            TitleCentredToolbar(
                title = {
                    Text(
                        text = stringResource(id = R.string.title_settings_more),
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    BackNavigationIcon(onBackPressed = { navigator.navigateUp() })
                }
            )
        },
    ) { paddingValues ->
        val snackbarHostState = LocalSnackbarHostState.current
        val context = LocalContext.current
        val resources = LocalResources.current
        var cacheSize by remember { mutableStateOf("0.0B") }
        var dbStats by remember { mutableStateOf(DatabaseStats()) }
        var memorySnapshot by remember { mutableStateOf(AppMemoryManager.getMemorySnapshot(context)) }
        var memoryPressure by remember { mutableStateOf(AppMemoryManager.refreshMemoryPressureLevel()) }

        LaunchedEffect(Unit) {
            cacheSize = withContext(Dispatchers.IO) { ImageCacheUtil.getCacheSize(context) }
            dbStats = AppDatabaseManager.getDatabaseStats(context)
        }
        PrefsScreen(
            dataStore = LocalContext.current.dataStore,
            dividerThickness = 0.dp,
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize(),
        ) {
            if (context.appPreferences.showExperimentalFeatures) {
                prefsItem {
                    SwitchPref(
                        leadingIcon = {
                            LeadingIcon {
                                AvatarIcon(
                                    icon = Icons.Outlined.BugReport,
                                    size = Sizes.Small,
                                    contentDescription = null,
                                )
                            }
                        },
                        key = "checkCIUpdate",
                        title = stringResource(id = R.string.title_check_ci_update),
                        defaultChecked = false,
                        summary = stringResource(id = R.string.tip_check_ci_update)
                    )
                }
            }
            prefsItem {
                SwitchPref(
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = ImageVector.vectorResource(id = R.drawable.ic_chrome),
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    key = "use_webview",
                    title = stringResource(id = R.string.title_use_webview),
                    defaultChecked = true,
                    summary = {
                        if (it) stringResource(id = R.string.tip_use_webview_on)
                        else stringResource(id = R.string.tip_use_webview)
                    },
                )
            }
            prefsItem {
                SwitchPref(
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = ImageVector.vectorResource(id = R.drawable.ic_today),
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    enabled = dependNot(key = "use_webview"),
                    key = "use_custom_tabs",
                    title = stringResource(id = R.string.title_use_custom_tabs),
                    defaultChecked = true,
                    summary = {
                        if (it) stringResource(id = R.string.tip_use_custom_tab_on)
                        else stringResource(id = R.string.tip_use_custom_tab)
                    },
                )
            }
            prefsItem {
                SwitchPref(
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.ContentPaste,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    key = AppPreferencesUtils.KEY_ENABLE_CLIPBOARD_LINK_DETECT,
                    title = stringResource(id = R.string.title_clipboard_link_detect),
                    defaultChecked = AppPreferencesUtils.DEFAULT_ENABLE_CLIPBOARD_LINK_DETECT,
                    onCheckedChange = { enabled ->
                        if (!enabled) {
                            ClipBoardLinkDetector.clearPreview()
                        }
                    },
                    summary = {
                        if (it) stringResource(id = R.string.summary_clipboard_link_detect_on)
                        else stringResource(id = R.string.summary_clipboard_link_detect_off)
                    },
                )
            }
            prefsItem {
                SwitchPref(
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Fingerprint,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    key = AppPreferencesUtils.KEY_ENABLE_OAID_COLLECTION,
                    title = stringResource(id = R.string.title_oaid_collection),
                    defaultChecked = AppPreferencesUtils.DEFAULT_ENABLE_OAID_COLLECTION,
                    onCheckedChange = { enabled ->
                        OAIDGetter.onPreferenceChanged(enabled)
                    },
                    summary = {
                        if (it) stringResource(id = R.string.summary_oaid_collection_on)
                        else stringResource(id = R.string.summary_oaid_collection_off)
                    },
                )
            }
            prefsItem {
                TextPref(
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.OfflineBolt,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    enabled = true,
                    title = stringResource(id = R.string.title_clear_picture_cache),
                    onClick = {
                        coroutineScope.launch {
                            ImageCacheUtil.clearImageAllCache(context)
                            cacheSize = "0.0B"
                            snackbarHostState.showSnackbar(resources.getString(R.string.toast_clear_picture_cache_success))
                        }
                    },
                    summary = stringResource(id = R.string.tip_cache, cacheSize)
                )
            }
            prefsItem {
                val walSuffix = if (dbStats.walEnabled) " · WAL" else ""
                TextPref(
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Storage,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    enabled = true,
                    title = stringResource(id = R.string.title_db_maintenance),
                    onClick = {
                        coroutineScope.launch {
                            val report = withContext(Dispatchers.IO) {
                                DatabaseMaintenanceCoordinator.runMaintenanceIfDue(context, force = true)
                            }
                            dbStats = AppDatabaseManager.getDatabaseStats(context)
                            val purged = report.expiredDraftsDeleted + report.expiredHistoryDeleted + report.expiredSearchDeleted
                            snackbarHostState.showSnackbar(
                                resources.getString(R.string.toast_db_maintenance_done, purged)
                            )
                        }
                    },
                    summary = stringResource(
                        id = R.string.summary_db_maintenance,
                        AppDatabaseManager.formatBytes(dbStats.dbFileSizeBytes),
                        dbStats.historyCount,
                        dbStats.draftCount,
                        walSuffix
                    )
                )
            }
            prefsItem {
                val pressureText = when (memoryPressure) {
                    AppMemoryManager.PRESSURE_CRITICAL -> stringResource(id = R.string.memory_pressure_critical)
                    AppMemoryManager.PRESSURE_MODERATE -> stringResource(id = R.string.memory_pressure_moderate)
                    else -> stringResource(id = R.string.memory_pressure_normal)
                }
                TextPref(
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Memory,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    enabled = true,
                    title = stringResource(id = R.string.title_memory_diagnostics),
                    onClick = {
                        coroutineScope.launch {
                            AppMemoryManager.trimMemory(context, ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
                            memorySnapshot = AppMemoryManager.getMemorySnapshot(context)
                            memoryPressure = AppMemoryManager.refreshMemoryPressureLevel()
                            snackbarHostState.showSnackbar(
                                resources.getString(R.string.toast_memory_trimmed)
                            )
                        }
                    },
                    summary = stringResource(
                        id = R.string.summary_memory_diagnostics,
                        AppDatabaseManager.formatBytes(memorySnapshot.usedHeapBytes),
                        AppDatabaseManager.formatBytes(memorySnapshot.maxHeapBytes),
                        memorySnapshot.heapUsagePercentage,
                        pressureText
                    )
                )
            }
            prefsItem {
                TextPref(
                    leadingIcon = {
                        LeadingIcon {
                            AvatarIcon(
                                icon = Icons.Outlined.Info,
                                size = Sizes.Small,
                                contentDescription = null,
                            )
                        }
                    },
                    enabled = true,
                    title = stringResource(id = R.string.title_about),
                    onClick = {
                        navigator.navigate(AboutPageDestination)
                    },
                    summary = stringResource(id = R.string.tip_about, BuildConfig.VERSION_NAME)
                )
            }
        }
    }
}