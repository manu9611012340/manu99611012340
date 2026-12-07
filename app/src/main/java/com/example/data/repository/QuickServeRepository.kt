package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.example.R
import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.AdminSettings
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.model.CustomerProfile
import com.example.data.model.ServiceCardMenu
import com.example.data.model.ServiceCatalog
import com.example.data.model.ServiceConfig
import com.example.data.model.ServiceProfileCard
import com.example.data.model.WHATSAPP_LINK_PREFIX
import com.example.data.model.WHATSAPP_PHONE_PREFIX
import com.example.util.ExternalLinkLauncher
import com.example.util.LocationFetchHelper
import com.example.util.PhoneCallHelper
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class LoginProfilesLoadResult(
  val profiles: List<CustomerProfile>,
  val notice: String? = null
)

object ProviderLinkHelper {

  /**
   * Generates a working, clickable HTTPS link that redirects to the app's custom scheme:
   * quickserve://booking-response?bookingId=...&code=...&action=...
   *
   * It requests a short link from TinyURL with a quick timeout.
   * When tapped in WhatsApp:
   * 1. WhatsApp opens the browser with this HTTPS link (WhatsApp requires http/https).
   * 2. The browser receives an HTTP 301/302 redirect with Location: quickserve://booking-response?...
   * 3. The browser triggers the Android intent for quickserve://booking-response.
   * 4. Android launches Ads Pro (MainActivity) and displays the confirmation dialog!
   *
   * If TinyURL is unavailable or offline, it immediately falls back to postman-echo.com/redirect-to,
   * which also never returns 404.
   */
  fun generateDirectAppResponseUri(
    bookingId: String,
    bookingCode: String,
    action: String
  ): String {
    val targetUri = "quickserve://booking-response?bookingId=${Uri.encode(bookingId)}&code=${Uri.encode(bookingCode)}&action=$action"
    return try {
      val apiUrl = "https://tinyurl.com/api-create.php?url=" + java.net.URLEncoder.encode(targetUri, "UTF-8")
      val conn = (java.net.URL(apiUrl).openConnection() as java.net.HttpURLConnection).apply {
        connectTimeout = 1500
        readTimeout = 1500
        requestMethod = "GET"
        setRequestProperty("User-Agent", "AdsPro-Android")
      }
      val responseCode = conn.responseCode
      if (responseCode == java.net.HttpURLConnection.HTTP_OK) {
        val shortUrl = conn.inputStream.bufferedReader().use { it.readText() }.trim()
        if (shortUrl.startsWith("http://") || shortUrl.startsWith("https://")) {
          return shortUrl
        }
      }
      buildFallbackRedirectUrl(targetUri)
    } catch (_: Exception) {
      buildFallbackRedirectUrl(targetUri)
    }
  }

  fun buildFallbackRedirectUrl(targetUri: String): String {
    return "https://postman-echo.com/redirect-to?url=" + Uri.encode(targetUri)
  }

  suspend fun generateAppResponseLinks(
    bookingId: String,
    bookingCode: String
  ): Pair<String, String> = withContext(Dispatchers.IO) {
    val confirmLink = generateDirectAppResponseUri(bookingId, bookingCode, "CONFIRMED")
    val rejectLink = generateDirectAppResponseUri(bookingId, bookingCode, "REJECTED")
    confirmLink to rejectLink
  }
}

object WhatsAppHelper {

  const val PREFIX = WHATSAPP_LINK_PREFIX // "https://wa.me/+91"
  const val PHONE_PREFIX = WHATSAPP_PHONE_PREFIX // "+91"

  /**
   * Extracts the Indian subscriber digits from any user input (whether raw 10-digit number,
   * "+91...", "91...", "https://wa.me/+91...", or "https://wa.me/91...") and returns:
   *   first  -> "https://wa.me/+91<digits>"
   *   second -> "+91<digits>"
   */
  fun normalizeWhatsAppInput(rawInput: String): Pair<String, String> {
    val subscriberDigits = extractSubscriberDigits(rawInput)
    return "$PREFIX$subscriberDigits" to "$PHONE_PREFIX$subscriberDigits"
  }

  fun extractSubscriberDigits(rawInput: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty() || PREFIX.startsWith(trimmed) || PHONE_PREFIX.startsWith(trimmed)) {
      return ""
    }
    var cleaned = trimmed
      .substringBefore("?")
      .removePrefix("https://wa.me/")
      .removePrefix("http://wa.me/")
      .removePrefix("https://api.whatsapp.com/send?phone=")
      .removePrefix("wa.me/")
      .trim()

    cleaned = when {
      cleaned.startsWith("+91") -> cleaned.removePrefix("+91")
      cleaned.startsWith("+9") -> cleaned.removePrefix("+9")
      cleaned.startsWith("0091") -> cleaned.removePrefix("0091")
      else -> cleaned
    }

    val digits = cleaned.filter { it.isDigit() }
    return when {
      digits.length >= 12 && digits.startsWith("91") -> digits.removePrefix("91").take(12)
      digits.length == 11 && digits.startsWith("0") -> digits.removePrefix("0")
      else -> digits.take(12)
    }
  }

  /**
   * Ensures any WhatsApp Link text box keeps the mandatory "https://wa.me/+91" prefix intact
   * as the user types or pastes a phone number.
   */
  fun enforceWhatsAppLinkPrefix(userTyped: String): String {
    val digits = extractSubscriberDigits(userTyped)
    return "$PREFIX$digits"
  }

  /**
   * Ensures a mobile number field keeps "+91" prefix intact and computes its "https://wa.me/+91..." link.
   */
  fun enforcePhonePrefix(userTyped: String): String {
    val digits = extractSubscriberDigits(userTyped)
    return "$PHONE_PREFIX$digits"
  }

  fun buildProviderDispatchMessage(
    booking: Booking,
    bookingId: String,
    businessName: String = "Ads Pro",
    confirmAppLink: String? = null,
    rejectAppLink: String? = null
  ): String {
    val (customerWaLink, _) = normalizeWhatsAppInput(
      booking.customerWhatsappLink.ifBlank { booking.customerMobile }
    )
    val customerDigits = extractSubscriberDigits(customerWaLink)
    val customerPhone = if (customerDigits.isNotEmpty()) "+91$customerDigits" else booking.customerMobile

    val resolvedMapsLink = LocationFetchHelper.resolveGoogleMapsLink(
      explicitMapsLink = booking.customerGoogleMapsLink,
      address = booking.customerAddress,
      location = booking.customerLocation
    )

    // 1-Tap WhatsApp Action Links (open customer WhatsApp chat with pre-filled status reply)
    val confirmReplyMsg = Uri.encode("CONFIRM ${booking.bookingCode}: Accepted, on the way!")
    val rejectReplyMsg = Uri.encode("REJECT ${booking.bookingCode}: Sorry, currently unavailable")
    val waConfirmLink = if (customerDigits.isNotEmpty()) {
      "https://wa.me/+91$customerDigits?text=$confirmReplyMsg"
    } else {
      ""
    }
    val waRejectLink = if (customerDigits.isNotEmpty()) {
      "https://wa.me/+91$customerDigits?text=$rejectReplyMsg"
    } else {
      ""
    }

    // Mobile App Action Links (recognized by WhatsApp as clickable hyperlinks)
    // Uses pre-shortened TinyURL or resilient 302 gateway that immediately redirects to quickserve://booking-response
    // This completely eliminates any "404 page not found" error when clicked in mobile WhatsApp/browsers.
    val resolvedConfirmAppLink = confirmAppLink?.takeIf { it.isNotBlank() }
      ?: ProviderLinkHelper.buildFallbackRedirectUrl(
          "quickserve://booking-response?bookingId=${Uri.encode(bookingId)}&code=${Uri.encode(booking.bookingCode)}&action=CONFIRMED"
        )
    val resolvedRejectAppLink = rejectAppLink?.takeIf { it.isNotBlank() }
      ?: ProviderLinkHelper.buildFallbackRedirectUrl(
          "quickserve://booking-response?bookingId=${Uri.encode(bookingId)}&code=${Uri.encode(booking.bookingCode)}&action=REJECTED"
        )

    return buildString {
      appendLine("*New Service Booking - $businessName*")
      appendLine("Ref Code: *${booking.bookingCode}*")
      appendLine("Service: *${booking.serviceName}*")
      appendLine("--------------------------------")
      appendLine("*Customer Details:*")
      appendLine("Name: ${booking.customerName}")
      appendLine("Mobile: $customerPhone")
      appendLine("Customer WhatsApp: $customerWaLink")
      appendLine("Address: ${booking.customerAddress}")
      appendLine("Location: ${booking.customerLocation}")
      appendLine("Google Maps Location: $resolvedMapsLink")
      if (!booking.notes.isNullOrBlank()) {
        appendLine("Notes: ${booking.notes}")
      }
      appendLine("--------------------------------")
      appendLine("*PROVIDER QUICK ACTIONS:*")
      appendLine("Tap a button link below to respond:")
      appendLine()
      if (waConfirmLink.isNotBlank()) {
        appendLine("✅ *[ 1-TAP CONFIRM VIA WHATSAPP ]*")
        appendLine(waConfirmLink)
        appendLine()
      }
      if (waRejectLink.isNotBlank()) {
        appendLine("❌ *[ 1-TAP REJECT VIA WHATSAPP ]*")
        appendLine(waRejectLink)
        appendLine()
      }
      appendLine("📱 *[ CONFIRM IN ADS PRO APP ]*")
      appendLine(resolvedConfirmAppLink)
      appendLine()
      appendLine("🚫 *[ REJECT IN ADS PRO APP ]*")
      appendLine(resolvedRejectAppLink)
      appendLine()
      append("💬 *Or Reply in Chat:* CONFIRM ${booking.bookingCode} / REJECT ${booking.bookingCode}")
    }
  }

  fun buildWhatsAppLaunchUri(whatsappLinkOrNumber: String, message: String): Uri {
    val encodedMessage = Uri.encode(message)
    val (normalizedLink, _) = normalizeWhatsAppInput(whatsappLinkOrNumber)
    return Uri.parse("$normalizedLink?text=$encodedMessage")
  }

  fun buildCustomerFollowUpWhatsAppUri(
    booking: Booking,
    businessName: String = "Ads Pro"
  ): Uri {
    val statusWord = when (booking.parsedStatus) {
      BookingStatus.CONFIRMED -> "CONFIRMED"
      BookingStatus.REJECTED -> "UNAVAILABLE / REJECTED"
      BookingStatus.CANCELLED -> "CANCELLED"
      BookingStatus.PENDING -> "PENDING"
    }
    val message = buildString {
      appendLine("*$businessName Booking Update*")
      appendLine("Hello ${booking.customerName},")
      appendLine("Your booking *${booking.bookingCode}* for *${booking.serviceName}* has been *$statusWord*.")
      if (!booking.providerResponseNote.isNullOrBlank()) {
        appendLine("Provider Note: ${booking.providerResponseNote}")
      }
      append("Thank you for choosing $businessName!")
    }
    val targetCustomerWa = booking.customerWhatsappLink.ifBlank { booking.customerMobile }
    return buildWhatsAppLaunchUri(targetCustomerWa, message)
  }

  data class ParsedProviderReply(
    val bookingCode: String?,
    val status: BookingStatus,
    val note: String?
  )

  fun parseProviderWhatsAppReply(rawReply: String): ParsedProviderReply? {
    val text = rawReply.trim()
    if (text.isBlank()) return null

    val upper = text.uppercase()
    val status = when {
      upper.contains("CONFIRM") || upper.contains("ACCEPT") || upper.contains("APPROVED") ->
        BookingStatus.CONFIRMED
      upper.contains("REJECT") || upper.contains("DECLINE") || upper.contains("UNAVAILABLE") ->
        BookingStatus.REJECTED
      else -> return null
    }

    val codeRegex = Regex("(QS-[A-Z0-9]{4,10})", RegexOption.IGNORE_CASE)
    val matchedCode = codeRegex.find(text)?.value?.uppercase()
    val notePart = text.substringAfter(":", "").trim().takeIf { it.isNotEmpty() }
      ?: text.take(200)

    return ParsedProviderReply(
      bookingCode = matchedCode,
      status = status,
      note = notePart
    )
  }
}

