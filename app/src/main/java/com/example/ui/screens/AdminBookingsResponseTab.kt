package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.repository.WhatsAppHelper
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.viewmodel.UiState
import com.example.util.LocationFetchHelper

@Composable
fun AdminBookingsResponseTab(
  bookingsState: UiState<List<Booking>>,
  defaultFollowUpEnabled: Boolean,
  onRespond: (Booking, BookingStatus, String?, Boolean) -> Unit,
  onFollowUpWhatsAppOnly: (Booking) -> Unit,
  onParseRawReply: (String) -> Unit
) {
  var quickReplyText by rememberSaveable { mutableStateOf("") }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 720.dp)
  ) {
    item {
      Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Text(
            text = "Process Incoming WhatsApp Provider Reply",
            style = MaterialTheme.typography.titleSmall
          )
          OutlinedTextField(
            value = quickReplyText,
            onValueChange = { quickReplyText = it },
            placeholder = { Text("e.g., CONFIRM QS-1A2B3C: Technician arriving at 5 PM") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          FilledTonalButton(
            onClick = {
              onParseRawReply(quickReplyText)
              quickReplyText = ""
            },
            enabled = quickReplyText.isNotBlank(),
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Text("Apply Reply to Booking")
          }
        }
      }
    }

    when (bookingsState) {
      is UiState.Loading -> {
        item {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(32.dp),
            contentAlignment = Alignment.Center
          ) {
            CircularProgressIndicator()
          }
        }
      }
      is UiState.Error -> {
        item {
          Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
          ) {
            Text(
              text = bookingsState.message,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(16.dp)
            )
          }
        }
      }
      is UiState.Success -> {
        if (bookingsState.data.isEmpty()) {
          item {
            Text(
              text = "No customer bookings found yet.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(16.dp)
            )
          }
        } else {
          items(bookingsState.data, key = { it.id }) { booking ->
            ProviderBookingActionCard(
              booking = booking,
              defaultFollowUpEnabled = defaultFollowUpEnabled,
              onRespond = onRespond,
              onFollowUpWhatsAppOnly = { onFollowUpWhatsAppOnly(booking) }
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ProviderBookingActionCard(
  booking: Booking,
  defaultFollowUpEnabled: Boolean,
  onRespond: (Booking, BookingStatus, String?, Boolean) -> Unit,
  onFollowUpWhatsAppOnly: () -> Unit
) {
  val context = LocalContext.current
  var responseNote by rememberSaveable(booking.id) {
    mutableStateOf(booking.providerResponseNote.orEmpty())
  }
  var sendFollowUpOnWhatsApp by rememberSaveable(booking.id, defaultFollowUpEnabled) {
    mutableStateOf(defaultFollowUpEnabled)
  }

  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier.fillMaxWidth()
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
        Column(modifier = Modifier.weight(1f)) {
          Text(booking.serviceName, style = MaterialTheme.typography.titleMedium)
          Text(
            text = "Ref: ${booking.bookingCode}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
          )
        }
        BookingStatusBadge(status = booking.parsedStatus)
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
          Text(
            text = "Customer: ${booking.customerName}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold
          )
          Text("Mobile: ${booking.customerMobile}", style = MaterialTheme.typography.bodySmall)
          Text(
            text = "Customer WhatsApp: ${WhatsAppHelper.enforceWhatsAppLinkPrefix(booking.customerWhatsappLink.ifBlank { booking.customerMobile })}",
            style = MaterialTheme.typography.bodySmall,
            color = WhatsAppGreen
          )
          Text("Address: ${booking.customerAddress}", style = MaterialTheme.typography.bodySmall)
          Text("Location: ${booking.customerLocation}", style = MaterialTheme.typography.bodySmall)
          val customerMapsUrl = LocationFetchHelper.resolveGoogleMapsLink(
            explicitMapsLink = booking.customerGoogleMapsLink,
            address = booking.customerAddress,
            location = booking.customerLocation
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
              text = "Google Maps: $customerMapsUrl",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.weight(1f)
            )
            TextButton(
              onClick = { LocationFetchHelper.openMapsLink(context, customerMapsUrl) },
              contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
              modifier = Modifier.minimumInteractiveComponentSize()
            ) {
              Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Map")
            }
          }
          Text(
            text = "Provider WhatsApp: ${WhatsAppHelper.enforceWhatsAppLinkPrefix(booking.providerWhatsapp)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
          )
          if (!booking.notes.isNullOrBlank()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text("Notes: ${booking.notes}", style = MaterialTheme.typography.bodySmall)
          }
        }
      }

      OutlinedTextField(
        value = responseNote,
        onValueChange = { responseNote = it },
        label = { Text("Provider Confirmation / Rejection Note") },
        placeholder = { Text("e.g., Confirmed! Arriving in 20 mins / Unavailable today") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )

      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
      ) {
        Checkbox(
          checked = sendFollowUpOnWhatsApp,
          onCheckedChange = { sendFollowUpOnWhatsApp = it }
        )
        Text(
          text = "Also send WhatsApp follow-up notification to customer",
          style = MaterialTheme.typography.bodySmall
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Button(
          onClick = {
            onRespond(booking, BookingStatus.CONFIRMED, responseNote, sendFollowUpOnWhatsApp)
          },
          colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("provider_confirm_button")
        ) {
          Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Confirm")
        }

        OutlinedButton(
          onClick = {
            onRespond(booking, BookingStatus.REJECTED, responseNote, sendFollowUpOnWhatsApp)
          },
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("provider_reject_button")
        ) {
          Icon(
            Icons.Filled.Cancel,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Reject", color = MaterialTheme.colorScheme.error)
        }
      }

      if (booking.parsedStatus != BookingStatus.PENDING) {
        FilledTonalButton(
          onClick = onFollowUpWhatsAppOnly,
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("followup_whatsapp_button")
        ) {
          Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.send_customer_followup))
        }
      }
    }
  }
}
