package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.GoogleAuthHelper
import com.example.data.model.AdminSettings
import com.example.data.model.FirebaseBackupSummary
import com.example.data.repository.QuickServeRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminFirebaseSettingsTab(
  projectId: String,
  databaseId: String,
  signedInEmail: String?,
  signedInUid: String?,
  isSignedInWithGoogle: Boolean,
  adminSettings: AdminSettings,
  activeServicesCount: Int,
  isFirestoreNetworkEnabled: Boolean,
  isBackupBusy: Boolean,
  lastBackupOperationTitle: String?,
  lastBackupSummary: FirebaseBackupSummary?,
  lastExportedJsonPreview: String?,
  onToggleFirestoreNetwork: (Boolean) -> Unit,
  onUpdateFirestorePreferences: (offlinePersistence: Boolean, realtimeAutoSync: Boolean) -> Unit,
  onForceSyncLocalToCloud: () -> Unit,
  onClearLocalCache: () -> Unit,
  onRefreshSnapshotCounts: () -> Unit,
  onExportJsonToUri: (android.net.Uri) -> Unit,
  onImportJsonFromUri: (android.net.Uri) -> Unit,
  onImportRawJson: (String) -> Unit,
  onAccountSwitched: (String?) -> Unit = {},
  onAccountSignedOut: () -> Unit = {},
  onAccountSwitchError: (String) -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  var isSwitchingAccount by remember { mutableStateOf(false) }
  var showJsonPreviewDialog by rememberSaveable { mutableStateOf(false) }
  var showPasteImportDialog by rememberSaveable { mutableStateOf(false) }
  var pastedJsonInput by rememberSaveable { mutableStateOf("") }

  LaunchedEffect(isSignedInWithGoogle, signedInUid) {
    if (isSignedInWithGoogle && !signedInUid.isNullOrBlank() && lastBackupSummary == null) {
      onRefreshSnapshotCounts()
    }
  }

  val exportDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json")
  ) { targetUri ->
    if (targetUri != null) {
      onExportJsonToUri(targetUri)
    }
  }

  val importDocumentLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { sourceUri ->
    if (sourceUri != null) {
      onImportJsonFromUri(sourceUri)
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 720.dp)
      .testTag("admin_firebase_settings_page")
  ) {
    item {
      FirebaseConnectionDiagnosticsCard(
        projectId = projectId,
        databaseId = databaseId,
        signedInEmail = signedInEmail,
        signedInUid = signedInUid,
        isSignedInWithGoogle = isSignedInWithGoogle,
        isFirestoreNetworkEnabled = isFirestoreNetworkEnabled,
        activeServicesCount = activeServicesCount,
        isBackupBusy = isBackupBusy,
        isSwitchingAccount = isSwitchingAccount,
        onChangeGmailAccount = {
          isSwitchingAccount = true
          GoogleAuthHelper.switchGoogleAccount(
            context = context,
            credentialManager = credentialManager,
            onAccountSwitched = { newEmail ->
              isSwitchingAccount = false
              onAccountSwitched(newEmail)
            },
            onAuthError = { errMsg ->
              isSwitchingAccount = false
              onAccountSwitchError(errMsg)
            },
            scope = scope,
            onAuthCancelled = {
              isSwitchingAccount = false
            }
          )
        },
        onSignOutGmailAccount = {
          isSwitchingAccount = true
          GoogleAuthHelper.signOut(
            credentialManager = credentialManager,
            onSignOutComplete = {
              isSwitchingAccount = false
              onAccountSignedOut()
            },
            scope = scope
          )
        },
        onRefreshCounts = onRefreshSnapshotCounts
      )
    }

    item {
      FirestoreSyncAndCacheCard(
        adminSettings = adminSettings,
        isFirestoreNetworkEnabled = isFirestoreNetworkEnabled,
        isSignedInWithGoogle = isSignedInWithGoogle,
        isBackupBusy = isBackupBusy,
        onToggleFirestoreNetwork = onToggleFirestoreNetwork,
        onUpdateFirestorePreferences = onUpdateFirestorePreferences,
        onForceSyncLocalToCloud = onForceSyncLocalToCloud,
        onClearLocalCache = onClearLocalCache
      )
    }

    item {
      ManualJsonBackupRestoreCard(
        isBackupBusy = isBackupBusy,
        lastBackupOperationTitle = lastBackupOperationTitle,
        lastBackupSummary = lastBackupSummary,
        hasPreviewJson = !lastExportedJsonPreview.isNullOrBlank(),
        onExportFileClicked = {
          val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
          exportDocumentLauncher.launch("ads_pro_firebase_backup_$stamp.json")
        },
        onImportFileClicked = {
          importDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        },
        onPreviewJsonClicked = {
          if (lastExportedJsonPreview.isNullOrBlank()) {
            onRefreshSnapshotCounts()
          }
          showJsonPreviewDialog = true
        },
        onPasteJsonClicked = {
          showPasteImportDialog = true
        }
      )
    }
  }

  if (showJsonPreviewDialog) {
    val jsonText = lastExportedJsonPreview ?: "Generating Cloud Firestore JSON snapshot..."
    AlertDialog(
      onDismissRequest = { showJsonPreviewDialog = false },
      title = { Text("Firebase JSON Snapshot Preview") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Includes /admin_settings, /service_configs, /service_card_menus, /service_profile_cards, /users, /bookings, and /admins.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(min = 160.dp, max = 340.dp)
          ) {
            Text(
              text = jsonText,
              style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
              modifier = Modifier
                .padding(10.dp)
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
            )
          }
        }
      },
      confirmButton = {
        FilledTonalButton(
          onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Ads Pro Firebase Backup JSON", jsonText))
            showJsonPreviewDialog = false
          },
          enabled = !lastExportedJsonPreview.isNullOrBlank(),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_copy_json_confirm_button")
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Copy JSON")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showJsonPreviewDialog = false },
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text(stringResource(R.string.cancel_action))
        }
      }
    )
  }

  if (showPasteImportDialog) {
    AlertDialog(
      onDismissRequest = { showPasteImportDialog = false },
      title = { Text("Paste Backup JSON to Import") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Paste an exported Ads Pro JSON backup payload below to restore settings, service icons/links, customer profiles, and bookings.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          OutlinedTextField(
            value = pastedJsonInput,
            onValueChange = { pastedJsonInput = it },
            label = { Text("Backup JSON Content") },
            minLines = 6,
            maxLines = 10,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("admin_paste_json_input")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val payload = pastedJsonInput.trim()
            if (payload.isNotEmpty()) {
              onImportRawJson(payload)
              pastedJsonInput = ""
              showPasteImportDialog = false
            }
          },
          enabled = pastedJsonInput.isNotBlank() && !isBackupBusy,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_paste_json_confirm_button")
        ) {
          Text("Restore JSON")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showPasteImportDialog = false },
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text(stringResource(R.string.cancel_action))
        }
      }
    )
  }
}

