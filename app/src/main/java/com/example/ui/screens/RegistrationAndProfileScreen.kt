package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CustomerProfile
import com.example.data.model.WHATSAPP_PHONE_PREFIX
import com.example.data.repository.WhatsAppHelper
import com.example.ui.theme.WhatsAppGreen
import com.example.util.LocationFetchHelper
import kotlinx.coroutines.launch

@Composable
fun RegistrationOnboardingScreen(
  initialName: String,
  userEmail: String,
  existingProfile: CustomerProfile?,
  isSubmitting: Boolean,
  onSaveRegistration: (
    name: String,
    mobile: String,
    address: String,
    location: String,
    googleMapsLink: String?
  ) -> Unit,
  onOpenAdminLogin: () -> Unit,
  onSignOut: () -> Unit
) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .windowInsetsPadding(WindowInsets.safeDrawing),
    contentAlignment = Alignment.TopCenter
  ) {
    Column(
      modifier = Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 16.dp)
        .widthIn(max = 600.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
      ) {
        Surface(
          shape = RoundedCornerShape(50),
          color = MaterialTheme.colorScheme.secondaryContainer
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.VerifiedUser,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Step 2 of 2 • Required to Book",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSecondaryContainer
            )
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(
            onClick = onOpenAdminLogin,
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Admin")
          }
          TextButton(
            onClick = onSignOut,
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Text(stringResource(R.string.sign_out_action))
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      Text(
        text = stringResource(R.string.registration_title),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = stringResource(R.string.registration_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      if (userEmail.isNotBlank()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Signed in as $userEmail",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary
        )
      }

      Spacer(modifier = Modifier.height(20.dp))

      CustomerProfileFormCard(
        initialName = existingProfile?.name?.ifBlank { initialName } ?: initialName,
        initialMobile = existingProfile?.mobileNumber ?: WHATSAPP_PHONE_PREFIX,
        initialAddress = existingProfile?.address.orEmpty(),
        initialLocation = existingProfile?.location.orEmpty(),
        initialGoogleMapsLink = existingProfile?.googleMapsLink,
        submitLabel = stringResource(R.string.save_registration_action),
        isSubmitting = isSubmitting,
        onCancelEdit = null,
        onAutoSaveOnGps = { name, mobile, address, location, mapsLink ->
          onSaveRegistration(name, mobile, address, location, mapsLink)
        },
        onSubmit = onSaveRegistration
      )
    }
  }
}

@Composable
fun CustomerProfileScreen(
  profile: CustomerProfile,
  userEmail: String,
  isSubmitting: Boolean,
  onSaveProfile: (
    name: String,
    mobile: String,
    address: String,
    location: String,
    googleMapsLink: String?,
    onDone: () -> Unit
  ) -> Unit,
  onOpenAdminPortal: () -> Unit,
  onSignOut: () -> Unit,
  startInEditMode: Boolean = false
) {
  val context = LocalContext.current
  var isEditing by rememberSaveable(startInEditMode) { mutableStateOf(startInEditMode) }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = 20.dp, vertical = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 600.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
      // Profile Header Card
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer
        )
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp)
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                text = profile.name.trim().take(1).uppercase().ifEmpty { "U" },
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onPrimary
              )
            }
          }
          Spacer(modifier = Modifier.width(16.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = profile.name,
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
              text = userEmail.ifBlank { profile.email },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = "Registration Verified • Booking Enabled",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
              )
            }
          }
          Spacer(modifier = Modifier.width(8.dp))
          FilledTonalIconButton(
            onClick = { isEditing = !isEditing },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("profile_edit_toggle_button")
          ) {
            Icon(
              imageVector = Icons.Filled.Edit,
              contentDescription = stringResource(R.string.edit_profile_action),
              modifier = Modifier.size(20.dp)
            )
          }
        }
      }

      if (isEditing) {
        CustomerProfileFormCard(
          initialName = profile.name,
          initialMobile = profile.mobileNumber,
          initialAddress = profile.address,
          initialLocation = profile.location,
          initialGoogleMapsLink = profile.googleMapsLink,
          submitLabel = stringResource(R.string.save_profile_changes_action),
          isSubmitting = isSubmitting,
          onCancelEdit = { isEditing = false },
          onAutoSaveOnGps = { name, mobile, address, location, mapsLink ->
            onSaveProfile(name, mobile, address, location, mapsLink) {}
          },
          onSubmit = { name, mobile, address, location, mapsLink ->
            onSaveProfile(name, mobile, address, location, mapsLink) {
              isEditing = false
            }
          }
        )
      } else {
        // Read-Only Profile Details Card
        Card(
          shape = MaterialTheme.shapes.large,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
          ) {
            ProfileDetailRow(
              icon = Icons.Filled.Person,
              label = "Full Name",
              value = profile.name
            )
            ProfileDetailRow(
              icon = Icons.Filled.Phone,
              label = "Mobile Number",
              value = WhatsAppHelper.enforcePhonePrefix(profile.mobileNumber)
            )
            ProfileDetailRow(
              icon = Icons.Filled.Link,
              label = "Saved WhatsApp Link",
              value = WhatsAppHelper.enforceWhatsAppLinkPrefix(
                profile.whatsappLink.ifBlank { profile.mobileNumber }
              )
            )
            ProfileDetailRow(
              icon = Icons.Filled.Home,
              label = "Street Address",
              value = profile.address
            )
            ProfileDetailRow(
              icon = Icons.Filled.LocationOn,
              label = "Location / Landmark",
              value = profile.location
            )
            val savedMapsUrl = LocationFetchHelper.resolveGoogleMapsLink(
              explicitMapsLink = profile.googleMapsLink,
              address = profile.address,
              location = profile.location
            )
            ProfileDetailRow(
              icon = Icons.Filled.Map,
              label = "Saved Google Maps Location Link",
              value = savedMapsUrl
            )
            OutlinedButton(
              onClick = { LocationFetchHelper.openMapsLink(context, savedMapsUrl) },
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .testTag("profile_open_maps_button")
            ) {
              Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text("Open Saved Location in Google Maps")
            }
          }
        }
      }

      // Admin Console & Sign-Out Actions
      Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
        )
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedButton(
            onClick = onOpenAdminPortal,
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("profile_open_admin_button")
          ) {
            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Admin & Service Provider Portal")
          }

          OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("sign_out_button")
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.sign_out_action))
          }
        }
      }
    }
  }
}

