package com.example.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val WHATSAPP_LINK_PREFIX = "https://wa.me/+91"
const val WHATSAPP_PHONE_PREFIX = "+91"

@IgnoreExtraProperties
data class CustomerProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val email: String = "",
  val name: String = "",
  val mobileNumber: String = WHATSAPP_PHONE_PREFIX,
  val whatsappLink: String = WHATSAPP_LINK_PREFIX,
  val address: String = "",
  val location: String = "",
  val googleMapsLink: String? = null,
  val registrationCompleted: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
) {
  val isComplete: Boolean
    get() = registrationCompleted &&
      name.trim().length >= 2 &&
      mobileNumber.count { it.isDigit() } >= 8 &&
      address.trim().length >= 3 &&
      location.trim().length >= 2
}

@IgnoreExtraProperties
data class AdminSettings(
  @DocumentId val id: String = "whatsapp_config",
  val settingId: String = "whatsapp_config",
  val whatsappPrefix: String = WHATSAPP_LINK_PREFIX,
  val defaultWhatsappLink: String = WHATSAPP_LINK_PREFIX,
  val businessName: String = "Ads Pro",
  val autoFollowUpEnabled: Boolean = true,
  val offlinePersistenceEnabled: Boolean = true,
  val realtimeAutoSyncEnabled: Boolean = true,
  val newsPageLink: String = "",
  val newsPageIconBase64: String? = null,
  val updatedByUid: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
)

data class FirebaseBackupSummary(
  val adminSettingsExported: Boolean = false,
  val serviceConfigsCount: Int = 0,
  val serviceCardMenusCount: Int = 0,
  val serviceProfileCardsCount: Int = 0,
  val usersCount: Int = 0,
  val bookingsCount: Int = 0,
  val adminsCount: Int = 0,
  val warnings: List<String> = emptyList()
)

@IgnoreExtraProperties
data class ServiceCardMenu(
  @DocumentId val id: String = "",
  val menuId: String = "",
  val menuName: String = "",
  val iconBase64: String? = null,
  val ownerUid: String = "",
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ServiceProfileCard(
  @DocumentId val id: String = "",
  val cardId: String = "",
  val menuId: String = "",
  val name: String = "",
  val details: String = "",
  val mobileNumber: String = WHATSAPP_PHONE_PREFIX,
  val photoBase64: String? = null,
  val ownerUid: String = "",
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class ServiceConfig(
  @DocumentId val id: String = "",
  val serviceId: String = "",
  val serviceName: String = "",
  val whatsappLink: String = WHATSAPP_LINK_PREFIX,
  val whatsappNumber: String = WHATSAPP_PHONE_PREFIX,
  val instantCallNumber: String = "",
  val providerName: String = "",
  val providerUid: String? = null,
  val iconBase64: String? = null,
  val sortOrder: Int = 0,
  val isActive: Boolean = true,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
) {
  val hasValidSubscriberNumber: Boolean
    get() = whatsappLink.removePrefix(WHATSAPP_LINK_PREFIX).count { it.isDigit() } >= 6

  val hasUploadedIcon: Boolean
    get() = !iconBase64.isNullOrBlank()

  val hasValidInstantCallNumber: Boolean
    get() = com.example.util.PhoneCallHelper.isValidCallNumber(instantCallNumber)
}

data class ResolvedServiceItem(
  val serviceId: String,
  val serviceName: String,
  val iconBase64: String?,
  val whatsappLink: String,
  val whatsappNumber: String,
  val instantCallNumber: String = "",
  val providerName: String,
  val providerUid: String?,
  val promptHint: String,
  val sortOrder: Int,
  val isCustom: Boolean
) {
  val hasValidSubscriberNumber: Boolean
    get() = whatsappLink.removePrefix(WHATSAPP_LINK_PREFIX).count { it.isDigit() } >= 6

  val hasValidInstantCallNumber: Boolean
    get() = com.example.util.PhoneCallHelper.isValidCallNumber(instantCallNumber)
}

enum class BookingStatus(val wireValue: String, val displayLabel: String) {
  PENDING("PENDING", "Pending Provider Reply"),
  CONFIRMED("CONFIRMED", "Confirmed"),
  REJECTED("REJECTED", "Rejected"),
  CANCELLED("CANCELLED", "Cancelled");

  companion object {
    fun fromWire(value: String?): BookingStatus =
      entries.find { it.wireValue.equals(value, ignoreCase = true) } ?: PENDING
  }
}

@IgnoreExtraProperties
data class Booking(
  @DocumentId val id: String = "",
  val userId: String = "",
  val bookingCode: String = "",
  val serviceId: String = "",
  val serviceName: String = "",
  val customerName: String = "",
  val customerMobile: String = WHATSAPP_PHONE_PREFIX,
  val customerWhatsappLink: String = WHATSAPP_LINK_PREFIX,
  val customerAddress: String = "",
  val customerLocation: String = "",
  val customerGoogleMapsLink: String? = null,
  val notes: String? = null,
  val providerWhatsapp: String = WHATSAPP_LINK_PREFIX,
  val assignedProviderUid: String? = null,
  val status: String = BookingStatus.PENDING.wireValue,
  val providerResponseNote: String? = null,
  val respondedBy: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null
) {
  val parsedStatus: BookingStatus
    get() = BookingStatus.fromWire(status)
}
