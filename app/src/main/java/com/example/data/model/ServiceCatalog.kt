package com.example.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class ServiceItemDefinition(
  val id: String,
  val number: Int,
  val title: String,
  val subtitle: String,
  val accentColor: Color,
  val secondaryColor: Color,
  val icon: ImageVector,
  val defaultProviderName: String,
  val promptHint: String
)

object ServiceCatalog {
  val services: List<ServiceItemDefinition> = listOf(
    ServiceItemDefinition(
      id = "service_1",
      number = 1,
      title = "Delivery Service",
      subtitle = "Food | Grocery | Fuel | Medicine",
      accentColor = Color(0xFF0A6E6D),
      secondaryColor = Color(0xFF14B8A6),
      icon = Icons.Filled.LocalShipping,
      defaultProviderName = "Ads Pro Express Delivery",
      promptHint = "List items (Food, Grocery, Fuel, or Medicine) & preferred delivery window"
    ),
    ServiceItemDefinition(
      id = "service_2",
      number = 2,
      title = "Driver Service",
      subtitle = "On-Demand Chauffeur & Outstation Trips",
      accentColor = Color(0xFF0E5CAD),
      secondaryColor = Color(0xFF3B82F6),
      icon = Icons.Filled.DirectionsCar,
      defaultProviderName = "Ads Pro Chauffeur Desk",
      promptHint = "Vehicle type, trip duration, and pickup schedule"
    ),
    ServiceItemDefinition(
      id = "service_3",
      number = 3,
      title = "Advertisement",
      subtitle = "(Poster & Promotion Videos) Any Product Promotion",
      accentColor = Color(0xFF5E17EB),
      secondaryColor = Color(0xFF8B5CF6),
      icon = Icons.Filled.Campaign,
      defaultProviderName = "Ads Pro Creative Media",
      promptHint = "Product/brand name, poster or video format, and campaign timeline"
    ),
    ServiceItemDefinition(
      id = "service_4",
      number = 4,
      title = "Ambulance Service",
      subtitle = "24/7 Emergency & Medical Patient Transport",
      accentColor = Color(0xFFC82323),
      secondaryColor = Color(0xFFEF4444),
      icon = Icons.Filled.MedicalServices,
      defaultProviderName = "Ads Pro Rapid Response Ambulance",
      promptHint = "Destination hospital, patient support needs (BLS/ALS/Oxygen), urgency"
    ),
    ServiceItemDefinition(
      id = "service_5",
      number = 5,
      title = "Water Tank Cleaning",
      subtitle = "Mechanized Overhead & Sump Sanitization",
      accentColor = Color(0xFF0C6E87),
      secondaryColor = Color(0xFF06B6D4),
      icon = Icons.Filled.WaterDrop,
      defaultProviderName = "Ads Pro Hygiene Care",
      promptHint = "Tank capacity (liters), number of tanks, and preferred slot"
    ),
    ServiceItemDefinition(
      id = "service_6",
      number = 6,
      title = "CCTV Service",
      subtitle = "Smart Camera Installation & Maintenance",
      accentColor = Color(0xFF0B396F),
      secondaryColor = Color(0xFF2563EB),
      icon = Icons.Filled.Videocam,
      defaultProviderName = "Ads Pro Security Systems",
      promptHint = "New installation or repair, camera count, indoor/outdoor site"
    ),
    ServiceItemDefinition(
      id = "service_7",
      number = 7,
      title = "Live Streaming",
      subtitle = "HD Multi-Camera Event Broadcast",
      accentColor = Color(0xFFBE126A),
      secondaryColor = Color(0xFFEC4899),
      icon = Icons.Filled.WifiTethering,
      defaultProviderName = "Ads Pro Live Broadcast Team",
      promptHint = "Event type, date/time, venue, and streaming platform (YouTube/FB)"
    ),
    ServiceItemDefinition(
      id = "service_8",
      number = 8,
      title = "Tour Packages",
      subtitle = "Flights, Luxury Coaches & Group Holidays",
      accentColor = Color(0xFFE06D06),
      secondaryColor = Color(0xFFF59E0B),
      icon = Icons.Filled.FlightTakeoff,
      defaultProviderName = "Ads Pro Holidays & Tours",
      promptHint = "Destination, travel dates, number of adults & children"
    ),
    ServiceItemDefinition(
      id = "service_9",
      number = 9,
      title = "Health & Vehicle Insurance",
      subtitle = "Family Medical & Motor Policy Assistance",
      accentColor = Color(0xFF0E7C3A),
      secondaryColor = Color(0xFF22C55E),
      icon = Icons.Filled.HealthAndSafety,
      defaultProviderName = "Ads Pro Insurance Advisors",
      promptHint = "Health or Vehicle policy, new coverage or renewal details"
    ),
    ServiceItemDefinition(
      id = "service_10",
      number = 10,
      title = "Surprise Gift Arrangement",
      subtitle = "Curated Celebrations, Decor & Gifting",
      accentColor = Color(0xFF5912C4),
      secondaryColor = Color(0xFFA855F7),
      icon = Icons.Filled.CardGiftcard,
      defaultProviderName = "Ads Pro Celebration Studio",
      promptHint = "Occasion, recipient preferences, delivery date & time"
    ),
    ServiceItemDefinition(
      id = "service_11",
      number = 11,
      title = "Training Programs",
      subtitle = "Corporate & Career Skill Workshops",
      accentColor = Color(0xFF0A7463),
      secondaryColor = Color(0xFF10B981),
      icon = Icons.Filled.School,
      defaultProviderName = "Ads Pro Training Academy",
      promptHint = "Program topic, individual or batch enrollment, preferred schedule"
    ),
    ServiceItemDefinition(
      id = "service_12",
      number = 12,
      title = "Job Vacancy's",
      subtitle = "Recruitment & Verified Career Openings",
      accentColor = Color(0xFF0C458A),
      secondaryColor = Color(0xFF3B82F6),
      icon = Icons.Filled.Work,
      defaultProviderName = "Ads Pro Placement Desk",
      promptHint = "Role sought or hiring requirement, qualification & experience"
    )
  )

