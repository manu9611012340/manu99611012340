package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.GoogleAuthHelper
import com.example.data.model.AdminSettings
import com.example.data.model.Booking
import com.example.data.model.ResolvedServiceItem
import com.example.data.model.ServiceCatalog
import com.example.data.model.ServiceConfig
import com.example.data.model.WHATSAPP_LINK_PREFIX
import com.example.data.repository.QuickServeRepository
import com.example.data.repository.WhatsAppHelper
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.BookingNotificationHelper
import com.example.util.ExternalLinkLauncher
import com.example.util.PhoneCallHelper
import com.example.util.ServiceIconImageHelper
import com.example.util.WhatsAppLauncher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPortalScreen(
  viewModel: AdminViewModel,
  adminSettings: AdminSettings,
  serviceConfigs: Map<String, ServiceConfig>,
  bookingsState: UiState<List<Booking>>,
  feedbackMessage: String?,
  savingServiceId: String?,
  isSavingGlobalSettings: Boolean,
  realtimeSyncStatus: String,
  isSignedInWithGoogle: Boolean,
  signedInEmail: String? = null,
  signedInUid: String? = null,
  onGoogleConnected: () -> Unit,
  onExitAdmin: () -> Unit
) {
  BackHandler { onExitAdmin() }

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val snackbarHostState = remember { SnackbarHostState() }
  var selectedTab by rememberSaveable { mutableIntStateOf(0) }
  var isConnectingGoogle by remember { mutableStateOf(false) }

  val isFirestoreNetworkEnabled by viewModel.isFirestoreNetworkEnabled.collectAsStateWithLifecycle()
  val isBackupBusy by viewModel.isBackupBusy.collectAsStateWithLifecycle()
  val isSavingCardMenu by viewModel.isSavingCardMenu.collectAsStateWithLifecycle()
  val serviceCardMenus by viewModel.serviceCardMenus.collectAsStateWithLifecycle()
  val serviceProfileCards by viewModel.serviceProfileCards.collectAsStateWithLifecycle()
  val lastBackupOpTitle by viewModel.lastBackupOperationTitle.collectAsStateWithLifecycle()
  val lastBackupSummary by viewModel.lastBackupSummary.collectAsStateWithLifecycle()
  val lastExportedPreview by viewModel.lastExportedJsonPreview.collectAsStateWithLifecycle()
  val loginProfiles by viewModel.loginProfiles.collectAsStateWithLifecycle()
  val isLoadingProfiles by viewModel.isLoadingProfiles.collectAsStateWithLifecycle()
  val profilesNotice by viewModel.profilesNotice.collectAsStateWithLifecycle()
  val isExportingProfiles by viewModel.isExportingProfiles.collectAsStateWithLifecycle()

  val resolvedActiveServices = remember(serviceConfigs) {
    ServiceCatalog.buildResolvedServices(serviceConfigs)
  }

  LaunchedEffect(Unit) {
    if (!isSignedInWithGoogle) {
      GoogleAuthHelper.attemptAutoSignIn(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = onGoogleConnected,
        onUnauthenticated = {},
        scope = scope
      )
    }
  }

  LaunchedEffect(feedbackMessage) {
    if (!feedbackMessage.isNullOrBlank()) {
      snackbarHostState.showSnackbar(feedbackMessage)
      viewModel.clearFeedback()
    }
  }

  Scaffold(
    contentWindowInsets = WindowInsets.safeDrawing,
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text("Admin & Provider Console", style = MaterialTheme.typography.titleMedium)
            Text(
              text = "Gallery Icons (0.8\" × 0.8\") • Prefix: $WHATSAPP_LINK_PREFIX",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onExitAdmin,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("admin_back_button")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Exit Admin Portal"
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface
        )
      )
    }
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      if (!isSignedInWithGoogle) {
        Surface(
          color = MaterialTheme.colorScheme.tertiaryContainer,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Filled.CloudSync,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer
              )
              Spacer(modifier = Modifier.width(10.dp))
              Text(
                text = "Connect Google to sync Gallery icons, Service Names & WhatsApp links in real time to Firestore.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
              onClick = {
                isConnectingGoogle = true
                GoogleAuthHelper.onGoogleSignInClicked(
                  context = context,
                  credentialManager = credentialManager,
                  onAuthSuccess = {
                    isConnectingGoogle = false
                    onGoogleConnected()
                  },
                  onAuthError = { isConnectingGoogle = false },
                  scope = scope,
                  onAuthCancelled = { isConnectingGoogle = false }
                )
              },
              enabled = !isConnectingGoogle,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("admin_connect_google_button")
            ) {
              Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Connect")
            }
          }
        }
      } else {
        Surface(
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            Icon(
              imageVector = Icons.Filled.CloudDone,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = realtimeSyncStatus,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer
            )
          }
        }
      }

      PrimaryScrollableTabRow(
        selectedTabIndex = selectedTab,
        edgePadding = 12.dp
      ) {
        Tab(
          selected = selectedTab == 0,
          onClick = { selectedTab = 0 },
          text = { Text("1. Icons & Links (${resolvedActiveServices.size})", maxLines = 1) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_tab_whatsapp_links")
        )
        Tab(
          selected = selectedTab == 1,
          onClick = { selectedTab = 1 },
          text = { Text("2. Responses", maxLines = 1) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_tab_bookings")
        )
        Tab(
          selected = selectedTab == 2,
          onClick = { selectedTab = 2 },
          text = { Text(stringResource(R.string.admin_tab_firebase_title), maxLines = 1) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_tab_firebase_settings")
        )
        Tab(
          selected = selectedTab == 3,
          onClick = { selectedTab = 3 },
          text = { Text("4. Card Menus (${serviceCardMenus.size})", maxLines = 1) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_tab_card_menus")
        )
        Tab(
          selected = selectedTab == 4,
          onClick = {
            selectedTab = 4
            viewModel.refreshLoginProfiles(showErrorsInSnackbar = false)
          },
          text = { Text("5. Profiles (${loginProfiles.size})", maxLines = 1) },
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_tab_login_profiles")
        )
      }

      when (selectedTab) {
        0 -> {
          AdminWhatsAppLinksTab(
            adminSettings = adminSettings,
            activeServices = resolvedActiveServices,
            serviceConfigs = serviceConfigs,
            savingServiceId = savingServiceId,
            isSavingGlobalSettings = isSavingGlobalSettings,
            isSignedInWithGoogle = isSignedInWithGoogle,
            onSaveGlobalSettings = { defaultLink, bizName, autoFollowUp, showSnack ->
              viewModel.saveGlobalAdminSettings(defaultLink, bizName, autoFollowUp, showSnack)
            },
            onSaveNewsPageLink = { newsLink, showSnack ->
              viewModel.saveNewsPageLink(newsLink, showSnack)
            },
            onSaveNewsPageIcon = { iconBase64 ->
              viewModel.saveNewsPageIcon(iconBase64)
            },
            onImageError = { errMsg ->
              viewModel.postFeedback(errMsg)
            },
            onTestNewsPageLink = { newsLink ->
              ExternalLinkLauncher.openInRelatedApp(
                context = context,
                rawLink = newsLink,
                onResultMessage = { msg -> viewModel.postFeedback(msg) }
              )
            },
            onAddNewService = { serviceName, iconB64, waLink, callNumber ->
              viewModel.addNewService(
                serviceName = serviceName,
                iconBase64 = iconB64,
                whatsappLinkOrNumber = waLink,
                instantCallNumber = callNumber
              )
            },
            onSaveConfig = { serviceId, linkInput, providerName, serviceName, iconB64, callNumber, showSnack ->
              viewModel.saveServiceWhatsAppLink(
                serviceId = serviceId,
                whatsappLinkOrNumber = linkInput,
                providerName = providerName,
                serviceName = serviceName,
                iconBase64 = iconB64,
                instantCallNumber = callNumber,
                showSnackbar = showSnack
              )
            },
            onSetServiceActive = { serviceId, isActive ->
              viewModel.setServiceActive(serviceId, isActive)
            },
            onTestWhatsAppLink = { linkInput, serviceTitle ->
              val uri = WhatsAppHelper.buildWhatsAppLaunchUri(
                linkInput,
                "${adminSettings.businessName.ifBlank { "Ads Pro" }} Admin test message for $serviceTitle"
              )
              WhatsAppLauncher.openWhatsAppUri(context, uri)
            }
          )
        }
        1 -> {
          AdminBookingsResponseTab(
            bookingsState = bookingsState,
            defaultFollowUpEnabled = adminSettings.autoFollowUpEnabled,
            onRespond = { booking, newStatus, note, sendWhatsAppFollowUp ->
              viewModel.respondToCustomerBooking(
                booking = booking,
                newStatus = newStatus,
                note = note
              ) { updated ->
                BookingNotificationHelper.notifyBookingStatusChanged(context, updated)
                if (sendWhatsAppFollowUp) {
                  WhatsAppLauncher.launchCustomerFollowUp(
                    context = context,
                    booking = updated,
                    businessName = adminSettings.businessName.ifBlank { "Ads Pro" }
                  )
                }
              }
            },
            onFollowUpWhatsAppOnly = { booking ->
              WhatsAppLauncher.launchCustomerFollowUp(
                context = context,
                booking = booking,
                businessName = adminSettings.businessName.ifBlank { "Ads Pro" }
              )
            },
            onParseRawReply = { raw ->
              viewModel.applyRawProviderWhatsAppReply(raw)
            }
          )
        }
        2 -> {
          AdminFirebaseSettingsTab(
            projectId = viewModel.projectId,
            databaseId = viewModel.databaseId,
            signedInEmail = signedInEmail,
            signedInUid = signedInUid,
            isSignedInWithGoogle = isSignedInWithGoogle,
            adminSettings = adminSettings,
            activeServicesCount = resolvedActiveServices.size,
            isFirestoreNetworkEnabled = isFirestoreNetworkEnabled,
            isBackupBusy = isBackupBusy,
            lastBackupOperationTitle = lastBackupOpTitle,
            lastBackupSummary = lastBackupSummary,
            lastExportedJsonPreview = lastExportedPreview,
            onToggleFirestoreNetwork = { enabled ->
              viewModel.toggleFirestoreNetwork(enabled)
            },
            onUpdateFirestorePreferences = { offlinePersist, realtimeAutoSync ->
              viewModel.updateFirestorePreferences(offlinePersist, realtimeAutoSync)
            },
            onForceSyncLocalToCloud = {
              viewModel.forceSyncLocalToCloud()
            },
            onClearLocalCache = {
              viewModel.clearLocalCache()
            },
            onRefreshSnapshotCounts = {
              viewModel.generateExportPreview(showSnackbar = true)
            },
            onExportJsonToUri = { uri ->
              viewModel.exportAllDataToUri(context, uri)
            },
            onImportJsonFromUri = { uri ->
              viewModel.importAllDataFromUri(context, uri)
            },
            onImportRawJson = { rawJson ->
              viewModel.importAllDataFromRawJson(rawJson)
            },
            onAccountSwitched = { newEmail ->
              onGoogleConnected()
              viewModel.postFeedback(
                "Switched Firebase authenticated account to ${newEmail ?: "selected Gmail account"}."
              )
            },
            onAccountSignedOut = {
              viewModel.postFeedback(
                "Disconnected Gmail account from Firebase Auth (Offline Local Mode)."
              )
            },
            onAccountSwitchError = { errMsg ->
              viewModel.postFeedback("Account switch error: $errMsg")
            }
          )
        }
        3 -> {
          AdminServiceCardMenusTab(
            menus = serviceCardMenus,
            profileCards = serviceProfileCards,
            isBusy = isSavingCardMenu,
            onSaveMenu = { menuId, menuName, iconB64, active, onDone ->
              viewModel.saveServiceCardMenu(
                menuId = menuId,
                menuName = menuName,
                iconBase64 = iconB64,
                isActive = active,
                onSaved = { onDone() }
              )
            },
            onDeleteMenu = { menuId, menuName ->
              viewModel.deleteServiceCardMenu(menuId, menuName)
            },
            onSaveProfileCard = { cardId, menuId, name, details, mobile, photoB64, active, onDone ->
              viewModel.saveServiceProfileCard(
                cardId = cardId,
                menuId = menuId,
                name = name,
                details = details,
                mobileNumber = mobile,
                photoBase64 = photoB64,
                isActive = active,
                onSaved = { onDone() }
              )
            },
            onDeleteProfileCard = { cardId, cardName ->
              viewModel.deleteServiceProfileCard(cardId, cardName)
            },
            onCallFeedback = { msg -> viewModel.postFeedback(msg) }
          )
        }
        else -> {
          AdminLoginProfilesTab(
            profiles = loginProfiles,
            isLoading = isLoadingProfiles,
            isExporting = isExportingProfiles,
            noticeMessage = profilesNotice,
            onRefreshProfiles = {
              viewModel.refreshLoginProfiles(showErrorsInSnackbar = true)
            },
            onExportPdfToUri = { uri, exportList ->
              viewModel.exportLoginProfilesToPdf(
                context = context,
                targetUri = uri,
                profilesToExport = exportList,
                exportedByEmail = signedInEmail
              )
            },
            onExportExcelToUri = { uri, exportList ->
              viewModel.exportMobileNumbersToExcel(
                context = context,
                targetUri = uri,
                profilesToExport = exportList
              )
            },
            onFeedback = { msg -> viewModel.postFeedback(msg) }
          )
        }
      }
    }
  }
}

@Composable
fun WhatsAppLinkOutlinedField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier
) {
  val normalizedExternal = WhatsAppHelper.enforceWhatsAppLinkPrefix(value)
  var tfv by remember {
    mutableStateOf(
      TextFieldValue(
        text = normalizedExternal,
        selection = TextRange(normalizedExternal.length)
      )
    )
  }

  LaunchedEffect(normalizedExternal) {
    if (tfv.text != normalizedExternal) {
      tfv = TextFieldValue(
        text = normalizedExternal,
        selection = TextRange(normalizedExternal.length)
      )
    }
  }

  OutlinedTextField(
    value = tfv,
    onValueChange = { incoming ->
      val enforced = WhatsAppHelper.enforceWhatsAppLinkPrefix(incoming.text)
      val minCursor = WHATSAPP_LINK_PREFIX.length
      val desiredCursor = if (enforced != incoming.text) {
        enforced.length
      } else {
        incoming.selection.end.coerceIn(minCursor, enforced.length)
      }
      tfv = TextFieldValue(
        text = enforced,
        selection = TextRange(desiredCursor)
      )
      if (enforced != normalizedExternal) {
        onValueChange(enforced)
      }
    },
    label = { Text(label) },
    placeholder = { Text("${WHATSAPP_LINK_PREFIX}9876543210") },
    leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
    supportingText = {
      val digitsCount = WhatsAppHelper.extractSubscriberDigits(tfv.text).length
      Text(
        text = if (digitsCount >= 6) {
          "Ready • Saved format: ${tfv.text}"
        } else {
          "Prefix $WHATSAPP_LINK_PREFIX locked — enter provider 10-digit WhatsApp number"
        }
      )
    },
    modifier = modifier
  )
}