@Composable
private fun FirebaseConnectionDiagnosticsCard(
  projectId: String,
  databaseId: String,
  signedInEmail: String?,
  signedInUid: String?,
  isSignedInWithGoogle: Boolean,
  isFirestoreNetworkEnabled: Boolean,
  activeServicesCount: Int,
  isBackupBusy: Boolean,
  isSwitchingAccount: Boolean,
  onChangeGmailAccount: () -> Unit,
  onSignOutGmailAccount: () -> Unit,
  onRefreshCounts: () -> Unit
) {
  val isBootstrappedAdmin = remember(signedInEmail) {
    signedInEmail.equals(QuickServeRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)
  }

  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f)
    ),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_firebase_diagnostics_card")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = if (isFirestoreNetworkEnabled && isSignedInWithGoogle) {
              Icons.Filled.CloudDone
            } else {
              Icons.Filled.CloudOff
            },
            contentDescription = null,
            tint = if (isFirestoreNetworkEnabled && isSignedInWithGoogle) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.error
            }
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              text = stringResource(R.string.firebase_settings_heading),
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = if (!isSignedInWithGoogle) {
                "Local Portal Mode • Sign in with Gmail below for full Cloud Firestore access"
              } else if (isFirestoreNetworkEnabled) {
                "Online • Connected to Named Cloud Firestore Database"
              } else {
                "Offline Cache Mode • Cloud Firestore network paused"
              },
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      HorizontalDivider()

      // Dedicated Firebase Authenticated Gmail Account section with Change / Switch Account option
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_firebase_account_section")
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = "Firebase Authenticated Gmail Account",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = if (isSignedInWithGoogle) {
              signedInEmail ?: "Signed-in Google Account"
            } else {
              "No Gmail account authenticated"
            },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
          )
          if (isSignedInWithGoogle && !signedInUid.isNullOrBlank()) {
            Text(
              text = "UID: $signedInUid",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Button(
              onClick = onChangeGmailAccount,
              enabled = !isSwitchingAccount && !isBackupBusy,
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("admin_change_gmail_account_button")
            ) {
              if (isSwitchingAccount) {
                CircularProgressIndicator(
                  modifier = Modifier.size(16.dp),
                  color = MaterialTheme.colorScheme.onPrimary,
                  strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Switching...")
              } else {
                Icon(
                  imageVector = Icons.Filled.ManageAccounts,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (isSignedInWithGoogle) {
                    stringResource(R.string.change_gmail_account_action)
                  } else {
                    stringResource(R.string.connect_gmail_account_action)
                  }
                )
              }
            }

            if (isSignedInWithGoogle) {
              OutlinedButton(
                onClick = onSignOutGmailAccount,
                enabled = !isSwitchingAccount && !isBackupBusy,
                modifier = Modifier
                  .minimumInteractiveComponentSize()
                  .testTag("admin_sign_out_gmail_button")
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Logout,
                  contentDescription = stringResource(R.string.disconnect_gmail_account_action),
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.disconnect_gmail_account_action))
              }
            }
          }
        }
      }

      DiagnosticKeyValueRow("Firebase Project ID", projectId.ifBlank { "Configured via google-services.json" })
      DiagnosticKeyValueRow("Firestore Database ID", databaseId.ifBlank { "(default)" })
      DiagnosticKeyValueRow(
        label = "Firestore Security Role",
        value = when {
          isBootstrappedAdmin -> "Verified Primary Cloud Admin (Full Backup & Restore Access)"
          isSignedInWithGoogle -> "Signed-in Google Account"
          else -> "Offline Local Cache Session"
        }
      )
      DiagnosticKeyValueRow("Active Catalog Services", "$activeServicesCount configured")

      OutlinedButton(
        onClick = onRefreshCounts,
        enabled = !isBackupBusy && !isSwitchingAccount,
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("admin_refresh_cloud_counts_button")
      ) {
        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(stringResource(R.string.refresh_cloud_snapshot_action))
      }
    }
  }
}

