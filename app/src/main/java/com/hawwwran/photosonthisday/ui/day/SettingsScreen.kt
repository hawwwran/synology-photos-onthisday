package com.hawwwran.photosonthisday.ui.day

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import com.hawwwran.photosonthisday.R
import com.hawwwran.photosonthisday.likes.SyncResult
import com.hawwwran.photosonthisday.log.LogFile
import com.hawwwran.photosonthisday.ui.formatBytes
import com.hawwwran.photosonthisday.update.UpdateUiState
import com.hawwwran.photosonthisday.update.UpdateViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings: where the app points, how often it refreshes, the cache footprint and a way to clear
 * it, and sign out. The base URL and account are shown but not edited here; changing them means
 * signing out, which is the one-account-per-install reset (decision 006).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    baseUrl: String,
    account: String,
    refreshHours: Long,
    likesFolder: String,
    onLikesFolderChange: (String) -> Unit,
    /** The last likes reconciliation, shown in full: a File Station refusal names the DSM setting to change. */
    likesSync: SyncResult?,
    likedByYear: Boolean,
    onLikedByYearChange: (Boolean) -> Unit,
    onClearCache: suspend () -> Unit,
    /** Writes the rolling log to a shareable copy and opens the share sheet; see `DayHost`. */
    onShareLog: () -> Unit,
    /** The activity-scoped instance that drives the banner and modal in `AppRoot`. */
    updateViewModel: UpdateViewModel,
    onBack: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cacheGeneration by remember { mutableStateOf(0) }

    val cacheBytes by produceState(initialValue = -1L, cacheGeneration) {
        value = withContext(Dispatchers.IO) {
            SingletonImageLoader.get(context).diskCache?.size ?: 0L
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.viewer_back))
                    }
                },
            )
        },
    ) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Setting(stringResource(R.string.settings_nas), baseUrl)
            Setting(stringResource(R.string.settings_account), account)
            Setting(stringResource(R.string.settings_refresh), stringResource(R.string.settings_refresh_value, refreshHours))
            HorizontalDivider()
            var folder by remember(likesFolder) { mutableStateOf(likesFolder) }
            OutlinedTextField(
                value = folder,
                onValueChange = { folder = it },
                label = { Text(stringResource(R.string.settings_likes_folder)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (folder.trim().trimEnd('/') != likesFolder) {
                OutlinedButton(onClick = { onLikesFolderChange(folder) }) {
                    Text(stringResource(R.string.settings_likes_folder_save))
                }
            }
            Setting(stringResource(R.string.settings_likes_sync), likesSyncText(likesSync))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_liked_by_year), modifier = Modifier.weight(1f))
                Switch(checked = likedByYear, onCheckedChange = onLikedByYearChange)
            }
            HorizontalDivider()
            Setting(
                stringResource(R.string.settings_cache),
                if (cacheBytes < 0) stringResource(R.string.settings_cache_measuring) else formatBytes(cacheBytes),
            )
            OutlinedButton(onClick = {
                scope.launch { onClearCache(); cacheGeneration++ }
            }) {
                Text(stringResource(R.string.settings_clear_cache))
            }
            HorizontalDivider()
            Setting(
                stringResource(R.string.settings_log),
                stringResource(R.string.settings_log_value, LogFile.MAX_LINES),
            )
            OutlinedButton(onClick = onShareLog) {
                Text(stringResource(R.string.settings_share_log))
            }
            HorizontalDivider()
            val updateState by updateViewModel.state.collectAsState()
            val versionName = remember {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: "?"
            }
            Setting(stringResource(R.string.settings_version, versionName), updateSubtitle(updateState))
            OutlinedButton(onClick = updateViewModel::onForceCheck) {
                Text(stringResource(R.string.update_check_now))
            }
            HorizontalDivider()
            Button(onClick = onSignOut) { Text(stringResource(R.string.sign_out)) }
        }
    }
}

@Composable
private fun likesSyncText(result: SyncResult?): String = when (result) {
    null -> stringResource(R.string.settings_likes_sync_never)
    is SyncResult.Success ->
        if (result.skippedKeys == 0) stringResource(R.string.settings_likes_sync_ok)
        else stringResource(R.string.settings_likes_sync_skipped, result.skippedKeys)
    SyncResult.SessionExpired -> stringResource(R.string.settings_likes_sync_expired)
    is SyncResult.Failed -> stringResource(R.string.settings_likes_sync_failed, result.message)
}

@Composable
private fun updateSubtitle(state: UpdateUiState): String = when (state) {
    is UpdateUiState.Available ->
        if (state.dismissed) stringResource(R.string.update_sub_available_skipped, state.info.latestVersion)
        else stringResource(R.string.update_sub_available, state.info.latestVersion)
    is UpdateUiState.NoUpdate -> stringResource(R.string.update_sub_uptodate)
    UpdateUiState.CheckFailed -> stringResource(R.string.update_sub_error)
    is UpdateUiState.Checking -> stringResource(R.string.update_title_checking)
    is UpdateUiState.Downloading -> stringResource(R.string.update_title_downloading)
    is UpdateUiState.Launching -> stringResource(R.string.update_body_launching)
    is UpdateUiState.NeedsPermission -> stringResource(R.string.update_title_needs_permission)
    is UpdateUiState.Error -> stringResource(R.string.update_sub_error)
    UpdateUiState.Idle -> stringResource(R.string.update_sub_idle)
}

@Composable
private fun Setting(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