@Composable
private fun AdminWhatsAppLinksTab(
  adminSettings: AdminSettings,
  activeServices: List<ResolvedServiceItem>,
  serviceConfigs: Map<String, ServiceConfig>,
  savingServiceId: String?,
  isSavingGlobalSettings: Boolean,
  isSignedInWithGoogle: Boolean,
  onSaveGlobalSettings: (defaultWa: String, businessName: String, autoFollowUp: Boolean, showSnackbar: Boolean) -> Unit,
  onSaveNewsPageLink: (newsLink: String, showSnackbar: Boolean) -> Unit,
  onSaveNewsPageIcon: (iconBase64: String?) -> Unit,
  onImageError: (String) -> Unit,
  onTestNewsPageLink: (newsLink: String) -> Unit,
  onAddNewService: (serviceName: String, iconBase64: String?, whatsappLink: String, instantCallNumber: String) -> Unit,
  onSaveConfig: (
    serviceId: String,
    whatsappInput: String,
    providerName: String,
    serviceName: String,
    iconBase64: String?,
    instantCallNumber: String,
    showSnackbar: Boolean
  ) -> Unit,
  onSetServiceActive: (serviceId: String, isActive: Boolean) -> Unit,
  onTestWhatsAppLink: (whatsappInput: String, serviceTitle: String) -> Unit
) {
  val hiddenServices = remember(serviceConfigs) {
    serviceConfigs.values.filter { !it.isActive && it.serviceId.isNotBlank() }
  }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 720.dp)
  ) {
    item {
      GlobalAdminSettingsCard(
        adminSettings = adminSettings,
        isSaving = isSavingGlobalSettings,
        isSignedInWithGoogle = isSignedInWithGoogle,
        onSaveSettings = onSaveGlobalSettings,
        onTestDefaultLink = { link ->
          onTestWhatsAppLink(link, "Default Admin Dispatch")
        }
      )
    }

    item {
      AdminNewsBannerCard(
        adminSettings = adminSettings,
        isSaving = isSavingGlobalSettings,
        isSignedInWithGoogle = isSignedInWithGoogle,
        onSaveNewsLink = onSaveNewsPageLink,
        onSaveNewsIcon = onSaveNewsPageIcon,
        onImageError = onImageError,
        onTestNewsLink = onTestNewsPageLink
      )
    }

    item {
      AdminAddNewServiceCard(
        defaultWhatsappLink = adminSettings.defaultWhatsappLink,
        isSaving = savingServiceId == "new_service",
        onAddService = onAddNewService
      )
    }

    item {
      Text(
        text = "Services Gallery Icons, Names & WhatsApp Links",
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 6.dp)
      )
      Text(
        text = "Upload a Gallery image for each service icon (0.8\" × 0.8\" in 3-column grid), edit Service Name, and set $WHATSAPP_LINK_PREFIX link.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }

    items(activeServices, key = { it.serviceId }) { service ->
      AdminServiceConfigCard(
        service = service,
        existingConfig = serviceConfigs[service.serviceId],
        isSaving = savingServiceId == service.serviceId,
        isSignedInWithGoogle = isSignedInWithGoogle,
        realtimeAutoSyncEnabled = adminSettings.realtimeAutoSyncEnabled,
        onSave = { link, provider, svcName, iconB64, callNum, showSnack ->
          onSaveConfig(service.serviceId, link, provider, svcName, iconB64, callNum, showSnack)
        },
        onHideService = { onSetServiceActive(service.serviceId, false) },
        onTest = { link -> onTestWhatsAppLink(link, service.serviceName) }
      )
    }

    if (hiddenServices.isNotEmpty()) {
      item {
        Text(
          text = "Hidden Services (${hiddenServices.size})",
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(top = 8.dp)
        )
      }
      items(hiddenServices, key = { "hidden_${it.serviceId}" }) { hidden ->
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = hidden.serviceName.ifBlank { hidden.serviceId },
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.weight(1f)
            )
            OutlinedButton(
              onClick = { onSetServiceActive(hidden.serviceId, true) },
              modifier = Modifier.minimumInteractiveComponentSize()
            ) {
              Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("Restore")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun GlobalAdminSettingsCard(
  adminSettings: AdminSettings,
  isSaving: Boolean,
  isSignedInWithGoogle: Boolean,
  onSaveSettings: (defaultWa: String, businessName: String, autoFollowUp: Boolean, showSnackbar: Boolean) -> Unit,
  onTestDefaultLink: (String) -> Unit
) {
  var defaultWaInput by rememberSaveable(adminSettings.defaultWhatsappLink) {
    mutableStateOf(WhatsAppHelper.enforceWhatsAppLinkPrefix(adminSettings.defaultWhatsappLink))
  }
  var businessNameInput by rememberSaveable(adminSettings.businessName) {
    mutableStateOf(adminSettings.businessName.ifBlank { "Ads Pro" })
  }
  var autoFollowUp by rememberSaveable(adminSettings.autoFollowUpEnabled) {
    mutableStateOf(adminSettings.autoFollowUpEnabled)
  }

  LaunchedEffect(
    defaultWaInput,
    businessNameInput,
    autoFollowUp,
    isSignedInWithGoogle,
    adminSettings.realtimeAutoSyncEnabled
  ) {
    if (!isSignedInWithGoogle || !adminSettings.realtimeAutoSyncEnabled) return@LaunchedEffect
    val normalizedCurrent = WhatsAppHelper.enforceWhatsAppLinkPrefix(defaultWaInput)
    val normalizedSaved = WhatsAppHelper.enforceWhatsAppLinkPrefix(adminSettings.defaultWhatsappLink)
    val cleanBiz = businessNameInput.trim().ifBlank { "Ads Pro" }
    val hasChanged = normalizedCurrent != normalizedSaved ||
      cleanBiz != adminSettings.businessName.ifBlank { "Ads Pro" } ||
      autoFollowUp != adminSettings.autoFollowUpEnabled

    if (hasChanged) {
      delay(650)
      onSaveSettings(normalizedCurrent, cleanBiz, autoFollowUp, false)
    }
  }

  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    ),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_global_settings_card")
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
            imageVector = Icons.Filled.Settings,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
          )
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              text = "Global Admin Settings",
              style = MaterialTheme.typography.titleMedium
            )
            Text(
              text = "Auto-saved in real time to Firestore (/admin_settings/whatsapp_config)",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }

      Surface(
        shape = RoundedCornerShape(8.dp),
        color = WhatsAppGreen.copy(alpha = 0.14f)
      ) {
        Text(
          text = "Saved WhatsApp Link Prefix: $WHATSAPP_LINK_PREFIX",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = WhatsAppGreen,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
      }

      OutlinedTextField(
        value = businessNameInput,
        onValueChange = { businessNameInput = it },
        label = { Text("Business Name in WhatsApp Dispatch") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_business_name_input")
      )

      WhatsAppLinkOutlinedField(
        value = defaultWaInput,
        onValueChange = { defaultWaInput = it },
        label = "Default Fallback Admin WhatsApp Link",
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_default_wa_input")
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Auto-Enable Customer WhatsApp Follow-Up",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium
          )
          Text(
            text = "Pre-checks customer follow-up message when confirming/rejecting bookings",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
          checked = autoFollowUp,
          onCheckedChange = { autoFollowUp = it },
          modifier = Modifier.testTag("admin_auto_followup_switch")
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (WhatsAppHelper.extractSubscriberDigits(defaultWaInput).length >= 6) {
          OutlinedButton(
            onClick = { onTestDefaultLink(defaultWaInput) },
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Test")
          }
        }

        Button(
          onClick = {
            onSaveSettings(defaultWaInput, businessNameInput, autoFollowUp, true)
          },
          enabled = !isSaving,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_save_global_settings")
        ) {
          if (isSaving) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp
            )
          } else {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save Settings to Firestore")
          }
        }
      }
    }
  }
}

