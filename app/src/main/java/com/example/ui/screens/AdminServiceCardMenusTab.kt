package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ServiceCardMenu
import com.example.data.model.ServiceProfileCard
import com.example.data.repository.QuickServeRepository
import com.example.util.PhoneCallHelper
import com.example.util.ServiceIconImageHelper
import kotlinx.coroutines.launch

@Composable
fun AdminServiceCardMenusTab(
  menus: List<ServiceCardMenu>,
  profileCards: List<ServiceProfileCard>,
  isBusy: Boolean,
  onSaveMenu: (
    menuId: String?,
    menuName: String,
    iconBase64: String?,
    isActive: Boolean,
    onDone: () -> Unit
  ) -> Unit,
  onDeleteMenu: (menuId: String, menuName: String) -> Unit,
  onSaveProfileCard: (
    cardId: String?,
    menuId: String,
    name: String,
    details: String,
    mobileNumber: String,
    photoBase64: String?,
    isActive: Boolean,
    onDone: () -> Unit
  ) -> Unit,
  onDeleteProfileCard: (cardId: String, cardName: String) -> Unit,
  onCallFeedback: (String) -> Unit
) {
  val context = LocalContext.current

  var showMenuEditor by remember { mutableStateOf(false) }
  var editingMenu by remember { mutableStateOf<ServiceCardMenu?>(null) }
  var deletingMenu by remember { mutableStateOf<ServiceCardMenu?>(null) }

  var showCardEditor by remember { mutableStateOf(false) }
  var cardEditorMenu by remember { mutableStateOf<ServiceCardMenu?>(null) }
  var editingCard by remember { mutableStateOf<ServiceProfileCard?>(null) }
  var deletingCard by remember { mutableStateOf<ServiceProfileCard?>(null) }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 720.dp)
      .testTag("admin_card_menus_tab_list")
  ) {
    item {
      Card(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        ),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Filled.Contacts,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text(
                text = "Service Card List Menus & Directory",
                style = MaterialTheme.typography.titleMedium
              )
              Text(
                text = "Create directory menus (e.g., \"Taxi\") and add multiple Profile Cards with Photo, Name, Details, Mobile Number, and instant direct calling.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          Button(
            onClick = {
              editingMenu = null
              showMenuEditor = true
            },
            enabled = !isBusy,
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("admin_add_menu_button")
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.add_service_card_menu_action))
          }
        }
      }
    }

    if (menus.isEmpty()) {
      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_card_menus_empty_state")
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Contacts,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(40.dp)
            )
            Text(
              text = "No Service Card Menus Yet",
              style = MaterialTheme.typography.titleSmall
            )
            Text(
              text = "Tap \"Add Service Card Menu\" above to create a menu such as \"Taxi\", then add driver or provider profile cards with a direct call number.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    } else {
      items(menus, key = { it.menuId }) { menu ->
        val menuCards = remember(profileCards, menu.menuId) {
          profileCards.filter { it.menuId == menu.menuId }
        }
        AdminServiceMenuCard(
          menu = menu,
          cards = menuCards,
          isBusy = isBusy,
          onEditMenu = {
            editingMenu = menu
            showMenuEditor = true
          },
          onDeleteMenu = { deletingMenu = menu },
          onAddProfileCard = {
            cardEditorMenu = menu
            editingCard = null
            showCardEditor = true
          },
          onEditProfileCard = { card ->
            cardEditorMenu = menu
            editingCard = card
            showCardEditor = true
          },
          onDeleteProfileCard = { card -> deletingCard = card },
          onCallCard = { card ->
            PhoneCallHelper.dialPhoneNumber(
              context = context,
              rawNumber = card.mobileNumber,
              onResultMessage = onCallFeedback
            )
          }
        )
      }
    }
  }

  if (showMenuEditor) {
    MenuEditorDialog(
      existingMenu = editingMenu,
      isBusy = isBusy,
      onDismiss = { showMenuEditor = false },
      onSave = { name, iconB64, isActive ->
        onSaveMenu(editingMenu?.menuId, name, iconB64, isActive) {
          showMenuEditor = false
        }
      }
    )
  }

  val activeEditorMenu = cardEditorMenu
  if (showCardEditor && activeEditorMenu != null) {
    ProfileCardEditorDialog(
      menuName = activeEditorMenu.menuName,
      existingCard = editingCard,
      isBusy = isBusy,
      onDismiss = { showCardEditor = false },
      onSave = { name, details, mobile, photoB64, isActive ->
        onSaveProfileCard(
          editingCard?.cardId,
          activeEditorMenu.menuId,
          name,
          details,
          mobile,
          photoB64,
          isActive
        ) {
          showCardEditor = false
        }
      }
    )
  }

  val menuToDelete = deletingMenu
  if (menuToDelete != null) {
    val count = profileCards.count { it.menuId == menuToDelete.menuId }
    AlertDialog(
      onDismissRequest = { deletingMenu = null },
      title = { Text("Delete Menu \"${menuToDelete.menuName}\"?") },
      text = {
        Text(
          text = if (count > 0) {
            "This will permanently delete \"${menuToDelete.menuName}\" and all $count profile card(s) inside it."
          } else {
            "This will permanently delete \"${menuToDelete.menuName}\"."
          }
        )
      },
      confirmButton = {
        Button(
          onClick = {
            onDeleteMenu(menuToDelete.menuId, menuToDelete.menuName)
            deletingMenu = null
          },
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { deletingMenu = null },
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text(stringResource(R.string.cancel_action))
        }
      }
    )
  }

  val cardToDelete = deletingCard
  if (cardToDelete != null) {
    AlertDialog(
      onDismissRequest = { deletingCard = null },
      title = { Text("Delete Profile Card?") },
      text = { Text("Remove \"${cardToDelete.name}\" (${cardToDelete.mobileNumber}) from this menu?") },
      confirmButton = {
        Button(
          onClick = {
            onDeleteProfileCard(cardToDelete.cardId, cardToDelete.name)
            deletingCard = null
          },
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { deletingCard = null },
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text(stringResource(R.string.cancel_action))
        }
      }
    )
  }
}

