package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AdminSettings
import com.example.data.model.CustomerProfile
import com.example.data.model.ResolvedServiceItem
import com.example.data.model.ServiceCardMenu
import com.example.data.model.ServiceCatalog
import com.example.data.model.ServiceConfig
import com.example.data.model.ServiceProfileCard
import com.example.data.repository.WhatsAppHelper
import com.example.ui.theme.WhatsAppGreen
import com.example.util.ExternalLinkLauncher
import com.example.util.LocationFetchHelper
import com.example.util.PhoneCallHelper
import com.example.util.ServiceIconImageHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServicesCatalogScreen(
  profile: CustomerProfile,
  serviceConfigs: Map<String, ServiceConfig>,
  adminSettings: AdminSettings,
  isBookingInProgress: Boolean,
  onBookService: (serviceId: String, notes: String) -> Unit,
  onNavigateToEditProfile: () -> Unit,
  serviceCardMenus: List<ServiceCardMenu> = emptyList(),
  serviceProfileCards: List<ServiceProfileCard> = emptyList(),
  onActionMessage: (String) -> Unit = {}
) {
  val context = LocalContext.current
  var selectedService by remember { mutableStateOf<ResolvedServiceItem?>(null) }
  var selectedMenu by remember { mutableStateOf<ServiceCardMenu?>(null) }

  val resolvedServices = remember(serviceConfigs) {
    ServiceCatalog.buildResolvedServices(serviceConfigs)
  }
  val activeMenus = remember(serviceCardMenus) {
    serviceCardMenus.filter { it.isActive }
  }
  val activeCards = remember(serviceProfileCards) {
    serviceProfileCards.filter { it.isActive }
  }

  val physical08InchDp = ServiceIconImageHelper.rememberServiceIconSizeDp(
    inches = ServiceIconImageHelper.SERVICE_ICON_INCHES
  )

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    // 3 icons in a row with 6.dp outer horizontal padding (12.dp total) + 2 x 6.dp spacing (12.dp total)
    val maxCellSide = ((maxWidth - 24.dp) / 3).coerceAtLeast(64.dp)
    val iconSize = minOf(physical08InchDp, maxCellSide)

    LazyVerticalGrid(
      columns = GridCells.Fixed(3),
      contentPadding = PaddingValues(horizontal = 6.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
      modifier = Modifier
        .fillMaxSize()
        .testTag("services_three_column_grid")
    ) {
      item(span = { GridItemSpan(3) }) {
        NewsPageBannerRow(
          bannerHeight = iconSize.coerceIn(88.dp, 124.dp),
          iconBase64 = adminSettings.newsPageIconBase64,
          onClick = {
            ExternalLinkLauncher.openInRelatedApp(
              context = context,
              rawLink = adminSettings.newsPageLink,
              onResultMessage = onActionMessage
            )
          }
        )
      }

      if (activeMenus.isNotEmpty()) {
        item(span = { GridItemSpan(3) }) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Contacts,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp)
            )
            Text(
              text = "Direct Call Directories",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.Bold
            )
          }
        }

        items(activeMenus, key = { "menu_${it.menuId}" }) { menu ->
          val cardCount = activeCards.count { it.menuId == menu.menuId }
          ServiceCardMenuTile(
            menu = menu,
            cardCount = cardCount,
            iconSize = iconSize,
            onClick = { selectedMenu = menu }
          )
        }

        item(span = { GridItemSpan(3) }) {
          Column(modifier = Modifier.padding(horizontal = 8.dp)) {
            HorizontalDivider(modifier = Modifier.padding(bottom = 10.dp))
            Text(
              text = "All Services",
              style = MaterialTheme.typography.titleSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }

      items(resolvedServices, key = { it.serviceId }) { service ->
        ServiceIconTile(
          service = service,
          iconSize = iconSize,
          onClick = { selectedService = service },
          onCallService = { rawNumber ->
            PhoneCallHelper.dialPhoneNumber(
              context = context,
              rawNumber = rawNumber,
              onResultMessage = onActionMessage
            )
          }
        )
      }
    }
  }

  val sheetService = selectedService
  if (sheetService != null) {
    BookServiceBottomSheet(
      service = sheetService,
      profile = profile,
      adminSettings = adminSettings,
      isSubmitting = isBookingInProgress,
      onDismiss = { selectedService = null },
      onEditProfile = {
        selectedService = null
        onNavigateToEditProfile()
      },
      onCallService = { rawNumber ->
        PhoneCallHelper.dialPhoneNumber(
          context = context,
          rawNumber = rawNumber,
          onResultMessage = onActionMessage
        )
      },
      onConfirmBook = { notes ->
        onBookService(sheetService.serviceId, notes)
        selectedService = null
      }
    )
  }

  val sheetMenu = selectedMenu
  if (sheetMenu != null) {
    val menuCards = remember(activeCards, sheetMenu.menuId) {
      activeCards.filter { it.menuId == sheetMenu.menuId }
    }
    ServiceCardMenuDetailSheet(
      menu = sheetMenu,
      cards = menuCards,
      onDismiss = { selectedMenu = null },
      onDialError = onActionMessage
    )
  }
}