class QuickServeRepository(
  private val db: FirebaseFirestore,
  private val localPrefs: SharedPreferences? = null
) {
  constructor(context: Context) : this(
    db = FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    ),
    localPrefs = context.applicationContext.getSharedPreferences(
      LOCAL_ADMIN_PREFS,
      Context.MODE_PRIVATE
    )
  )

  private val auth = Firebase.auth

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  // --- Customer Profile Operations ---

  fun observeCustomerProfile(userId: String): Flow<CustomerProfile?> {
    val path = "users/$userId"
    return db.collection("users")
      .document(userId)
      .snapshots()
      .map { snapshot ->
        if (snapshot.exists()) {
          val raw = snapshot.toObject(
            CustomerProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          )
          raw?.let {
            val (waLink, waPhone) = WhatsAppHelper.normalizeWhatsAppInput(it.mobileNumber)
            val resolvedMaps = LocationFetchHelper.resolveGoogleMapsLink(
              explicitMapsLink = it.googleMapsLink,
              address = it.address,
              location = it.location
            )
            it.copy(
              mobileNumber = waPhone,
              whatsappLink = waLink,
              googleMapsLink = resolvedMaps
            )
          }
        } else {
          null
        }
      }
      .catch { error ->
        if (error is Exception) handleFirestoreError(error, OperationType.GET, path)
        throw error
      }
  }

  suspend fun getCustomerProfile(userId: String): Result<CustomerProfile?> {
    val path = "users/$userId"
    return try {
      val snapshot = db.collection("users").document(userId).get().await()
      val profile = if (snapshot.exists()) {
        snapshot.toObject(
          CustomerProfile::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        )?.let {
          val (waLink, waPhone) = WhatsAppHelper.normalizeWhatsAppInput(it.mobileNumber)
          val resolvedMaps = LocationFetchHelper.resolveGoogleMapsLink(
            explicitMapsLink = it.googleMapsLink,
            address = it.address,
            location = it.location
          )
          it.copy(
            mobileNumber = waPhone,
            whatsappLink = waLink,
            googleMapsLink = resolvedMaps
          )
        }
      } else {
        null
      }
      Result.success(profile)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
      Result.failure(e)
    }
  }

  suspend fun saveCustomerProfile(
    name: String,
    mobileNumber: String,
    address: String,
    location: String,
    googleMapsLink: String? = null,
    emailOverride: String? = null
  ): Result<Unit> {
    val uid = requireUserId()
    val cleanName = name.trim()
    val subscriberDigits = WhatsAppHelper.extractSubscriberDigits(mobileNumber)
    val (customerWaLink, cleanMobile) = WhatsAppHelper.normalizeWhatsAppInput(mobileNumber)
    val cleanAddress = address.trim()
    val cleanLocation = location.trim()

    require(cleanName.length in 2..100) { "Name must be between 2 and 100 characters." }
    require(subscriberDigits.length in 6..12) { "Enter a valid mobile number after +91 (6-12 digits)." }
    require(cleanAddress.length in 3..300) { "Address must be between 3 and 300 characters." }
    require(cleanLocation.length in 2..200) { "Location must be between 2 and 200 characters." }

    val resolvedMapsLink = LocationFetchHelper.resolveGoogleMapsLink(
      explicitMapsLink = googleMapsLink,
      address = cleanAddress,
      location = cleanLocation
    ).take(500)

    val resolvedEmail = (emailOverride ?: auth.currentUser?.email)
      ?.trim()
      ?.takeIf { it.length >= 3 }
      ?: "$uid@user.adspro.app"

    val docRef = db.collection("users").document(uid)
    return try {
      val existingSnap = docRef.get().await()
      if (existingSnap.exists()) {
        val updatePayload = mapOf(
          "email" to resolvedEmail,
          "name" to cleanName,
          "mobileNumber" to cleanMobile,
          "whatsappLink" to customerWaLink,
          "address" to cleanAddress,
          "location" to cleanLocation,
          "googleMapsLink" to resolvedMapsLink,
          "registrationCompleted" to true,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.update(updatePayload).await()
      } else {
        val createPayload = mapOf(
          "userId" to uid,
          "email" to resolvedEmail,
          "name" to cleanName,
          "mobileNumber" to cleanMobile,
          "whatsappLink" to customerWaLink,
          "address" to cleanAddress,
          "location" to cleanLocation,
          "googleMapsLink" to resolvedMapsLink,
          "registrationCompleted" to true,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        docRef.set(createPayload).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docRef.path)
      Result.failure(e)
    }
  }

  private fun normalizeCustomerProfile(raw: CustomerProfile, docIdFallback: String = ""): CustomerProfile {
    val resolvedId = raw.userId.ifBlank { raw.id }.ifBlank { docIdFallback }
    val (waLink, waPhone) = WhatsAppHelper.normalizeWhatsAppInput(
      raw.mobileNumber.ifBlank { raw.whatsappLink }
    )
    val resolvedMaps = LocationFetchHelper.resolveGoogleMapsLink(
      explicitMapsLink = raw.googleMapsLink,
      address = raw.address,
      location = raw.location
    )
    return raw.copy(
      id = resolvedId,
      userId = resolvedId,
      mobileNumber = waPhone,
      whatsappLink = waLink,
      googleMapsLink = resolvedMaps
    )
  }

  fun getCachedLoginProfiles(): List<CustomerProfile> = readLocalLoginProfiles()

  suspend fun fetchAllLoginProfiles(): Result<LoginProfilesLoadResult> {
    val currentUser = auth.currentUser
    if (currentUser == null) {
      val cached = readLocalLoginProfiles()
      return if (cached.isNotEmpty()) {
        Result.success(
          LoginProfilesLoadResult(
            profiles = cached,
            notice = "Offline Local Mode • Showing ${cached.size} cached profile(s). Tap Connect above to load live users."
          )
        )
      } else {
        Result.failure(
          IllegalStateException(
            "Connect Google Account above with Admin Gmail ($BOOTSTRAPPED_ADMIN_EMAIL) to view and export login profiles."
          )
        )
      }
    }

    val isAdmin = isSignedInUserAdmin(
      uid = currentUser.uid,
      email = currentUser.email,
      isEmailVerified = currentUser.isEmailVerified
    )

    if (isAdmin) {
      try {
        val snap = db.collection("users").get().await()
        val list = snap.documents
          .mapNotNull { doc ->
            doc.toObject(
              CustomerProfile::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )?.let { normalizeCustomerProfile(it, doc.id) }
          }
          .sortedWith(
            compareBy<CustomerProfile> {
              it.name.trim().ifBlank { it.email }.lowercase()
            }.thenBy { it.email.lowercase() }
          )
        writeLocalLoginProfiles(list)
        return Result.success(LoginProfilesLoadResult(profiles = list, notice = null))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.LIST, "users")
        val cached = readLocalLoginProfiles()
        if (cached.isNotEmpty()) {
          return Result.success(
            LoginProfilesLoadResult(
              profiles = cached,
              notice = "Cloud query failed (${e.localizedMessage ?: "network error"}). Showing cached profiles."
            )
          )
        }
        return Result.failure(e)
      }
    }

    // Signed in, but not verified Admin: fetch user's own profile and inform Admin how to unlock full list
    return try {
      val ownSnap = db.collection("users").document(currentUser.uid).get().await()
      val ownList = if (ownSnap.exists()) {
        listOfNotNull(
          ownSnap.toObject(
            CustomerProfile::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          )?.let { normalizeCustomerProfile(it, ownSnap.id) }
        )
      } else {
        emptyList()
      }
      Result.success(
        LoginProfilesLoadResult(
          profiles = ownList,
          notice = "Signed in as ${currentUser.email ?: "non-admin account"}. Switch to Admin Gmail ($BOOTSTRAPPED_ADMIN_EMAIL) in Tab 3 (Firebase & JSON) to view and export ALL registered user profiles."
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, "users/${currentUser.uid}")
      Result.failure(e)
    }
  }

  private suspend fun isSignedInUserAdmin(
    uid: String,
    email: String?,
    isEmailVerified: Boolean
  ): Boolean {
    if (email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && isEmailVerified) {
      return true
    }
    return try {
      val doc = db.collection("admins").document(uid).get().await()
      doc.exists()
    } catch (_: Exception) {
      false
    }
  }

  // --- Global Admin Settings Realtime Firestore Operations ---

  fun observeAdminSettings(): Flow<AdminSettings> {
    val path = "admin_settings/$ADMIN_SETTINGS_DOC_ID"
    return db.collection("admin_settings")
      .document(ADMIN_SETTINGS_DOC_ID)
      .snapshots()
      .map { snapshot ->
        if (snapshot.exists()) {
          val remote = snapshot.toObject(
            AdminSettings::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          ) ?: readLocalAdminSettings()
          val (normalizedDefaultLink, _) = WhatsAppHelper.normalizeWhatsAppInput(
            remote.defaultWhatsappLink
          )
          val normalized = remote.copy(
            whatsappPrefix = WHATSAPP_LINK_PREFIX,
            defaultWhatsappLink = normalizedDefaultLink,
            newsPageLink = ExternalLinkLauncher.normalizeExternalUrl(remote.newsPageLink),
            newsPageIconBase64 = remote.newsPageIconBase64?.takeIf { it.isNotBlank() }
          )
          writeLocalAdminSettings(normalized)
          normalized
        } else {
          readLocalAdminSettings()
        }
      }
      .catch { error ->
        if (error is Exception) handleFirestoreError(error, OperationType.GET, path)
        throw error
      }
  }

  fun getCachedAdminSettings(): AdminSettings = readLocalAdminSettings()

  suspend fun saveAdminSettingsRealtime(
    defaultWhatsappInput: String,
    businessName: String,
    autoFollowUpEnabled: Boolean,
    offlinePersistenceEnabled: Boolean? = null,
    realtimeAutoSyncEnabled: Boolean? = null,
    newsPageLinkInput: String? = KEEP_EXISTING_NEWS_LINK,
    newsPageIconBase64Input: String? = KEEP_EXISTING_ICON
  ): Result<AdminSettings> {
    val cached = readLocalAdminSettings()
    val resolvedOfflinePersist = offlinePersistenceEnabled ?: cached.offlinePersistenceEnabled
    val resolvedRealtimeSync = realtimeAutoSyncEnabled ?: cached.realtimeAutoSyncEnabled
    val resolvedNewsLink = when (newsPageLinkInput) {
      KEEP_EXISTING_NEWS_LINK -> cached.newsPageLink
      null -> ""
      else -> ExternalLinkLauncher.normalizeExternalUrl(newsPageLinkInput)
    }
    val resolvedNewsIcon = when (newsPageIconBase64Input) {
      KEEP_EXISTING_ICON -> cached.newsPageIconBase64
      else -> newsPageIconBase64Input?.takeIf { it.isNotBlank() }
    }
    val (normalizedDefaultLink, _) = WhatsAppHelper.normalizeWhatsAppInput(defaultWhatsappInput)
    val cleanBusinessName = businessName.trim().ifBlank { "Ads Pro" }.take(100)
    val currentUid = auth.currentUser?.uid

    val localModel = AdminSettings(
      id = ADMIN_SETTINGS_DOC_ID,
      settingId = ADMIN_SETTINGS_DOC_ID,
      whatsappPrefix = WHATSAPP_LINK_PREFIX,
      defaultWhatsappLink = normalizedDefaultLink,
      businessName = cleanBusinessName,
      autoFollowUpEnabled = autoFollowUpEnabled,
      offlinePersistenceEnabled = resolvedOfflinePersist,
      realtimeAutoSyncEnabled = resolvedRealtimeSync,
      newsPageLink = resolvedNewsLink,
      newsPageIconBase64 = resolvedNewsIcon,
      updatedByUid = currentUid.orEmpty(),
      createdAt = Timestamp.now(),
      updatedAt = Timestamp.now()
    )
    writeLocalAdminSettings(localModel)

    if (currentUid == null) {
      return Result.failure(
        IllegalStateException("Connect Google Account at the top of Admin Console to sync settings to Cloud Firestore.")
      )
    }

    val docRef = db.collection("admin_settings").document(ADMIN_SETTINGS_DOC_ID)
    return try {
      val existingSnap = docRef.get().await()
      if (existingSnap.exists()) {
        val finalNewsLink = when (newsPageLinkInput) {
          KEEP_EXISTING_NEWS_LINK ->
            existingSnap.getString("newsPageLink")?.let { ExternalLinkLauncher.normalizeExternalUrl(it) }
              ?.takeIf { it.isNotBlank() } ?: resolvedNewsLink
          else -> resolvedNewsLink
        }
        val finalNewsIcon = when (newsPageIconBase64Input) {
          KEEP_EXISTING_ICON ->
            existingSnap.getString("newsPageIconBase64")?.takeIf { it.isNotBlank() }
              ?: resolvedNewsIcon
          else -> resolvedNewsIcon
        }
        val finalModel = localModel.copy(
          newsPageLink = finalNewsLink,
          newsPageIconBase64 = finalNewsIcon
        )
        writeLocalAdminSettings(finalModel)

        val updatePayload = mutableMapOf<String, Any>(
          "whatsappPrefix" to WHATSAPP_LINK_PREFIX,
          "defaultWhatsappLink" to normalizedDefaultLink,
          "businessName" to cleanBusinessName,
          "autoFollowUpEnabled" to autoFollowUpEnabled,
          "offlinePersistenceEnabled" to resolvedOfflinePersist,
          "realtimeAutoSyncEnabled" to resolvedRealtimeSync,
          "updatedByUid" to currentUid,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (newsPageLinkInput != KEEP_EXISTING_NEWS_LINK) {
          updatePayload["newsPageLink"] = finalNewsLink.ifBlank { FieldValue.delete() }
        } else if (finalNewsLink.isNotBlank() && existingSnap.getString("newsPageLink") == null) {
          updatePayload["newsPageLink"] = finalNewsLink
        }
        if (newsPageIconBase64Input != KEEP_EXISTING_ICON) {
          updatePayload["newsPageIconBase64"] = finalNewsIcon ?: FieldValue.delete()
        } else if (finalNewsIcon != null && existingSnap.getString("newsPageIconBase64") == null) {
          updatePayload["newsPageIconBase64"] = finalNewsIcon
        }
        docRef.update(updatePayload).await()
        Result.success(finalModel)
      } else {
        val createPayload = mutableMapOf<String, Any>(
          "settingId" to ADMIN_SETTINGS_DOC_ID,
          "whatsappPrefix" to WHATSAPP_LINK_PREFIX,
          "defaultWhatsappLink" to normalizedDefaultLink,
          "businessName" to cleanBusinessName,
          "autoFollowUpEnabled" to autoFollowUpEnabled,
          "offlinePersistenceEnabled" to resolvedOfflinePersist,
          "realtimeAutoSyncEnabled" to resolvedRealtimeSync,
          "updatedByUid" to currentUid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (resolvedNewsLink.isNotBlank()) {
          createPayload["newsPageLink"] = resolvedNewsLink
        }
        if (!resolvedNewsIcon.isNullOrBlank()) {
          createPayload["newsPageIconBase64"] = resolvedNewsIcon
        }
        docRef.set(createPayload).await()
        Result.success(localModel)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docRef.path)
      Result.failure(e)
    }
  }

  // --- Service WhatsApp & Gallery Icon Configuration Realtime Firestore Operations ---

  fun observeActiveServiceConfigs(): Flow<Map<String, ServiceConfig>> {
    val path = "service_configs"
    return db.collection("service_configs")
      .snapshots()
      .map { snapshot ->
        val remoteConfigs = snapshot.toObjects(
          ServiceConfig::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ).associate { cfg ->
          val sid = cfg.serviceId.ifBlank { cfg.id }
          val (normLink, normPhone) = WhatsAppHelper.normalizeWhatsAppInput(cfg.whatsappLink)
          val normCallNumber = PhoneCallHelper.normalizeInstantCallNumber(cfg.instantCallNumber)
          val normalizedCfg = cfg.copy(
            id = sid,
            serviceId = sid,
            whatsappLink = normLink,
            whatsappNumber = normPhone,
            instantCallNumber = normCallNumber
          )
          writeLocalServiceConfig(normalizedCfg)
          sid to normalizedCfg
        }
        readLocalServiceConfigs() + remoteConfigs
      }
      .catch { error ->
        if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
        throw error
      }
  }

  fun getCachedServiceConfigs(): Map<String, ServiceConfig> = readLocalServiceConfigs()

  suspend fun saveServiceConfig(
    serviceId: String,
    whatsappInput: String,
    providerNameInput: String,
    serviceNameInput: String? = null,
    iconBase64Input: String? = KEEP_EXISTING_ICON,
    isActive: Boolean = true,
    sortOrderInput: Int? = null,
    instantCallNumberInput: String? = KEEP_EXISTING_CALL_NUMBER
  ): Result<ServiceConfig> {
    if (!serviceId.matches(Regex("^service_[a-zA-Z0-9_]{1,64}$"))) {
      return Result.failure(IllegalArgumentException("Invalid service ID format: $serviceId"))
    }

    val catalogItem = ServiceCatalog.findById(serviceId)
    val cachedExisting = readLocalServiceConfigs()[serviceId]
    val (normalizedLink, normalizedNumber) = WhatsAppHelper.normalizeWhatsAppInput(whatsappInput)

    val resolvedCallNumber = when (instantCallNumberInput) {
      KEEP_EXISTING_CALL_NUMBER -> cachedExisting?.instantCallNumber.orEmpty()
      null -> ""
      else -> PhoneCallHelper.normalizeInstantCallNumber(instantCallNumberInput)
    }

    val resolvedServiceName = serviceNameInput?.trim()?.takeIf { it.isNotEmpty() }?.take(100)
      ?: cachedExisting?.serviceName?.takeIf { it.isNotBlank() }
      ?: catalogItem?.title
      ?: "Service"

    val cleanProviderName = providerNameInput.trim()
      .ifBlank {
        cachedExisting?.providerName?.takeIf { it.isNotBlank() }
          ?: catalogItem?.defaultProviderName
          ?: "$resolvedServiceName Provider"
      }
      .take(100)

    val resolvedSortOrder = sortOrderInput
      ?: cachedExisting?.sortOrder?.takeIf { it > 0 }
      ?: catalogItem?.number
      ?: (ServiceCatalog.services.size + 1)

    val resolvedLocalIcon = when (iconBase64Input) {
      KEEP_EXISTING_ICON -> cachedExisting?.iconBase64
      else -> iconBase64Input?.takeIf { it.isNotBlank() }
    }

    val currentUid = auth.currentUser?.uid
    val localModel = ServiceConfig(
      id = serviceId,
      serviceId = serviceId,
      serviceName = resolvedServiceName,
      whatsappLink = normalizedLink,
      whatsappNumber = normalizedNumber,
      instantCallNumber = resolvedCallNumber,
      providerName = cleanProviderName,
      providerUid = currentUid,
      iconBase64 = resolvedLocalIcon,
      sortOrder = resolvedSortOrder,
      isActive = isActive,
      createdAt = Timestamp.now(),
      updatedAt = Timestamp.now()
    )
    writeLocalServiceConfig(localModel)

    if (currentUid == null) {
      return Result.failure(
        IllegalStateException("Connect Google Account above to save $resolvedServiceName in real time to Cloud Firestore.")
      )
    }

    val docRef = db.collection("service_configs").document(serviceId)
    return try {
      val existingSnap = docRef.get().await()
      val finalIcon = when (iconBase64Input) {
        KEEP_EXISTING_ICON -> existingSnap.getString("iconBase64")?.takeIf { it.isNotBlank() } ?: resolvedLocalIcon
        else -> iconBase64Input?.takeIf { it.isNotBlank() }
      }
      val finalCallNumber = when (instantCallNumberInput) {
        KEEP_EXISTING_CALL_NUMBER ->
          existingSnap.getString("instantCallNumber")?.trim()?.takeIf { it.isNotBlank() }
            ?: resolvedCallNumber
        else -> resolvedCallNumber
      }
      val finalModel = localModel.copy(
        iconBase64 = finalIcon,
        instantCallNumber = finalCallNumber
      )
      writeLocalServiceConfig(finalModel)

      if (existingSnap.exists()) {
        val updateMap = mutableMapOf<String, Any?>(
          "serviceName" to resolvedServiceName,
          "whatsappLink" to normalizedLink,
          "whatsappNumber" to normalizedNumber,
          "providerName" to cleanProviderName,
          "providerUid" to currentUid,
          "sortOrder" to resolvedSortOrder,
          "isActive" to isActive,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (iconBase64Input != KEEP_EXISTING_ICON) {
          updateMap["iconBase64"] = finalIcon ?: FieldValue.delete()
        } else if (finalIcon != null && existingSnap.getString("iconBase64") == null) {
          updateMap["iconBase64"] = finalIcon
        }
        if (instantCallNumberInput != KEEP_EXISTING_CALL_NUMBER) {
          updateMap["instantCallNumber"] = finalCallNumber.ifBlank { FieldValue.delete() }
        } else if (finalCallNumber.isNotBlank() && existingSnap.getString("instantCallNumber") == null) {
          updateMap["instantCallNumber"] = finalCallNumber
        }
        docRef.update(updateMap).await()
      } else {
        val createMap = mutableMapOf<String, Any>(
          "serviceId" to serviceId,
          "serviceName" to resolvedServiceName,
          "whatsappLink" to normalizedLink,
          "whatsappNumber" to normalizedNumber,
          "providerName" to cleanProviderName,
          "providerUid" to currentUid,
          "sortOrder" to resolvedSortOrder,
          "isActive" to isActive,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (finalIcon != null) {
          createMap["iconBase64"] = finalIcon
        }
        if (finalCallNumber.isNotBlank()) {
          createMap["instantCallNumber"] = finalCallNumber
        }
        docRef.set(createMap).await()
      }
      Result.success(finalModel)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun addCustomService(
    serviceName: String,
    iconBase64: String?,
    whatsappInput: String,
    providerNameInput: String = "",
    instantCallNumberInput: String = ""
  ): Result<ServiceConfig> {
    val cleanName = serviceName.trim()
    if (cleanName.isEmpty()) {
      return Result.failure(IllegalArgumentException("Please enter a Service Name."))
    }
    val shortUuid = UUID.randomUUID().toString().replace("-", "").take(8).lowercase()
    val customId = "service_custom_$shortUuid"
    val nextSortOrder = (readLocalServiceConfigs().values.maxOfOrNull { it.sortOrder }
      ?: ServiceCatalog.services.size) + 1

    return saveServiceConfig(
      serviceId = customId,
      whatsappInput = whatsappInput,
      providerNameInput = providerNameInput.ifBlank { "$cleanName Provider" },
      serviceNameInput = cleanName,
      iconBase64Input = iconBase64,
      isActive = true,
      sortOrderInput = nextSortOrder,
      instantCallNumberInput = instantCallNumberInput
    )
  }

  suspend fun setServiceActive(
    serviceId: String,
    isActive: Boolean
  ): Result<ServiceConfig> {
    val existing = readLocalServiceConfigs()[serviceId]
    val catalog = ServiceCatalog.findById(serviceId)
    return saveServiceConfig(
      serviceId = serviceId,
      whatsappInput = existing?.whatsappLink ?: WHATSAPP_LINK_PREFIX,
      providerNameInput = existing?.providerName ?: catalog?.defaultProviderName ?: "Service Provider",
      serviceNameInput = existing?.serviceName ?: catalog?.title ?: "Service",
      iconBase64Input = KEEP_EXISTING_ICON,
      isActive = isActive,
      sortOrderInput = existing?.sortOrder ?: catalog?.number,
      instantCallNumberInput = KEEP_EXISTING_CALL_NUMBER
    )
  }

  suspend fun syncPendingLocalConfigsToCloud() {
    val currentUid = auth.currentUser?.uid ?: return

    // Sync cached admin settings if not yet created in cloud
    val localSettings = readLocalAdminSettings()
    val settingsRef = db.collection("admin_settings").document(ADMIN_SETTINGS_DOC_ID)
    try {
      val settingsSnap = settingsRef.get().await()
      if (!settingsSnap.exists()) {
        val (normDefault, _) = WhatsAppHelper.normalizeWhatsAppInput(localSettings.defaultWhatsappLink)
        val settingsPayload = mutableMapOf<String, Any>(
          "settingId" to ADMIN_SETTINGS_DOC_ID,
          "whatsappPrefix" to WHATSAPP_LINK_PREFIX,
          "defaultWhatsappLink" to normDefault,
          "businessName" to localSettings.businessName.ifBlank { "Ads Pro" },
          "autoFollowUpEnabled" to localSettings.autoFollowUpEnabled,
          "offlinePersistenceEnabled" to localSettings.offlinePersistenceEnabled,
          "realtimeAutoSyncEnabled" to localSettings.realtimeAutoSyncEnabled,
          "updatedByUid" to currentUid,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (localSettings.newsPageLink.isNotBlank()) {
          settingsPayload["newsPageLink"] = localSettings.newsPageLink
        }
        if (!localSettings.newsPageIconBase64.isNullOrBlank()) {
          settingsPayload["newsPageIconBase64"] = localSettings.newsPageIconBase64
        }
        settingsRef.set(settingsPayload).await()
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, settingsRef.path)
    }

    // Sync cached service configs
    val locals = readLocalServiceConfigs()
    for ((serviceId, config) in locals) {
      val docRef = db.collection("service_configs").document(serviceId)
      try {
        val existingSnap = docRef.get().await()
        val (normLink, normNum) = WhatsAppHelper.normalizeWhatsAppInput(config.whatsappLink)
        if (!existingSnap.exists()) {
          val payload = mutableMapOf<String, Any>(
            "serviceId" to serviceId,
            "serviceName" to config.serviceName.ifBlank { "Service" },
            "whatsappLink" to normLink,
            "whatsappNumber" to normNum,
            "providerName" to config.providerName.ifBlank { "Service Provider" },
            "providerUid" to currentUid,
            "sortOrder" to config.sortOrder,
            "isActive" to config.isActive,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
          if (!config.iconBase64.isNullOrBlank()) {
            payload["iconBase64"] = config.iconBase64
          }
          if (config.instantCallNumber.isNotBlank()) {
            payload["instantCallNumber"] = config.instantCallNumber
          }
          docRef.set(payload).await()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docRef.path)
      }
    }

    // Sync cached service card menus
    for (menu in readLocalServiceCardMenus()) {
      val docRef = db.collection("service_card_menus").document(menu.menuId)
      try {
        val snap = docRef.get().await()
        if (!snap.exists()) {
          val payload = mutableMapOf<String, Any>(
            "menuId" to menu.menuId,
            "menuName" to menu.menuName.ifBlank { "Menu" },
            "ownerUid" to currentUid,
            "sortOrder" to menu.sortOrder,
            "isActive" to menu.isActive,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
          if (!menu.iconBase64.isNullOrBlank()) {
            payload["iconBase64"] = menu.iconBase64
          }
          docRef.set(payload).await()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docRef.path)
      }
    }

    // Sync cached service profile cards
    for (card in readLocalServiceProfileCards()) {
      val docRef = db.collection("service_profile_cards").document(card.cardId)
      try {
        val snap = docRef.get().await()
        if (!snap.exists()) {
          val payload = mutableMapOf<String, Any>(
            "cardId" to card.cardId,
            "menuId" to card.menuId,
            "name" to card.name.ifBlank { "Provider" },
            "details" to card.details,
            "mobileNumber" to card.mobileNumber,
            "ownerUid" to currentUid,
            "sortOrder" to card.sortOrder,
            "isActive" to card.isActive,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
          if (!card.photoBase64.isNullOrBlank()) {
            payload["photoBase64"] = card.photoBase64
          }
          docRef.set(payload).await()
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docRef.path)
      }
    }
  }

  // --- Service Card List Menus (e.g. "Taxi") & Profile Cards ---

  fun observeServiceCardMenus(): Flow<List<ServiceCardMenu>> {
    val path = "service_card_menus"
    return db.collection("service_card_menus")
      .snapshots()
      .map { snapshot ->
        val remoteMenus = snapshot.toObjects(
          ServiceCardMenu::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ).map { m ->
          val id = m.menuId.ifBlank { m.id }
          val normalized = m.copy(id = id, menuId = id)
          writeLocalServiceCardMenu(normalized)
          normalized
        }
        val mergedById = readLocalServiceCardMenus().associateBy { it.menuId }.toMutableMap()
        remoteMenus.forEach { mergedById[it.menuId] = it }
        mergedById.values.sortedWith(compareBy<ServiceCardMenu> { it.sortOrder }.thenBy { it.menuName })
      }
      .catch { error ->
        if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
        throw error
      }
  }

  fun getCachedServiceCardMenus(): List<ServiceCardMenu> = readLocalServiceCardMenus()

  suspend fun saveServiceCardMenu(
    menuIdInput: String? = null,
    menuName: String,
    iconBase64Input: String? = KEEP_EXISTING_ICON,
    isActive: Boolean = true,
    sortOrderInput: Int? = null
  ): Result<ServiceCardMenu> {
    val cleanName = menuName.trim().take(80)
    if (cleanName.isEmpty()) {
      return Result.failure(IllegalArgumentException("Please enter a Service Card Menu name (e.g. Taxi)."))
    }
    val existingId = menuIdInput?.trim()?.takeIf { it.matches(Regex("^menu_[a-zA-Z0-9_]{1,64}$")) }
    val menuId = existingId ?: ("menu_" + UUID.randomUUID().toString().replace("-", "").take(10).lowercase())
    val existingLocal = readLocalServiceCardMenus().find { it.menuId == menuId }
    val resolvedSort = sortOrderInput ?: existingLocal?.sortOrder
      ?: ((readLocalServiceCardMenus().maxOfOrNull { it.sortOrder } ?: 0) + 1)

    val resolvedLocalIcon = when (iconBase64Input) {
      KEEP_EXISTING_ICON -> existingLocal?.iconBase64
      else -> iconBase64Input?.takeIf { it.isNotBlank() }
    }
    val currentUid = auth.currentUser?.uid
    val localModel = ServiceCardMenu(
      id = menuId,
      menuId = menuId,
      menuName = cleanName,
      iconBase64 = resolvedLocalIcon,
      ownerUid = currentUid.orEmpty(),
      sortOrder = resolvedSort,
      isActive = isActive,
      createdAt = existingLocal?.createdAt ?: Timestamp.now(),
      updatedAt = Timestamp.now()
    )
    writeLocalServiceCardMenu(localModel)

    if (currentUid == null) {
      return Result.failure(
        IllegalStateException("Saved locally. Connect Google Account to sync $cleanName to Cloud Firestore.")
      )
    }

    val docRef = db.collection("service_card_menus").document(menuId)
    return try {
      val existingSnap = docRef.get().await()
      val finalIcon = when (iconBase64Input) {
        KEEP_EXISTING_ICON -> existingSnap.getString("iconBase64")?.takeIf { it.isNotBlank() } ?: resolvedLocalIcon
        else -> iconBase64Input?.takeIf { it.isNotBlank() }
      }
      val finalModel = localModel.copy(iconBase64 = finalIcon)
      writeLocalServiceCardMenu(finalModel)

      if (existingSnap.exists()) {
        val updateMap = mutableMapOf<String, Any?>(
          "menuName" to cleanName,
          "ownerUid" to currentUid,
          "sortOrder" to resolvedSort,
          "isActive" to isActive,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (iconBase64Input != KEEP_EXISTING_ICON) {
          updateMap["iconBase64"] = finalIcon ?: FieldValue.delete()
        } else if (finalIcon != null && existingSnap.getString("iconBase64") == null) {
          updateMap["iconBase64"] = finalIcon
        }
        docRef.update(updateMap).await()
      } else {
        val createMap = mutableMapOf<String, Any>(
          "menuId" to menuId,
          "menuName" to cleanName,
          "ownerUid" to currentUid,
          "sortOrder" to resolvedSort,
          "isActive" to isActive,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (finalIcon != null) {
          createMap["iconBase64"] = finalIcon
        }
        docRef.set(createMap).await()
      }
      Result.success(finalModel)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun deleteServiceCardMenu(menuId: String): Result<Unit> {
    removeLocalServiceCardMenu(menuId)
    val childCards = readLocalServiceProfileCards().filter { it.menuId == menuId }
    childCards.forEach { removeLocalServiceProfileCard(it.cardId) }

    val currentUid = auth.currentUser?.uid
      ?: return Result.success(Unit)

    return try {
      val cardDocs = db.collection("service_profile_cards")
        .whereEqualTo("menuId", menuId)
        .get()
        .await()
      for (doc in cardDocs.documents) {
        try {
          doc.reference.delete().await()
        } catch (_: Exception) {
          // Ignore individual card cleanup errors
        }
      }
      db.collection("service_card_menus").document(menuId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, "service_card_menus/$menuId (uid=$currentUid)")
      Result.failure(e)
    }
  }

  fun observeServiceProfileCards(): Flow<List<ServiceProfileCard>> {
    val path = "service_profile_cards"
    return db.collection("service_profile_cards")
      .snapshots()
      .map { snapshot ->
        val remoteCards = snapshot.toObjects(
          ServiceProfileCard::class.java,
          DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ).map { c ->
          val cid = c.cardId.ifBlank { c.id }
          val normalized = c.copy(id = cid, cardId = cid)
          writeLocalServiceProfileCard(normalized)
          normalized
        }
        val mergedById = readLocalServiceProfileCards().associateBy { it.cardId }.toMutableMap()
        remoteCards.forEach { mergedById[it.cardId] = it }
        mergedById.values.sortedWith(compareBy<ServiceProfileCard> { it.sortOrder }.thenBy { it.name })
      }
      .catch { error ->
        if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
        throw error
      }
  }

  fun getCachedServiceProfileCards(): List<ServiceProfileCard> = readLocalServiceProfileCards()

  suspend fun saveServiceProfileCard(
    cardIdInput: String? = null,
    menuId: String,
    name: String,
    details: String,
    mobileNumber: String,
    photoBase64Input: String? = KEEP_EXISTING_ICON,
    isActive: Boolean = true,
    sortOrderInput: Int? = null
  ): Result<ServiceProfileCard> {
    if (!menuId.matches(Regex("^menu_[a-zA-Z0-9_]{1,64}$"))) {
      return Result.failure(IllegalArgumentException("Invalid menu selection."))
    }
    val cleanName = name.trim().take(100)
    if (cleanName.isEmpty()) {
      return Result.failure(IllegalArgumentException("Please enter the profile name."))
    }
    val cleanDetails = details.trim().take(500)
    val sanitizedMobile = PhoneCallHelper.sanitizePhoneForDialer(mobileNumber)
    if (sanitizedMobile.count { it.isDigit() } < 6) {
      return Result.failure(IllegalArgumentException("Please enter a valid mobile number (at least 6 digits)."))
    }
    val formattedMobile = if (sanitizedMobile.startsWith("+")) {
      sanitizedMobile.take(30)
    } else if (sanitizedMobile.length == 10) {
      "+91$sanitizedMobile"
    } else {
      sanitizedMobile.take(30)
    }

    val existingId = cardIdInput?.trim()?.takeIf { it.matches(Regex("^card_[a-zA-Z0-9_]{1,64}$")) }
    val cardId = existingId ?: ("card_" + UUID.randomUUID().toString().replace("-", "").take(10).lowercase())
    val existingLocal = readLocalServiceProfileCards().find { it.cardId == cardId }
    val resolvedSort = sortOrderInput ?: existingLocal?.sortOrder
      ?: ((readLocalServiceProfileCards().filter { it.menuId == menuId }.maxOfOrNull { it.sortOrder } ?: 0) + 1)

    val resolvedLocalPhoto = when (photoBase64Input) {
      KEEP_EXISTING_ICON -> existingLocal?.photoBase64
      else -> photoBase64Input?.takeIf { it.isNotBlank() }
    }
    val currentUid = auth.currentUser?.uid
    val localModel = ServiceProfileCard(
      id = cardId,
      cardId = cardId,
      menuId = menuId,
      name = cleanName,
      details = cleanDetails,
      mobileNumber = formattedMobile,
      photoBase64 = resolvedLocalPhoto,
      ownerUid = currentUid.orEmpty(),
      sortOrder = resolvedSort,
      isActive = isActive,
      createdAt = existingLocal?.createdAt ?: Timestamp.now(),
      updatedAt = Timestamp.now()
    )
    writeLocalServiceProfileCard(localModel)

    if (currentUid == null) {
      return Result.failure(
        IllegalStateException("Saved locally. Connect Google Account to sync $cleanName to Cloud Firestore.")
      )
    }

    val docRef = db.collection("service_profile_cards").document(cardId)
    return try {
      val existingSnap = docRef.get().await()
      val finalPhoto = when (photoBase64Input) {
        KEEP_EXISTING_ICON -> existingSnap.getString("photoBase64")?.takeIf { it.isNotBlank() } ?: resolvedLocalPhoto
        else -> photoBase64Input?.takeIf { it.isNotBlank() }
      }
      val finalModel = localModel.copy(photoBase64 = finalPhoto)
      writeLocalServiceProfileCard(finalModel)

      if (existingSnap.exists()) {
        val updateMap = mutableMapOf<String, Any?>(
          "menuId" to menuId,
          "name" to cleanName,
          "details" to cleanDetails,
          "mobileNumber" to formattedMobile,
          "ownerUid" to currentUid,
          "sortOrder" to resolvedSort,
          "isActive" to isActive,
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (photoBase64Input != KEEP_EXISTING_ICON) {
          updateMap["photoBase64"] = finalPhoto ?: FieldValue.delete()
        } else if (finalPhoto != null && existingSnap.getString("photoBase64") == null) {
          updateMap["photoBase64"] = finalPhoto
        }
        docRef.update(updateMap).await()
      } else {
        val createMap = mutableMapOf<String, Any>(
          "cardId" to cardId,
          "menuId" to menuId,
          "name" to cleanName,
          "details" to cleanDetails,
          "mobileNumber" to formattedMobile,
          "ownerUid" to currentUid,
          "sortOrder" to resolvedSort,
          "isActive" to isActive,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
        if (finalPhoto != null) {
          createMap["photoBase64"] = finalPhoto
        }
        docRef.set(createMap).await()
      }
      Result.success(finalModel)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun deleteServiceProfileCard(cardId: String): Result<Unit> {
    removeLocalServiceProfileCard(cardId)
    if (auth.currentUser?.uid == null) return Result.success(Unit)
    return try {
      db.collection("service_profile_cards").document(cardId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, "service_profile_cards/$cardId")
      Result.failure(e)
    }
  }

  // --- Booking Operations ---

  suspend fun createBooking(
    profile: CustomerProfile,
    serviceId: String,
    notes: String,
    serviceConfig: ServiceConfig?,
    adminSettings: AdminSettings? = null
  ): Result<Booking> {
    val uid = requireUserId()
    if (!profile.isComplete) {
      return Result.failure(
        IllegalStateException("Complete your registration details (name, mobile, address, location) before booking.")
      )
    }

    val cachedConfig = readLocalServiceConfigs()[serviceId]
    val serviceDef = ServiceCatalog.findById(serviceId)
    val resolvedServiceName = serviceConfig?.serviceName?.trim()?.takeIf { it.isNotEmpty() }
      ?: cachedConfig?.serviceName?.trim()?.takeIf { it.isNotEmpty() }
      ?: serviceDef?.title
      ?: return Result.failure(IllegalArgumentException("Invalid service selected."))

    val rawTargetWhatsapp = when {
      serviceConfig != null && serviceConfig.hasValidSubscriberNumber -> serviceConfig.whatsappLink
      cachedConfig?.hasValidSubscriberNumber == true -> cachedConfig.whatsappLink
      !adminSettings?.defaultWhatsappLink.isNullOrBlank() -> adminSettings!!.defaultWhatsappLink
      else -> readLocalAdminSettings().defaultWhatsappLink
    }
    val (resolvedProviderWhatsapp, _) = WhatsAppHelper.normalizeWhatsAppInput(rawTargetWhatsapp)
    val (customerWaLink, customerPhone) = WhatsAppHelper.normalizeWhatsAppInput(profile.mobileNumber)

    val assignedProviderUid = serviceConfig?.providerUid?.takeIf { it.isNotBlank() }
      ?: cachedConfig?.providerUid?.takeIf { it.isNotBlank() }

    val bookingId = UUID.randomUUID().toString()
    val shortCode = "QS-" + bookingId.replace("-", "").take(6).uppercase()
    val cleanNotes = notes.trim().take(500).takeIf { it.isNotEmpty() }
    val resolvedCustomerMapsLink = LocationFetchHelper.resolveGoogleMapsLink(
      explicitMapsLink = profile.googleMapsLink,
      address = profile.address,
      location = profile.location
    ).take(500)

    val payload = mutableMapOf<String, Any>(
      "userId" to uid,
      "bookingCode" to shortCode,
      "serviceId" to serviceId,
      "serviceName" to resolvedServiceName,
      "customerName" to profile.name.trim(),
      "customerMobile" to customerPhone,
      "customerWhatsappLink" to customerWaLink,
      "customerAddress" to profile.address.trim(),
      "customerLocation" to profile.location.trim(),
      "customerGoogleMapsLink" to resolvedCustomerMapsLink,
      "providerWhatsapp" to resolvedProviderWhatsapp,
      "status" to BookingStatus.PENDING.wireValue,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    if (cleanNotes != null) {
      payload["notes"] = cleanNotes
    }
    if (assignedProviderUid != null) {
      payload["assignedProviderUid"] = assignedProviderUid
    }

    val docRef = db.collection("bookings").document(bookingId)
    return try {
      docRef.set(payload).await()
      val createdBooking = Booking(
        id = bookingId,
        userId = uid,
        bookingCode = shortCode,
        serviceId = serviceId,
        serviceName = resolvedServiceName,
        customerName = profile.name.trim(),
        customerMobile = customerPhone,
        customerWhatsappLink = customerWaLink,
        customerAddress = profile.address.trim(),
        customerLocation = profile.location.trim(),
        customerGoogleMapsLink = resolvedCustomerMapsLink,
        notes = cleanNotes,
        providerWhatsapp = resolvedProviderWhatsapp,
        assignedProviderUid = assignedProviderUid,
        status = BookingStatus.PENDING.wireValue,
        createdAt = Timestamp.now(),
        updatedAt = Timestamp.now()
      )
      Result.success(createdBooking)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docRef.path)
      Result.failure(e)
    }
  }

  fun observeUserBookings(): Flow<List<Booking>> = flow {
    val uid = requireUserId()
    val path = "bookings"
    emitAll(
      db.collection("bookings")
        .whereEqualTo("userId", uid)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            Booking::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          ).map { normalizeBookingLinks(it) }
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
          throw error
        }
    )
  }

  fun observeProviderAndAdminBookings(): Flow<List<Booking>> = flow {
    val currentUser = auth.currentUser
      ?: throw IllegalStateException("Sign in with Google to load live cloud bookings.")
    val path = "bookings"
    val isBootstrapped =
      currentUser.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) &&
        currentUser.isEmailVerified

    if (isBootstrapped) {
      emitAll(
        db.collection("bookings")
          .snapshots()
          .map { snapshot ->
            snapshot.toObjects(
              Booking::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).map { normalizeBookingLinks(it) }
              .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
          }
          .catch { error ->
            if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
            throw error
          }
      )
    } else {
      val assignedFlow = db.collection("bookings")
        .whereEqualTo("assignedProviderUid", currentUser.uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(
            Booking::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          )
        }

      val ownFlow = db.collection("bookings")
        .whereEqualTo("userId", currentUser.uid)
        .snapshots()
        .map { snap ->
          snap.toObjects(
            Booking::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          )
        }

      emitAll(
        combine(assignedFlow, ownFlow) { assignedList, ownList ->
          (assignedList + ownList)
            .distinctBy { it.id }
            .map { normalizeBookingLinks(it) }
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }.catch { error ->
          if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
          throw error
        }
      )
    }
  }

  private fun normalizeBookingLinks(booking: Booking): Booking {
    val (provLink, _) = WhatsAppHelper.normalizeWhatsAppInput(booking.providerWhatsapp)
    val (custLink, custPhone) = WhatsAppHelper.normalizeWhatsAppInput(
      booking.customerWhatsappLink.ifBlank { booking.customerMobile }
    )
    val resolvedMaps = LocationFetchHelper.resolveGoogleMapsLink(
      explicitMapsLink = booking.customerGoogleMapsLink,
      address = booking.customerAddress,
      location = booking.customerLocation
    )
    return booking.copy(
      providerWhatsapp = provLink,
      customerWhatsappLink = custLink,
      customerMobile = custPhone,
      customerGoogleMapsLink = resolvedMaps
    )
  }

  suspend fun getBookingById(bookingId: String): Result<Booking> {
    val docRef = db.collection("bookings").document(bookingId)
    return try {
      val snapshot = docRef.get().await()
      val booking = snapshot.toObject(
        Booking::class.java,
        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
      )?.let { normalizeBookingLinks(it) }
        ?: return Result.failure(IllegalArgumentException("Booking not found."))
      Result.success(booking)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun respondToBooking(
    bookingId: String,
    newStatus: BookingStatus,
    responseNote: String?,
    responderLabel: String = "Service Provider"
  ): Result<Unit> {
    requireUserId()
    require(newStatus == BookingStatus.CONFIRMED || newStatus == BookingStatus.REJECTED) {
      "Provider response must be CONFIRMED or REJECTED."
    }
    val docRef = db.collection("bookings").document(bookingId)
    val payload = mutableMapOf<String, Any>(
      "status" to newStatus.wireValue,
      "respondedBy" to responderLabel.trim().ifBlank { "Service Provider" }.take(120),
      "updatedAt" to FieldValue.serverTimestamp()
    )
    val cleanNote = responseNote?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
    if (cleanNote != null) {
      payload["providerResponseNote"] = cleanNote
    }

    return try {
      docRef.update(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docRef.path)
      Result.failure(e)
    }
  }

  suspend fun cancelBooking(bookingId: String): Result<Unit> {
    requireUserId()
    val docRef = db.collection("bookings").document(bookingId)
    val payload = mapOf(
      "status" to BookingStatus.CANCELLED.wireValue,
      "updatedAt" to FieldValue.serverTimestamp()
    )
    return try {
      docRef.update(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docRef.path)
      Result.failure(e)
    }
  }

  // --- Local Preferences Mirror for Offline Resilience ---

  private fun writeLocalAdminSettings(settings: AdminSettings) {
    val prefs = localPrefs ?: return
    val json = JSONObject().apply {
      put("settingId", settings.settingId)
      put("whatsappPrefix", WHATSAPP_LINK_PREFIX)
      put("defaultWhatsappLink", settings.defaultWhatsappLink)
      put("businessName", settings.businessName)
      put("autoFollowUpEnabled", settings.autoFollowUpEnabled)
      put("offlinePersistenceEnabled", settings.offlinePersistenceEnabled)
      put("realtimeAutoSyncEnabled", settings.realtimeAutoSyncEnabled)
      put("newsPageLink", ExternalLinkLauncher.normalizeExternalUrl(settings.newsPageLink))
      put("newsPageIconBase64", settings.newsPageIconBase64.orEmpty())
    }
    prefs.edit().putString("global_admin_settings", json.toString()).apply()
  }

  private fun readLocalAdminSettings(): AdminSettings {
    val prefs = localPrefs ?: return AdminSettings()
    val raw = prefs.getString("global_admin_settings", null) ?: return AdminSettings()
    return try {
      val obj = JSONObject(raw)
      val (normLink, _) = WhatsAppHelper.normalizeWhatsAppInput(
        obj.optString("defaultWhatsappLink", WHATSAPP_LINK_PREFIX)
      )
      AdminSettings(
        id = ADMIN_SETTINGS_DOC_ID,
        settingId = ADMIN_SETTINGS_DOC_ID,
        whatsappPrefix = WHATSAPP_LINK_PREFIX,
        defaultWhatsappLink = normLink,
        businessName = obj.optString("businessName", "Ads Pro"),
        autoFollowUpEnabled = obj.optBoolean("autoFollowUpEnabled", true),
        offlinePersistenceEnabled = obj.optBoolean("offlinePersistenceEnabled", true),
        realtimeAutoSyncEnabled = obj.optBoolean("realtimeAutoSyncEnabled", true),
        newsPageLink = ExternalLinkLauncher.normalizeExternalUrl(obj.optString("newsPageLink", "")),
        newsPageIconBase64 = obj.optString("newsPageIconBase64", "").takeIf { it.isNotBlank() }
      )
    } catch (_: Exception) {
      AdminSettings()
    }
  }

  private fun writeLocalServiceConfig(config: ServiceConfig) {
    val prefs = localPrefs ?: return
    if (!readLocalAdminSettings().offlinePersistenceEnabled) return
    val (normLink, normPhone) = WhatsAppHelper.normalizeWhatsAppInput(config.whatsappLink)
    val json = JSONObject().apply {
      put("serviceId", config.serviceId)
      put("serviceName", config.serviceName)
      put("whatsappLink", normLink)
      put("whatsappNumber", normPhone)
      put("instantCallNumber", PhoneCallHelper.normalizeInstantCallNumber(config.instantCallNumber))
      put("providerName", config.providerName)
      put("providerUid", config.providerUid ?: "")
      put("iconBase64", config.iconBase64 ?: "")
      put("sortOrder", config.sortOrder)
      put("isActive", config.isActive)
    }
    prefs.edit().putString("cfg_${config.serviceId}", json.toString()).apply()
  }

  fun clearLocalServiceCache() {
    val prefs = localPrefs ?: return
    val editor = prefs.edit()
    prefs.all.keys.filter { it.startsWith("cfg_") }.forEach { editor.remove(it) }
    editor.apply()
  }

  private fun readLocalServiceConfigs(): Map<String, ServiceConfig> {
    val prefs = localPrefs ?: return emptyMap()
    val result = mutableMapOf<String, ServiceConfig>()
    for ((key, rawAny) in prefs.all) {
      if (!key.startsWith("cfg_")) continue
      val raw = rawAny as? String ?: continue
      try {
        val obj = JSONObject(raw)
        val fallbackId = key.removePrefix("cfg_")
        val sid = obj.optString("serviceId", fallbackId).ifBlank { fallbackId }
        val catalog = ServiceCatalog.findById(sid)
        val (normLink, normPhone) = WhatsAppHelper.normalizeWhatsAppInput(
          obj.optString("whatsappLink", WHATSAPP_LINK_PREFIX)
        )
        result[sid] = ServiceConfig(
          id = sid,
          serviceId = sid,
          serviceName = obj.optString("serviceName", catalog?.title ?: "Service"),
          whatsappLink = normLink,
          whatsappNumber = normPhone,
          instantCallNumber = PhoneCallHelper.normalizeInstantCallNumber(
            obj.optString("instantCallNumber", "")
          ),
          providerName = obj.optString("providerName", catalog?.defaultProviderName ?: "Service Provider"),
          providerUid = obj.optString("providerUid", "").takeIf { it.isNotEmpty() },
          iconBase64 = obj.optString("iconBase64", "").takeIf { it.isNotEmpty() },
          sortOrder = obj.optInt("sortOrder", catalog?.number ?: 0),
          isActive = obj.optBoolean("isActive", true)
        )
      } catch (_: Exception) {
        // Ignore malformed cache entry
      }
    }
    return result
  }

  private fun writeLocalServiceCardMenu(menu: ServiceCardMenu) {
    val prefs = localPrefs ?: return
    if (!readLocalAdminSettings().offlinePersistenceEnabled) return
    val json = JSONObject().apply {
      put("menuId", menu.menuId)
      put("menuName", menu.menuName)
      put("iconBase64", menu.iconBase64 ?: "")
      put("ownerUid", menu.ownerUid)
      put("sortOrder", menu.sortOrder)
      put("isActive", menu.isActive)
    }
    prefs.edit().putString("cmenu_${menu.menuId}", json.toString()).apply()
  }

  private fun removeLocalServiceCardMenu(menuId: String) {
    localPrefs?.edit()?.remove("cmenu_$menuId")?.apply()
  }

  private fun readLocalServiceCardMenus(): List<ServiceCardMenu> {
    val prefs = localPrefs ?: return emptyList()
    val result = mutableListOf<ServiceCardMenu>()
    for ((key, rawAny) in prefs.all) {
      if (!key.startsWith("cmenu_")) continue
      val raw = rawAny as? String ?: continue
      try {
        val obj = JSONObject(raw)
        val fallbackId = key.removePrefix("cmenu_")
        val mid = obj.optString("menuId", fallbackId).ifBlank { fallbackId }
        result.add(
          ServiceCardMenu(
            id = mid,
            menuId = mid,
            menuName = obj.optString("menuName", "Menu"),
            iconBase64 = obj.optString("iconBase64", "").takeIf { it.isNotEmpty() },
            ownerUid = obj.optString("ownerUid", ""),
            sortOrder = obj.optInt("sortOrder", 0),
            isActive = obj.optBoolean("isActive", true)
          )
        )
      } catch (_: Exception) {
        // Ignore malformed cache entry
      }
    }
    return result.sortedWith(compareBy<ServiceCardMenu> { it.sortOrder }.thenBy { it.menuName })
  }

  private fun writeLocalServiceProfileCard(card: ServiceProfileCard) {
    val prefs = localPrefs ?: return
    if (!readLocalAdminSettings().offlinePersistenceEnabled) return
    val json = JSONObject().apply {
      put("cardId", card.cardId)
      put("menuId", card.menuId)
      put("name", card.name)
      put("details", card.details)
      put("mobileNumber", card.mobileNumber)
      put("photoBase64", card.photoBase64 ?: "")
      put("ownerUid", card.ownerUid)
      put("sortOrder", card.sortOrder)
      put("isActive", card.isActive)
    }
    prefs.edit().putString("pcard_${card.cardId}", json.toString()).apply()
  }

  private fun removeLocalServiceProfileCard(cardId: String) {
    localPrefs?.edit()?.remove("pcard_$cardId")?.apply()
  }

  private fun readLocalServiceProfileCards(): List<ServiceProfileCard> {
    val prefs = localPrefs ?: return emptyList()
    val result = mutableListOf<ServiceProfileCard>()
    for ((key, rawAny) in prefs.all) {
      if (!key.startsWith("pcard_")) continue
      val raw = rawAny as? String ?: continue
      try {
        val obj = JSONObject(raw)
        val fallbackId = key.removePrefix("pcard_")
        val cid = obj.optString("cardId", fallbackId).ifBlank { fallbackId }
        result.add(
          ServiceProfileCard(
            id = cid,
            cardId = cid,
            menuId = obj.optString("menuId", ""),
            name = obj.optString("name", "Provider"),
            details = obj.optString("details", ""),
            mobileNumber = obj.optString("mobileNumber", ""),
            photoBase64 = obj.optString("photoBase64", "").takeIf { it.isNotEmpty() },
            ownerUid = obj.optString("ownerUid", ""),
            sortOrder = obj.optInt("sortOrder", 0),
            isActive = obj.optBoolean("isActive", true)
          )
        )
      } catch (_: Exception) {
        // Ignore malformed cache entry
      }
    }
    return result.sortedWith(compareBy<ServiceProfileCard> { it.sortOrder }.thenBy { it.name })
  }

  private fun writeLocalLoginProfiles(profiles: List<CustomerProfile>) {
    val prefs = localPrefs ?: return
    if (!readLocalAdminSettings().offlinePersistenceEnabled) return
    val array = JSONArray()
    profiles.forEach { profile ->
      array.put(
        JSONObject().apply {
          put("userId", profile.userId.ifBlank { profile.id })
          put("email", profile.email)
          put("name", profile.name)
          put("mobileNumber", profile.mobileNumber)
          put("whatsappLink", profile.whatsappLink)
          put("address", profile.address)
          put("location", profile.location)
          put("googleMapsLink", profile.googleMapsLink.orEmpty())
          put("registrationCompleted", profile.registrationCompleted)
        }
      )
    }
    prefs.edit().putString("cached_login_profiles", array.toString()).apply()
  }

  private fun readLocalLoginProfiles(): List<CustomerProfile> {
    val prefs = localPrefs ?: return emptyList()
    val raw = prefs.getString("cached_login_profiles", null) ?: return emptyList()
    return try {
      val array = JSONArray(raw)
      val list = mutableListOf<CustomerProfile>()
      for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        val uid = obj.optString("userId", "")
        val (waLink, waPhone) = WhatsAppHelper.normalizeWhatsAppInput(
          obj.optString("mobileNumber", WHATSAPP_PHONE_PREFIX)
        )
        list.add(
          CustomerProfile(
            id = uid,
            userId = uid,
            email = obj.optString("email", ""),
            name = obj.optString("name", ""),
            mobileNumber = waPhone,
            whatsappLink = waLink,
            address = obj.optString("address", ""),
            location = obj.optString("location", ""),
            googleMapsLink = obj.optString("googleMapsLink", "").takeIf { it.isNotBlank() },
            registrationCompleted = obj.optBoolean("registrationCompleted", false)
          )
        )
      }
      list.sortedWith(
        compareBy<CustomerProfile> {
          it.name.trim().ifBlank { it.email }.lowercase()
        }.thenBy { it.email.lowercase() }
      )
    } catch (_: Exception) {
      emptyList()
    }
  }

  companion object {
    const val LOCAL_ADMIN_PREFS = "quickserve_admin_service_configs"
    const val ADMIN_SETTINGS_DOC_ID = "whatsapp_config"
    const val BOOTSTRAPPED_ADMIN_EMAIL = "manu9611012340@gmail.com"
    const val KEEP_EXISTING_ICON = "__KEEP_EXISTING_ICON__"
    const val KEEP_EXISTING_CALL_NUMBER = "__KEEP_EXISTING_CALL_NUMBER__"
    const val KEEP_EXISTING_NEWS_LINK = "__KEEP_EXISTING_NEWS_LINK__"
  }
}
