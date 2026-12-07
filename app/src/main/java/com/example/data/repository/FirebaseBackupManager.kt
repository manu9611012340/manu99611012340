package com.example.data.repository

import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.AdminSettings
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.model.CustomerProfile
import com.example.data.model.FirebaseBackupSummary
import com.example.data.model.ServiceCardMenu
import com.example.data.model.ServiceConfig
import com.example.data.model.ServiceProfileCard
import com.example.data.model.WHATSAPP_LINK_PREFIX
import com.example.util.LocationFetchHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class FirebaseJsonExportResult(
  val jsonContent: String,
  val summary: FirebaseBackupSummary
)

class FirebaseBackupManager(
  private val db: FirebaseFirestore,
  private val repository: QuickServeRepository
) {
  private val auth: FirebaseAuth = FirebaseAuth.getInstance(db.app)

  suspend fun setFirestoreNetworkEnabled(enabled: Boolean): Result<Unit> {
    return try {
      if (enabled) {
        db.enableNetwork().await()
      } else {
        db.disableNetwork().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun exportAllDataAsJson(databaseId: String): Result<FirebaseJsonExportResult> =
    withContext(Dispatchers.IO) {
      try {
        val currentUser = auth.currentUser
        val warnings = mutableListOf<String>()

        // 1. Export /admin_settings/whatsapp_config (fallback to local cache if offline/unauthed)
        var adminSettingsExported = false
        val adminSettingsObj = JSONObject()
        val adminSettingsModel = if (currentUser != null) {
          try {
            val snap = db.collection("admin_settings")
              .document(QuickServeRepository.ADMIN_SETTINGS_DOC_ID)
              .get()
              .await()
            if (snap.exists()) {
              adminSettingsExported = true
              snap.toObject(
                AdminSettings::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
              ) ?: repository.getCachedAdminSettings()
            } else {
              repository.getCachedAdminSettings()
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            warnings.add("admin_settings read fallback to local cache: ${e.localizedMessage}")
            repository.getCachedAdminSettings()
          }
        } else {
          warnings.add("Exported in Offline Local Mode (sign in with Google to include cloud users & bookings).")
          repository.getCachedAdminSettings()
        }

        val (normAdminDefault, _) = WhatsAppHelper.normalizeWhatsAppInput(
          adminSettingsModel.defaultWhatsappLink
        )
        adminSettingsObj.apply {
          put("settingId", QuickServeRepository.ADMIN_SETTINGS_DOC_ID)
          put("whatsappPrefix", WHATSAPP_LINK_PREFIX)
          put("defaultWhatsappLink", normAdminDefault)
          put("businessName", adminSettingsModel.businessName.ifBlank { "Ads Pro" })
          put("autoFollowUpEnabled", adminSettingsModel.autoFollowUpEnabled)
          put("offlinePersistenceEnabled", adminSettingsModel.offlinePersistenceEnabled)
          put("realtimeAutoSyncEnabled", adminSettingsModel.realtimeAutoSyncEnabled)
          put("newsPageLink", adminSettingsModel.newsPageLink)
          put("newsPageIconBase64", adminSettingsModel.newsPageIconBase64.orEmpty())
          put("updatedByUid", adminSettingsModel.updatedByUid.ifBlank { currentUser?.uid.orEmpty() })
        }

        // 2. Export /service_configs (merged remote + local cache)
        val serviceConfigsMap = mutableMapOf<String, ServiceConfig>()
        serviceConfigsMap.putAll(repository.getCachedServiceConfigs())
        if (currentUser != null) {
          try {
            val svcSnap = db.collection("service_configs").get().await()
            svcSnap.toObjects(
              ServiceConfig::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).forEach { cfg ->
              val sid = cfg.serviceId.ifBlank { cfg.id }
              if (sid.isNotBlank()) {
                serviceConfigsMap[sid] = cfg.copy(id = sid, serviceId = sid)
              }
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            warnings.add("service_configs cloud query fallback to local cache.")
          }
        }
        val serviceConfigsArray = JSONArray()
        serviceConfigsMap.values.sortedBy { it.sortOrder }.forEach { cfg ->
          val (normLink, normPhone) = WhatsAppHelper.normalizeWhatsAppInput(cfg.whatsappLink)
          serviceConfigsArray.put(
            JSONObject().apply {
              put("serviceId", cfg.serviceId.ifBlank { cfg.id })
              put("serviceName", cfg.serviceName)
              put("whatsappLink", normLink)
              put("whatsappNumber", normPhone)
              put("instantCallNumber", cfg.instantCallNumber)
              put("providerName", cfg.providerName)
              put("providerUid", cfg.providerUid.orEmpty())
              put("iconBase64", cfg.iconBase64.orEmpty())
              put("sortOrder", cfg.sortOrder)
              put("isActive", cfg.isActive)
            }
          )
        }

        // 3. Export /users (All users if verified Admin; otherwise signed-in user's own profile)
        val usersList = mutableListOf<CustomerProfile>()
        if (currentUser != null) {
          val isVerifiedAdmin = isCurrentUserAdmin(currentUser.uid, currentUser.email, currentUser.isEmailVerified)
          if (isVerifiedAdmin) {
            try {
              val allUsersSnap = db.collection("users").get().await()
              usersList.addAll(
                allUsersSnap.toObjects(
                  CustomerProfile::class.java,
                  DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
              )
            } catch (e: CancellationException) {
              throw e
            } catch (e: Exception) {
              warnings.add("Could not list all /users; exporting current user profile.")
              repository.getCustomerProfile(currentUser.uid).getOrNull()?.let { usersList.add(it) }
            }
          } else {
            repository.getCustomerProfile(currentUser.uid).getOrNull()?.let { usersList.add(it) }
          }
        }
        val usersArray = JSONArray()
        usersList.forEach { u ->
          val uid = u.userId.ifBlank { u.id }
          val (waLink, waPhone) = WhatsAppHelper.normalizeWhatsAppInput(u.mobileNumber)
          val mapsLink = LocationFetchHelper.resolveGoogleMapsLink(
            explicitMapsLink = u.googleMapsLink,
            address = u.address,
            location = u.location
          )
          usersArray.put(
            JSONObject().apply {
              put("userId", uid)
              put("email", u.email)
              put("name", u.name)
              put("mobileNumber", waPhone)
              put("whatsappLink", waLink)
              put("address", u.address)
              put("location", u.location)
              put("googleMapsLink", mapsLink)
              put("registrationCompleted", u.registrationCompleted)
            }
          )
        }

        // 4. Export /bookings (All bookings if verified Admin; otherwise assigned + own bookings)
        val bookingsList = mutableListOf<Booking>()
        if (currentUser != null) {
          val isVerifiedAdmin = isCurrentUserAdmin(currentUser.uid, currentUser.email, currentUser.isEmailVerified)
          if (isVerifiedAdmin) {
            try {
              val allBookingsSnap = db.collection("bookings").get().await()
              bookingsList.addAll(
                allBookingsSnap.toObjects(
                  Booking::class.java,
                  DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
              )
            } catch (e: CancellationException) {
              throw e
            } catch (e: Exception) {
              warnings.add("Full /bookings query restricted; exporting accessible bookings.")
              bookingsList.addAll(fetchAccessibleBookings(currentUser.uid))
            }
          } else {
            bookingsList.addAll(fetchAccessibleBookings(currentUser.uid))
          }
        }
        val bookingsArray = JSONArray()
        bookingsList.distinctBy { it.id }.forEach { b ->
          val (provLink, _) = WhatsAppHelper.normalizeWhatsAppInput(b.providerWhatsapp)
          val (custLink, custPhone) = WhatsAppHelper.normalizeWhatsAppInput(
            b.customerWhatsappLink.ifBlank { b.customerMobile }
          )
          val mapsLink = LocationFetchHelper.resolveGoogleMapsLink(
            explicitMapsLink = b.customerGoogleMapsLink,
            address = b.customerAddress,
            location = b.customerLocation
          )
          bookingsArray.put(
            JSONObject().apply {
              put("id", b.id)
              put("userId", b.userId)
              put("bookingCode", b.bookingCode)
              put("serviceId", b.serviceId)
              put("serviceName", b.serviceName)
              put("customerName", b.customerName)
              put("customerMobile", custPhone)
              put("customerWhatsappLink", custLink)
              put("customerAddress", b.customerAddress)
              put("customerLocation", b.customerLocation)
              put("customerGoogleMapsLink", mapsLink)
              put("notes", b.notes.orEmpty())
              put("providerWhatsapp", provLink)
              put("assignedProviderUid", b.assignedProviderUid.orEmpty())
              put("status", b.status.ifBlank { BookingStatus.PENDING.wireValue })
              put("providerResponseNote", b.providerResponseNote.orEmpty())
              put("respondedBy", b.respondedBy.orEmpty())
            }
          )
        }

        // 5. Export /admins (if accessible)
        val adminsArray = JSONArray()
        if (currentUser != null) {
          val isVerifiedAdmin = isCurrentUserAdmin(currentUser.uid, currentUser.email, currentUser.isEmailVerified)
          if (isVerifiedAdmin) {
            try {
              val adminsSnap = db.collection("admins").get().await()
              for (doc in adminsSnap.documents) {
                adminsArray.put(
                  JSONObject().apply {
                    put("adminId", doc.getString("adminId") ?: doc.id)
                    put("email", doc.getString("email").orEmpty())
                    put("grantedBy", doc.getString("grantedBy").orEmpty())
                  }
                )
              }
            } catch (_: Exception) {
              // Optional admin roster
            }
          }
        }

        val isoFormatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
          timeZone = TimeZone.getTimeZone("UTC")
        }

        // 2b. Export /service_card_menus (merged remote + local cache)
        val menusMap = mutableMapOf<String, ServiceCardMenu>()
        repository.getCachedServiceCardMenus().forEach { menusMap[it.menuId] = it }
        if (currentUser != null) {
          try {
            val menuSnap = db.collection("service_card_menus").get().await()
            menuSnap.toObjects(
              ServiceCardMenu::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).forEach { m ->
              val mid = m.menuId.ifBlank { m.id }
              if (mid.isNotBlank()) {
                menusMap[mid] = m.copy(id = mid, menuId = mid)
              }
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            warnings.add("service_card_menus cloud query fallback to local cache.")
          }
        }
        val serviceCardMenusArray = JSONArray()
        menusMap.values.sortedWith(compareBy<ServiceCardMenu> { it.sortOrder }.thenBy { it.menuName }).forEach { m ->
          serviceCardMenusArray.put(
            JSONObject().apply {
              put("menuId", m.menuId.ifBlank { m.id })
              put("menuName", m.menuName)
              put("iconBase64", m.iconBase64.orEmpty())
              put("ownerUid", m.ownerUid)
              put("sortOrder", m.sortOrder)
              put("isActive", m.isActive)
            }
          )
        }

        // 2c. Export /service_profile_cards (merged remote + local cache)
        val cardsMap = mutableMapOf<String, ServiceProfileCard>()
        repository.getCachedServiceProfileCards().forEach { cardsMap[it.cardId] = it }
        if (currentUser != null) {
          try {
            val cardSnap = db.collection("service_profile_cards").get().await()
            cardSnap.toObjects(
              ServiceProfileCard::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ).forEach { c ->
              val cid = c.cardId.ifBlank { c.id }
              if (cid.isNotBlank()) {
                cardsMap[cid] = c.copy(id = cid, cardId = cid)
              }
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            warnings.add("service_profile_cards cloud query fallback to local cache.")
          }
        }
        val serviceProfileCardsArray = JSONArray()
        cardsMap.values.sortedWith(compareBy<ServiceProfileCard> { it.sortOrder }.thenBy { it.name }).forEach { c ->
          serviceProfileCardsArray.put(
            JSONObject().apply {
              put("cardId", c.cardId.ifBlank { c.id })
              put("menuId", c.menuId)
              put("name", c.name)
              put("details", c.details)
              put("mobileNumber", c.mobileNumber)
              put("photoBase64", c.photoBase64.orEmpty())
              put("ownerUid", c.ownerUid)
              put("sortOrder", c.sortOrder)
              put("isActive", c.isActive)
            }
          )
        }

        val root = JSONObject().apply {
          put("schemaVersion", 2)
          put("appName", "Ads Pro")
          put("exportedAtIso", isoFormatter.format(Date()))
          put("projectId", db.app.options.projectId.orEmpty())
          put("databaseId", databaseId)
          put("exportedByUid", currentUser?.uid.orEmpty())
          put("exportedByEmail", currentUser?.email.orEmpty())
          put("admin_settings", adminSettingsObj)
          put("service_configs", serviceConfigsArray)
          put("service_card_menus", serviceCardMenusArray)
          put("service_profile_cards", serviceProfileCardsArray)
          put("users", usersArray)
          put("bookings", bookingsArray)
          put("admins", adminsArray)
        }

        val summary = FirebaseBackupSummary(
          adminSettingsExported = adminSettingsExported || adminSettingsObj.length() > 0,
          serviceConfigsCount = serviceConfigsArray.length(),
          serviceCardMenusCount = serviceCardMenusArray.length(),
          serviceProfileCardsCount = serviceProfileCardsArray.length(),
          usersCount = usersArray.length(),
          bookingsCount = bookingsArray.length(),
          adminsCount = adminsArray.length(),
          warnings = warnings
        )

        Result.success(
          FirebaseJsonExportResult(
            jsonContent = root.toString(2),
            summary = summary
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  suspend fun importAllDataFromJson(rawJson: String): Result<FirebaseBackupSummary> =
    withContext(Dispatchers.IO) {
      try {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Selected JSON file is empty." }
        val root = JSONObject(trimmed)

        val currentUser = auth.currentUser
        val currentUid = currentUser?.uid
        val warnings = mutableListOf<String>()

        var adminSettingsImported = false
        var serviceConfigsImported = 0
        var menusImported = 0
        var cardsImported = 0
        var usersImported = 0
        var bookingsImported = 0
        var adminsImported = 0

        // 1. Restore /admin_settings/whatsapp_config
        val settingsObj = root.optJSONObject("admin_settings")
        if (settingsObj != null) {
          val defaultWa = settingsObj.optString("defaultWhatsappLink", WHATSAPP_LINK_PREFIX)
          val bizName = settingsObj.optString("businessName", "Ads Pro").ifBlank { "Ads Pro" }
          val autoFollow = settingsObj.optBoolean("autoFollowUpEnabled", true)
          val offlinePersist = settingsObj.optBoolean("offlinePersistenceEnabled", true)
          val realtimeSync = settingsObj.optBoolean("realtimeAutoSyncEnabled", true)
          val newsLink = settingsObj.optString("newsPageLink", "")
          val newsIconB64 = settingsObj.optString("newsPageIconBase64", "").takeIf { it.isNotBlank() }

          val saveRes = repository.saveAdminSettingsRealtime(
            defaultWhatsappInput = defaultWa,
            businessName = bizName,
            autoFollowUpEnabled = autoFollow,
            offlinePersistenceEnabled = offlinePersist,
            realtimeAutoSyncEnabled = realtimeSync,
            newsPageLinkInput = newsLink,
            newsPageIconBase64Input = newsIconB64
          )
          adminSettingsImported = true
          if (saveRes.isFailure && currentUid != null) {
            warnings.add("admin_settings cloud write warning: ${saveRes.exceptionOrNull()?.localizedMessage}")
          }
        }

        // 2. Restore /service_configs
        val svcArray = root.optJSONArray("service_configs")
        if (svcArray != null) {
          for (i in 0 until svcArray.length()) {
            val item = svcArray.optJSONObject(i) ?: continue
            val sid = item.optString("serviceId", "").trim()
            if (!sid.matches(Regex("^service_[a-zA-Z0-9_]{1,64}$"))) continue
            val svcName = item.optString("serviceName", "Service").trim().ifBlank { "Service" }
            val waLink = item.optString("whatsappLink", WHATSAPP_LINK_PREFIX)
            val callNum = item.optString("instantCallNumber", "")
            val provName = item.optString("providerName", "$svcName Provider")
            val iconB64 = item.optString("iconBase64", "").takeIf { it.isNotBlank() }
            val sortOrd = item.optInt("sortOrder", i + 1)
            val active = item.optBoolean("isActive", true)

            val res = repository.saveServiceConfig(
              serviceId = sid,
              whatsappInput = waLink,
              providerNameInput = provName,
              serviceNameInput = svcName,
              iconBase64Input = iconB64,
              isActive = active,
              sortOrderInput = sortOrd,
              instantCallNumberInput = callNum
            )
            if (res.isSuccess || currentUid == null) {
              serviceConfigsImported++
            } else {
              warnings.add("Skipped service $sid: ${res.exceptionOrNull()?.localizedMessage}")
            }
          }
        }

        // 2b. Restore /service_card_menus
        val menusArray = root.optJSONArray("service_card_menus")
        if (menusArray != null) {
          for (i in 0 until menusArray.length()) {
            val mObj = menusArray.optJSONObject(i) ?: continue
            val mid = mObj.optString("menuId", "").trim()
            if (!mid.matches(Regex("^menu_[a-zA-Z0-9_]{1,64}$"))) continue
            val menuName = mObj.optString("menuName", "Menu").trim().ifBlank { "Menu" }
            val iconB64 = mObj.optString("iconBase64", "").takeIf { it.isNotBlank() }
            val sortOrd = mObj.optInt("sortOrder", i + 1)
            val active = mObj.optBoolean("isActive", true)

            val res = repository.saveServiceCardMenu(
              menuIdInput = mid,
              menuName = menuName,
              iconBase64Input = iconB64,
              isActive = active,
              sortOrderInput = sortOrd
            )
            if (res.isSuccess || currentUid == null) {
              menusImported++
            } else {
              warnings.add("Skipped menu $mid: ${res.exceptionOrNull()?.localizedMessage}")
            }
          }
        }

        // 2c. Restore /service_profile_cards
        val cardsArray = root.optJSONArray("service_profile_cards")
        if (cardsArray != null) {
          for (i in 0 until cardsArray.length()) {
            val cObj = cardsArray.optJSONObject(i) ?: continue
            val cid = cObj.optString("cardId", "").trim()
            val mid = cObj.optString("menuId", "").trim()
            if (!cid.matches(Regex("^card_[a-zA-Z0-9_]{1,64}$"))) continue
            if (!mid.matches(Regex("^menu_[a-zA-Z0-9_]{1,64}$"))) continue
            val name = cObj.optString("name", "").trim()
            val details = cObj.optString("details", "").trim()
            val mobile = cObj.optString("mobileNumber", "").trim()
            val photoB64 = cObj.optString("photoBase64", "").takeIf { it.isNotBlank() }
            val sortOrd = cObj.optInt("sortOrder", i + 1)
            val active = cObj.optBoolean("isActive", true)

            val res = repository.saveServiceProfileCard(
              cardIdInput = cid,
              menuId = mid,
              name = name,
              details = details,
              mobileNumber = mobile,
              photoBase64Input = photoB64,
              isActive = active,
              sortOrderInput = sortOrd
            )
            if (res.isSuccess || currentUid == null) {
              cardsImported++
            } else {
              warnings.add("Skipped card $cid: ${res.exceptionOrNull()?.localizedMessage}")
            }
          }
        }

        if (currentUid == null) {
          warnings.add("Imported Admin settings, service configs & card menus locally. Connect Google Account to import users & bookings to Cloud Firestore.")
          return@withContext Result.success(
            FirebaseBackupSummary(
              adminSettingsExported = adminSettingsImported,
              serviceConfigsCount = serviceConfigsImported,
              serviceCardMenusCount = menusImported,
              serviceProfileCardsCount = cardsImported,
              usersCount = 0,
              bookingsCount = 0,
              adminsCount = 0,
              warnings = warnings
            )
          )
        }

        val isVerifiedAdmin = isCurrentUserAdmin(
          currentUid,
          currentUser.email,
          currentUser.isEmailVerified
        )

        // 3. Restore /users/{userId}
        val usersArray = root.optJSONArray("users")
        if (usersArray != null) {
          for (i in 0 until usersArray.length()) {
            val uObj = usersArray.optJSONObject(i) ?: continue
            val targetUid = uObj.optString("userId", "").trim()
            if (targetUid.isEmpty() || !targetUid.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) continue
            if (!isVerifiedAdmin && targetUid != currentUid) {
              warnings.add("Skipped cross-user profile $targetUid (requires verified Admin account).")
              continue
            }

            val name = uObj.optString("name", "").trim()
            val email = uObj.optString("email", "$targetUid@user.adspro.app").trim()
              .ifBlank { "$targetUid@user.adspro.app" }
            val rawMobile = uObj.optString("mobileNumber", "+919999999999")
            val (waLink, cleanMobile) = WhatsAppHelper.normalizeWhatsAppInput(rawMobile)
            val address = uObj.optString("address", "").trim()
            val location = uObj.optString("location", "").trim()
            if (name.length < 2 || address.length < 3 || location.length < 2) continue

            val mapsLink = LocationFetchHelper.resolveGoogleMapsLink(
              explicitMapsLink = uObj.optString("googleMapsLink", "").takeIf { it.isNotBlank() },
              address = address,
              location = location
            ).take(500)

            val docRef = db.collection("users").document(targetUid)
            try {
              val existing = docRef.get().await()
              if (existing.exists()) {
                docRef.update(
                  mapOf(
                    "email" to email.take(200),
                    "name" to name.take(100),
                    "mobileNumber" to cleanMobile,
                    "whatsappLink" to waLink,
                    "address" to address.take(300),
                    "location" to location.take(200),
                    "googleMapsLink" to mapsLink,
                    "registrationCompleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                  )
                ).await()
              } else {
                docRef.set(
                  mapOf(
                    "userId" to targetUid,
                    "email" to email.take(200),
                    "name" to name.take(100),
                    "mobileNumber" to cleanMobile,
                    "whatsappLink" to waLink,
                    "address" to address.take(300),
                    "location" to location.take(200),
                    "googleMapsLink" to mapsLink,
                    "registrationCompleted" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                  )
                ).await()
              }
              usersImported++
            } catch (e: CancellationException) {
              throw e
            } catch (e: Exception) {
              handleFirestoreError(e, OperationType.WRITE, docRef.path)
              warnings.add("User $targetUid skipped: ${e.localizedMessage}")
            }
          }
        }

        // 4. Restore /bookings/{bookingId}
        val bookingsArray = root.optJSONArray("bookings")
        if (bookingsArray != null) {
          val nonAdminExistingBookingIds = if (!isVerifiedAdmin) {
            fetchAccessibleBookings(currentUid).map { it.id }.toSet()
          } else {
            emptySet()
          }
          for (i in 0 until bookingsArray.length()) {
            val bObj = bookingsArray.optJSONObject(i) ?: continue
            val bookingId = bObj.optString("id", "").trim()
            val bookingUserId = bObj.optString("userId", "").trim()
            if (bookingId.isEmpty() || !bookingId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) continue
            if (bookingUserId.isEmpty() || !bookingUserId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) continue
            if (!isVerifiedAdmin && bookingUserId != currentUid) {
              warnings.add("Skipped booking $bookingId owned by another user (requires verified Admin account).")
              continue
            }

            val bookingCode = bObj.optString("bookingCode", "QS-IMPORT").trim().take(20)
            val serviceId = bObj.optString("serviceId", "service_1").trim()
            val serviceName = bObj.optString("serviceName", "Service").trim().take(100)
            val customerName = bObj.optString("customerName", "Customer").trim().take(100)
            val rawCustMob = bObj.optString("customerMobile", "+919999999999")
            val (custWaLink, custPhone) = WhatsAppHelper.normalizeWhatsAppInput(rawCustMob)
            val customerAddress = bObj.optString("customerAddress", "Address").trim().take(300)
            val customerLocation = bObj.optString("customerLocation", "Location").trim().take(200)
            val mapsLink = LocationFetchHelper.resolveGoogleMapsLink(
              explicitMapsLink = bObj.optString("customerGoogleMapsLink", "").takeIf { it.isNotBlank() },
              address = customerAddress,
              location = customerLocation
            ).take(500)
            val (provWaLink, _) = WhatsAppHelper.normalizeWhatsAppInput(
              bObj.optString("providerWhatsapp", WHATSAPP_LINK_PREFIX)
            )
            val statusStr = BookingStatus.fromWire(bObj.optString("status", "PENDING")).wireValue
            val notes = bObj.optString("notes", "").trim().take(500).takeIf { it.isNotEmpty() }
            val assignedProviderUid = bObj.optString("assignedProviderUid", "").trim()
              .takeIf { it.isNotEmpty() && it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
            val responseNote = bObj.optString("providerResponseNote", "").trim().take(500)
              .takeIf { it.isNotEmpty() }
            val respondedBy = bObj.optString("respondedBy", "").trim().take(120)
              .takeIf { it.length >= 2 }

            val docRef = db.collection("bookings").document(bookingId)
            try {
              val existsAlready = if (isVerifiedAdmin) {
                docRef.get().await().exists()
              } else {
                bookingId in nonAdminExistingBookingIds
              }
              if (existsAlready) {
                if (isVerifiedAdmin) {
                  val upd = mutableMapOf<String, Any>(
                    "serviceName" to serviceName,
                    "customerName" to customerName,
                    "customerMobile" to custPhone,
                    "customerWhatsappLink" to custWaLink,
                    "customerAddress" to customerAddress,
                    "customerLocation" to customerLocation,
                    "customerGoogleMapsLink" to mapsLink,
                    "providerWhatsapp" to provWaLink,
                    "status" to statusStr,
                    "updatedAt" to FieldValue.serverTimestamp()
                  )
                  if (notes != null) upd["notes"] = notes
                  if (assignedProviderUid != null) upd["assignedProviderUid"] = assignedProviderUid
                  if (responseNote != null) upd["providerResponseNote"] = responseNote
                  if (respondedBy != null) upd["respondedBy"] = respondedBy
                  docRef.update(upd).await()
                  bookingsImported++
                }
              } else {
                // Non-admin create requires status == 'PENDING' per security rules
                val effectiveCreateStatus = if (isVerifiedAdmin) statusStr else BookingStatus.PENDING.wireValue
                val createMap = mutableMapOf<String, Any>(
                  "userId" to bookingUserId,
                  "bookingCode" to bookingCode,
                  "serviceId" to serviceId,
                  "serviceName" to serviceName,
                  "customerName" to customerName,
                  "customerMobile" to custPhone,
                  "customerWhatsappLink" to custWaLink,
                  "customerAddress" to customerAddress,
                  "customerLocation" to customerLocation,
                  "customerGoogleMapsLink" to mapsLink,
                  "providerWhatsapp" to provWaLink,
                  "status" to effectiveCreateStatus,
                  "createdAt" to FieldValue.serverTimestamp(),
                  "updatedAt" to FieldValue.serverTimestamp()
                )
                if (notes != null) createMap["notes"] = notes
                if (assignedProviderUid != null) createMap["assignedProviderUid"] = assignedProviderUid
                if (responseNote != null) createMap["providerResponseNote"] = responseNote
                if (respondedBy != null) createMap["respondedBy"] = respondedBy
                docRef.set(createMap).await()
                bookingsImported++
              }
            } catch (e: CancellationException) {
              throw e
            } catch (e: Exception) {
              handleFirestoreError(e, OperationType.WRITE, docRef.path)
              warnings.add("Booking $bookingCode skipped: ${e.localizedMessage}")
            }
          }
        }

        // 5. Restore /admins (only bootstrapped admin can create /admins records)
        val isBootstrapped = currentUser.email.equals(
          QuickServeRepository.BOOTSTRAPPED_ADMIN_EMAIL,
          ignoreCase = true
        ) && currentUser.isEmailVerified
        val adminsArray = root.optJSONArray("admins")
        if (adminsArray != null && isBootstrapped) {
          for (i in 0 until adminsArray.length()) {
            val aObj = adminsArray.optJSONObject(i) ?: continue
            val aid = aObj.optString("adminId", "").trim()
            val email = aObj.optString("email", "").trim()
            if (aid.isEmpty() || email.length < 3) continue
            val docRef = db.collection("admins").document(aid)
            try {
              if (!docRef.get().await().exists()) {
                docRef.set(
                  mapOf(
                    "adminId" to aid,
                    "email" to email.take(200),
                    "grantedBy" to currentUid,
                    "createdAt" to FieldValue.serverTimestamp()
                  )
                ).await()
                adminsImported++
              }
            } catch (_: Exception) {
              // Ignore
            }
          }
        }

        Result.success(
          FirebaseBackupSummary(
            adminSettingsExported = adminSettingsImported,
            serviceConfigsCount = serviceConfigsImported,
            serviceCardMenusCount = menusImported,
            serviceProfileCardsCount = cardsImported,
            usersCount = usersImported,
            bookingsCount = bookingsImported,
            adminsCount = adminsImported,
            warnings = warnings
          )
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private suspend fun isCurrentUserAdmin(
    uid: String,
    email: String?,
    emailVerified: Boolean
  ): Boolean {
    if (email.equals(QuickServeRepository.BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && emailVerified) {
      return true
    }
    return try {
      db.collection("admins").document(uid).get().await().exists()
    } catch (_: Exception) {
      false
    }
  }

  private suspend fun fetchAccessibleBookings(uid: String): List<Booking> {
    val combined = mutableListOf<Booking>()
    try {
      val own = db.collection("bookings").whereEqualTo("userId", uid).get().await()
      combined.addAll(
        own.toObjects(Booking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      )
    } catch (_: Exception) {
      // Ignore
    }
    try {
      val assigned = db.collection("bookings").whereEqualTo("assignedProviderUid", uid).get().await()
      combined.addAll(
        assigned.toObjects(Booking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      )
    } catch (_: Exception) {
      // Ignore
    }
    return combined.distinctBy { it.id }
  }
}