@Composable
private fun AdminServiceMenuCard(
  menu: ServiceCardMenu,
  cards: List<ServiceProfileCard>,
  isBusy: Boolean,
  onEditMenu: () -> Unit,
  onDeleteMenu: () -> Unit,
  onAddProfileCard: () -> Unit,
  onEditProfileCard: (ServiceProfileCard) -> Unit,
  onDeleteProfileCard: (ServiceProfileCard) -> Unit,
  onCallCard: (ServiceProfileCard) -> Unit
) {
  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_menu_card_${menu.menuId}")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        MenuAvatarBox(
          iconBase64 = menu.iconBase64,
          menuName = menu.menuName,
          size = 52.dp
        )
        Column(modifier = Modifier.weight(1f)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Text(
              text = menu.menuName,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false)
            )
            Surface(
              shape = RoundedCornerShape(6.dp),
              color = if (menu.isActive) {
                MaterialTheme.colorScheme.secondaryContainer
              } else {
                MaterialTheme.colorScheme.errorContainer
              }
            ) {
              Text(
                text = if (menu.isActive) "Active" else "Hidden",
                style = MaterialTheme.typography.labelSmall,
                color = if (menu.isActive) {
                  MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                  MaterialTheme.colorScheme.onErrorContainer
                },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
              )
            }
          }
          Text(
            text = "${cards.size} profile card(s) added",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        IconButton(
          onClick = onEditMenu,
          enabled = !isBusy,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_edit_menu_${menu.menuId}")
        ) {
          Icon(Icons.Filled.Edit, contentDescription = "Edit menu ${menu.menuName}")
        }

        IconButton(
          onClick = onDeleteMenu,
          enabled = !isBusy,
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("admin_delete_menu_${menu.menuId}")
        ) {
          Icon(
            Icons.Filled.DeleteOutline,
            contentDescription = "Delete menu ${menu.menuName}",
            tint = MaterialTheme.colorScheme.error
          )
        }
      }

      FilledTonalButton(
        onClick = onAddProfileCard,
        enabled = !isBusy,
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("admin_add_card_${menu.menuId}")
      ) {
        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("${stringResource(R.string.add_profile_card_action)} in ${menu.menuName}")
      }

      if (cards.isNotEmpty()) {
        HorizontalDivider()
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          cards.forEach { card ->
            AdminProfileCardRow(
              card = card,
              isBusy = isBusy,
              onCall = { onCallCard(card) },
              onEdit = { onEditProfileCard(card) },
              onDelete = { onDeleteProfileCard(card) }
            )
          }
        }
      } else {
        Text(
          text = "No profile cards yet inside \"${menu.menuName}\". Add one above with photo, name, details, and mobile number.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun AdminProfileCardRow(
  card: ServiceProfileCard,
  isBusy: Boolean,
  onCall: () -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit
) {
  Surface(
    shape = MaterialTheme.shapes.medium,
    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_profile_card_${card.cardId}")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
      ProfilePhotoAvatar(
        photoBase64 = card.photoBase64,
        name = card.name,
        size = 50.dp
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        Text(
          text = if (card.isActive) card.name else "${card.name} (Hidden)",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
        if (card.details.isNotBlank()) {
          Text(
            text = card.details,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
          )
        }
        Text(
          text = card.mobileNumber,
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold
        )
      }

      IconButton(
        onClick = onCall,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("admin_call_card_${card.cardId}")
      ) {
        Icon(
          imageVector = Icons.Filled.Call,
          contentDescription = "Call ${card.name}",
          tint = MaterialTheme.colorScheme.primary
        )
      }

      IconButton(
        onClick = onEdit,
        enabled = !isBusy,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("admin_edit_card_${card.cardId}")
      ) {
        Icon(Icons.Filled.Edit, contentDescription = "Edit ${card.name}")
      }

      IconButton(
        onClick = onDelete,
        enabled = !isBusy,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("admin_delete_card_${card.cardId}")
      ) {
        Icon(
          Icons.Filled.DeleteOutline,
          contentDescription = "Delete ${card.name}",
          tint = MaterialTheme.colorScheme.error
        )
      }
    }
  }
}

@Composable
private fun MenuEditorDialog(
  existingMenu: ServiceCardMenu?,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onSave: (menuName: String, iconBase64: String?, isActive: Boolean) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var menuName by rememberSaveable(existingMenu?.menuId) {
    mutableStateOf(existingMenu?.menuName.orEmpty())
  }
  var isActive by rememberSaveable(existingMenu?.menuId) {
    mutableStateOf(existingMenu?.isActive ?: true)
  }
  var iconChoice by remember {
    mutableStateOf(
      if (existingMenu != null) QuickServeRepository.KEEP_EXISTING_ICON else null
    )
  }
  var previewBase64 by remember(existingMenu?.menuId) {
    mutableStateOf(existingMenu?.iconBase64)
  }
  var isEncoding by remember { mutableStateOf(false) }
  var validationError by remember { mutableStateOf<String?>(null) }

  val galleryLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        isEncoding = true
        val res = ServiceIconImageHelper.encodeGalleryUriToBase64(context, uri)
        isEncoding = false
        res.fold(
          onSuccess = { b64 ->
            iconChoice = b64
            previewBase64 = b64
          },
          onFailure = { err ->
            validationError = err.localizedMessage ?: "Failed to load selected image."
          }
        )
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(if (existingMenu == null) "Add Service Card Menu" else "Edit Service Card Menu")
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          MenuAvatarBox(
            iconBase64 = previewBase64,
            menuName = menuName.ifBlank { "M" },
            size = 64.dp
          )
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FilledTonalButton(
              onClick = {
                galleryLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              enabled = !isEncoding && !isBusy,
              modifier = Modifier.minimumInteractiveComponentSize()
            ) {
              Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (previewBase64 != null) "Change Menu Icon" else "Optional Menu Icon")
            }
            if (previewBase64 != null) {
              TextButton(
                onClick = {
                  iconChoice = null
                  previewBase64 = null
                },
                modifier = Modifier.minimumInteractiveComponentSize()
              ) {
                Text("Remove Icon")
              }
            }
          }
        }

        OutlinedTextField(
          value = menuName,
          onValueChange = {
            menuName = it
            validationError = null
          },
          label = { Text("Menu Name (e.g., Taxi)") },
          placeholder = { Text("Taxi") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_menu_name_input")
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Visible to Customers", style = MaterialTheme.typography.bodyMedium)
          Switch(
            checked = isActive,
            onCheckedChange = { isActive = it },
            modifier = Modifier.testTag("admin_menu_active_switch")
          )
        }

        if (isEncoding) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text("Processing image...", style = MaterialTheme.typography.bodySmall)
          }
        }

        if (validationError != null) {
          Text(
            text = validationError!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val clean = menuName.trim()
          if (clean.isEmpty()) {
            validationError = "Please enter a Menu Name (e.g., Taxi)."
            return@Button
          }
          onSave(clean, iconChoice, isActive)
        },
        enabled = !isBusy && !isEncoding,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("admin_menu_save_button")
      ) {
        Text("Save Menu")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize()
      ) {
        Text(stringResource(R.string.cancel_action))
      }
    }
  )
}

