package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminSettings
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.model.CustomerProfile
import com.example.data.model.FirebaseBackupSummary
import com.example.data.model.ServiceCardMenu
import com.example.data.model.ServiceConfig
import com.example.data.model.ServiceProfileCard
import com.example.data.repository.FirebaseBackupManager
import com.example.data.repository.QuickServeRepository
import com.example.data.repository.WhatsAppHelper
import com.example.util.ProfileExportHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AdminViewModel(
  private val repository: QuickServeRepository,
  private val backupManager: FirebaseBackupManager? = null,
  val databaseId: String = "",
  val projectId: String = ""
) : ViewModel() {

  private val _adminSettings = MutableStateFlow(repository.getCachedAdminSettings())
  val adminSettings: StateFlow<AdminSettings> = _adminSettings.asStateFlow()

  private val _serviceConfigs = MutableStateFlow<Map<String, ServiceConfig>>(
    repository.getCachedServiceConfigs()
  )
  val serviceConfigs: StateFlow<Map<String, ServiceConfig>> = _serviceConfigs.asStateFlow()

  private val _serviceCardMenus = MutableStateFlow<List<ServiceCardMenu>>(
    repository.getCachedServiceCardMenus()
  )
  val serviceCardMenus: StateFlow<List<ServiceCardMenu>> = _serviceCardMenus.asStateFlow()

  private val _serviceProfileCards = MutableStateFlow<List<ServiceProfileCard>>(
    repository.getCachedServiceProfileCards()
  )
  val serviceProfileCards: StateFlow<List<ServiceProfileCard>> = _serviceProfileCards.asStateFlow()

  private val _isSavingCardMenu = MutableStateFlow(false)
  val isSavingCardMenu: StateFlow<Boolean> = _isSavingCardMenu.asStateFlow()

  private val _bookingsState = MutableStateFlow<UiState<List<Booking>>>(UiState.Loading)
  val bookingsState: StateFlow<UiState<List<Booking>>> = _bookingsState.asStateFlow()

  private val _feedbackMessage = MutableStateFlow<String?>(null)
  val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

  private val _savingServiceId = MutableStateFlow<String?>(null)
  val savingServiceId: StateFlow<String?> = _savingServiceId.asStateFlow()

  private val _isSavingGlobalSettings = MutableStateFlow(false)
  val isSavingGlobalSettings: StateFlow<Boolean> = _isSavingGlobalSettings.asStateFlow()

  private val _realtimeSyncStatus = MutableStateFlow(
    "Connect Google Account above to sync Admin settings & links in real time to Cloud Firestore"
  )
  val realtimeSyncStatus: StateFlow<String> = _realtimeSyncStatus.asStateFlow()

  private val _isFirestoreNetworkEnabled = MutableStateFlow(true)
  val isFirestoreNetworkEnabled: StateFlow<Boolean> = _isFirestoreNetworkEnabled.asStateFlow()

  private val _isBackupBusy = MutableStateFlow(false)
  val isBackupBusy: StateFlow<Boolean> = _isBackupBusy.asStateFlow()

  private val _lastBackupOperationTitle = MutableStateFlow<String?>(null)
  val lastBackupOperationTitle: StateFlow<String?> = _lastBackupOperationTitle.asStateFlow()

  private val _lastBackupSummary = MutableStateFlow<FirebaseBackupSummary?>(null)
  val lastBackupSummary: StateFlow<FirebaseBackupSummary?> = _lastBackupSummary.asStateFlow()

  private val _lastExportedJsonPreview = MutableStateFlow<String?>(null)
  val lastExportedJsonPreview: StateFlow<String?> = _lastExportedJsonPreview.asStateFlow()

  private val _loginProfiles = MutableStateFlow<List<CustomerProfile>>(
    repository.getCachedLoginProfiles()
  )
  val loginProfiles: StateFlow<List<CustomerProfile>> = _loginProfiles.asStateFlow()

  private val _isLoadingProfiles = MutableStateFlow(false)
  val isLoadingProfiles: StateFlow<Boolean> = _isLoadingProfiles.asStateFlow()

  private val _profilesNotice = MutableStateFlow<String?>(null)
  val profilesNotice: StateFlow<String?> = _profilesNotice.asStateFlow()

  private val _isExportingProfiles = MutableStateFlow(false)
  val isExportingProfiles: StateFlow<Boolean> = _isExportingProfiles.asStateFlow()

  private var activeCloudUid: String? = null
  private var cloudSettingsJob: Job? = null
  private var cloudConfigsJob: Job? = null
  private var cloudMenusJob: Job? = null
  private var cloudProfileCardsJob: Job? = null
  private var cloudBookingsJob: Job? = null

  private val timeFormat = SimpleDateFormat("hh:mm:ss a", Locale.getDefault())

  fun onCloudAuthChanged(isSignedInWithGoogle: Boolean, currentUid: String? = null) {
    if (!isSignedInWithGoogle) {
      activeCloudUid = null
      cloudSettingsJob?.cancel()
      cloudConfigsJob?.cancel()
      cloudMenusJob?.cancel()
      cloudProfileCardsJob?.cancel()
      cloudBookingsJob?.cancel()
      _adminSettings.value = repository.getCachedAdminSettings()
      _serviceConfigs.value = repository.getCachedServiceConfigs()
      _serviceCardMenus.value = repository.getCachedServiceCardMenus()
      _serviceProfileCards.value = repository.getCachedServiceProfileCards()
      _loginProfiles.value = repository.getCachedLoginProfiles()
      _profilesNotice.value =
        "Offline Local Mode • Connect Admin Gmail above to fetch live registered user profiles."
      _lastBackupSummary.value = null
      _lastExportedJsonPreview.value = null
      _realtimeSyncStatus.value =
        "Offline Local Mode • Connect Google to enable realtime Cloud Firestore sync"
      _bookingsState.value = UiState.Error(
        "Connect with Google to load & respond to live Cloud Firestore customer bookings."
      )
      return
    }

    if (currentUid != null && activeCloudUid != null && currentUid != activeCloudUid) {
      cloudSettingsJob?.cancel()
      cloudConfigsJob?.cancel()
      cloudMenusJob?.cancel()
      cloudProfileCardsJob?.cancel()
      cloudBookingsJob?.cancel()
      _lastBackupSummary.value = null
      _lastExportedJsonPreview.value = null
      _profilesNotice.value = null
    }
    if (currentUid != null) {
      activeCloudUid = currentUid
    }

    _realtimeSyncStatus.value = "Cloud Firestore Realtime Sync Active — Listening for live updates"

    viewModelScope.launch {
      repository.syncPendingLocalConfigsToCloud()
    }
    refreshLoginProfiles(showErrorsInSnackbar = false)

    if (cloudSettingsJob?.isActive != true) {
      cloudSettingsJob = viewModelScope.launch {
        repository.observeAdminSettings()
          .catch { e ->
            Log.w(TAG, "Admin observeAdminSettings fallback to cache", e)
            _adminSettings.value = repository.getCachedAdminSettings()
          }
          .collect { liveSettings ->
            _adminSettings.value = liveSettings
          }
      }
    }

    if (cloudConfigsJob?.isActive != true) {
      cloudConfigsJob = viewModelScope.launch {
        repository.observeActiveServiceConfigs()
          .catch { e ->
            Log.w(TAG, "Admin observeActiveServiceConfigs fallback to cache", e)
            _serviceConfigs.value = repository.getCachedServiceConfigs()
          }
          .collect { merged ->
            _serviceConfigs.value = merged
          }
      }
    }

    if (cloudMenusJob?.isActive != true) {
      cloudMenusJob = viewModelScope.launch {
        repository.observeServiceCardMenus()
          .catch { e ->
            Log.w(TAG, "Admin observeServiceCardMenus fallback to cache", e)
            _serviceCardMenus.value = repository.getCachedServiceCardMenus()
          }
          .collect { menus ->
            _serviceCardMenus.value = menus
          }
      }
    }

    if (cloudProfileCardsJob?.isActive != true) {
      cloudProfileCardsJob = viewModelScope.launch {
        repository.observeServiceProfileCards()
          .catch { e ->
            Log.w(TAG, "Admin observeServiceProfileCards fallback to cache", e)
            _serviceProfileCards.value = repository.getCachedServiceProfileCards()
          }
          .collect { cards ->
            _serviceProfileCards.value = cards
          }
      }
    }

    if (cloudBookingsJob?.isActive != true) {
      _bookingsState.value = UiState.Loading
      cloudBookingsJob = viewModelScope.launch {
        repository.observeProviderAndAdminBookings()
          .catch { e ->
            Log.w(TAG, "Admin observeProviderAndAdminBookings failed", e)
            _bookingsState.value = UiState.Error(
              e.localizedMessage ?: "Failed to load live bookings."
            )
          }
          .collect { list ->
            _bookingsState.value = UiState.Success(list)
          }
      }
    }
  }

  fun saveGlobalAdminSettings(
    defaultWhatsappLinkOrNumber: String,
    businessName: String,
    autoFollowUpEnabled: Boolean,
    showSnackbar: Boolean = false
  ) {
    viewModelScope.launch {
      _isSavingGlobalSettings.value = true
      _realtimeSyncStatus.value = "Saving global Admin settings to Cloud Firestore..."
      val result = repository.saveAdminSettingsRealtime(
        defaultWhatsappInput = defaultWhatsappLinkOrNumber,
        businessName = businessName,
        autoFollowUpEnabled = autoFollowUpEnabled,
        newsPageLinkInput = QuickServeRepository.KEEP_EXISTING_NEWS_LINK,
        newsPageIconBase64Input = QuickServeRepository.KEEP_EXISTING_ICON
      )
      _isSavingGlobalSettings.value = false
      result.fold(
        onSuccess = { saved ->
          _adminSettings.value = saved
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Synced to Cloud Firestore • Global settings saved at $stamp"
          if (showSnackbar) {
            _feedbackMessage.value =
              "Admin settings saved to Cloud Firestore (${saved.defaultWhatsappLink})."
          }
        },
        onFailure = { err ->
          val msg = err.localizedMessage ?: "Failed to sync Admin settings to Firestore."
          _realtimeSyncStatus.value = msg
          if (showSnackbar) {
            _feedbackMessage.value = msg
          }
        }
      )
    }
  }

  fun saveNewsPageLink(
    newsLinkInput: String,
    showSnackbar: Boolean = true
  ) {
    viewModelScope.launch {
      val current = _adminSettings.value
      _isSavingGlobalSettings.value = true
      _realtimeSyncStatus.value = "Saving News Page link to Cloud Firestore..."
      val result = repository.saveAdminSettingsRealtime(
        defaultWhatsappInput = current.defaultWhatsappLink,
        businessName = current.businessName,
        autoFollowUpEnabled = current.autoFollowUpEnabled,
        newsPageLinkInput = newsLinkInput,
        newsPageIconBase64Input = QuickServeRepository.KEEP_EXISTING_ICON
      )
      _isSavingGlobalSettings.value = false
      result.fold(
        onSuccess = { saved ->
          _adminSettings.value = saved
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Synced News Page link to Cloud Firestore at $stamp"
          if (showSnackbar) {
            _feedbackMessage.value = if (saved.newsPageLink.isNotBlank()) {
              "Saved News Page link (${saved.newsPageLink})."
            } else {
              "Cleared News Page link."
            }
          }
        },
        onFailure = { err ->
          _adminSettings.value = repository.getCachedAdminSettings()
          val msg = err.localizedMessage ?: "Failed to sync News Page link to Firestore."
          _realtimeSyncStatus.value = msg
          if (showSnackbar) {
            _feedbackMessage.value = msg
          }
        }
      )
    }
  }

  fun saveNewsPageIcon(iconBase64: String?) {
    viewModelScope.launch {
      val current = _adminSettings.value
      _isSavingGlobalSettings.value = true
      _realtimeSyncStatus.value = "Saving News Page banner image to Cloud Firestore..."
      val result = repository.saveAdminSettingsRealtime(
        defaultWhatsappInput = current.defaultWhatsappLink,
        businessName = current.businessName,
        autoFollowUpEnabled = current.autoFollowUpEnabled,
        newsPageLinkInput = QuickServeRepository.KEEP_EXISTING_NEWS_LINK,
        newsPageIconBase64Input = iconBase64
      )
      _isSavingGlobalSettings.value = false
      result.fold(
        onSuccess = { saved ->
          _adminSettings.value = saved
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Synced News Page banner image to Cloud Firestore at $stamp"
          _feedbackMessage.value = if (!saved.newsPageIconBase64.isNullOrBlank()) {
            "Updated News Page banner image."
          } else {
            "Reset News Page banner to default C-NEWS image."
          }
        },
        onFailure = { err ->
          _adminSettings.value = repository.getCachedAdminSettings()
          val msg = err.localizedMessage ?: "Failed to sync News Page banner image."
          _realtimeSyncStatus.value = msg
          _feedbackMessage.value = msg
        }
      )
    }
  }

  fun updateFirestorePreferences(
    offlinePersistenceEnabled: Boolean,
    realtimeAutoSyncEnabled: Boolean
  ) {
    viewModelScope.launch {
      val current = _adminSettings.value
      _isSavingGlobalSettings.value = true
      val result = repository.saveAdminSettingsRealtime(
        defaultWhatsappInput = current.defaultWhatsappLink,
        businessName = current.businessName,
        autoFollowUpEnabled = current.autoFollowUpEnabled,
        offlinePersistenceEnabled = offlinePersistenceEnabled,
        realtimeAutoSyncEnabled = realtimeAutoSyncEnabled
      )
      _isSavingGlobalSettings.value = false
      result.fold(
        onSuccess = { saved ->
          _adminSettings.value = saved
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Synced Firebase preferences to Cloud Firestore at $stamp"
          _feedbackMessage.value = "Firebase & cache preferences updated."
        },
        onFailure = { err ->
          // Local preference was still saved to SharedPreferences
          _adminSettings.value = repository.getCachedAdminSettings()
          val msg = err.localizedMessage ?: "Saved preferences locally (connect Google for cloud sync)."
          _realtimeSyncStatus.value = msg
          _feedbackMessage.value = msg
        }
      )
    }
  }

  fun toggleFirestoreNetwork(enabled: Boolean) {
    val manager = backupManager ?: return
    viewModelScope.launch {
      _isBackupBusy.value = true
      val res = manager.setFirestoreNetworkEnabled(enabled)
      _isBackupBusy.value = false
      res.fold(
        onSuccess = {
          _isFirestoreNetworkEnabled.value = enabled
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value = if (enabled) {
            "Cloud Firestore Network ONLINE • Resumed live sync at $stamp"
          } else {
            "Cloud Firestore Network PAUSED • Operating on local cache ($stamp)"
          }
          _feedbackMessage.value = if (enabled) {
            "Cloud Firestore live network connection enabled."
          } else {
            "Cloud Firestore switched to Offline Mode."
          }
        },
        onFailure = { err ->
          _feedbackMessage.value =
            err.localizedMessage ?: "Failed to toggle Firestore network state."
        }
      )
    }
  }

  fun forceSyncLocalToCloud() {
    viewModelScope.launch {
      _isBackupBusy.value = true
      _realtimeSyncStatus.value = "Pushing local cached settings & service configs to Cloud Firestore..."
      try {
        repository.syncPendingLocalConfigsToCloud()
        val stamp = timeFormat.format(Date())
        _realtimeSyncStatus.value = "Force-synced local cache to Cloud Firestore at $stamp"
        _feedbackMessage.value = "Local cache force-synced to Cloud Firestore."
      } catch (e: Exception) {
        _feedbackMessage.value = e.localizedMessage ?: "Force sync failed."
      } finally {
        _isBackupBusy.value = false
      }
    }
  }

  fun clearLocalCache() {
    repository.clearLocalServiceCache()
    _feedbackMessage.value = "Cleared local mirrored service cache on this device."
  }

  fun generateExportPreview(showSnackbar: Boolean = true) {
    val manager = backupManager ?: return
    viewModelScope.launch {
      _isBackupBusy.value = true
      val res = manager.exportAllDataAsJson(databaseId)
      _isBackupBusy.value = false
      res.fold(
        onSuccess = { exported ->
          _lastExportedJsonPreview.value = exported.jsonContent
          _lastBackupOperationTitle.value = "Cloud Snapshot Ready"
          _lastBackupSummary.value = exported.summary
          if (showSnackbar) {
            _feedbackMessage.value =
              "Loaded snapshot: ${exported.summary.serviceConfigsCount} services, " +
                "${exported.summary.usersCount} users, ${exported.summary.bookingsCount} bookings."
          }
        },
        onFailure = { err ->
          _feedbackMessage.value =
            err.localizedMessage ?: "Failed to read Firebase data for export."
        }
      )
    }
  }

  fun exportAllDataToUri(context: Context, targetUri: Uri) {
    val manager = backupManager ?: return
    viewModelScope.launch {
      _isBackupBusy.value = true
      _realtimeSyncStatus.value = "Exporting all Firebase collections to JSON file..."
      val exportRes = manager.exportAllDataAsJson(databaseId)
      exportRes.fold(
        onSuccess = { exported ->
          val writeResult = withContext(Dispatchers.IO) {
            runCatching {
              val stream = context.contentResolver.openOutputStream(targetUri, "wt")
                ?: context.contentResolver.openOutputStream(targetUri)
                ?: throw IllegalStateException("Unable to open selected file for writing.")
              stream.use { out ->
                out.write(exported.jsonContent.toByteArray(Charsets.UTF_8))
                out.flush()
              }
            }
          }
          _isBackupBusy.value = false
          writeResult.fold(
            onSuccess = {
              _lastExportedJsonPreview.value = exported.jsonContent
              _lastBackupOperationTitle.value = "JSON Export Complete"
              _lastBackupSummary.value = exported.summary
              val stamp = timeFormat.format(Date())
              _realtimeSyncStatus.value =
                "Exported Firebase backup JSON at $stamp"
              _feedbackMessage.value =
                "Exported JSON (${exported.summary.serviceConfigsCount} services, " +
                  "${exported.summary.usersCount} users, ${exported.summary.bookingsCount} bookings)."
            },
            onFailure = { writeErr ->
              _feedbackMessage.value =
                writeErr.localizedMessage ?: "Failed writing JSON file."
            }
          )
        },
        onFailure = { err ->
          _isBackupBusy.value = false
          _feedbackMessage.value =
            err.localizedMessage ?: "Failed to export Firebase data."
        }
      )
    }
  }

  fun importAllDataFromUri(context: Context, sourceUri: Uri) {
    viewModelScope.launch {
      _isBackupBusy.value = true
      _realtimeSyncStatus.value = "Reading selected JSON backup file..."
      val readResult = withContext(Dispatchers.IO) {
        runCatching {
          val stream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Unable to open selected JSON file.")
          stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
      }
      readResult.fold(
        onSuccess = { rawJson ->
          importAllDataFromRawJsonInternal(rawJson)
        },
        onFailure = { err ->
          _isBackupBusy.value = false
          _feedbackMessage.value =
            err.localizedMessage ?: "Could not read selected JSON file."
        }
      )
    }
  }

  fun importAllDataFromRawJson(rawJson: String) {
    viewModelScope.launch {
      _isBackupBusy.value = true
      importAllDataFromRawJsonInternal(rawJson)
    }
  }

  private suspend fun importAllDataFromRawJsonInternal(rawJson: String) {
    val manager = backupManager
    if (manager == null) {
      _isBackupBusy.value = false
      _feedbackMessage.value = "Backup manager unavailable."
      return
    }
    _realtimeSyncStatus.value = "Importing JSON backup into Cloud Firestore..."
    val importRes = manager.importAllDataFromJson(rawJson)
    _isBackupBusy.value = false
    importRes.fold(
      onSuccess = { summary ->
        _adminSettings.value = repository.getCachedAdminSettings()
        val updatedLocal = repository.getCachedServiceConfigs()
        if (updatedLocal.isNotEmpty()) {
          _serviceConfigs.value = _serviceConfigs.value + updatedLocal
        }
        val updatedMenus = repository.getCachedServiceCardMenus()
        if (updatedMenus.isNotEmpty()) {
          _serviceCardMenus.value = updatedMenus
        }
        val updatedCards = repository.getCachedServiceProfileCards()
        if (updatedCards.isNotEmpty()) {
          _serviceProfileCards.value = updatedCards
        }
        _lastBackupOperationTitle.value = "JSON Import Complete"
        _lastBackupSummary.value = summary
        val stamp = timeFormat.format(Date())
        _realtimeSyncStatus.value =
          "Imported JSON backup into Cloud Firestore at $stamp"
        _feedbackMessage.value =
          "Imported ${summary.serviceConfigsCount} services, ${summary.serviceCardMenusCount} menus, " +
            "${summary.serviceProfileCardsCount} cards, ${summary.usersCount} users, ${summary.bookingsCount} bookings."
      },
      onFailure = { err ->
        val msg = err.localizedMessage ?: "Invalid JSON backup file."
        _realtimeSyncStatus.value = msg
        _feedbackMessage.value = "Import failed: $msg"
      }
    )
  }

  fun saveServiceWhatsAppLink(
    serviceId: String,
    whatsappLinkOrNumber: String,
    providerName: String,
    serviceName: String? = null,
    iconBase64: String? = QuickServeRepository.KEEP_EXISTING_ICON,
    instantCallNumber: String = QuickServeRepository.KEEP_EXISTING_CALL_NUMBER,
    showSnackbar: Boolean = true
  ) {
    viewModelScope.launch {
      _savingServiceId.value = serviceId
      _realtimeSyncStatus.value = "Syncing $serviceId icon & settings to Cloud Firestore..."
      val result = repository.saveServiceConfig(
        serviceId = serviceId,
        whatsappInput = whatsappLinkOrNumber,
        providerNameInput = providerName,
        serviceNameInput = serviceName,
        iconBase64Input = iconBase64,
        isActive = true,
        instantCallNumberInput = instantCallNumber
      )
      _savingServiceId.value = null
      result.fold(
        onSuccess = { saved ->
          _serviceConfigs.value = _serviceConfigs.value + (serviceId to saved)
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Synced to Cloud Firestore • ${saved.serviceName} saved at $stamp"
          if (showSnackbar) {
            _feedbackMessage.value =
              "Saved '${saved.serviceName}' (${saved.whatsappLink}) to Cloud Firestore."
          }
        },
        onFailure = { err ->
          val msg = err.localizedMessage ?: "Failed to save service configuration."
          _realtimeSyncStatus.value = msg
          if (showSnackbar) {
            _feedbackMessage.value = msg
          }
        }
      )
    }
  }

  fun addNewService(
    serviceName: String,
    iconBase64: String?,
    whatsappLinkOrNumber: String,
    providerName: String = "",
    instantCallNumber: String = "",
    onAdded: () -> Unit = {}
  ) {
    viewModelScope.launch {
      _savingServiceId.value = "new_service"
      _realtimeSyncStatus.value = "Adding new service '$serviceName' to Cloud Firestore..."
      val result = repository.addCustomService(
        serviceName = serviceName,
        iconBase64 = iconBase64,
        whatsappInput = whatsappLinkOrNumber,
        providerNameInput = providerName,
        instantCallNumberInput = instantCallNumber
      )
      _savingServiceId.value = null
      result.fold(
        onSuccess = { created ->
          _serviceConfigs.value = _serviceConfigs.value + (created.serviceId to created)
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Synced to Cloud Firestore • Added '${created.serviceName}' at $stamp"
          _feedbackMessage.value = "Added '${created.serviceName}' to services grid."
          onAdded()
        },
        onFailure = { err ->
          val msg = err.localizedMessage ?: "Failed to add new service."
          _realtimeSyncStatus.value = msg
          _feedbackMessage.value = msg
        }
      )
    }
  }

  fun setServiceActive(serviceId: String, isActive: Boolean) {
    viewModelScope.launch {
      _savingServiceId.value = serviceId
      val result = repository.setServiceActive(serviceId, isActive)
      _savingServiceId.value = null
      result.fold(
        onSuccess = { updated ->
          _serviceConfigs.value = _serviceConfigs.value + (serviceId to updated)
          val actionWord = if (isActive) "Restored" else "Hidden"
          _feedbackMessage.value = "$actionWord '${updated.serviceName}'."
        },
        onFailure = { err ->
          _feedbackMessage.value = err.localizedMessage ?: "Could not update service visibility."
        }
      )
    }
  }

  fun saveServiceCardMenu(
    menuId: String? = null,
    menuName: String,
    iconBase64: String? = QuickServeRepository.KEEP_EXISTING_ICON,
    isActive: Boolean = true,
    onSaved: (ServiceCardMenu) -> Unit = {}
  ) {
    viewModelScope.launch {
      _isSavingCardMenu.value = true
      val result = repository.saveServiceCardMenu(
        menuIdInput = menuId,
        menuName = menuName,
        iconBase64Input = iconBase64,
        isActive = isActive
      )
      _isSavingCardMenu.value = false
      result.fold(
        onSuccess = { saved ->
          _serviceCardMenus.value = repository.getCachedServiceCardMenus()
            .ifEmpty {
              (_serviceCardMenus.value.filterNot { it.menuId == saved.menuId } + saved)
                .sortedWith(compareBy<ServiceCardMenu> { it.sortOrder }.thenBy { it.menuName })
            }
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value = "Synced Service Card Menu '${saved.menuName}' at $stamp"
          _feedbackMessage.value = "Saved Service Card Menu '${saved.menuName}'."
          onSaved(saved)
        },
        onFailure = { err ->
          _serviceCardMenus.value = repository.getCachedServiceCardMenus()
          _feedbackMessage.value = err.localizedMessage ?: "Could not save Service Card Menu."
        }
      )
    }
  }

  fun deleteServiceCardMenu(menuId: String, menuName: String) {
    viewModelScope.launch {
      _isSavingCardMenu.value = true
      val result = repository.deleteServiceCardMenu(menuId)
      _isSavingCardMenu.value = false
      _serviceCardMenus.value = repository.getCachedServiceCardMenus()
      _serviceProfileCards.value = repository.getCachedServiceProfileCards()
      result.fold(
        onSuccess = {
          _feedbackMessage.value = "Deleted Service Card Menu '$menuName' and its profile cards."
        },
        onFailure = { err ->
          _feedbackMessage.value = err.localizedMessage ?: "Failed to delete menu."
        }
      )
    }
  }

  fun saveServiceProfileCard(
    cardId: String? = null,
    menuId: String,
    name: String,
    details: String,
    mobileNumber: String,
    photoBase64: String? = QuickServeRepository.KEEP_EXISTING_ICON,
    isActive: Boolean = true,
    onSaved: (ServiceProfileCard) -> Unit = {}
  ) {
    viewModelScope.launch {
      _isSavingCardMenu.value = true
      val result = repository.saveServiceProfileCard(
        cardIdInput = cardId,
        menuId = menuId,
        name = name,
        details = details,
        mobileNumber = mobileNumber,
        photoBase64Input = photoBase64,
        isActive = isActive
      )
      _isSavingCardMenu.value = false
      result.fold(
        onSuccess = { saved ->
          _serviceProfileCards.value = repository.getCachedServiceProfileCards()
            .ifEmpty {
              (_serviceProfileCards.value.filterNot { it.cardId == saved.cardId } + saved)
                .sortedWith(compareBy<ServiceProfileCard> { it.sortOrder }.thenBy { it.name })
            }
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value = "Synced Profile Card '${saved.name}' at $stamp"
          _feedbackMessage.value = "Saved Profile Card '${saved.name}' (${saved.mobileNumber})."
          onSaved(saved)
        },
        onFailure = { err ->
          _serviceProfileCards.value = repository.getCachedServiceProfileCards()
          _feedbackMessage.value = err.localizedMessage ?: "Could not save Profile Card."
        }
      )
    }
  }

  fun deleteServiceProfileCard(cardId: String, cardName: String) {
    viewModelScope.launch {
      _isSavingCardMenu.value = true
      val result = repository.deleteServiceProfileCard(cardId)
      _isSavingCardMenu.value = false
      _serviceProfileCards.value = repository.getCachedServiceProfileCards()
      result.fold(
        onSuccess = {
          _feedbackMessage.value = "Deleted Profile Card '$cardName'."
        },
        onFailure = { err ->
          _feedbackMessage.value = err.localizedMessage ?: "Failed to delete Profile Card."
        }
      )
    }
  }

  fun respondToCustomerBooking(
    booking: Booking,
    newStatus: BookingStatus,
    note: String?,
    onSuccess: (Booking) -> Unit = {}
  ) {
    viewModelScope.launch {
      val result = repository.respondToBooking(
        bookingId = booking.id,
        newStatus = newStatus,
        responseNote = note,
        responderLabel = "Service Provider / Admin"
      )
      result.fold(
        onSuccess = {
          val updatedBooking = booking.copy(
            status = newStatus.wireValue,
            providerResponseNote = note?.trim()?.takeIf { it.isNotEmpty() }
          )
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Synced to Cloud Firestore • Booking ${booking.bookingCode} updated at $stamp"
          _feedbackMessage.value =
            "Booking ${booking.bookingCode} marked ${newStatus.displayLabel}."
          onSuccess(updatedBooking)
        },
        onFailure = { err ->
          _feedbackMessage.value = err.localizedMessage ?: "Unable to update booking status."
        }
      )
    }
  }

  fun applyRawProviderWhatsAppReply(rawReply: String) {
    val parsed = WhatsAppHelper.parseProviderWhatsAppReply(rawReply)
    if (parsed == null || parsed.bookingCode == null) {
      _feedbackMessage.value =
        "Format reply as: CONFIRM QS-XXXXXX: <note> or REJECT QS-XXXXXX: <reason>"
      return
    }
    val currentList = (_bookingsState.value as? UiState.Success)?.data.orEmpty()
    val matching = currentList.find {
      it.bookingCode.equals(parsed.bookingCode, ignoreCase = true)
    }
    if (matching == null) {
      _feedbackMessage.value = "No booking found with code ${parsed.bookingCode}."
      return
    }
    respondToCustomerBooking(
      booking = matching,
      newStatus = parsed.status,
      note = parsed.note
    )
  }

  fun refreshLoginProfiles(showErrorsInSnackbar: Boolean = false) {
    viewModelScope.launch {
      _isLoadingProfiles.value = true
      val res = repository.fetchAllLoginProfiles()
      _isLoadingProfiles.value = false
      res.fold(
        onSuccess = { loaded ->
          _loginProfiles.value = loaded.profiles
          _profilesNotice.value = loaded.notice
          if (showErrorsInSnackbar) {
            _feedbackMessage.value = "Loaded ${loaded.profiles.size} login profile(s)."
          }
        },
        onFailure = { err ->
          val msg = err.localizedMessage ?: "Failed to load login profiles."
          _profilesNotice.value = msg
          if (showErrorsInSnackbar) {
            _feedbackMessage.value = msg
          }
        }
      )
    }
  }

  fun exportLoginProfilesToPdf(
    context: Context,
    targetUri: Uri,
    profilesToExport: List<CustomerProfile> = _loginProfiles.value,
    exportedByEmail: String? = null
  ) {
    viewModelScope.launch {
      _isExportingProfiles.value = true
      val businessName = _adminSettings.value.businessName.ifBlank { "Ads Pro" }
      val writeRes = withContext(Dispatchers.IO) {
        runCatching {
          val stream = context.contentResolver.openOutputStream(targetUri, "wt")
            ?: context.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("Unable to open selected PDF destination.")
          stream.use { out ->
            ProfileExportHelper.writeLoginProfilesPdf(
              profiles = profilesToExport,
              outputStream = out,
              businessName = businessName,
              exportedByEmail = exportedByEmail
            )
          }
        }
      }
      _isExportingProfiles.value = false
      writeRes.fold(
        onSuccess = {
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Exported ${profilesToExport.size} login profile(s) to PDF at $stamp"
          _feedbackMessage.value =
            "Exported ${profilesToExport.size} login profile(s) as PDF."
        },
        onFailure = { err ->
          _feedbackMessage.value =
            "PDF export failed: ${err.localizedMessage ?: "Unable to write file."}"
        }
      )
    }
  }

  fun exportMobileNumbersToExcel(
    context: Context,
    targetUri: Uri,
    profilesToExport: List<CustomerProfile> = _loginProfiles.value
  ) {
    viewModelScope.launch {
      _isExportingProfiles.value = true
      val writeRes = withContext(Dispatchers.IO) {
        runCatching {
          val stream = context.contentResolver.openOutputStream(targetUri, "wt")
            ?: context.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("Unable to open selected Excel destination.")
          stream.use { out ->
            ProfileExportHelper.writeMobileNumbersExcelXlsx(
              profiles = profilesToExport,
              outputStream = out
            )
          }
        }
      }
      _isExportingProfiles.value = false
      writeRes.fold(
        onSuccess = {
          val stamp = timeFormat.format(Date())
          _realtimeSyncStatus.value =
            "Exported ${profilesToExport.size} contact(s) to Excel (.xlsx) at $stamp"
          _feedbackMessage.value =
            "Exported ${profilesToExport.size} name & mobile number(s) in Excel (.xlsx) format."
        },
        onFailure = { err ->
          _feedbackMessage.value =
            "Excel export failed: ${err.localizedMessage ?: "Unable to write file."}"
        }
      )
    }
  }

  fun postFeedback(message: String) {
    _feedbackMessage.value = message
    _realtimeSyncStatus.value = message
  }

  fun clearFeedback() {
    _feedbackMessage.value = null
  }

  companion object {
    private const val TAG = "AdminVM"
  }
}
