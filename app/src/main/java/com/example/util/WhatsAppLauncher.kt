package com.example.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import com.example.data.model.Booking
import com.example.data.repository.ProviderLinkHelper
import com.example.data.repository.WhatsAppHelper
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object WhatsAppLauncher {

  fun launchBookingDispatchToProvider(
    context: Context,
    booking: Booking,
    businessName: String = "Ads Pro",
    scope: CoroutineScope? = null,
    onResultMessage: (String) -> Unit = {}
  ) {
    val coroutineScope = scope ?: CoroutineScope(Dispatchers.Main)
    coroutineScope.launch {
      val (confirmLink, rejectLink) = ProviderLinkHelper.generateAppResponseLinks(
        bookingId = booking.id,
        bookingCode = booking.bookingCode
      )
      val message = WhatsAppHelper.buildProviderDispatchMessage(
        booking = booking,
        bookingId = booking.id,
        businessName = businessName,
        confirmAppLink = confirmLink,
        rejectAppLink = rejectLink
      )
      val uri = WhatsAppHelper.buildWhatsAppLaunchUri(booking.providerWhatsapp, message)
      openWhatsAppUri(context, uri, onResultMessage)
    }
  }

  fun launchCustomerFollowUp(
    context: Context,
    booking: Booking,
    businessName: String = "Ads Pro",
    onResultMessage: (String) -> Unit = {}
  ) {
    val uri = WhatsAppHelper.buildCustomerFollowUpWhatsAppUri(
      booking = booking,
      businessName = businessName
    )
    openWhatsAppUri(context, uri, onResultMessage)
  }

  fun openWhatsAppUri(
    context: Context,
    uri: Uri,
    onResultMessage: (String) -> Unit = {}
  ) {
    val pm = context.packageManager
    val whatsappPackages = listOf("com.whatsapp", "com.whatsapp.w4b")

    for (pkg in whatsappPackages) {
      val directIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        setPackage(pkg)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      if (directIntent.resolveActivity(pm) != null) {
        try {
          context.startActivity(directIntent)
          return
        } catch (_: ActivityNotFoundException) {
          // Try next option
        }
      }
    }

    // Fallback to browser https://wa.me/... link (works seamlessly on emulators & devices without native WhatsApp installed)
    val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
      context.startActivity(fallbackIntent)
      onResultMessage("Opened WhatsApp web dispatch link.")
    } catch (_: Exception) {
      onResultMessage("Could not launch external browser or WhatsApp app on this device.")
    }
  }
}

object PhoneCallHelper {

  fun sanitizePhoneForDialer(rawNumber: String): String {
    val trimmed = rawNumber.trim()
    val hasLeadingPlus = trimmed.startsWith("+")
    val digitsOnly = trimmed.filter { it.isDigit() }
    if (digitsOnly.isEmpty()) return ""
    return (if (hasLeadingPlus) "+$digitsOnly" else digitsOnly).take(30)
  }

  fun normalizeInstantCallNumber(rawInput: String): String =
    sanitizePhoneForDialer(rawInput)

  fun isValidCallNumber(rawInput: String): Boolean {
    val clean = sanitizePhoneForDialer(rawInput)
    val digitCount = clean.count { it.isDigit() }
    return digitCount >= 3 && clean != "+91"
  }

  fun dialPhoneNumber(
    context: Context,
    rawNumber: String,
    onResultMessage: (String) -> Unit = {}
  ) {
    val cleanNumber = sanitizePhoneForDialer(rawNumber)
    if (!isValidCallNumber(cleanNumber)) {
      onResultMessage("Invalid mobile number for calling.")
      return
    }
    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$cleanNumber")).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
      context.startActivity(dialIntent)
    } catch (_: Exception) {
      onResultMessage("No phone dialer app available on this device ($cleanNumber).")
    }
  }
}

object ExternalLinkLauncher {

  fun normalizeExternalUrl(rawInput: String): String {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return ""
    val withoutSpaces = trimmed.replace(" ", "")
    val normalized = when {
      withoutSpaces.contains("://") -> withoutSpaces
      withoutSpaces.startsWith("mailto:", ignoreCase = true) ||
        withoutSpaces.startsWith("tel:", ignoreCase = true) -> withoutSpaces
      else -> "https://$withoutSpaces"
    }
    return normalized.take(500)
  }

  fun isValidExternalUrl(rawInput: String): Boolean {
    val normalized = normalizeExternalUrl(rawInput)
    if (normalized.length < 4 || normalized.length > 500) return false
    return try {
      val parsed = Uri.parse(normalized)
      val scheme = parsed.scheme?.lowercase().orEmpty()
      if (scheme.isEmpty()) return false
      if (scheme == "http" || scheme == "https") {
        val host = parsed.host.orEmpty()
        host.isNotBlank() && host.contains(".")
      } else {
        !parsed.schemeSpecificPart.isNullOrBlank()
      }
    } catch (_: Exception) {
      false
    }
  }