  fun findById(serviceId: String): ServiceItemDefinition? =
    services.find { it.id == serviceId }

  fun buildResolvedServices(configs: Map<String, ServiceConfig>): List<ResolvedServiceItem> {
    val builtInIds = services.map { it.id }.toSet()

    val builtInResolved = services.mapNotNull { def ->
      val cfg = configs[def.id]
      if (cfg != null && !cfg.isActive) {
        null
      } else {
        ResolvedServiceItem(
          serviceId = def.id,
          serviceName = cfg?.serviceName?.trim()?.takeIf { it.isNotEmpty() } ?: def.title,
          iconBase64 = cfg?.iconBase64?.takeIf { it.isNotBlank() },
          whatsappLink = cfg?.whatsappLink ?: WHATSAPP_LINK_PREFIX,
          whatsappNumber = cfg?.whatsappNumber ?: WHATSAPP_PHONE_PREFIX,
          instantCallNumber = cfg?.instantCallNumber?.trim().orEmpty(),
          providerName = cfg?.providerName?.trim()?.takeIf { it.isNotEmpty() } ?: def.defaultProviderName,
          providerUid = cfg?.providerUid,
          promptHint = def.promptHint,
          sortOrder = cfg?.sortOrder?.takeIf { it > 0 } ?: def.number,
          isCustom = false
        )
      }
    }

    val customResolved = configs.values
      .filter { cfg ->
        val sid = cfg.serviceId.ifBlank { cfg.id }
        sid.isNotBlank() && sid !in builtInIds && cfg.isActive
      }
      .sortedWith(
        compareBy<ServiceConfig> { if (it.sortOrder > 0) it.sortOrder else Int.MAX_VALUE }
          .thenBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
      )
      .mapIndexed { idx, cfg ->
        val sid = cfg.serviceId.ifBlank { cfg.id }
        val cleanTitle = cfg.serviceName.trim().ifEmpty { "Service ${services.size + idx + 1}" }
        ResolvedServiceItem(
          serviceId = sid,
          serviceName = cleanTitle,
          iconBase64 = cfg.iconBase64?.takeIf { it.isNotBlank() },
          whatsappLink = cfg.whatsappLink.ifBlank { WHATSAPP_LINK_PREFIX },
          whatsappNumber = cfg.whatsappNumber.ifBlank { WHATSAPP_PHONE_PREFIX },
          instantCallNumber = cfg.instantCallNumber.trim(),
          providerName = cfg.providerName.trim().ifEmpty { "$cleanTitle Provider" },
          providerUid = cfg.providerUid,
          promptHint = "Describe your booking requirements and preferred appointment time",
          sortOrder = if (cfg.sortOrder > 0) cfg.sortOrder else (services.size + idx + 1),
          isCustom = true
        )
      }

    return builtInResolved + customResolved
  }
}