@Composable
private fun ProfileDetailRow(
  icon: ImageVector,
  label: String,
  value: String
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier
        .padding(top = 2.dp)
        .size(20.dp)
    )
    Spacer(modifier = Modifier.width(12.dp))
    Column {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface
      )
    }
  }
}

@Composable
fun CustomerProfileFormCard(
  initialName: String,
  initialMobile: String,
  initialAddress: String,
  initialLocation: String,
  initialGoogleMapsLink: String? = null,
  submitLabel: String,
  isSubmitting: Boolean,
  onCancelEdit: (() -> Unit)?,
  onAutoSaveOnGps: ((
    name: String,
    mobile: String,
    address: String,
    location: String,
    googleMapsLink: String
  ) -> Unit)? = null,
  onSubmit: (
    name: String,
    mobile: String,
    address: String,
    location: String,
    googleMapsLink: String?
  ) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val enforcedInitialMobile = WhatsAppHelper.enforcePhonePrefix(initialMobile)
  var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
  var mobile by rememberSaveable(enforcedInitialMobile) { mutableStateOf(enforcedInitialMobile) }
  var mobileFieldValue by remember(enforcedInitialMobile) {
    mutableStateOf(
      TextFieldValue(
        text = enforcedInitialMobile,
        selection = TextRange(enforcedInitialMobile.length)
      )
    )
  }
  var address by rememberSaveable(initialAddress) { mutableStateOf(initialAddress) }
  var location by rememberSaveable(initialLocation) { mutableStateOf(initialLocation) }
  var googleMapsLink by rememberSaveable(initialGoogleMapsLink) {
    mutableStateOf(initialGoogleMapsLink.orEmpty())
  }
  var gpsAutoSavedNotice by rememberSaveable { mutableStateOf<String?>(null) }
  var isLocating by remember { mutableStateOf(false) }
  var validationError by rememberSaveable { mutableStateOf<String?>(null) }

  val locationPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { grants ->
    val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
      grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    if (granted) {
      isLocating = true
      scope.launch {
        val result = LocationFetchHelper.fetchCurrentAddressAndLocation(context)
        isLocating = false
        result.fold(
          onSuccess = { detected ->
            location = detected.locationLabel
            if (address.isBlank()) {
              address = detected.streetAddress ?: detected.locationLabel
            }
            googleMapsLink = detected.googleMapsLink
            validationError = null

            val cleanName = name.trim()
            val cleanAddr = address.trim()
            val cleanLoc = location.trim()
            val subDigits = WhatsAppHelper.extractSubscriberDigits(mobile).length
            if (cleanName.length >= 2 &&
              subDigits >= 6 &&
              cleanAddr.length >= 3 &&
              cleanLoc.length >= 2 &&
              onAutoSaveOnGps != null
            ) {
              gpsAutoSavedNotice = "GPS location & Google Maps link auto-saved to your profile!"
              onAutoSaveOnGps(cleanName, mobile.trim(), cleanAddr, cleanLoc, detected.googleMapsLink)
            } else {
              gpsAutoSavedNotice =
                "GPS Google Maps link captured! It will be saved automatically with your profile."
            }
          },
          onFailure = { err ->
            validationError = err.localizedMessage ?: "Unable to fetch GPS location."
          }
        )
      }
    } else {
      validationError = "Location permission denied. You can type your location manually."
    }
  }

  LaunchedEffect(initialName) {
    if (name.isBlank() && initialName.isNotBlank()) {
      name = initialName
    }
  }

  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      OutlinedTextField(
        value = name,
        onValueChange = {
          name = it
          validationError = null
        },
        label = { Text(stringResource(R.string.field_full_name)) },
        placeholder = { Text("e.g., Rahul Menon") },
        leadingIcon = { Icon(Icons.Filled.Person, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
          capitalization = KeyboardCapitalization.Words,
          imeAction = ImeAction.Next
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("reg_name_input")
      )

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
          value = mobileFieldValue,
          onValueChange = { incoming ->
            val enforced = WhatsAppHelper.enforcePhonePrefix(incoming.text)
            val minCursor = WHATSAPP_PHONE_PREFIX.length
            val cursor = if (enforced != incoming.text) {
              enforced.length
            } else {
              incoming.selection.end.coerceIn(minCursor, enforced.length)
            }
            mobileFieldValue = TextFieldValue(
              text = enforced,
              selection = TextRange(cursor)
            )
            mobile = enforced
            validationError = null
          },
          label = { Text(stringResource(R.string.field_mobile_number)) },
          placeholder = { Text("+919876543210") },
          leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = null) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Phone,
            imeAction = ImeAction.Next
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("reg_mobile_input")
        )

        val previewWaLink = WhatsAppHelper.enforceWhatsAppLinkPrefix(mobile)
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = WhatsAppGreen.copy(alpha = 0.12f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Link,
              contentDescription = null,
              tint = WhatsAppGreen,
              modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Saved WhatsApp Link: $previewWaLink",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = WhatsAppGreen
            )
          }
        }
      }

      OutlinedTextField(
        value = address,
        onValueChange = {
          address = it
          validationError = null
        },
        label = { Text(stringResource(R.string.field_address)) },
        placeholder = { Text("House / Building No., Street Name") },
        leadingIcon = { Icon(Icons.Filled.Home, contentDescription = null) },
        minLines = 2,
        maxLines = 3,
        keyboardOptions = KeyboardOptions(
          capitalization = KeyboardCapitalization.Sentences,
          imeAction = ImeAction.Next
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("reg_address_input")
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        OutlinedTextField(
          value = location,
          onValueChange = {
            location = it
            // If user manually edits location text after GPS, clear coordinate pin so query link matches unless re-detected
            if (googleMapsLink.isNotBlank() && it != initialLocation) {
              googleMapsLink = ""
              gpsAutoSavedNotice = null
            }
            validationError = null
          },
          label = { Text(stringResource(R.string.field_location)) },
          placeholder = { Text("City, Area, or GPS") },
          leadingIcon = { Icon(Icons.Filled.LocationOn, contentDescription = null) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done
          ),
          modifier = Modifier
            .weight(1f)
            .testTag("reg_location_input")
        )

        FilledTonalButton(
          onClick = {
            locationPermissionLauncher.launch(
              arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
              )
            )
          },
          enabled = !isLocating,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("reg_gps_button")
        ) {
          if (isLocating) {
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp),
              strokeWidth = 2.dp
            )
          } else {
            Icon(
              imageVector = Icons.Filled.MyLocation,
              contentDescription = stringResource(R.string.detect_gps_location),
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.detect_gps_location))
          }
        }
      }

      val previewMapsLink = remember(googleMapsLink, address, location) {
        if (googleMapsLink.isNotBlank()) {
          googleMapsLink
        } else if (location.trim().length >= 2 || address.trim().length >= 3) {
          LocationFetchHelper.buildGoogleMapsQueryLink(address, location)
        } else {
          ""
        }
      }

      if (previewMapsLink.isNotBlank()) {
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("reg_google_maps_preview")
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
              ) {
                Icon(
                  imageVector = Icons.Filled.Map,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = if (googleMapsLink.isNotBlank()) {
                    "Auto-Saved GPS Google Maps Link (Sent via WhatsApp)"
                  } else {
                    "Auto-Generated Google Maps Link (Sent via WhatsApp)"
                  },
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSecondaryContainer
                )
              }
              TextButton(
                onClick = { LocationFetchHelper.openMapsLink(context, previewMapsLink) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.minimumInteractiveComponentSize()
              ) {
                Text("Open Map", style = MaterialTheme.typography.labelSmall)
              }
            }
            Text(
              text = previewMapsLink,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary
            )
            if (!gpsAutoSavedNotice.isNullOrBlank()) {
              Text(
                text = gpsAutoSavedNotice!!,
                style = MaterialTheme.typography.labelSmall,
                color = WhatsAppGreen,
                fontWeight = FontWeight.Medium
              )
            }
          }
        }
      }

      if (validationError != null) {
        Surface(
          color = MaterialTheme.colorScheme.errorContainer,
          shape = MaterialTheme.shapes.small,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = validationError ?: "",
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(10.dp)
          )
        }
      }

      val subscriberDigitsCount = WhatsAppHelper.extractSubscriberDigits(mobile).length
      val allFilled = name.trim().length >= 2 &&
        subscriberDigitsCount >= 6 &&
        address.trim().length >= 3 &&
        location.trim().length >= 2

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        if (onCancelEdit != null) {
          OutlinedButton(
            onClick = onCancelEdit,
            enabled = !isSubmitting,
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
          ) {
            Text(stringResource(R.string.cancel_action))
          }
        }

        Button(
          onClick = {
            when {
              name.trim().length < 2 ->
                validationError = "Please enter your full name (at least 2 characters)."
              subscriberDigitsCount < 6 ->
                validationError = "Please enter a valid mobile number after +91 (at least 6 digits)."
              address.trim().length < 3 ->
                validationError = "Please enter your complete street address."
              location.trim().length < 2 ->
                validationError = "Please enter or auto-detect your location."
              else -> {
                val finalMaps = LocationFetchHelper.resolveGoogleMapsLink(
                  explicitMapsLink = googleMapsLink.takeIf { it.isNotBlank() },
                  address = address.trim(),
                  location = location.trim()
                )
                onSubmit(name.trim(), mobile.trim(), address.trim(), location.trim(), finalMaps)
              }
            }
          },
          enabled = !isSubmitting,
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(vertical = 14.dp, horizontal = 16.dp),
          modifier = Modifier
            .weight(if (onCancelEdit != null) 1.5f else 1f)
            .minimumInteractiveComponentSize()
            .testTag("profile_save_button")
        ) {
          if (isSubmitting) {
            CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              color = MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Saving...")
          } else {
            Text(
              text = if (allFilled) submitLabel else "$submitLabel (Fill All Fields)",
              style = MaterialTheme.typography.labelLarge
            )
          }
        }
      }
    }
  }
}
