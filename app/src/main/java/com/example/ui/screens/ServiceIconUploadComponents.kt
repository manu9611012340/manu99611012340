package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ResolvedServiceItem
import com.example.data.model.WHATSAPP_LINK_PREFIX
import com.example.data.repository.WhatsAppHelper
import com.example.util.ServiceIconImageHelper
import kotlinx.coroutines.launch

/**
 * Renders ONLY the uploaded gallery image at the requested physical size (0.8" x 0.8").
 * When no gallery image has been uploaded yet, renders a clean, minimal empty square frame
 * with zero generated vector icons, badges, or decorative gradients.
 */
@Composable
fun UploadedServiceIconBox(
  iconBase64: String?,
  contentDescription: String?,
  size: Dp,
  modifier: Modifier = Modifier
) {
  val decodedBitmap = remember(iconBase64) {
    ServiceIconImageHelper.decodeBase64ToImageBitmap(iconBase64)
  }
  val shape = RoundedCornerShape(12.dp)

  if (decodedBitmap != null) {
    Image(
      bitmap = decodedBitmap,
      contentDescription = contentDescription,
      contentScale = ContentScale.Crop,
      modifier = modifier
        .size(size)
        .clip(shape)
        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)), shape)
    )
  } else {
    Box(
      modifier = modifier
        .size(size)
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
        .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape)
    )
  }
}

/**
 * Direct BottomSheet accessible from the Services screen TopAppBar allowing users/admins
 * to pick an image directly from the Android Gallery (Photo Picker), set the Service Name text,
 * and either update an existing service slot or add a brand-new service to the 3-column grid.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DirectGalleryServiceSheet(
  existingServices: List<ResolvedServiceItem>,
  defaultWhatsappLink: String,
  isSaving: Boolean,
  onDismiss: () -> Unit,
  onSaveService: (
    targetServiceId: String?,
    serviceName: String,
    iconBase64: String?,
    whatsappLink: String
  ) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val iconSizeDp = ServiceIconImageHelper.rememberServiceIconSizeDp()

  var selectedTargetId by rememberSaveable { mutableStateOf<String?>(null) }
  var serviceNameInput by rememberSaveable { mutableStateOf("") }
  var whatsappInput by rememberSaveable {
    mutableStateOf(WhatsAppHelper.enforceWhatsAppLinkPrefix(defaultWhatsappLink))
  }
  var pickedIconBase64 by remember { mutableStateOf<String?>(null) }
  var isEncodingImage by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(selectedTargetId) {
    val existing = existingServices.find { it.serviceId == selectedTargetId }
    if (existing != null) {
      serviceNameInput = existing.serviceName
      whatsappInput = WhatsAppHelper.enforceWhatsAppLinkPrefix(
        existing.whatsappLink.ifBlank { defaultWhatsappLink }
      )
      pickedIconBase64 = existing.iconBase64
    } else {
      serviceNameInput = ""
      whatsappInput = WhatsAppHelper.enforceWhatsAppLinkPrefix(defaultWhatsappLink)
      pickedIconBase64 = null
    }
    errorText = null
  }

  val galleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        isEncodingImage = true
        errorText = null
        val result = ServiceIconImageHelper.encodeGalleryUriToBase64(context, uri)
        isEncodingImage = false
        result.fold(
          onSuccess = { b64 -> pickedIconBase64 = b64 },
          onFailure = { err -> errorText = err.localizedMessage ?: "Could not load gallery image." }
        )
      }
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Text(
        text = stringResource(R.string.upload_gallery_icon_action),
        style = MaterialTheme.typography.titleLarge
      )
      Text(
        text = "Select an image from your Gallery (0.8\" × 0.8\" icon) and enter the Service Name.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )

      // Target selector: Add New Service OR update an existing service slot
      Text(
        text = "Choose Target Service Slot",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
      )
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
      ) {
        FilterChip(
          selected = selectedTargetId == null,
          onClick = { selectedTargetId = null },
          label = { Text("+ New Service") },
          leadingIcon = if (selectedTargetId == null) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
          } else null,
          modifier = Modifier.testTag("sheet_target_new_service")
        )
        existingServices.forEach { svc ->
          val isSelected = selectedTargetId == svc.serviceId
          FilterChip(
            selected = isSelected,
            onClick = { selectedTargetId = svc.serviceId },
            label = { Text(svc.serviceName) },
            leadingIcon = if (isSelected) {
              { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
            } else null,
            modifier = Modifier.testTag("sheet_target_${svc.serviceId}")
          )
        }
      }

      HorizontalDivider()

      // 0.8" x 0.8" Live Preview + Direct Gallery Picker Button
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          UploadedServiceIconBox(
            iconBase64 = pickedIconBase64,
            contentDescription = serviceNameInput.ifBlank { "Selected service icon preview" },
            size = iconSizeDp,
            modifier = Modifier.testTag("sheet_icon_preview_box")
          )
          if (isEncodingImage) {
            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = "Icon Size: 0.8 × 0.8 inches",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          FilledTonalButton(
            onClick = {
              galleryLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            enabled = !isEncodingImage && !isSaving,
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("sheet_pick_gallery_button")
          ) {
            Icon(
              imageVector = Icons.Filled.PhotoLibrary,
              contentDescription = null,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.choose_gallery_image_action))
          }

          if (!pickedIconBase64.isNullOrBlank()) {
            OutlinedButton(
              onClick = { pickedIconBase64 = null },
              enabled = !isEncodingImage && !isSaving,
              modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
            ) {
              Icon(
                imageVector = Icons.Filled.DeleteOutline,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text("Clear Image")
            }
          }
        }
      }

      OutlinedTextField(
        value = serviceNameInput,
        onValueChange = {
          serviceNameInput = it
          errorText = null
        },
        label = { Text(stringResource(R.string.service_name_label)) },
        placeholder = { Text("Enter Service Name") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("sheet_service_name_input")
      )

      WhatsAppLinkOutlinedField(
        value = whatsappInput,
        onValueChange = { whatsappInput = it },
        label = "Direct WhatsApp Link ($WHATSAPP_LINK_PREFIX...)",
        modifier = Modifier
          .fillMaxWidth()
          .testTag("sheet_service_wa_input")
      )

      if (!errorText.isNullOrBlank()) {
        Text(
          text = errorText!!,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error
        )
      }

      Button(
        onClick = {
          val cleanName = serviceNameInput.trim()
          if (cleanName.isEmpty()) {
            errorText = "Please enter a Service Name."
            return@Button
          }
          onSaveService(selectedTargetId, cleanName, pickedIconBase64, whatsappInput)
        },
        enabled = !isSaving && !isEncodingImage,
        contentPadding = PaddingValues(vertical = 14.dp, horizontal = 20.dp),
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("sheet_save_service_button")
      ) {
        if (isSaving) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp
          )
        } else {
          Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.save_service_icon_action))
        }
      }
    }
  }
}

/**
 * Reusable Admin card at the top of the Admin Console allowing direct creation of a new service
 * with a Gallery-picked 0.8" x 0.8" icon, Service Name text, and https://wa.me/+91 WhatsApp link.
 */