@Composable
private fun AdminNewsBannerCard(
  adminSettings: AdminSettings,
  isSaving: Boolean,
  isSignedInWithGoogle: Boolean,
  onSaveNewsLink: (newsLink: String, showSnackbar: Boolean) -> Unit,
  onSaveNewsIcon: (iconBase64: String?) -> Unit,
  onImageError: (String) -> Unit,
  onTestNewsLink: (String) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val savedLink = ExternalLinkLauncher.normalizeExternalUrl(adminSettings.newsPageLink)
  var newsLinkInput by rememberSaveable(savedLink) { mutableStateOf(savedLink) }
  var isEncodingBanner by remember { mutableStateOf(false) }

  val customBannerBitmap = remember(adminSettings.newsPageIconBase64) {
    ServiceIconImageHelper.decodeBase64ToImageBitmap(adminSettings.newsPageIconBase64)
  }

  val galleryPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        isEncodingBanner = true
        val res = ServiceIconImageHelper.encodeWideBannerUriToBase64(context, uri)
        isEncodingBanner = false
        res.fold(
          onSuccess = { b64 ->
            onSaveNewsIcon(b64)
          },
          onFailure = { err ->
            onImageError(err.localizedMessage ?: "Failed to load selected gallery image.")
          }
        )
      }
    }
  }

  LaunchedEffect(
    newsLinkInput,
    isSignedInWithGoogle,
    adminSettings.realtimeAutoSyncEnabled
  ) {
    if (!isSignedInWithGoogle || !adminSettings.realtimeAutoSyncEnabled) return@LaunchedEffect
    val normCurrent = ExternalLinkLauncher.normalizeExternalUrl(newsLinkInput)
    if (normCurrent != savedLink && (normCurrent.isEmpty() || ExternalLinkLauncher.isValidExternalUrl(normCurrent))) {
      delay(650)
      onSaveNewsLink(normCurrent, false)
    }
  }

  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_news_banner_card")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Icon(
          imageVector = Icons.Filled.Newspaper,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary
        )
        Column {
          Text(
            text = stringResource(R.string.admin_news_link_title),
            style = MaterialTheme.typography.titleMedium
          )
          Text(
            text = "Pinned at top of home screen (full 3-icon row). Tapping opens this link in its related app.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.Black,
        modifier = Modifier
          .fillMaxWidth()
          .height(78.dp)
      ) {
        if (customBannerBitmap != null) {
          Image(
            bitmap = customBannerBitmap,
            contentDescription = stringResource(R.string.news_page_banner_desc),
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxSize()
              .padding(4.dp)
          )
        } else {
          Image(
            painter = painterResource(id = R.drawable.c_news_banner),
            contentDescription = stringResource(R.string.news_page_banner_desc),
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxSize()
              .padding(4.dp)
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        FilledTonalButton(
          onClick = {
            galleryPicker.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          enabled = !isEncodingBanner && !isSaving,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_pick_news_banner_gallery")
        ) {
          if (isEncodingBanner) {
            CircularProgressIndicator(
              modifier = Modifier.size(16.dp),
              strokeWidth = 2.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Processing image...")
          } else {
            Icon(
              imageVector = Icons.Filled.PhotoLibrary,
              contentDescription = "Choose news banner image from gallery",
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              stringResource(
                if (customBannerBitmap != null) {
                  R.string.change_news_banner_image_action
                } else {
                  R.string.upload_news_banner_image_action
                }
              )
            )
          }
        }

        if (!adminSettings.newsPageIconBase64.isNullOrBlank()) {
          OutlinedButton(
            onClick = { onSaveNewsIcon(null) },
            enabled = !isEncodingBanner && !isSaving,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("admin_reset_news_banner_button")
          ) {
            Icon(
              imageVector = Icons.Filled.DeleteOutline,
              contentDescription = "Reset to default banner image",
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(stringResource(R.string.reset_news_banner_image_action))
          }
        }
      }

      OutlinedTextField(
        value = newsLinkInput,
        onValueChange = { incoming ->
          if (incoming.length <= 500) {
            newsLinkInput = incoming
          }
        },
        label = { Text(stringResource(R.string.admin_news_link_label)) },
        placeholder = { Text("https://youtube.com/@cnews or https://cnews.in") },
        leadingIcon = { Icon(Icons.Filled.Link, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        supportingText = {
          val normalized = ExternalLinkLauncher.normalizeExternalUrl(newsLinkInput)
          Text(
            text = when {
              normalized.isBlank() -> "Enter a website, YouTube, Instagram, Facebook, Telegram, or app link."
              ExternalLinkLauncher.isValidExternalUrl(normalized) -> "Ready • Opens in related app: $normalized"
              else -> "Enter a valid URL or app link (e.g. https://...)"
            }
          )
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_news_link_input")
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (ExternalLinkLauncher.isValidExternalUrl(newsLinkInput)) {
          OutlinedButton(
            onClick = { onTestNewsLink(newsLinkInput) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("admin_test_news_link")
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.OpenInNew,
              contentDescription = "Open link",
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Open")
          }
        }

        Button(
          onClick = { onSaveNewsLink(newsLinkInput, true) },
          enabled = !isSaving,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_save_news_link")
        ) {
          if (isSaving) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp
            )
          } else {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.save_news_link_action))
          }
        }
      }
    }
  }
}

@Composable
private fun AdminServiceConfigCard(
  service: ResolvedServiceItem,
  existingConfig: ServiceConfig?,
  isSaving: Boolean,
  isSignedInWithGoogle: Boolean,
  realtimeAutoSyncEnabled: Boolean = true,
  onSave: (
    whatsappInput: String,
    providerName: String,
    serviceName: String,
    iconBase64: String?,
    instantCallNumber: String,
    showSnackbar: Boolean
  ) -> Unit,
  onHideService: () -> Unit,
  onTest: (String) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val savedLink = WhatsAppHelper.enforceWhatsAppLinkPrefix(service.whatsappLink)
  val savedProvider = service.providerName
  val savedServiceName = service.serviceName
  val savedCallNumber = service.instantCallNumber.trim()

  var whatsappInput by rememberSaveable(savedLink) { mutableStateOf(savedLink) }
  var providerName by rememberSaveable(savedProvider) { mutableStateOf(savedProvider) }
  var serviceNameInput by rememberSaveable(savedServiceName) { mutableStateOf(savedServiceName) }
  var instantCallNumberInput by rememberSaveable(savedCallNumber) { mutableStateOf(savedCallNumber) }
  var isEncodingGallery by remember { mutableStateOf(false) }

  val galleryPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        isEncodingGallery = true
        val encoded = ServiceIconImageHelper.encodeGalleryUriToBase64(context, uri)
        isEncodingGallery = false
        encoded.onSuccess { b64 ->
          onSave(
            whatsappInput,
            providerName,
            serviceNameInput.trim().ifEmpty { service.serviceName },
            b64,
            instantCallNumberInput,
            true
          )
        }
      }
    }
  }

  // Real-time debounced auto-save to Cloud Firestore whenever Admin edits Service Name, Provider, WhatsApp link, or Instant Call number
  LaunchedEffect(
    whatsappInput,
    providerName,
    serviceNameInput,
    instantCallNumberInput,
    isSignedInWithGoogle,
    realtimeAutoSyncEnabled
  ) {
    if (!isSignedInWithGoogle || !realtimeAutoSyncEnabled) return@LaunchedEffect
    val normInput = WhatsAppHelper.enforceWhatsAppLinkPrefix(whatsappInput)
    val cleanProvider = providerName.trim().ifBlank { service.providerName }
    val cleanServiceName = serviceNameInput.trim().ifBlank { service.serviceName }
    val cleanCallNumber = PhoneCallHelper.normalizeInstantCallNumber(instantCallNumberInput)
    val digitsLen = WhatsAppHelper.extractSubscriberDigits(normInput).length
    val changedFromSaved = normInput != savedLink ||
      cleanProvider != savedProvider ||
      cleanServiceName != savedServiceName ||
      cleanCallNumber != savedCallNumber

    if (changedFromSaved && (digitsLen >= 6 || existingConfig != null || cleanServiceName != savedServiceName || cleanCallNumber != savedCallNumber)) {
      delay(650)
      onSave(
        normInput,
        cleanProvider,
        cleanServiceName,
        QuickServeRepository.KEEP_EXISTING_ICON,
        cleanCallNumber,
        false
      )
    }
  }

  Card(
    shape = MaterialTheme.shapes.medium,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_service_card_${service.serviceId}")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          UploadedServiceIconBox(
            iconBase64 = service.iconBase64,
            contentDescription = service.serviceName,
            size = 64.dp
          )
          if (isEncodingGallery) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = service.serviceName,
              style = MaterialTheme.typography.titleMedium,
              modifier = Modifier.weight(1f)
            )
            IconButton(
              onClick = onHideService,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("admin_hide_${service.serviceId}")
            ) {
              Icon(
                imageVector = Icons.Filled.VisibilityOff,
                contentDescription = "Hide service",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
              )
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
              onClick = {
                galleryPicker.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              enabled = !isEncodingGallery && !isSaving,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("admin_pick_gallery_${service.serviceId}")
            ) {
              Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = if (service.iconBase64 != null) "Change Gallery Icon" else "Upload Gallery Icon",
                style = MaterialTheme.typography.labelMedium
              )
            }

            if (service.iconBase64 != null) {
              TextButton(
                onClick = {
                  onSave(
                    whatsappInput,
                    providerName,
                    serviceNameInput.trim().ifEmpty { service.serviceName },
                    null,
                    instantCallNumberInput,
                    true
                  )
                },
                enabled = !isSaving,
                modifier = Modifier.minimumInteractiveComponentSize()
              ) {
                Icon(Icons.Filled.DeleteOutline, contentDescription = "Remove icon", modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }

      OutlinedTextField(
        value = serviceNameInput,
        onValueChange = { serviceNameInput = it },
        label = { Text(stringResource(R.string.service_name_label)) },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_service_name_${service.serviceId}")
      )

      OutlinedTextField(
        value = providerName,
        onValueChange = { providerName = it },
        label = { Text("Service Provider Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )

      WhatsAppLinkOutlinedField(
        value = whatsappInput,
        onValueChange = { whatsappInput = it },
        label = "Direct WhatsApp Link ($WHATSAPP_LINK_PREFIX...)",
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_wa_input_${service.serviceId}")
      )

      OutlinedTextField(
        value = instantCallNumberInput,
        onValueChange = { incoming ->
          if (incoming.length <= 30) {
            instantCallNumberInput = incoming
          }
        },
        label = { Text(stringResource(R.string.instant_call_number_label)) },
        placeholder = { Text("+919876543210") },
        leadingIcon = { Icon(Icons.Filled.Call, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        supportingText = {
          val normalizedPreview = PhoneCallHelper.normalizeInstantCallNumber(instantCallNumberInput)
          Text(
            text = if (PhoneCallHelper.isValidCallNumber(normalizedPreview)) {
              "Calling button shown in app: $normalizedPreview"
            } else if (instantCallNumberInput.isBlank()) {
              "Optional — enter a phone or helpline number (e.g. +919876543210 or 108)"
            } else {
              "Enter at least 3 digits to display calling button in services"
            }
          )
        },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_call_number_${service.serviceId}")
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        if (WhatsAppHelper.extractSubscriberDigits(whatsappInput).length >= 6) {
          OutlinedButton(
            onClick = { onTest(whatsappInput) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Test")
          }
        }

        if (PhoneCallHelper.isValidCallNumber(instantCallNumberInput)) {
          OutlinedButton(
            onClick = { PhoneCallHelper.dialPhoneNumber(context, instantCallNumberInput) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("admin_call_test_${service.serviceId}")
          ) {
            Icon(Icons.Filled.Call, contentDescription = "Test call", modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Call")
          }
        }

        Button(
          onClick = {
            onSave(
              whatsappInput,
              providerName,
              serviceNameInput.trim().ifEmpty { service.serviceName },
              QuickServeRepository.KEEP_EXISTING_ICON,
              instantCallNumberInput,
              true
            )
          },
          enabled = !isSaving,
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("admin_save_${service.serviceId}")
        ) {
          if (isSaving) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp
            )
          } else {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Save", maxLines = 1)
          }
        }
      }
    }
  }
}
