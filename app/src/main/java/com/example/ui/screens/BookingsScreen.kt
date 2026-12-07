package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.EventNote
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.ui.theme.StatusConfirmedBg
import com.example.ui.theme.StatusConfirmedFg
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingFg
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedFg
import com.example.ui.theme.WhatsAppGreen
import com.example.ui.viewmodel.UiState
import com.example.util.LocationFetchHelper
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun BookingsScreen(
  bookingsState: UiState<List<Booking>>,
  onResendWhatsApp: (Booking) -> Unit,
  onCancelBooking: (String) -> Unit,
  onApplyProviderStatus: (bookingId: String, status: BookingStatus, note: String?) -> Unit,
  onParseWhatsAppReply: (bookingId: String?, rawReply: String) -> Unit
) {
  var replyDialogBooking by remember { mutableStateOf<Booking?>(null) }
  var showQuickResponseDialog by rememberSaveable { mutableStateOf(false) }

  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter
  ) {
    when (bookingsState) {
      is UiState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      is UiState.Error -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center
        ) {
          Text(
            text = bookingsState.message,
            color = MaterialTheme.colorScheme.error,
            textAlign = TextAlign.Center
          )
        }
      }
      is UiState.Success -> {
        val bookings = bookingsState.data
        if (bookings.isEmpty()) {
          EmptyBookingsView(
            onOpenQuickResponse = { showQuickResponseDialog = true }
          )
        } else {
          LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
              .fillMaxWidth()
              .widthIn(max = 680.dp)
          ) {
            item {
              Card(
                colors = CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
              ) {
                Column(modifier = Modifier.padding(14.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = "Real-Time Booking Status",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                      )
                      Text(
                        text = "Updates automatically when provider responds via WhatsApp or Ads Pro link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                    FilledTonalButton(
                      onClick = { showQuickResponseDialog = true },
                      modifier = Modifier
                        .padding(start = 8.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("provider_quick_code_button")
                    ) {
                      Icon(
                        imageVector = Icons.Filled.MarkChatRead,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(4.dp))
                      Text("Provider Code", style = MaterialTheme.typography.labelMedium)
                    }
                  }
                }
              }
            }

            items(bookings, key = { it.id }) { booking ->
              BookingItemCard(
                booking = booking,
                onResendWhatsApp = { onResendWhatsApp(booking) },
                onCancel = { onCancelBooking(booking.id) },
                onRecordProviderReply = { replyDialogBooking = booking }
              )
            }
          }
        }
      }
    }
  }

  val activeBooking = replyDialogBooking
  if (activeBooking != null) {
    RecordWhatsAppReplyDialog(
      booking = activeBooking,
      onDismiss = { replyDialogBooking = null },
      onDirectStatusSelected = { status, note ->
        onApplyProviderStatus(activeBooking.id, status, note)
        replyDialogBooking = null
      },
      onPasteReplySubmitted = { raw ->
        onParseWhatsAppReply(activeBooking.id, raw)
        replyDialogBooking = null
      }
    )
  }

  if (showQuickResponseDialog) {
    QuickProviderCodeDialog(
      onDismiss = { showQuickResponseDialog = false },
      onSubmit = { code, action, note ->
        val formattedMsg = "$action $code${if (note.isNotBlank()) ": $note" else ""}"
        onParseWhatsAppReply(null, formattedMsg)
        showQuickResponseDialog = false
      }
    )
  }
}

@Composable
private fun EmptyBookingsView(
  onOpenQuickResponse: () -> Unit
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Filled.EventNote,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
      modifier = Modifier.size(64.dp)
    )
    Spacer(modifier = Modifier.height(14.dp))
    Text(
      text = "No Service Bookings Yet",
      style = MaterialTheme.typography.titleLarge
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = "Select any of the 12 services in the Services tab to dispatch an instant WhatsApp booking to the provider.",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center
    )
    Spacer(modifier = Modifier.height(16.dp))
    FilledTonalButton(
      onClick = onOpenQuickResponse,
      modifier = Modifier
        .minimumInteractiveComponentSize()
        .testTag("empty_view_quick_code_button")
    ) {
      Icon(
        imageVector = Icons.Filled.MarkChatRead,
        contentDescription = null,
        modifier = Modifier.size(16.dp)
      )
      Spacer(modifier = Modifier.width(6.dp))
      Text("Enter Provider Booking Code")
    }
  }
}