@Composable
private fun NewsPageBannerRow(
  bannerHeight: Dp,
  iconBase64: String?,
  onClick: () -> Unit
) {
  val customBannerBitmap = remember(iconBase64) {
    ServiceIconImageHelper.decodeBase64ToImageBitmap(iconBase64)
  }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(14.dp),
    color = Color.Black,
    tonalElevation = 2.dp,
    shadowElevation = 3.dp,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .height(bannerHeight)
      .minimumInteractiveComponentSize()
      .testTag("news_page_banner_button")
  ) {
    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center
    ) {
      if (customBannerBitmap != null) {
        Image(
          bitmap = customBannerBitmap,
          contentDescription = stringResource(R.string.news_page_banner_desc),
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 2.dp)
        )
      } else {
        Image(
          painter = painterResource(id = R.drawable.c_news_banner),
          contentDescription = stringResource(R.string.news_page_banner_desc),
          contentScale = ContentScale.Fit,
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 4.dp, vertical = 2.dp)
        )
      }
    }
  }
}

@Composable
private fun ServiceCardMenuTile(
  menu: ServiceCardMenu,
  cardCount: Int,
  iconSize: Dp,
  onClick: () -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 2.dp)
      .minimumInteractiveComponentSize()
      .testTag("service_card_menu_tile_${menu.menuId}")
  ) {
    MenuAvatarBox(
      iconBase64 = menu.iconBase64,
      menuName = menu.menuName,
      size = iconSize
    )

    Spacer(modifier = Modifier.height(6.dp))

    Text(
      text = menu.menuName,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 2.dp)
    )
    Text(
      text = if (cardCount == 1) "1 contact" else "$cardCount contacts",
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.primary
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServiceCardMenuDetailSheet(
  menu: ServiceCardMenu,
  cards: List<ServiceProfileCard>,
  onDismiss: () -> Unit,
  onDialError: (String) -> Unit
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  var searchQuery by rememberSaveable(menu.menuId) { mutableStateOf("") }

  val filteredCards = remember(cards, searchQuery) {
    val q = searchQuery.trim()
    if (q.isEmpty()) {
      cards
    } else {
      cards.filter {
        it.name.contains(q, ignoreCase = true) ||
          it.details.contains(q, ignoreCase = true) ||
          it.mobileNumber.contains(q, ignoreCase = true)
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
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        MenuAvatarBox(
          iconBase64 = menu.iconBase64,
          menuName = menu.menuName,
          size = 52.dp
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = menu.menuName,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
          )
          Text(
            text = if (cards.isEmpty()) {
              "No contacts added yet"
            } else {
              "${cards.size} Profile Card(s) • Tap Call for direct dialing"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      if (cards.size > 3) {
        OutlinedTextField(
          value = searchQuery,
          onValueChange = { searchQuery = it },
          placeholder = { Text("Search ${menu.menuName} by name, details, or mobile...") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("menu_cards_search_input")
        )
      }

      HorizontalDivider()

      if (filteredCards.isEmpty()) {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = if (cards.isEmpty()) {
              "Admin hasn't added any profile cards to \"${menu.menuName}\" yet."
            } else {
              "No profile cards match \"$searchQuery\"."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(18.dp)
          )
        }
      } else {
        LazyColumn(
          verticalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .testTag("menu_profile_cards_list_${menu.menuId}")
        ) {
          items(filteredCards, key = { it.cardId }) { card ->
            Card(
              shape = MaterialTheme.shapes.large,
              elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier
                .fillMaxWidth()
                .testTag("customer_profile_card_${card.cardId}")
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                  ProfilePhotoAvatar(
                    photoBase64 = card.photoBase64,
                    name = card.name,
                    size = 60.dp
                  )
                  Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                  ) {
                    Text(
                      text = card.name,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold
                    )
                    if (card.details.isNotBlank()) {
                      Text(
                        text = card.details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                    Text(
                      text = card.mobileNumber,
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.primary,
                      fontWeight = FontWeight.SemiBold
                    )
                  }
                }

                Button(
                  onClick = {
                    PhoneCallHelper.dialPhoneNumber(
                      context = context,
                      rawNumber = card.mobileNumber,
                      onResultMessage = onDialError
                    )
                  },
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("call_profile_card_${card.cardId}")
                ) {
                  Icon(
                    imageVector = Icons.Filled.Call,
                    contentDescription = "Call ${card.name}",
                    modifier = Modifier.size(18.dp)
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text("${stringResource(R.string.direct_call_action)} ${card.mobileNumber}")
                }
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Displays ONLY the uploaded 0.8" x 0.8" gallery icon image and the added Service Name text.
 * No generated Material vector icons, number badges, subtitles, or decorative banners.
 */
@Composable
private fun ServiceIconTile(
  service: ResolvedServiceItem,
  iconSize: Dp,
  onClick: () -> Unit,
  onCallService: (String) -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(vertical = 2.dp)
      .minimumInteractiveComponentSize()
      .testTag("service_card_${service.serviceId}")
  ) {
    UploadedServiceIconBox(
      iconBase64 = service.iconBase64,
      contentDescription = service.serviceName,
      size = iconSize,
      modifier = Modifier.testTag("service_icon_${service.serviceId}")
    )

    Spacer(modifier = Modifier.height(6.dp))

    Text(
      text = service.serviceName,
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 2.dp)
        .testTag("service_name_${service.serviceId}")
    )

    if (service.hasValidInstantCallNumber) {
      Spacer(modifier = Modifier.height(6.dp))
      Surface(
        onClick = { onCallService(service.instantCallNumber) },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        tonalElevation = 1.dp,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 2.dp)
          .minimumInteractiveComponentSize()
          .testTag("service_call_button_${service.serviceId}")
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center
        ) {
          Icon(
            imageVector = Icons.Filled.Call,
            contentDescription = "Call ${service.serviceName}",
            modifier = Modifier.size(14.dp)
          )
          Spacer(modifier = Modifier.width(4.dp))
          Text(
            text = service.instantCallNumber,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookServiceBottomSheet(
  service: ResolvedServiceItem,
  profile: CustomerProfile,
  adminSettings: AdminSettings,
  isSubmitting: Boolean,
  onDismiss: () -> Unit,
  onEditProfile: () -> Unit,
  onCallService: (String) -> Unit,
  onConfirmBook: (String) -> Unit
) {
  var notes by rememberSaveable { mutableStateOf("") }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  val resolvedProviderLink = WhatsAppHelper.enforceWhatsAppLinkPrefix(
    if (service.hasValidSubscriberNumber) {
      service.whatsappLink
    } else {
      adminSettings.defaultWhatsappLink
    }
  )
  val customerWaLink = WhatsAppHelper.enforceWhatsAppLinkPrefix(
    profile.whatsappLink.ifBlank { profile.mobileNumber }
  )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        UploadedServiceIconBox(
          iconBase64 = service.iconBase64,
          contentDescription = service.serviceName,
          size = 56.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = service.serviceName,
            style = MaterialTheme.typography.titleLarge
          )
          Text(
            text = service.providerName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      HorizontalDivider()

      Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "Customer Details Sent to Provider",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary
            )
            TextButton(
              onClick = onEditProfile,
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.minimumInteractiveComponentSize()
            ) {
              Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Edit Profile")
            }
          }
          val customerMapsUrl = LocationFetchHelper.resolveGoogleMapsLink(
            explicitMapsLink = profile.googleMapsLink,
            address = profile.address,
            location = profile.location
          )
          Text("Name: ${profile.name}", style = MaterialTheme.typography.bodySmall)
          Text("Mobile: ${profile.mobileNumber}", style = MaterialTheme.typography.bodySmall)
          Text("Customer WhatsApp: $customerWaLink", style = MaterialTheme.typography.bodySmall)
          Text("Address: ${profile.address}", style = MaterialTheme.typography.bodySmall)
          Text("Location: ${profile.location}", style = MaterialTheme.typography.bodySmall)
          Text(
            text = "Google Maps Link: $customerMapsUrl",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
          )
          Text(
            text = "Provider WhatsApp Link: $resolvedProviderLink",
            style = MaterialTheme.typography.labelSmall,
            color = WhatsAppGreen,
            fontWeight = FontWeight.SemiBold
          )
          if (service.hasValidInstantCallNumber) {
            Text(
              text = "Instant Call Number: ${service.instantCallNumber}",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.primary,
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }

      OutlinedTextField(
        value = notes,
        onValueChange = { notes = it },
        label = { Text("Appointment / Requirement Notes (Optional)") },
        placeholder = { Text(service.promptHint) },
        minLines = 2,
        maxLines = 4,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("booking_notes_input")
      )

      if (service.hasValidInstantCallNumber) {
        Button(
          onClick = { onCallService(service.instantCallNumber) },
          shape = RoundedCornerShape(14.dp),
          contentPadding = PaddingValues(vertical = 13.dp, horizontal = 20.dp),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("sheet_call_service_button_${service.serviceId}")
        ) {
          Icon(
            imageVector = Icons.Filled.Call,
            contentDescription = "Instant call ${service.serviceName}"
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = "${stringResource(R.string.instant_call_button_prefix)} ${service.instantCallNumber}",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }
      }

      Button(
        onClick = { onConfirmBook(notes) },
        enabled = !isSubmitting,
        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(vertical = 15.dp, horizontal = 20.dp),
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("confirm_book_whatsapp_button")
      ) {
        if (isSubmitting) {
          CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            color = Color.White,
            strokeWidth = 2.dp
          )
        } else {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = null,
            tint = Color.White
          )
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = stringResource(R.string.book_via_whatsapp),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium
          )
        }
      }
    }
  }
}
