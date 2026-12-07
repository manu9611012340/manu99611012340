package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminSettings
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.model.CustomerProfile
import com.example.data.model.ServiceCardMenu
import com.example.data.model.ServiceConfig
import com.example.data.model.ServiceProfileCard
import com.example.data.repository.QuickServeRepository
import com.example.data.repository.WhatsAppHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

class CustomerViewModel(
  private val repository: QuickServeRepository,
  private val currentUserId: String
) : ViewModel() {

  private val knownStatuses = mutableMapOf<String, BookingStatus>()
  private var initialSnapshotLoaded = false

  private val _statusNotificationEvents = MutableSharedFlow<Booking>(extraBufferCapacity = 8)
  val statusNotificationEvents: SharedFlow<Booking> = _statusNotificationEvents.asSharedFlow()

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _isSubmitting = MutableStateFlow(false)
  val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

  val profileState: StateFlow<UiState<CustomerProfile?>> =
    repository.observeCustomerProfile(currentUserId)
      .map<CustomerProfile?, UiState<CustomerProfile?>> { UiState.Success(it) }
      .catch { error ->
        Log.w(TAG, "Error observing customer profile", error)
        emit(UiState.Error(error.localizedMessage ?: "Failed to load customer profile"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
      )

  val adminSettingsState: StateFlow<AdminSettings> =
    repository.observeAdminSettings()
      .catch { error ->
        Log.w(TAG, "Error observing admin settings, falling back to cache", error)
        emit(repository.getCachedAdminSettings())
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = repository.getCachedAdminSettings()
      )

  val serviceConfigsState: StateFlow<UiState<Map<String, ServiceConfig>>> =
    repository.observeActiveServiceConfigs()
      .map<Map<String, ServiceConfig>, UiState<Map<String, ServiceConfig>>> { UiState.Success(it) }
      .catch { error ->
        Log.w(TAG, "Error observing service configs", error)
        emit(UiState.Success(repository.getCachedServiceConfigs()))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Success(repository.getCachedServiceConfigs())
      )

  val serviceCardMenusState: StateFlow<List<ServiceCardMenu>> =
    repository.observeServiceCardMenus()
      .catch { error ->
        Log.w(TAG, "Error observing service card menus", error)
        emit(repository.getCachedServiceCardMenus())
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = repository.getCachedServiceCardMenus()
      )

  val serviceProfileCardsState: StateFlow<List<ServiceProfileCard>> =
    repository.observeServiceProfileCards()
      .catch { error ->
        Log.w(TAG, "Error observing service profile cards", error)
        emit(repository.getCachedServiceProfileCards())
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = repository.getCachedServiceProfileCards()
      )

  val bookingsState: StateFlow<UiState<List<Booking>>> =
    repository.observeUserBookings()
      .onEach { bookings ->
        detectProviderStatusTransitions(bookings)
      }
      .map<List<Booking>, UiState<List<Booking>>> { UiState.Success(it) }
      .catch { error ->
        Log.w(TAG, "Error observing bookings", error)
        emit(UiState.Error(error.localizedMessage ?: "Failed to load bookings"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = UiState.Loading
      )

  init {
    viewModelScope.launch {
      repository.syncPendingLocalConfigsToCloud()
    }
  }

  private fun detectProviderStatusTransitions(bookings: List<Booking>) {
    if (!initialSnapshotLoaded) {
      for (b in bookings) {
        knownStatuses[b.id] = b.parsedStatus
      }
      initialSnapshotLoaded = true
      return
    }
    for (b in bookings) {
      val previous = knownStatuses[b.id]
      val current = b.parsedStatus
      knownStatuses[b.id] = current
      if (previous != null &&
        previous != current &&
        (current == BookingStatus.CONFIRMED || current == BookingStatus.REJECTED)
      ) {
        _statusNotificationEvents.tryEmit(b)
      }
    }
  }

  fun saveCustomerProfile(
    name: String,
    mobileNumber: String,
    address: String,
    location: String,
    googleMapsLink: String? = null,
    onSuccess: () -> Unit = {}
  ) {
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.saveCustomerProfile(
        name = name,
        mobileNumber = mobileNumber,
        address = address,
        location = location,
        googleMapsLink = googleMapsLink
      )
      _isSubmitting.value = false
      result.fold(
        onSuccess = {
          _actionMessage.value = "Profile, Google Maps link & WhatsApp link saved."
          onSuccess()
        },
        onFailure = { err ->
          _actionMessage.value = err.localizedMessage ?: "Could not save profile details."
        }
      )
    }
  }

  fun bookService(
    profile: CustomerProfile,
    serviceId: String,
    notes: String,
    onBooked: (Booking) -> Unit
  ) {
    val configsMap = (serviceConfigsState.value as? UiState.Success)?.data.orEmpty()
    val serviceConfig = configsMap[serviceId]
    val liveAdminSettings = adminSettingsState.value
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.createBooking(
        profile = profile,
        serviceId = serviceId,
        notes = notes,
        serviceConfig = serviceConfig,
        adminSettings = liveAdminSettings
      )
      _isSubmitting.value = false
      result.fold(
        onSuccess = { booking ->
          knownStatuses[booking.id] = BookingStatus.PENDING
          _actionMessage.value = "Booking ${booking.bookingCode} created! Opening WhatsApp..."
          onBooked(booking)
        },
        onFailure = { err ->
          _actionMessage.value = err.localizedMessage ?: "Booking failed. Please check your profile."
        }
      )
    }
  }

  fun cancelBooking(bookingId: String) {
    viewModelScope.launch {
      val result = repository.cancelBooking(bookingId)
      result.fold(
        onSuccess = { _actionMessage.value = "Booking cancelled." },
        onFailure = { err -> _actionMessage.value = err.localizedMessage ?: "Unable to cancel booking." }
      )
    }
  }

  fun applyProviderResponse(
    bookingId: String,
    status: BookingStatus,
    note: String?,
    responderLabel: String = "WhatsApp Service Provider",
    onUpdated: () -> Unit = {}
  ) {
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = repository.respondToBooking(
        bookingId = bookingId,
        newStatus = status,
        responseNote = note,
        responderLabel = responderLabel
      )
      _isSubmitting.value = false
      result.fold(
        onSuccess = {
          _actionMessage.value = "Booking marked as ${status.displayLabel}."
          onUpdated()
        },
        onFailure = { err ->
          _actionMessage.value = err.localizedMessage ?: "Could not update booking status."
        }
      )
    }
  }

  fun parseAndApplyWhatsAppReply(
    fallbackBookingId: String?,
    rawMessage: String,
    onSuccess: () -> Unit = {}
  ) {
    val parsed = WhatsAppHelper.parseProviderWhatsAppReply(rawMessage)
    if (parsed == null) {
      _actionMessage.value = "Include CONFIRM or REJECT in the provider reply text."
      return
    }
    val bookings = (bookingsState.value as? UiState.Success)?.data.orEmpty()
    val target = if (parsed.bookingCode != null) {
      bookings.find { it.bookingCode.equals(parsed.bookingCode, ignoreCase = true) }
    } else {
      bookings.find { it.id == fallbackBookingId }
    }

    if (target == null) {
      _actionMessage.value = "No matching pending booking found for that reply."
      return
    }
    applyProviderResponse(
      bookingId = target.id,
      status = parsed.status,
      note = parsed.note,
      responderLabel = "WhatsApp Reply",
      onUpdated = onSuccess
    )
  }

  fun saveOrUploadServiceIcon(
    targetServiceId: String?,
    serviceName: String,
    iconBase64: String?,
    whatsappLink: String,
    providerName: String = "",
    onSaved: () -> Unit = {}
  ) {
    viewModelScope.launch {
      _isSubmitting.value = true
      val result = if (targetServiceId.isNullOrBlank()) {
        repository.addCustomService(
          serviceName = serviceName,
          iconBase64 = iconBase64,
          whatsappInput = whatsappLink,
          providerNameInput = providerName
        )
      } else {
        repository.saveServiceConfig(
          serviceId = targetServiceId,
          whatsappInput = whatsappLink,
          providerNameInput = providerName,
          serviceNameInput = serviceName,
          iconBase64Input = iconBase64 ?: QuickServeRepository.KEEP_EXISTING_ICON,
          isActive = true
        )
      }
      _isSubmitting.value = false
      result.fold(
        onSuccess = { saved ->
          _actionMessage.value = "Saved service icon & name '${saved.serviceName}' to Firestore."
          onSaved()
        },
        onFailure = { err ->
          _actionMessage.value = err.localizedMessage ?: "Failed to save service icon."
        }
      )
    }
  }

  fun clearMessage() {
    _actionMessage.value = null
  }

  fun postMessage(msg: String) {
    _actionMessage.value = msg
  }

  companion object {
    private const val TAG = "CustomerVM"
    private const val STOP_TIMEOUT_MS = 5000L
  }
}