@Composable
fun BookingStatusBadge(status: BookingStatus) {
  val (bg, fg, icon) = when (status) {
    BookingStatus.CONFIRMED -> Triple(StatusConfirmedBg, StatusConfirmedFg, Icons.Filled.CheckCircle)
    BookingStatus.REJECTED -> Triple(StatusRejectedBg, StatusRejectedFg, Icons.Filled.Cancel)
    BookingStatus.CANCELLED -> Triple(Color(0xFFE2E8F0), Color(0xFF475569), Icons.Filled.Cancel)
    BookingStatus.PENDING -> Triple(StatusPendingBg, StatusPendingFg, Icons.Filled.HourglassTop)
  }

  Surface(
    shape = RoundedCornerShape(50),
    color = bg
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = fg,
        modifier = Modifier.size(14.dp)
      )
      Spacer(modifier = Modifier.width(5.dp))
      Text(
        text = status.displayLabel,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = fg
      )
    }
  }
}

@Composable
private fun BookingItemCard(
  booking: Booking,
  onResendWhatsApp: () -> Unit,
  onCancel: () -> Unit,
  onRecordProviderReply: () -> Unit
) {
  val context = LocalContext.current
  val dateFormatter = remember {
    SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
  }
  val displayDate = remember(booking.updatedAt, booking.createdAt) {
    val ts = booking.updatedAt ?: booking.createdAt
    ts?.toDate()?.let { dateFormatter.format(it) } ?: "Just now"
  }

  Card(
    shape = MaterialTheme.shapes.large,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("booking_card_${booking.bookingCode}")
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
          Text(
            text = booking.serviceName,
            style = MaterialTheme.typography.titleMedium
          )
          Text(
            text = "Ref: ${booking.bookingCode} • $displayDate",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
        BookingStatusBadge(status = booking.parsedStatus)
      }

      Text(
        text = "Provider WhatsApp: ${com.example.data.repository.WhatsAppHelper.enforceWhatsAppLinkPrefix(booking.providerWhatsapp)}",
        style = MaterialTheme.typography.labelSmall,
        color = WhatsAppGreen,
        fontWeight = FontWeight.SemiBold
      )

      val mapsUrl = LocationFetchHelper.resolveGoogleMapsLink(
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
          text = "Location Map: $mapsUrl",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f)
        )
        TextButton(
          onClick = { LocationFetchHelper.openMapsLink(context, mapsUrl) },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(14.dp))
          Spacer(modifier = Modifier.width(4.dp))
          Text("Open Map", style = MaterialTheme.typography.labelSmall)
        }
      }

      if (!booking.notes.isNullOrBlank()) {
        Text(
          text = "Request Notes: ${booking.notes}",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      if (!booking.providerResponseNote.isNullOrBlank()) {
        Surface(
          shape = MaterialTheme.shapes.small,
          color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.Top
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.Chat,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column {
              Text(
                text = "Provider Response",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
              )
              Text(
                text = booking.providerResponseNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
              )
            }
          }
        }
      }

      HorizontalDivider()

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        FilledTonalButton(
          onClick = onResendWhatsApp,
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.Send,
            contentDescription = null,
            modifier = Modifier.size(16.dp)
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("WhatsApp", style = MaterialTheme.typography.labelMedium)
        }

        if (booking.parsedStatus == BookingStatus.PENDING) {
          OutlinedButton(
            onClick = onRecordProviderReply,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            modifier = Modifier
              .weight(1.2f)
              .minimumInteractiveComponentSize()
              .testTag("sync_reply_${booking.bookingCode}")
          ) {
            Icon(
              imageVector = Icons.Filled.MarkChatRead,
              contentDescription = null,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text("Provider Reply", style = MaterialTheme.typography.labelMedium)
          }

          TextButton(
            onClick = onCancel,
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Text("Cancel", color = MaterialTheme.colorScheme.error)
          }
        }
      }
    }
  }
}

