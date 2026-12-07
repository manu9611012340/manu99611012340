package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Booking
import com.example.data.model.BookingStatus
import com.example.data.model.CustomerProfile
import com.example.data.model.ServiceCardMenu
import com.example.data.model.ServiceCatalog
import com.example.data.model.ServiceConfig
import com.example.data.model.ServiceProfileCard
import com.example.data.repository.WhatsAppHelper
import com.example.util.ExternalLinkLauncher
import com.example.util.LocationFetchHelper
import com.example.util.PhoneCallHelper
import com.example.util.ProfileExportHelper
import com.example.util.ServiceIconImageHelper
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun appName_andTwelveServicesCatalog_areConfiguredCorrectly() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Ads Pro", appName)
    assertTrue(R.raw.splash_video != 0)
    assertEquals(Color.BLACK, context.getColor(R.color.splash_background))
    assertEquals(12, ServiceCatalog.services.size)
    assertEquals("Delivery Service", ServiceCatalog.services.first().title)
    assertEquals("Job Vacancy's", ServiceCatalog.services.last().title)
  }

  @Test
  fun serviceIconHelper_measuresZeroPointEightInches_andRoundTripsGalleryBitmap() {
    val physicalDp = ServiceIconImageHelper.computePhysicalInchesDp(
      inches = 0.8f,
      xdpi = 420f,
      densityDpi = 420,
      density = 2.625f
    )
    assertEquals(128f, physicalDp.value, 0.5f)

    val fallbackDp = ServiceIconImageHelper.computePhysicalInchesDp(
      inches = 0.8f,
      xdpi = 0f,
      densityDpi = 160,
      density = 1f
    )
    assertEquals(128.dp, fallbackDp)

    // Verify rectangular gallery bitmap normalizes to 256x256 square, encodes to Base64, and decodes
    val rectBitmap = Bitmap.createBitmap(400, 240, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.rgb(20, 120, 200))
    }
    val squared = ServiceIconImageHelper.normalizeBitmapToSquare(rectBitmap)
    assertEquals(256, squared.width)
    assertEquals(256, squared.height)

    val encoded = ServiceIconImageHelper.encodeBitmapToBase64(squared)
    assertTrue(encoded.isNotBlank())
    val decodedImage = ServiceIconImageHelper.decodeBase64ToImageBitmap(encoded)
    assertNotNull(decodedImage)
    assertEquals(256, decodedImage?.width)
    assertEquals(256, decodedImage?.height)

    // Verify ServiceCatalog.buildResolvedServices merges custom uploaded icon & Service Name
    val merged = ServiceCatalog.buildResolvedServices(
      mapOf(
        "service_1" to ServiceConfig(
          id = "service_1",
          serviceId = "service_1",
          serviceName = "Custom Grocery Icon",
          iconBase64 = encoded
        ),
        "service_custom_99" to ServiceConfig(
          id = "service_custom_99",
          serviceId = "service_custom_99",
          serviceName = "Solar Panel Cleaning",
          iconBase64 = encoded,
          sortOrder = 13,
          isActive = true
        )
      )
    )
    assertEquals(13, merged.size)
    assertEquals("Custom Grocery Icon", merged.first().serviceName)
    assertEquals(encoded, merged.first().iconBase64)
    assertEquals("Solar Panel Cleaning", merged.last().serviceName)
    assertTrue(merged.last().isCustom)
  }

  @Test
  fun whatsAppHelper_preservesHttpsWaMePlus91Prefix_everywhere() {
    val (linkFrom10Digits, phoneFrom10Digits) = WhatsAppHelper.normalizeWhatsAppInput("9876543210")
    assertEquals("https://wa.me/+919876543210", linkFrom10Digits)
    assertEquals("+919876543210", phoneFrom10Digits)

    val (linkFromPrefixed, phoneFromPrefixed) = WhatsAppHelper.normalizeWhatsAppInput("https://wa.me/+91 98765-43210")
    assertEquals("https://wa.me/+919876543210", linkFromPrefixed)
    assertEquals("+919876543210", phoneFromPrefixed)

    val (emptyLink, emptyPhone) = WhatsAppHelper.normalizeWhatsAppInput("")
    assertEquals("https://wa.me/+91", emptyLink)
    assertEquals("+91", emptyPhone)

    val gpsMapsUrl = LocationFetchHelper.buildGoogleMapsCoordinateLink(8.524139, 76.936638)
    assertEquals("https://www.google.com/maps/search/?api=1&query=8.524139,76.936638", gpsMapsUrl)

    val booking = Booking(
      id = "b_test_001",
      userId = "u_1",
      bookingCode = "QS-778899",
      serviceId = "service_4",
      serviceName = "Ambulance Service",
      customerName = "Meera Krishnan",
      customerMobile = "+919847012345",
      customerWhatsappLink = "https://wa.me/+919847012345",
      customerAddress = "12 Hospital Road",
      customerLocation = "Trivandrum",
      customerGoogleMapsLink = gpsMapsUrl,
      notes = "Immediate oxygen ambulance",
      providerWhatsapp = linkFrom10Digits
    )

    val dispatchMsg = WhatsAppHelper.buildProviderDispatchMessage(booking, booking.id)
    assertTrue(dispatchMsg.contains("https://wa.me/+919847012345"))
    assertTrue(dispatchMsg.contains("Meera Krishnan"))
    assertTrue(dispatchMsg.contains("Google Maps Location: $gpsMapsUrl"))
    assertTrue(dispatchMsg.contains("booking-response"))
    assertTrue(dispatchMsg.contains("CONFIRM%20QS-778899"))

    val launchUri = WhatsAppHelper.buildWhatsAppLaunchUri(booking.providerWhatsapp, dispatchMsg)
    assertTrue(launchUri.toString().startsWith("https://wa.me/+919876543210?text="))

    val followUpUri = WhatsAppHelper.buildCustomerFollowUpWhatsAppUri(booking)
    assertTrue(followUpUri.toString().startsWith("https://wa.me/+919847012345?text="))

    val confirmParsed = WhatsAppHelper.parseProviderWhatsAppReply(
      "CONFIRM QS-778899: Ambulance dispatched, ETA 8 mins"
    )
    assertNotNull(confirmParsed)
    assertEquals(BookingStatus.CONFIRMED, confirmParsed?.status)
  }

  @Test
  fun phoneCallHelper_andServiceCardMenuModels_sanitizeMobileForDirectDial() {
    assertEquals("+919876543210", PhoneCallHelper.sanitizePhoneForDialer("+91 98765-43210"))
    assertEquals("9876543210", PhoneCallHelper.sanitizePhoneForDialer("(987) 654-3210"))
    assertEquals("", PhoneCallHelper.sanitizePhoneForDialer("abc"))

    val taxiMenu = ServiceCardMenu(
      id = "menu_taxi",
      menuId = "menu_taxi",
      menuName = "Taxi",
      sortOrder = 1,
      isActive = true
    )
    val driverCard = ServiceProfileCard(
      id = "card_taxi_1",
      cardId = "card_taxi_1",
      menuId = taxiMenu.menuId,
      name = "Rajesh Kumar",
      details = "Swift Dzire AC • Airport & Outstation",
      mobileNumber = "+919876543210",
      isActive = true
    )
    assertEquals("menu_taxi", driverCard.menuId)
    assertEquals("+919876543210", PhoneCallHelper.sanitizePhoneForDialer(driverCard.mobileNumber))
  }

  @Test
  fun instantCallNumber_normalizesValidatesAndPropagatesToResolvedServices() {
    assertEquals("+919876543210", PhoneCallHelper.normalizeInstantCallNumber("+91 98765-43210"))
    assertEquals("108", PhoneCallHelper.normalizeInstantCallNumber(" 108 "))
    assertTrue(PhoneCallHelper.isValidCallNumber("108"))
    assertTrue(PhoneCallHelper.isValidCallNumber("+919876543210"))
    assertTrue(!PhoneCallHelper.isValidCallNumber("+91"))
    assertTrue(!PhoneCallHelper.isValidCallNumber("12"))
    assertTrue(!PhoneCallHelper.isValidCallNumber(""))

    val resolved = ServiceCatalog.buildResolvedServices(
      mapOf(
        "service_4" to ServiceConfig(
          id = "service_4",
          serviceId = "service_4",
          serviceName = "Ambulance Service",
          instantCallNumber = "108",
          isActive = true
        ),
        "service_custom_plumb" to ServiceConfig(
          id = "service_custom_plumb",
          serviceId = "service_custom_plumb",
          serviceName = "Emergency Plumber",
          instantCallNumber = "+919900112233",
          sortOrder = 13,
          isActive = true
        )
      )
    )

    val ambulance = resolved.first { it.serviceId == "service_4" }
    assertEquals("108", ambulance.instantCallNumber)
    assertTrue(ambulance.hasValidInstantCallNumber)

    val plumber = resolved.first { it.serviceId == "service_custom_plumb" }
    assertEquals("+919900112233", plumber.instantCallNumber)
    assertTrue(plumber.hasValidInstantCallNumber)

    val unconfigured = resolved.first { it.serviceId == "service_1" }
    assertEquals("", unconfigured.instantCallNumber)
    assertTrue(!unconfigured.hasValidInstantCallNumber)
  }

  @Test
  fun newsPageBanner_drawableExists_andExternalLinkLauncherNormalizesUrls() {
    assertTrue(R.drawable.c_news_banner != 0)
    assertEquals(
      "https://www.youtube.com/@cnews",
      ExternalLinkLauncher.normalizeExternalUrl(" www.youtube.com/@cnews ")
    )
    assertEquals(
      "https://cnews.in/live",
      ExternalLinkLauncher.normalizeExternalUrl("https://cnews.in/live")
    )
    assertEquals(
      "tg://resolve?domain=cnews",
      ExternalLinkLauncher.normalizeExternalUrl("tg://resolve?domain=cnews")
    )
    assertEquals("", ExternalLinkLauncher.normalizeExternalUrl("   "))

    assertTrue(ExternalLinkLauncher.isValidExternalUrl("www.youtube.com/@cnews"))
    assertTrue(ExternalLinkLauncher.isValidExternalUrl("https://cnews.in"))
    assertTrue(ExternalLinkLauncher.isValidExternalUrl("tg://resolve?domain=cnews"))
    assertTrue(!ExternalLinkLauncher.isValidExternalUrl(""))
    assertTrue(!ExternalLinkLauncher.isValidExternalUrl("notadomain"))
  }

  @Test
  fun serviceIconHelper_normalizesWideNewsBannerWithoutCropping_andRoundTrips() {
    val wideSource = Bitmap.createBitmap(1440, 376, Bitmap.Config.ARGB_8888)
    wideSource.eraseColor(Color.RED)

    val normalized = ServiceIconImageHelper.normalizeWideBannerBitmap(
      source = wideSource,
      rotationDegrees = 0f,
      maxWidthPx = 720,
      maxHeightPx = 360
    )
    assertEquals(720, normalized.width)
    assertEquals(188, normalized.height)

    val encoded = ServiceIconImageHelper.encodeBitmapToBase64(normalized)
    assertTrue(encoded.isNotBlank())
    assertTrue(encoded.length <= 400_000)

    val decoded = ServiceIconImageHelper.decodeBase64ToImageBitmap(encoded)
    assertNotNull(decoded)
    assertEquals(720, decoded?.width)
    assertEquals(188, decoded?.height)
  }

  @Test
  fun profileExportHelper_writesValidXlsxWorkbook_andMultiPagePdf() {
    val sampleProfiles = (1..15).map { idx ->
      CustomerProfile(
        id = "uid_$idx",
        userId = "uid_$idx",
        email = "user$idx@example.com",
        name = if (idx == 1) "Asha & Co <VIP>" else "Customer $idx",
        mobileNumber = "+9198765432${idx.toString().padStart(2, '0')}",
        whatsappLink = "https://wa.me/+9198765432${idx.toString().padStart(2, '0')}",
        address = "Plot $idx, MG Road, Near Central Mall, Ward 4",
        location = "Bengaluru Zone $idx",
        googleMapsLink = "https://www.google.com/maps/search/?api=1&query=12.9716,77.5946",
        registrationCompleted = true
      )
    }

    // 1. Verify Excel (.xlsx) OOXML archive and worksheet XML content
    val xlsxBytesOut = ByteArrayOutputStream()
    ProfileExportHelper.writeMobileNumbersExcelXlsx(sampleProfiles, xlsxBytesOut)
    val xlsxBytes = xlsxBytesOut.toByteArray()
    assertTrue(xlsxBytes.size > 500)

    val zipEntries = mutableMapOf<String, String>()
    ZipInputStream(ByteArrayInputStream(xlsxBytes)).use { zis ->
      var entry = zis.nextEntry
      while (entry != null) {
        zipEntries[entry.name] = zis.bufferedReader(Charsets.UTF_8).readText()
        zis.closeEntry()
        entry = zis.nextEntry
      }
    }

    assertTrue(zipEntries.containsKey("[Content_Types].xml"))
    assertTrue(zipEntries.containsKey("_rels/.rels"))
    assertTrue(zipEntries.containsKey("xl/workbook.xml"))
    assertTrue(zipEntries.containsKey("xl/_rels/workbook.xml.rels"))
    assertTrue(zipEntries.containsKey("xl/styles.xml"))
    val sheet1 = zipEntries["xl/worksheets/sheet1.xml"]
    assertNotNull(sheet1)
    assertTrue(sheet1!!.contains(">Name<"))
    assertTrue(sheet1.contains(">Mobile Number<"))
    assertTrue(sheet1.contains("Asha &amp; Co &lt;VIP&gt;"))
    assertTrue(sheet1.contains("+919876543201"))
    assertTrue(sheet1.contains("Customer 15"))
    assertTrue(sheet1.contains("+919876543215"))

    // 2. Verify multi-page PDF export starts with %PDF- header and handles empty list
    val pdfOut = ByteArrayOutputStream()
    ProfileExportHelper.writeLoginProfilesPdf(
      profiles = sampleProfiles,
      outputStream = pdfOut,
      businessName = "Ads Pro",
      exportedByEmail = "manu9611012340@gmail.com"
    )
    val pdfBytes = pdfOut.toByteArray()
    assertTrue(pdfBytes.size > 1000)
    assertEquals("%PDF-", String(pdfBytes, 0, 5, Charsets.US_ASCII))
    assertTrue(String(pdfBytes, Charsets.US_ASCII).contains("%%EOF"))

    val emptyPdfOut = ByteArrayOutputStream()
    ProfileExportHelper.writeLoginProfilesPdf(
      profiles = emptyList(),
      outputStream = emptyPdfOut,
      businessName = "Ads Pro"
    )
    val emptyPdfBytes = emptyPdfOut.toByteArray()
    assertEquals("%PDF-", String(emptyPdfBytes, 0, 5, Charsets.US_ASCII))
    assertTrue(String(emptyPdfBytes, Charsets.US_ASCII).contains("%%EOF"))
  }
}
