package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Pending
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CustomerProfile
import com.example.util.LocationFetchHelper
import com.example.util.PhoneCallHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AdminLoginProfilesTab(
  profiles: List<CustomerProfile>,
  isLoading: Boolean,
  isExporting: Boolean,
  noticeMessage: String?,
  onRefreshProfiles: () -> Unit,
  onExportPdfToUri: (Uri, List<CustomerProfile>) -> Unit,
  onExportExcelToUri: (Uri, List<CustomerProfile>) -> Unit,
  onFeedback: (String) -> Unit
) {
  val context = LocalContext.current
  var searchQuery by rememberSaveable { mutableStateOf("") }

  val filteredProfiles = remember(profiles, searchQuery) {
    val q = searchQuery.trim().lowercase()
    if (q.isEmpty()) {
      profiles
    } else {
      profiles.filter { p ->
        p.name.lowercase().contains(q) ||
          p.email.lowercase().contains(q) ||
          p.mobileNumber.lowercase().contains(q) ||
          p.address.lowercase().contains(q) ||
          p.location.lowercase().contains(q) ||
          p.userId.lowercase().contains(q)
      }
    }
  }

  val pdfCreateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/pdf")
  ) { uri ->
    if (uri != null) {
      onExportPdfToUri(uri, filteredProfiles)
    }
  }

  val excelCreateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument(
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    )
  ) { uri ->
    if (uri != null) {
      onExportExcelToUri(uri, filteredProfiles)
    }
  }

  LazyColumn(
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier
      .fillMaxWidth()
      .widthIn(max = 720.dp)
      .testTag("admin_login_profiles_tab_list")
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
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically
            ) {
              Icon(
                imageVector = Icons.Filled.Group,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  text = stringResource(R.string.login_profiles_heading),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold
                )
                Text(
                  text = if (searchQuery.isBlank()) {
                    "${profiles.size} registered login profile(s)"
                  } else {
                    "Showing ${filteredProfiles.size} of ${profiles.size} profile(s)"
                  },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }

            IconButton(
              onClick = onRefreshProfiles,
              enabled = !isLoading,
              modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("admin_refresh_profiles_button")
            ) {
              if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
              } else {
                Icon(
                  imageVector = Icons.Filled.Refresh,
                  contentDescription = "Refresh Login Profiles"
                )
              }
            }
          }

          if (!noticeMessage.isNullOrBlank()) {
            Surface(
              shape = RoundedCornerShape(10.dp),
              color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.8f),
              modifier = Modifier.fillMaxWidth()
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                Icon(
                  imageVector = Icons.Filled.Info,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onTertiaryContainer,
                  modifier = Modifier.size(18.dp)
                )
                Text(
                  text = noticeMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer
                )
              }
            }
          }

          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search name, mobile, email, location...") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }) {
                  Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                }
              }
            },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("admin_profiles_search_input")
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            Button(
              onClick = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                pdfCreateLauncher.launch("ads_pro_login_profiles_$stamp.pdf")
              },
              enabled = !isExporting && filteredProfiles.isNotEmpty(),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("admin_export_profiles_pdf_button")
            ) {
              if (isExporting) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  color = MaterialTheme.colorScheme.onPrimary,
                  strokeWidth = 2.dp
                )
              } else {
                Icon(
                  imageVector = Icons.Filled.PictureAsPdf,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                  text = stringResource(R.string.export_profiles_pdf_action),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
                )
              }
            }

            FilledTonalButton(
              onClick = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                excelCreateLauncher.launch("ads_pro_mobile_numbers_$stamp.xlsx")
              },
              enabled = !isExporting && filteredProfiles.isNotEmpty(),
              modifier = Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("admin_export_mobile_excel_button")
            ) {
              Icon(
                imageVector = Icons.Filled.TableChart,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
              )
              Spacer(modifier = Modifier.width(6.dp))
              Text(
                text = stringResource(R.string.export_mobile_excel_action),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
              )
            }
          }

          Text(
            text = "PDF exports full details (Name, Email, Mobile, WhatsApp, Address, Location, Maps Link, UID). Excel (.xlsx) exports Name + Mobile Number columns.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }

    if (isLoading && profiles.isEmpty()) {
      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(24.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
          ) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Text("Loading login profiles from Cloud Firestore...")
          }
        }
      }
    } else if (filteredProfiles.isEmpty()) {
      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
          ),
          modifier = Modifier.fillMaxWidth()
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.Group,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(36.dp)
            )
            Text(
              text = if (searchQuery.isBlank()) {
                "No login profiles loaded yet."
              } else {
                "No profiles match \"$searchQuery\"."
              },
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold
            )
            Text(
              text = if (searchQuery.isBlank()) {
                "Tap Refresh above after connecting with your Admin Gmail account."
              } else {
                "Clear the search filter to see all registered users."
              },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    } else {
      itemsIndexed(
        items = filteredProfiles,
        key = { index, item -> "${item.userId.ifBlank { item.id }}_${item.email}_$index" }
      ) { index, profile ->
        LoginProfileDetailCard(
          index = index + 1,
          profile = profile,
          onCallMobile = { rawNumber ->
            PhoneCallHelper.dialPhoneNumber(
              context = context,
              rawNumber = rawNumber,
              onResultMessage = onFeedback
            )
          },
          onOpenMaps = { url ->
            LocationFetchHelper.openMapsLink(context, url)
          }
        )
      }
    }
  }
}