@Composable
private fun RecordWhatsAppReplyDialog(
  booking: Booking,
  onDismiss: () -> Unit,
  onDirectStatusSelected: (BookingStatus, String?) -> Unit,
  onPasteReplySubmitted: (String) -> Unit
) {
  var replyText by rememberSaveable { mutableStateOf("") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Sync WhatsApp Provider Response") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Booking ${booking.bookingCode} (${booking.serviceName})",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.primary
        )
        Text(
          text = "Paste the provider's WhatsApp reply message (e.g., \"CONFIRM ${booking.bookingCode}: Arriving at 4 PM\") or record their confirmation/rejection below:",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
          value = replyText,
          onValueChange = { replyText = it },
          label = { Text("Provider WhatsApp Reply / Note") },
          placeholder = { Text("e.g., Confirmed, technician on the way") },
          minLines = 2,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth()
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Button(
            onClick = { onDirectStatusSelected(BookingStatus.CONFIRMED, replyText) },
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen),
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
          ) {
            Text("Confirmed")
          }
          OutlinedButton(
            onClick = { onDirectStatusSelected(BookingStatus.REJECTED, replyText) },
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
          ) {
            Text("Rejected", color = MaterialTheme.colorScheme.error)
          }
        }
      }
    },
    confirmButton = {
      if (replyText.isNotBlank()) {
        TextButton(
          onClick = { onPasteReplySubmitted(replyText) },
          modifier = Modifier.minimumInteractiveComponentSize()
        ) {
          Text("Auto-Parse Text")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize()
      ) {
        Text("Close")
      }
    }
  )
}

@Composable
private fun QuickProviderCodeDialog(
  onDismiss: () -> Unit,
  onSubmit: (code: String, action: String, note: String) -> Unit
) {
  var codeInput by rememberSaveable { mutableStateOf("") }
  var noteInput by rememberSaveable { mutableStateOf("") }
  var selectedAction by rememberSaveable { mutableStateOf("CONFIRM") }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Provider Quick Response") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
          text = "Enter the Booking Reference Code (e.g. QS-8C0CBC) or paste a provider WhatsApp reply to confirm or reject the booking instantly:",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
          value = codeInput,
          onValueChange = { codeInput = it.uppercase() },
          label = { Text("Booking Reference Code") },
          placeholder = { Text("e.g. QS-8C0CBC") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("quick_code_input")
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          Button(
            onClick = { selectedAction = "CONFIRM" },
            colors = if (selectedAction == "CONFIRM") {
              ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
            } else {
              ButtonDefaults.outlinedButtonColors()
            },
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
          ) {
            Text(if (selectedAction == "CONFIRM") "✔ Confirm" else "Confirm")
          }
          Button(
            onClick = { selectedAction = "REJECT" },
            colors = if (selectedAction == "REJECT") {
              ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            } else {
              ButtonDefaults.outlinedButtonColors()
            },
            modifier = Modifier
              .weight(1f)
              .minimumInteractiveComponentSize()
          ) {
            Text(if (selectedAction == "REJECT") "✖ Reject" else "Reject")
          }
        }
        OutlinedTextField(
          value = noteInput,
          onValueChange = { noteInput = it },
          label = { Text("Optional Provider Note") },
          placeholder = { Text("e.g., Accepted, on the way!") },
          minLines = 1,
          maxLines = 2,
          modifier = Modifier.fillMaxWidth()
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (codeInput.isNotBlank()) {
            onSubmit(codeInput.trim(), selectedAction, noteInput.trim())
          }
        },
        enabled = codeInput.isNotBlank(),
        modifier = Modifier
          .minimumInteractiveComponentSize()
          .testTag("quick_code_submit_btn")
      ) {
        Text("Apply Response")
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize()
      ) {
        Text("Cancel")
      }
    }
  )
}