@Composable
private fun ProfileCardEditorDialog(
  menuName: String,
  existingCard: ServiceProfileCard?,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onSave: (
    name: String,
    details: String,
    mobileNumber: String,
    photoBase64: String?,
    isActive: Boolean
  ) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  var name by rememberSaveable(existingCard?.cardId) {
    mutableStateOf(existingCard?.name.orEmpty())
  }
  var details by rememberSaveable(existingCard?.cardId) {
    mutableStateOf(existingCard?.details.orEmpty())
  }
  var mobileNumber by rememberSaveable(existingCard?.cardId) {
    mutableStateOf(existingCard?.mobileNumber ?: "+91")
  }
  var isActive by rememberSaveable(existingCard?.cardId) {
    mutableStateOf(existingCard?.isActive ?: true)
  }
  var photoChoice by remember(existingCard?.cardId) {
    mutableStateOf(
      if (existingCard != null) QuickServeRepository.KEEP_EXISTING_ICON else null
    )
  }
  var previewPhotoBase64 by remember(existingCard?.cardId) {
    mutableStateOf(existingCard?.photoBase64)
  }
  var isEncoding by remember { mutableStateOf(false) }
  var validationError by remember { mutableStateOf<String?>(null) }

  val photoLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    if (uri != null) {
      scope.launch {
        isEncoding = true
        val res = ServiceIconImageHelper.encodeGalleryUriToBase64(context, uri)
        isEncoding = false
        res.fold(
          onSuccess = { b64 ->
            photoChoice = b64
            previewPhotoBase64 = b64
          },
          onFailure = { err ->
            validationError = err.localizedMessage ?: "Failed to load selected profile photo."
          }
        )
      }
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Column {
        Text(if (existingCard == null) "Add Profile Card" else "Edit Profile Card")
        Text(
          text = "Menu: $menuName",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary
        )
      }
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          ProfilePhotoAvatar(
            photoBase64 = previewPhotoBase64,
            name = name.ifBlank { "P" },
            size = 64.dp
          )
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledTonalButton(
              onClick = {
                photoLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              enabled = !isEncoding && !isBusy,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("admin_card_pick_photo_button")
            ) {
              Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text(if (previewPhotoBase64 != null) "Change Photo" else "Profile Photo")
            }
            if (previewPhotoBase64 != null) {
              TextButton(
                onClick = {
                  photoChoice = null
                  previewPhotoBase64 = null
                },
                modifier = Modifier.minimumInteractiveComponentSize()
              ) {
                Text("Remove Photo")
              }
            }
          }
        }

        OutlinedTextField(
          value = name,
          onValueChange = {
            name = it
            validationError = null
          },
          label = { Text("Name") },
          placeholder = { Text("e.g., Rajesh Kumar") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_card_name_input")
        )

        OutlinedTextField(
          value = details,
          onValueChange = { details = it },
          label = { Text("Details") },
          placeholder = { Text("e.g., Swift Dzire AC • 24/7 Airport & Outstation") },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_card_details_input")
        )

        OutlinedTextField(
          value = mobileNumber,
          onValueChange = {
            mobileNumber = it
            validationError = null
          },
          label = { Text("Mobile Number (Direct Call)") },
          placeholder = { Text("+919876543210") },
          leadingIcon = { Icon(Icons.Filled.Call, contentDescription = null) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
          supportingText = {
            val cleaned = PhoneCallHelper.sanitizePhoneForDialer(mobileNumber)
            Text(
              if (cleaned.count { it.isDigit() } >= 6) {
                "Direct Call dial number: $cleaned"
              } else {
                "Enter at least 6 digits"
              }
            )
          },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_card_mobile_input")
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text("Visible to Customers", style = MaterialTheme.typography.bodyMedium)
          Switch(
            checked = isActive,
            onCheckedChange = { isActive = it },
            modifier = Modifier.testTag("admin_card_active_switch")
          )
        }

        if (isEncoding) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Text("Encoding profile photo...", style = MaterialTheme.typography.bodySmall)
          }
        }

        if (validationError != null) {
          Text(
            text = validationError!!,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (name.trim().isEmpty()) {
            validationError = "Please enter the profile Name."
            return@Button
          }
          val digitsCount = PhoneCallHelper.sanitizePhoneForDialer(mobileNumber).count { it.isDigit() }
          if (digitsCount < 6) {
            validationError = "Please enter a valid Mobile Number (at least 6 digits)."
            return@Button
          }
          onSave(name.trim(), details.trim(), mobileNumber.trim(), photoChoice, isActive)
        },
        enabled = !isBusy && !isEncoding,
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("admin_card_save_button")
      ) {
        Text("Save Profile Card")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize()
      ) {
        Text(stringResource(R.string.cancel_action))
      }
    }
  )
}