@Composable
fun AdminAddNewServiceCard(
  defaultWhatsappLink: String,
  isSaving: Boolean,
  onAddService: (
    serviceName: String,
    iconBase64: String?,
    whatsappLink: String,
    instantCallNumber: String
  ) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val previewSize = 72.dp

  var newServiceName by rememberSaveable { mutableStateOf("") }
  var newWhatsappLink by rememberSaveable(defaultWhatsappLink) {
    mutableStateOf(WhatsAppHelper.enforceWhatsAppLinkPrefix(defaultWhatsappLink))
  }
  var newInstantCallNumber by rememberSaveable { mutableStateOf("") }
  var newIconBase64 by remember { mutableStateOf<String?>(null) }
  var isEncoding by remember { mutableStateOf(false) }
  var localError by remember { mutableStateOf<String?>(null) }

  val galleryPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        isEncoding = true
        localError = null
        val encoded = ServiceIconImageHelper.encodeGalleryUriToBase64(context, uri)
        isEncoding = false
        encoded.fold(
          onSuccess = { newIconBase64 = it },
          onFailure = { localError = it.localizedMessage ?: "Failed to read gallery image." }
        )
      }
    }
  }

  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
    ),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_add_new_service_card")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
          imageVector = Icons.Filled.AddPhotoAlternate,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
          Text(
            text = "Add New Service (Gallery Icon + Name)",
            style = MaterialTheme.typography.titleMedium
          )
          Text(
            text = "Displays at 0.8\" × 0.8\" in the 3-column Services row",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Box(contentAlignment = Alignment.Center) {
          UploadedServiceIconBox(
            iconBase64 = newIconBase64,
            contentDescription = newServiceName.ifBlank { "New service icon" },
            size = previewSize
          )
          if (isEncoding) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
          }
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          FilledTonalButton(
            onClick = {
              galleryPicker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
              )
            },
            enabled = !isEncoding && !isSaving,
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("admin_new_service_pick_gallery")
          ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.choose_gallery_image_action))
          }
        }
      }

      OutlinedTextField(
        value = newServiceName,
        onValueChange = {
          newServiceName = it
          localError = null
        },
        label = { Text(stringResource(R.string.service_name_label)) },
        placeholder = { Text("Enter Service Name") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_new_service_name_input")
      )

      WhatsAppLinkOutlinedField(
        value = newWhatsappLink,
        onValueChange = { newWhatsappLink = it },
        label = "Direct WhatsApp Link ($WHATSAPP_LINK_PREFIX...)",
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_new_service_wa_input")
      )

      OutlinedTextField(
        value = newInstantCallNumber,
        onValueChange = { newInstantCallNumber = it },
        label = { Text(stringResource(R.string.instant_call_number_label)) },
        placeholder = { Text("+919876543210") },
        leadingIcon = { Icon(Icons.Filled.Call, contentDescription = null) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        supportingText = { Text("Optional — shown as a direct Call button on this service in the app") },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("admin_new_service_call_input")
      )

      if (!localError.isNullOrBlank()) {
        Text(
          text = localError!!,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error
        )
      }

      Button(
        onClick = {
          val clean = newServiceName.trim()
          if (clean.isEmpty()) {
            localError = "Enter a Service Name before adding."
            return@Button
          }
          onAddService(clean, newIconBase64, newWhatsappLink, newInstantCallNumber)
          newServiceName = ""
          newInstantCallNumber = ""
          newIconBase64 = null
        },
        enabled = !isSaving && !isEncoding,
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("admin_add_new_service_button")
      ) {
        if (isSaving) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = MaterialTheme.colorScheme.onPrimary,
            strokeWidth = 2.dp
          )
        } else {
          Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text(stringResource(R.string.add_new_service_action))
        }
      }
    }
  }
}