@Composable
private fun LoginProfileDetailCard(
  index: Int,
  profile: CustomerProfile,
  onCallMobile: (String) -> Unit,
  onOpenMaps: (String) -> Unit
) {
  val displayName = profile.name.trim().ifBlank { "Unnamed User" }
  val initial = displayName.firstOrNull()?.uppercaseChar()?.toString() ?: "U"
  val uidText = profile.userId.ifBlank { profile.id }.ifBlank { "-" }
  val mapsUrl = profile.googleMapsLink.orEmpty().ifBlank { "-" }

  Card(
    shape = MaterialTheme.shapes.medium,
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("admin_login_profile_card_$index")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
        ) {
          Text(
            text = initial,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
          )
        }

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "$index. $displayName",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
          Text(
            text = profile.email.ifBlank { "No email" },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
          )
        }

        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (profile.isComplete) {
            MaterialTheme.colorScheme.secondaryContainer
          } else {
            MaterialTheme.colorScheme.tertiaryContainer
          }
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            Icon(
              imageVector = if (profile.isComplete) Icons.Filled.CheckCircle else Icons.Filled.Pending,
              contentDescription = null,
              modifier = Modifier.size(14.dp),
              tint = if (profile.isComplete) {
                MaterialTheme.colorScheme.onSecondaryContainer
              } else {
                MaterialTheme.colorScheme.onTertiaryContainer
              }
            )
            Text(
              text = if (profile.isComplete) "Verified" else "Incomplete",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = if (profile.isComplete) {
                MaterialTheme.colorScheme.onSecondaryContainer
              } else {
                MaterialTheme.colorScheme.onTertiaryContainer
              }
            )
          }
        }
      }

      HorizontalDivider()

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        ProfileDetailRow(
          icon = Icons.Filled.Call,
          label = "Mobile",
          value = profile.mobileNumber.ifBlank { "-" },
          modifier = Modifier.weight(1f)
        )
        if (PhoneCallHelper.sanitizePhoneForDialer(profile.mobileNumber).isNotEmpty()) {
          IconButton(
            onClick = { onCallMobile(profile.mobileNumber) },
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("admin_profile_call_button_$index")
          ) {
            Icon(
              imageVector = Icons.Filled.Call,
              contentDescription = "Call $displayName",
              tint = MaterialTheme.colorScheme.primary
            )
          }
        }
      }

      ProfileDetailRow(
        icon = Icons.Filled.Link,
        label = "WhatsApp",
        value = profile.whatsappLink.ifBlank { "-" }
      )
      ProfileDetailRow(
        icon = Icons.Filled.Home,
        label = "Address",
        value = profile.address.ifBlank { "-" }
      )
      ProfileDetailRow(
        icon = Icons.Filled.LocationOn,
        label = "Location",
        value = profile.location.ifBlank { "-" }
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
      ) {
        ProfileDetailRow(
          icon = Icons.Filled.Map,
          label = "Maps",
          value = mapsUrl,
          modifier = Modifier.weight(1f)
        )
        if (mapsUrl.startsWith("http")) {
          TextButton(
            onClick = { onOpenMaps(mapsUrl) },
            modifier = Modifier.minimumInteractiveComponentSize()
          ) {
            Text("Open")
          }
        }
      }

      ProfileDetailRow(
        icon = Icons.Filled.Badge,
        label = "UID",
        value = uidText
      )
    }
  }
}

@Composable
private fun ProfileDetailRow(
  icon: ImageVector,
  label: String,
  value: String,
  modifier: Modifier = Modifier
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier
        .padding(top = 2.dp)
        .size(16.dp)
    )
    Column {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Text(
        text = value,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface
      )
    }
  }
}
