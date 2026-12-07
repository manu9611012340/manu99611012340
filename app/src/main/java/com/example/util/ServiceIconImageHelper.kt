package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object ServiceIconImageHelper {

  const val SERVICE_ICON_INCHES = 0.8f
  private const val TARGET_ICON_PX = 256
  private const val MAX_BASE64_CHARS = 340_000

  /**
   * Computes exact physical 0.8 inch dimension in Compose Dp using hardware DisplayMetrics (xdpi),
   * falling back to Android's baseline 160 dp/inch (0.8 * 160 = 128.dp) if xdpi is uncalibrated.
   */
  @Composable
  fun rememberServiceIconSizeDp(inches: Float = SERVICE_ICON_INCHES): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density, inches) {
      computePhysicalInchesDp(
        inches = inches,
        xdpi = context.resources.displayMetrics.xdpi,
        densityDpi = context.resources.displayMetrics.densityDpi,
        density = density.density
      )
    }
  }

  fun computePhysicalInchesDp(
    inches: Float,
    xdpi: Float,
    densityDpi: Int,
    density: Float
  ): Dp {
    val dpiValid = xdpi > 0f &&
      densityDpi > 0 &&
      density > 0f &&
      xdpi in (densityDpi * 0.75f)..(densityDpi * 1.25f)
    return if (dpiValid) {
      val metrics = android.util.DisplayMetrics().apply {
        this.xdpi = xdpi
      }
      val px = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_IN, inches, metrics)
      (px / density).dp
    } else {
      (inches * 160f).dp
    }
  }

  /**
   * Reads an image picked from the Android Gallery (Photo Picker), applies EXIF rotation,
   * center-crops to a 1:1 square, scales to 256x256 px, and encodes to compact Base64
   * suitable for real-time Cloud Firestore storage.
   */
  suspend fun encodeGalleryUriToBase64(
    context: Context,
    uri: Uri
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val resolver = context.contentResolver

      // 1. Read bounds first to avoid OutOfMemoryError on high-res photos
      val boundsOptions = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
      }
      resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOptions)
      }
      if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
        return@withContext Result.failure(
          IllegalArgumentException("Unable to decode selected gallery image.")
        )
      }

      // 2. Read EXIF orientation if available
      val rotationDegrees = try {
        resolver.openInputStream(uri)?.use { exifStream ->
          val exif = ExifInterface(exifStream)
          when (
            exif.getAttributeInt(
              ExifInterface.TAG_ORIENTATION,
              ExifInterface.ORIENTATION_NORMAL
            )
          ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
          }
        } ?: 0f
      } catch (_: Exception) {
        0f
      }

      // 3. Decode subsampled bitmap
      val maxSourceDim = max(boundsOptions.outWidth, boundsOptions.outHeight)
      var sampleSize = 1
      while (maxSourceDim / (sampleSize * 2) >= TARGET_ICON_PX) {
        sampleSize *= 2
      }
      val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      val decoded = resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
      } ?: return@withContext Result.failure(
        IllegalArgumentException("Could not open selected gallery image.")
      )

      val processed = normalizeBitmapToSquare(decoded, rotationDegrees, TARGET_ICON_PX)
      val base64 = encodeBitmapToBase64(processed)
      Result.success(base64)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun normalizeBitmapToSquare(
    source: Bitmap,
    rotationDegrees: Float = 0f,
    targetPx: Int = TARGET_ICON_PX
  ): Bitmap {
    val rotated = if (rotationDegrees != 0f) {
      val matrix = Matrix().apply { postRotate(rotationDegrees) }
      Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    } else {
      source
    }

    val side = min(rotated.width, rotated.height)
    val xOffset = (rotated.width - side) / 2
    val yOffset = (rotated.height - side) / 2
    val cropped = if (xOffset > 0 || yOffset > 0) {
      Bitmap.createBitmap(rotated, xOffset, yOffset, side, side)
    } else {
      rotated
    }

    return if (cropped.width != targetPx || cropped.height != targetPx) {
      Bitmap.createScaledBitmap(cropped, targetPx, targetPx, true)
    } else {
      cropped
    }
  }

  /**
   * Reads a wide horizontal banner picked from the Android Gallery (Photo Picker),
   * applies EXIF rotation, scales proportionally up to 720x360 px without cropping,
   * and encodes to compact Base64 suitable for Cloud Firestore storage.
   */
  suspend fun encodeWideBannerUriToBase64(
    context: Context,
    uri: Uri,
    maxWidthPx: Int = 720,
    maxHeightPx: Int = 360
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val resolver = context.contentResolver

      val boundsOptions = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
      }
      resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOptions)
      }
      if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
        return@withContext Result.failure(
          IllegalArgumentException("Unable to decode selected gallery banner image.")
        )
      }

      val rotationDegrees = try {
        resolver.openInputStream(uri)?.use { exifStream ->
          val exif = ExifInterface(exifStream)
          when (
            exif.getAttributeInt(
              ExifInterface.TAG_ORIENTATION,
              ExifInterface.ORIENTATION_NORMAL
            )
          ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
          }
        } ?: 0f
      } catch (_: Exception) {
        0f
      }

      var sampleSize = 1
      while (
        boundsOptions.outWidth / (sampleSize * 2) >= maxWidthPx &&
        boundsOptions.outHeight / (sampleSize * 2) >= maxHeightPx
      ) {
        sampleSize *= 2
      }
      val decodeOptions = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }
      val decoded = resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
      } ?: return@withContext Result.failure(
        IllegalArgumentException("Could not open selected gallery banner image.")
      )

      val processed = normalizeWideBannerBitmap(
        source = decoded,
        rotationDegrees = rotationDegrees,
        maxWidthPx = maxWidthPx,
        maxHeightPx = maxHeightPx
      )
      val base64 = encodeBitmapToBase64(processed)
      Result.success(base64)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun normalizeWideBannerBitmap(
    source: Bitmap,
    rotationDegrees: Float = 0f,
    maxWidthPx: Int = 720,
    maxHeightPx: Int = 360
  ): Bitmap {
    val rotated = if (rotationDegrees != 0f) {
      val matrix = Matrix().apply { postRotate(rotationDegrees) }
      Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    } else {
      source
    }

    val widthScale = maxWidthPx.toFloat() / rotated.width.coerceAtLeast(1).toFloat()
    val heightScale = maxHeightPx.toFloat() / rotated.height.coerceAtLeast(1).toFloat()
    val scale = min(min(widthScale, heightScale), 1f)

    return if (scale < 1f) {
      val targetW = (rotated.width * scale).toInt().coerceAtLeast(1)
      val targetH = (rotated.height * scale).toInt().coerceAtLeast(1)
      Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
    } else {
      rotated
    }
  }

  fun encodeBitmapToBase64(bitmap: Bitmap): String {
    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Bitmap.CompressFormat.WEBP_LOSSY
    } else {
      @Suppress("DEPRECATION")
      Bitmap.CompressFormat.WEBP
    }

    var quality = 86
    var encoded: String
    do {
      val out = ByteArrayOutputStream()
      bitmap.compress(format, quality, out)
      encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
      quality -= 14
    } while (encoded.length > MAX_BASE64_CHARS && quality >= 40)

    return encoded
  }

  fun decodeBase64ToImageBitmap(rawBase64: String?): ImageBitmap? {
    if (rawBase64.isNullOrBlank()) return null
    return try {
      val clean = rawBase64.substringAfter("base64,", rawBase64).trim()
      val bytes = Base64.decode(clean, Base64.DEFAULT)
      val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
      bitmap.asImageBitmap()
    } catch (_: Exception) {
      null
    }
  }
}