@Composable
private fun FirestoreSyncAndCacheCard(
  adminSettings: AdminSettings,
  isFirestoreNetworkEnabled: Boolean,
  isSignedInWithGoogle: Boolean,
  isBackupBusy: Boolean,
  onToggleFirestoreNetwork: (Boolean) -> Unit,
  onUpdateFirestorePreferences: (offlinePersistence: Boolean, realtimeAutoSync: Boolean) -> Unit,
  onForceSyncLocalToCloud: () -> Unit,
  onClearLocalCache: () -> Unit
) {
  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_firestore_controls_card")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Filled.Storage,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = "Firestore Network & Sync Controls",
          style = MaterialTheme.typography.titleMedium
        )
      }

      SettingToggleRow(
        title = "Cloud Firestore Live Network",
        subtitle = "Enable live online sync with Cloud Firestore or pause network to test offline cache mode.",
        checked = isFirestoreNetworkEnabled,
        enabled = !isBackupBusy,
        switchTag = "admin_firestore_network_switch",
        onCheckedChange = onToggleFirestoreNetwork
      )

      HorizontalDivider()

      SettingToggleRow(
        title = "Realtime Auto-Sync on Edit",
        subtitle = "Automatically push WhatsApp links, Gallery icons, and Admin settings to Firestore as you edit.",
        checked = adminSettings.realtimeAutoSyncEnabled,
        enabled = !isBackupBusy,
        switchTag = "admin_realtime_autosync_switch",
        onCheckedChange = { enabled ->
          onUpdateFirestorePreferences(adminSettings.offlinePersistenceEnabled, enabled)
        }
      )

      HorizontalDivider()

      SettingToggleRow(
        title = "Offline Local Cache Mirror",
        subtitle = "Keep a fast local mirror of service icons, names, and WhatsApp links on this device.",
        checked = adminSettings.offlinePersistenceEnabled,
        enabled = !isBackupBusy,
        switchTag = "admin_offline_cache_switch",
        onCheckedChange = { enabled ->
          onUpdateFirestorePreferences(enabled, adminSettings.realtimeAutoSyncEnabled)
        }
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        FilledTonalButton(
          onClick = onForceSyncLocalToCloud,
          enabled = !isBackupBusy && isSignedInWithGoogle,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_force_cloud_sync_button")
        ) {
          Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Force Cloud Sync")
        }

        OutlinedButton(
          onClick = onClearLocalCache,
          enabled = !isBackupBusy,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_clear_local_cache_button")
        ) {
          Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Clear Cache")
        }
      }
    }
  }
}

