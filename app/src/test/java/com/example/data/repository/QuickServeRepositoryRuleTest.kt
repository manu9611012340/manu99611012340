package com.example.data.repository

import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.BookingStatus
import com.example.data.model.CustomerProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class QuickServeRepositoryRuleTest : FirestoreEmulatorTestBase() {

  @Test
  fun realtimeAdminSettings_andServiceConfigs_persistWithWhatsAppPlus91Prefix() = runBlocking {
    val adminEmail = "admin_${UUID.randomUUID().toString().take(8)}@test.com"
    signInTestUser(adminEmail)
    val repo = QuickServeRepository(firestore)

    // 1. Save Global Admin Settings in real time to Firestore
    val settingsSave = withTimeout(TIMEOUT_MS) {
      repo.saveAdminSettingsRealtime(
        defaultWhatsappInput = "9900112233",
        businessName = "Ads Pro",
        autoFollowUpEnabled = true
      )
    }
    assertTrue("Expected admin settings save success: ${settingsSave.exceptionOrNull()}", settingsSave.isSuccess)

    val observedSettings = withTimeout(FLOW_TIMEOUT_MS) {
      repo.observeAdminSettings().first { it.defaultWhatsappLink == "https://wa.me/+919900112233" }
    }
    assertEquals("https://wa.me/+91", observedSettings.whatsappPrefix)
    assertEquals("https://wa.me/+919900112233", observedSettings.defaultWhatsappLink)

    // 2. Save Service Config with uploaded Gallery iconBase64 & custom Service Name in real time to Firestore
    val sampleBase64Icon = "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA="
    val svcSave = withTimeout(TIMEOUT_MS) {
      repo.saveServiceConfig(
        serviceId = "service_1",
        whatsappInput = "9876501234",
        providerNameInput = "Ads Pro Express",
        serviceNameInput = "Fast Delivery",
        iconBase64Input = sampleBase64Icon
      )
    }
    assertTrue("Expected service config save success: ${svcSave.exceptionOrNull()}", svcSave.isSuccess)

    // 3. Add a brand-new custom service with uploaded Gallery iconBase64 & Service Name
    val customSave = withTimeout(TIMEOUT_MS) {
      repo.addCustomService(
        serviceName = "Electrician Service",
        iconBase64 = sampleBase64Icon,
        whatsappInput = "9123456780"
      )
    }
    assertTrue("Expected addCustomService success: ${customSave.exceptionOrNull()}", customSave.isSuccess)
    val customId = customSave.getOrThrow().serviceId

    val observedConfigs = withTimeout(FLOW_TIMEOUT_MS) {
      repo.observeActiveServiceConfigs().first { map ->
        map["service_1"]?.whatsappLink == "https://wa.me/+919876501234" &&
          map[customId]?.serviceName == "Electrician Service"
      }
    }
    assertEquals("https://wa.me/+919876501234", observedConfigs["service_1"]?.whatsappLink)
    assertEquals("+919876501234", observedConfigs["service_1"]?.whatsappNumber)
    assertEquals("Fast Delivery", observedConfigs["service_1"]?.serviceName)
    assertEquals(sampleBase64Icon, observedConfigs["service_1"]?.iconBase64)
    assertEquals(sampleBase64Icon, observedConfigs[customId]?.iconBase64)
    assertEquals("https://wa.me/+919123456780", observedConfigs[customId]?.whatsappLink)
  }

  @Test
  fun saveAndEditProfile_thenCreateAndConfirmBooking_succeedsWithPlus91Links() = runBlocking {
    val uniqueEmail = "alice_${UUID.randomUUID().toString().take(8)}@test.com"
    val uid = signInTestUser(uniqueEmail)
    val repo = QuickServeRepository(firestore)

    val saveResult = withTimeout(TIMEOUT_MS) {
      repo.saveCustomerProfile(
        name = "Alice Nair",
        mobileNumber = "9876543210",
        address = "14 Park Street, Sector 4",
        location = "Kochi, Kerala",
        emailOverride = uniqueEmail
      )
    }
    assertTrue("Expected profile registration success: ${saveResult.exceptionOrNull()}", saveResult.isSuccess)

    val gpsMapsLink = "https://www.google.com/maps/search/?api=1&query=9.981636,76.299884"
    val editResult = withTimeout(TIMEOUT_MS) {
      repo.saveCustomerProfile(
        name = "Alice R. Nair",
        mobileNumber = "https://wa.me/+919876511111",
        address = "22 Marine Drive",
        location = "Ernakulam, Kochi",
        googleMapsLink = gpsMapsLink,
        emailOverride = uniqueEmail
      )
    }
    assertTrue("Expected profile update success: ${editResult.exceptionOrNull()}", editResult.isSuccess)

    val loadedProfile = withTimeout(TIMEOUT_MS) {
      repo.getCustomerProfile(uid).getOrThrow()
    }
    assertNotNull(loadedProfile)
    assertEquals("+919876511111", loadedProfile?.mobileNumber)
    assertEquals("https://wa.me/+919876511111", loadedProfile?.whatsappLink)
    assertEquals(gpsMapsLink, loadedProfile?.googleMapsLink)

    val configuredSvc = withTimeout(TIMEOUT_MS) {
      repo.saveServiceConfig("service_1", "9900112233", "Ads Pro Express").getOrThrow()
    }

    val bookingResult = withTimeout(TIMEOUT_MS) {
      repo.createBooking(
        profile = loadedProfile!!,
        serviceId = "service_1",
        notes = "Groceries and medicines urgent",
        serviceConfig = configuredSvc
      )
    }
    assertTrue("Expected booking creation success: ${bookingResult.exceptionOrNull()}", bookingResult.isSuccess)
    val createdBooking = bookingResult.getOrThrow()
    assertEquals("https://wa.me/+919900112233", createdBooking.providerWhatsapp)
    assertEquals("https://wa.me/+919876511111", createdBooking.customerWhatsappLink)
    assertEquals(gpsMapsLink, createdBooking.customerGoogleMapsLink)

    val providerMsg = WhatsAppHelper.buildProviderDispatchMessage(createdBooking, createdBooking.id)
    assertTrue("WhatsApp message must include Google Maps link", providerMsg.contains("Google Maps Location: $gpsMapsLink"))

    val respondResult = withTimeout(TIMEOUT_MS) {
      repo.respondToBooking(
        bookingId = createdBooking.id,
        newStatus = BookingStatus.CONFIRMED,
        responseNote = "Order accepted! Rider arriving in 20 minutes.",
        responderLabel = "Ads Pro Express"
      )
    }
    assertTrue("Expected provider confirmation success: ${respondResult.exceptionOrNull()}", respondResult.isSuccess)

    val observed = withTimeout(FLOW_TIMEOUT_MS) {
      repo.observeUserBookings().first { list ->
        list.any { it.id == createdBooking.id && it.status == BookingStatus.CONFIRMED.wireValue }
      }
    }
    val updated = observed.first { it.id == createdBooking.id }
    assertEquals("Order accepted! Rider arriving in 20 minutes.", updated.providerResponseNote)
  }

  @Test
  fun createBooking_beforeRegistrationInFirestore_rejectedBySecurityRules() = runBlocking {
    val unregisteredEmail = "unreg_${UUID.randomUUID().toString().take(8)}@test.com"
    val uid = signInTestUser(unregisteredEmail)
    val repo = QuickServeRepository(firestore)

    val fakeProfile = CustomerProfile(
      id = uid,
      userId = uid,
      email = unregisteredEmail,
      name = "Unregistered User",
      mobileNumber = "+919999999999",
      whatsappLink = "https://wa.me/+919999999999",
      address = "Fake Street",
      location = "Nowhere",
      registrationCompleted = true
    )

    val result = withTimeout(TIMEOUT_MS) {
      repo.createBooking(
        profile = fakeProfile,
        serviceId = "service_4",
        notes = "Bypass attempt",
        serviceConfig = null
      )
    }
    assertTrue("Expected PERMISSION_DENIED when /users/{uid} does not exist", result.isFailure)
    val fsEx = result.exceptionOrNull()?.unwrapFirestoreException()
    assertNotNull("Expected FirebaseFirestoreException, got ${result.exceptionOrNull()}", fsEx)
    assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx?.code)
  }

  @Test
  fun crossUserAccess_readingAnotherCustomerProfileOrBooking_failsWithPermissionDenied() = runBlocking {
    val aliceEmail = "alice_iso_${UUID.randomUUID().toString().take(8)}@test.com"
    val bobEmail = "bob_iso_${UUID.randomUUID().toString().take(8)}@test.com"

    val aliceUid = signInTestUser(aliceEmail)
    val aliceRepo = QuickServeRepository(firestore)
    withTimeout(TIMEOUT_MS) {
      aliceRepo.saveCustomerProfile(
        name = "Alice Private",
        mobileNumber = "+919888877777",
        address = "Secret Villa 9",
        location = "Mumbai",
        emailOverride = aliceEmail
      ).getOrThrow()
    }
    val aliceProfile = withTimeout(TIMEOUT_MS) { aliceRepo.getCustomerProfile(aliceUid).getOrThrow()!! }
    val aliceBooking = withTimeout(TIMEOUT_MS) {
      aliceRepo.createBooking(aliceProfile, "service_6", "CCTV install", null).getOrThrow()
    }

    signInTestUser(bobEmail)
    val bobRepo = QuickServeRepository(firestore)

    val profileRead = withTimeout(TIMEOUT_MS) { bobRepo.getCustomerProfile(aliceUid) }
    assertTrue(profileRead.isFailure)
    assertEquals(
      FirebaseFirestoreException.Code.PERMISSION_DENIED,
      profileRead.exceptionOrNull()?.unwrapFirestoreException()?.code
    )

    val bookingRead = withTimeout(TIMEOUT_MS) { bobRepo.getBookingById(aliceBooking.id) }
    assertTrue(bookingRead.isFailure)
    assertEquals(
      FirebaseFirestoreException.Code.PERMISSION_DENIED,
      bookingRead.exceptionOrNull()?.unwrapFirestoreException()?.code
    )
  }

  @Test
  fun unauthenticatedCaller_observingActiveServiceConfigs_failsWithPermissionDenied() = runBlocking {
    auth.signOut()
    val repo = QuickServeRepository(firestore)

    try {
      withTimeout(FLOW_TIMEOUT_MS) {
        repo.observeActiveServiceConfigs().first()
      }
      fail("Expected unauthenticated listener to fail with PERMISSION_DENIED")
    } catch (e: Exception) {
      val fsEx = checkNotNull(e.unwrapFirestoreException()) {
        "Expected nested FirebaseFirestoreException, got $e"
      }
      assertEquals(FirebaseFirestoreException.Code.PERMISSION_DENIED, fsEx.code)
    }
  }

  @Test
  fun firebaseBackupManager_exportsAndRestoresAllStoredDataAsJson() = runBlocking {
    val userEmail = "backup_owner_${UUID.randomUUID().toString().take(8)}@test.com"
    val uid = signInTestUser(userEmail)
    val repo = QuickServeRepository(firestore)
    val backupManager = FirebaseBackupManager(firestore, repo)

    // 1. Seed Admin Settings (with Firestore preferences), Service Config (with Gallery icon), User Profile & Booking
    withTimeout(TIMEOUT_MS) {
      repo.saveAdminSettingsRealtime(
        defaultWhatsappInput = "9900112233",
        businessName = "Ads Pro Cloud",
        autoFollowUpEnabled = true,
        offlinePersistenceEnabled = true,
        realtimeAutoSyncEnabled = false
      ).getOrThrow()

      repo.saveServiceConfig(
        serviceId = "service_2",
        whatsappInput = "9845011223",
        providerNameInput = "Driver Desk",
        serviceNameInput = "VIP Driver Service",
        iconBase64Input = "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA="
      ).getOrThrow()

      repo.saveCustomerProfile(
        name = "Rahul Verma",
        mobileNumber = "9876543210",
        address = "100 Brigade Road",
        location = "Bengaluru",
        googleMapsLink = "https://www.google.com/maps/search/?api=1&query=12.971891,77.606801",
        emailOverride = userEmail
      ).getOrThrow()
    }

    val profile = withTimeout(TIMEOUT_MS) { repo.getCustomerProfile(uid).getOrThrow()!! }
    val createdBooking = withTimeout(TIMEOUT_MS) {
      repo.createBooking(profile, "service_2", "Airport pickup at 7 AM", null).getOrThrow()
    }

    // 2. Export all stored data to JSON
    val exported = withTimeout(TIMEOUT_MS) {
      backupManager.exportAllDataAsJson(databaseId).getOrThrow()
    }
    assertTrue("JSON payload must contain Ads Pro metadata", exported.jsonContent.contains("\"appName\": \"Ads Pro\""))
    assertTrue("JSON payload must contain VIP Driver Service", exported.jsonContent.contains("VIP Driver Service"))
    assertTrue("JSON payload must contain Rahul Verma", exported.jsonContent.contains("Rahul Verma"))
    assertTrue("JSON payload must contain bookingCode ${createdBooking.bookingCode}", exported.jsonContent.contains(createdBooking.bookingCode))
    assertTrue(exported.summary.adminSettingsExported)
    assertTrue(exported.summary.serviceConfigsCount >= 1)
    assertEquals(1, exported.summary.usersCount)
    assertTrue(exported.summary.bookingsCount >= 1)

    // 3. Modify exported JSON slightly (e.g. updated businessName and restored new booking ID) and import it back
    val modifiedJson = exported.jsonContent
      .replace("\"Ads Pro Cloud\"", "\"Ads Pro Restored\"")
      .replace("\"id\": \"${createdBooking.id}\"", "\"id\": \"${createdBooking.id}_restored\"")

    val importSummary = withTimeout(TIMEOUT_MS) {
      backupManager.importAllDataFromJson(modifiedJson).getOrThrow()
    }
    assertTrue(importSummary.adminSettingsExported)
    assertTrue(importSummary.serviceConfigsCount >= 1)
    assertEquals(1, importSummary.usersCount)
    assertTrue(importSummary.bookingsCount >= 1)

    // 4. Verify restored settings and booking in Cloud Firestore
    val restoredSettings = withTimeout(FLOW_TIMEOUT_MS) {
      repo.observeAdminSettings().first { it.businessName == "Ads Pro Restored" }
    }
    assertEquals("Ads Pro Restored", restoredSettings.businessName)
    assertEquals(false, restoredSettings.realtimeAutoSyncEnabled)

    val restoredBooking = withTimeout(TIMEOUT_MS) {
      repo.getBookingById("${createdBooking.id}_restored").getOrThrow()
    }
    assertNotNull(restoredBooking)
    assertEquals(createdBooking.bookingCode, restoredBooking?.bookingCode)
  }

  @Test
  fun serviceCardMenus_andProfileCards_crudAndBackup_succeedAgainstFirestoreRules() = runBlocking {
    val ownerEmail = "menu_admin_${UUID.randomUUID().toString().take(8)}@test.com"
    signInTestUser(ownerEmail)
    val repo = QuickServeRepository(firestore)
    val backupManager = FirebaseBackupManager(firestore, repo)

    val savedMenu = withTimeout(TIMEOUT_MS) {
      repo.saveServiceCardMenu(
        menuName = "Taxi",
        iconBase64Input = null,
        isActive = true
      ).getOrThrow()
    }
    assertEquals("Taxi", savedMenu.menuName)
    assertTrue(savedMenu.menuId.startsWith("menu_"))

    val samplePhoto = "UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA="
    val savedCard1 = withTimeout(TIMEOUT_MS) {
      repo.saveServiceProfileCard(
        menuId = savedMenu.menuId,
        name = "Rajesh Kumar",
        details = "Swift Dzire AC • 24/7 Airport & City Ride",
        mobileNumber = "9876543210",
        photoBase64Input = samplePhoto,
        isActive = true
      ).getOrThrow()
    }
    assertEquals("+919876543210", savedCard1.mobileNumber)
    assertTrue(savedCard1.cardId.startsWith("card_"))

    val observedMenus = withTimeout(FLOW_TIMEOUT_MS) {
      repo.observeServiceCardMenus().first { list -> list.any { it.menuId == savedMenu.menuId } }
    }
    assertTrue(observedMenus.any { it.menuName == "Taxi" })

    val observedCards = withTimeout(FLOW_TIMEOUT_MS) {
      repo.observeServiceProfileCards().first { list -> list.any { it.cardId == savedCard1.cardId } }
    }
    assertTrue(observedCards.any { it.name == "Rajesh Kumar" && it.mobileNumber == "+919876543210" })

    val exported = withTimeout(TIMEOUT_MS) {
      backupManager.exportAllDataAsJson(databaseId).getOrThrow()
    }
    assertTrue(exported.summary.serviceCardMenusCount >= 1)
    assertTrue(exported.summary.serviceProfileCardsCount >= 1)
    assertTrue(exported.jsonContent.contains("Rajesh Kumar"))

    val deleteResult = withTimeout(TIMEOUT_MS) {
      repo.deleteServiceCardMenu(savedMenu.menuId)
    }
    assertTrue("Expected deleteServiceCardMenu success: ${deleteResult.exceptionOrNull()}", deleteResult.isSuccess)
  }

  private companion object {
    const val TIMEOUT_MS = 5000L
    const val FLOW_TIMEOUT_MS = 3500L
  }
}