  fun openInRelatedApp(
    context: Context,
    rawLink: String,
    onResultMessage: (String) -> Unit = {}
  ) {
    val normalized = normalizeExternalUrl(rawLink)
    if (!isValidExternalUrl(normalized)) {
      onResultMessage("News page link is not configured yet. Ask Admin to add a valid link.")
      return
    }
    val uri = Uri.parse(normalized)
    val scheme = uri.scheme?.lowercase().orEmpty()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && (scheme == "https" || scheme == "http")) {
      try {
        val appOnlyIntent = Intent(Intent.ACTION_VIEW, uri).apply {
          addCategory(Intent.CATEGORY_BROWSABLE)
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER)
        }
        context.startActivity(appOnlyIntent)
        return
      } catch (_: ActivityNotFoundException) {
        // No dedicated native app handles this URL; fall through to standard ACTION_VIEW (browser/chooser)
      } catch (_: Exception) {
        // Fall through to standard ACTION_VIEW
      }
    }

    val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
      context.startActivity(viewIntent)
    } catch (_: Exception) {
      onResultMessage("No app or browser found to open $normalized")
    }
  }
}

data class DetectedLocationData(
  val streetAddress: String?,
  val locationLabel: String,
  val googleMapsLink: String,
  val latitude: Double,
  val longitude: Double
)

object LocationFetchHelper {

  fun buildGoogleMapsCoordinateLink(latitude: Double, longitude: Double): String {
    val coords = String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
    return "https://www.google.com/maps/search/?api=1&query=$coords"
  }

  fun buildGoogleMapsQueryLink(address: String, location: String): String {
    val combined = listOf(address.trim(), location.trim())
      .filter { it.isNotEmpty() }
      .joinToString(", ")
      .ifEmpty { location.trim() }
    return "https://www.google.com/maps/search/?api=1&query=${Uri.encode(combined)}"
  }

  fun resolveGoogleMapsLink(
    explicitMapsLink: String?,
    address: String,
    location: String
  ): String {
    val cleaned = explicitMapsLink?.trim().orEmpty()
    if (cleaned.startsWith("https://www.google.com/maps") ||
      cleaned.startsWith("https://maps.google.com") ||
      cleaned.startsWith("https://maps.app.goo.gl")
    ) {
      return cleaned
    }
    return buildGoogleMapsQueryLink(address, location)
  }

  fun openMapsLink(context: Context, mapsLink: String) {
    if (mapsLink.isBlank()) return
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(mapsLink)).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
      context.startActivity(intent)
    } catch (_: Exception) {
      // No browser or Maps app available
    }
  }

  @Suppress("MissingPermission")
  suspend fun fetchCurrentAddressAndLocation(context: Context): Result<DetectedLocationData> {
    return try {
      val fusedClient = LocationServices.getFusedLocationProviderClient(context)
      val tokenSource = CancellationTokenSource()
      val loc = fusedClient.getCurrentLocation(
        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
        tokenSource.token
      ).await() ?: fusedClient.lastLocation.await()

      if (loc == null) {
        return Result.failure(
          IllegalStateException("GPS signal unavailable. Please enter your location manually.")
        )
      }

      val mapsLink = buildGoogleMapsCoordinateLink(loc.latitude, loc.longitude)
      val coordsText = String.format(Locale.US, "%.5f, %.5f", loc.latitude, loc.longitude)
      val geocodedPair = reverseGeocode(context, loc.latitude, loc.longitude)
      val data = if (geocodedPair != null) {
        DetectedLocationData(
          streetAddress = geocodedPair.first,
          locationLabel = geocodedPair.second,
          googleMapsLink = mapsLink,
          latitude = loc.latitude,
          longitude = loc.longitude
        )
      } else {
        DetectedLocationData(
          streetAddress = null,
          locationLabel = "GPS ($coordsText)",
          googleMapsLink = mapsLink,
          latitude = loc.latitude,
          longitude = loc.longitude
        )
      }
      Result.success(data)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private suspend fun reverseGeocode(
    context: Context,
    lat: Double,
    lng: Double
  ): Pair<String?, String>? = withContext(Dispatchers.IO) {
    if (!Geocoder.isPresent()) return@withContext null
    val geocoder = Geocoder(context, Locale.getDefault())
    try {
      val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        suspendCancellableCoroutine { cont ->
          geocoder.getFromLocation(lat, lng, 1) { list ->
            if (cont.isActive) cont.resume(list)
          }
        }
      } else {
        @Suppress("DEPRECATION")
        geocoder.getFromLocation(lat, lng, 1) ?: emptyList()
      }

      val first = addresses.firstOrNull() ?: return@withContext null
      val fullStreet = first.getAddressLine(0)?.takeIf { it.length >= 3 }
      val localityParts = listOfNotNull(
        first.subLocality,
        first.locality,
        first.adminArea
      ).distinct().filter { it.isNotBlank() }

      val locationLabel = if (localityParts.isNotEmpty()) {
        localityParts.joinToString(", ")
      } else {
        String.format(Locale.US, "%.5f, %.5f", lat, lng)
      }
      fullStreet to locationLabel
    } catch (_: Exception) {
      null
    }
  }
}