@Composable
private fun ManualJsonBackupRestoreCard(
  isBackupBusy: Boolean,
  lastBackupOperationTitle: String?,
  lastBackupSummary: FirebaseBackupSummary?,
  hasPreviewJson: Boolean,
  onExportFileClicked: () -> Unit,
  onImportFileClicked: () -> Unit,
  onPreviewJsonClicked: () -> Unit,
  onPasteJsonClicked: () -> Unit
) {
  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_json_backup_card")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Text(
        text = stringResource(R.string.firebase_backup_heading),
        style = MaterialTheme.typography.titleMedium
      )
      Text(
        text = "Manually export all Firebase stored app settings, service icons & WhatsApp links, registered customer profiles (with GPS Google Maps links), and bookings into a portable .json file — or restore from a .json backup anytime.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      if (isBackupBusy) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          Text(
            text = "Processing Firebase JSON operation...",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Button(
          onClick = onExportFileClicked,
          enabled = !isBackupBusy,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_export_json_button")
        ) {
          Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Export .JSON")
        }

        FilledTonalButton(
          onClick = onImportFileClicked,
          enabled = !isBackupBusy,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_import_json_button")
        ) {
          Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Import .JSON")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        OutlinedButton(
          onClick = onPreviewJsonClicked,
          enabled = !isBackupBusy,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_preview_json_button")
        ) {
          Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (hasPreviewJson) "View / Copy JSON" else "Inspect JSON")
        }

        OutlinedButton(
          onClick = onPasteJsonClicked,
          enabled = !isBackupBusy,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_paste_json_import_button")
        ) {
          Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Paste JSON")
        }
      }

      if (lastBackupSummary != null) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_backup_summary_banner")
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Text(
              text = lastBackupOperationTitle ?: "Firebase Collection Summary",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
              text = "• Admin Settings: ${if (lastBackupSummary.adminSettingsExported) "Included" else "Default"}  " +
                "• Services: ${lastBackupSummary.serviceConfigsCount}\n" +
                "• Card Menus: ${lastBackupSummary.serviceCardMenusCount}  " +
                "• Profile Cards: ${lastBackupSummary.serviceProfileCardsCount}\n" +
                "• Registered Users: ${lastBackupSummary.usersCount}  " +
                "• Bookings: ${lastBackupSummary.bookingsCount}  " +
                "• Admins: ${lastBackupSummary.adminsCount}",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            if (lastBackupSummary.warnings.isNotEmpty()) {
              Spacer(modifier = Modifier.height(2.dp))
              lastBackupSummary.warnings.take(3).forEach { warn ->
                Text(
                  text = "Note: $warn",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.error
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun DiagnosticKeyValueRow(label: String, value: String) {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.Medium
    )
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  enabled: Boolean,
  switchTag: String,
  onCheckedChange: (Boolean) -> Unit
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      enabled = enabled,
      modifier = Modifier.testTag(switchTag)
    )
  }
}