@Composable
fun MenuAvatarBox(
  iconBase64: String?,
  menuName: String,
  size: Dp,
  modifier: Modifier = Modifier
) {
  if (!iconBase64.isNullOrBlank()) {
    UploadedServiceIconBox(
      iconBase64 = iconBase64,
      contentDescription = menuName,
      size = size,
      modifier = modifier
    )
  } else {
    Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.primaryContainer,
      tonalElevation = 2.dp,
      modifier = modifier
        .size(size)
        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
    ) {
      Box(contentAlignment = Alignment.Center) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center
        ) {
          Icon(
            imageVector = Icons.Filled.Contacts,
            contentDescription = menuName,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size((size.value * 0.45f).dp)
          )
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = "MENU",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
          )
        }
      }
    }
  }
}

@Composable
fun ProfilePhotoAvatar(
  photoBase64: String?,
  name: String,
  size: Dp,
  modifier: Modifier = Modifier
) {
  val bitmap = remember(photoBase64) {
    ServiceIconImageHelper.decodeBase64ToImageBitmap(photoBase64)
  }
  val initials = remember(name) {
    name.trim()
      .split(Regex("\\s+"))
      .filter { it.isNotEmpty() }
      .take(2)
      .joinToString("") { it.first().uppercaseChar().toString() }
      .ifEmpty { "P" }
  }

  if (bitmap != null) {
    Image(
      bitmap = bitmap,
      contentDescription = "$name profile photo",
      contentScale = ContentScale.Crop,
      modifier = modifier
        .size(size)
        .clip(CircleShape)
        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), CircleShape)
    )
  } else {
    Box(
      contentAlignment = Alignment.Center,
      modifier = modifier
        .size(size)
        .clip(CircleShape)
        .background(MaterialTheme.colorScheme.secondaryContainer)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
    ) {
      Text(
        text = initials,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSecondaryContainer
      )
    }
  }
}
