package com.example.nameshareapp.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Normalized circular crop specification shared between the Compose crop dialog and
 * [CardPhotoStorage]:
 * - [zoom]: `1f` fills the circle with the image's shorter side, clamped to `1f..4f`.
 * - [centerX], [centerY]: normalized crop center coordinates in `0f..1f`.
 */
data class PhotoCropSpec(
    val zoom: Float = 1f,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f
)

/**
 * Pure-Kotlin square crop rectangle in upright source bitmap pixel coordinates.
 */
data class SquareCropRect(
    val left: Int,
    val top: Int,
    val size: Int
)

/**
 * Pure-Kotlin helper calculating the clamped square crop region for [spec] against an upright
 * image of dimensions [imageWidth] x [imageHeight].
 *
 * Guarantees the crop rectangle stays strictly within image bounds with zero blank gaps.
 */
fun calculateSquareCropRect(
    imageWidth: Int,
    imageHeight: Int,
    spec: PhotoCropSpec
): SquareCropRect {
    require(imageWidth > 0 && imageHeight > 0) {
        "Image dimensions must be positive (got ${imageWidth}x$imageHeight)"
    }
    val clampedZoom = spec.zoom.coerceIn(1f, 4f)
    val shortSide = min(imageWidth, imageHeight)
    val cropSize = (shortSide / clampedZoom).roundToInt().coerceIn(1, shortSide)
    val half = cropSize / 2f

    val rawCenterX = spec.centerX.coerceIn(0f, 1f) * imageWidth
    val rawCenterY = spec.centerY.coerceIn(0f, 1f) * imageHeight

    val maxLeft = (imageWidth - cropSize).coerceAtLeast(0)
    val maxTop = (imageHeight - cropSize).coerceAtLeast(0)

    val left = (rawCenterX - half).roundToInt().coerceIn(0, maxLeft)
    val top = (rawCenterY - half).roundToInt().coerceIn(0, maxTop)

    return SquareCropRect(left = left, top = top, size = cropSize)
}

data class DecodeSize(val width: Int, val height: Int)

/** Scales [width] x [height] down so the longest edge is at most [maxEdge]. Never upscales. */
fun calculateDecodeSize(width: Int, height: Int, maxEdge: Int): DecodeSize {
    val longest = max(width, height)
    if (longest <= maxEdge) return DecodeSize(width, height)
    val scale = maxEdge.toDouble() / longest
    return DecodeSize(
        width = (width * scale).roundToInt().coerceIn(1, maxEdge),
        height = (height * scale).roundToInt().coerceIn(1, maxEdge)
    )
}

/** Raw JPEG budget for the photo embedded in the NFC payload (about 4.7 KB as Base64). */
const val THUMB_MAX_BYTES = 3_500
const val THUMB_SIZE = 128
private const val THUMB_START_QUALITY = 78
private const val THUMB_MIN_QUALITY = 18
private const val THUMB_QUALITY_STEP = 6

/**
 * Calls [encode] with falling JPEG quality, then with smaller edges, until the result fits
 * [THUMB_MAX_BYTES]. Very noisy photos can miss the budget at 128 px on quality alone.
 */
fun encodeThumbUnderBudget(encode: (edge: Int, quality: Int) -> ByteArray): ByteArray {
    for (edge in intArrayOf(THUMB_SIZE, 96, 64, 48)) {
        for (quality in THUMB_START_QUALITY downTo THUMB_MIN_QUALITY step THUMB_QUALITY_STEP) {
            val bytes = encode(edge, quality)
            if (bytes.size <= THUMB_MAX_BYTES) return bytes
        }
    }
    throw IOException("Could not fit thumbnail in $THUMB_MAX_BYTES bytes")
}

/**
 * Saves and serves dual-resolution offline profile photos under `filesDir/card_photos/`:
 * - High-res JPEG: max 1080x1080 (never upscaled if cropped square is smaller), quality 88
 * - NFC thumbnail JPEG: 128x128, compressed iteratively to at most [THUMB_MAX_BYTES]
 */
object CardPhotoStorage {
    private const val PHOTOS_DIR = "card_photos"
    private const val HIGH_RES_MAX_EDGE = 1080
    private const val HIGH_RES_QUALITY = 88
    private const val AVATAR_EDGE = 256
    private const val DECODE_MAX_EDGE = 2048
    private const val TAG = "CardPhotoStorage"

    data class SavedPhoto(
        val highResFile: File,
        val thumbFile: File,
        val highResBytes: Int,
        val thumbBytes: Int
    )

    private fun photosDir(context: Context): File =
        File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }

    private fun safeId(cardId: String): String =
        cardId.replace(Regex("[^A-Za-z0-9._-]"), "_")

    fun highResFile(context: Context, cardId: String): File =
        File(photosDir(context), "${safeId(cardId)}_high.jpg")

    fun thumbFile(context: Context, cardId: String): File =
        File(photosDir(context), "${safeId(cardId)}_thumb.jpg")

    fun hasPhoto(context: Context, cardId: String): Boolean =
        thumbFile(context, cardId).exists() || highResFile(context, cardId).exists()

    fun readThumbBytes(context: Context, cardId: String): ByteArray? {
        val file = thumbFile(context, cardId)
        if (!file.exists()) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return null
        return if (bytes.size > THUMB_MAX_BYTES) shrinkLegacyThumb(context, cardId, bytes) else bytes
    }

    fun readHighResBytes(context: Context, cardId: String): ByteArray? {
        val file = highResFile(context, cardId)
        return if (file.exists()) runCatching { file.readBytes() }.getOrNull() else null
    }

    fun deletePhotos(context: Context, cardId: String) {
        runCatching { highResFile(context, cardId).delete() }
        runCatching { thumbFile(context, cardId).delete() }
    }

    fun deletePhotos(context: Context, cardIds: Set<String>) {
        cardIds.forEach { deletePhotos(context, it) }
    }

    /**
     * Decodes [uri] upright into a software ARGB_8888 bitmap whose longest edge is at most
     * [DECODE_MAX_EDGE] px. Full-size 12-50 MP frames exceed the canvas texture limit and hardware
     * bitmaps reject pixel access, so neither may reach the crop dialog.
     */
    fun decodeUprightBitmap(context: Context, uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.memorySizePolicy = ImageDecoder.MEMORY_POLICY_LOW_RAM
            decoder.isMutableRequired = false
            val target = calculateDecodeSize(info.size.width, info.size.height, DECODE_MAX_EDGE)
            if (target.width != info.size.width || target.height != info.size.height) {
                decoder.setTargetSize(target.width, target.height)
            }
        }
        return ensureSoftwareArgb8888(decoded)
    }

    private fun ensureSoftwareArgb8888(source: Bitmap): Bitmap {
        if (source.config == Bitmap.Config.ARGB_8888) return source
        try {
            return source.copy(Bitmap.Config.ARGB_8888, false)
                ?: throw IOException("Could not convert ${source.config} bitmap to ARGB_8888")
        } finally {
            source.recycle()
        }
    }

    fun cropSquareBitmap(source: Bitmap, cropSpec: PhotoCropSpec): Bitmap {
        val rect = calculateSquareCropRect(source.width, source.height, cropSpec)
        return Bitmap.createBitmap(source, rect.left, rect.top, rect.size, rect.size)
    }

    /** Decodes and crops [uri] into a small bitmap for the editor preview. */
    fun decodeCroppedPreview(context: Context, uri: Uri, cropSpec: PhotoCropSpec): Bitmap {
        val decoded = decodeUprightBitmap(context, uri)
        var cropped: Bitmap? = null
        var result: Bitmap? = null
        try {
            cropped = cropSquareBitmap(decoded, cropSpec)
            result = if (cropped.width > AVATAR_EDGE) {
                Bitmap.createScaledBitmap(cropped, AVATAR_EDGE, AVATAR_EDGE, true)
            } else {
                cropped
            }
            return result
        } finally {
            if (cropped != null && cropped !== result) cropped.recycle()
            if (decoded !== result) decoded.recycle()
        }
    }

    /**
     * Decodes the saved photo for on-screen avatars. Prefers the high-res file, because the NFC
     * thumbnail is too small to look sharp on dense displays.
     */
    fun decodeAvatarBitmap(context: Context, cardId: String): Bitmap? = try {
        decodeSampled(highResFile(context, cardId), AVATAR_EDGE)
            ?: decodeSampled(thumbFile(context, cardId), AVATAR_EDGE)
    } catch (t: Throwable) {
        Log.w(TAG, "Could not decode avatar", t)
        null
    }

    private fun decodeSampled(file: File, minEdge: Int): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val shortSide = min(bounds.outWidth, bounds.outHeight)
        if (shortSide <= 0) return null
        var sample = 1
        while (shortSide / (sample * 2) >= minEdge) sample *= 2
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }

    fun saveFromUri(
        context: Context,
        cardId: String,
        uri: Uri,
        cropSpec: PhotoCropSpec = PhotoCropSpec()
    ): SavedPhoto {
        val decoded = decodeUprightBitmap(context, uri)
        return try {
            saveFromBitmap(context, cardId, decoded, cropSpec)
        } finally {
            decoded.recycle()
        }
    }

    fun saveFromBitmap(
        context: Context,
        cardId: String,
        source: Bitmap,
        cropSpec: PhotoCropSpec = PhotoCropSpec()
    ): SavedPhoto {
        val croppedSquare = cropSquareBitmap(source, cropSpec)
        try {
            // High-res: up to 1080x1080, never upscaling smaller source crops
            val highBytes = compressScaled(
                croppedSquare,
                min(croppedSquare.width, HIGH_RES_MAX_EDGE),
                HIGH_RES_QUALITY
            )
            val thumbBytes = encodeThumb(croppedSquare)

            // Write only after both encodes succeed, so a failure keeps the previous photo intact
            val highOut = highResFile(context, cardId)
            val thumbOut = thumbFile(context, cardId)
            writeBytes(highOut, highBytes)
            writeBytes(thumbOut, thumbBytes)

            return SavedPhoto(
                highResFile = highOut,
                thumbFile = thumbOut,
                highResBytes = highBytes.size,
                thumbBytes = thumbBytes.size
            )
        } finally {
            if (croppedSquare !== source) croppedSquare.recycle()
        }
    }

    /**
     * Re-encodes a thumbnail saved by an older version (up to 14 KB) into the current NFC budget.
     * Returns the original bytes when that fails: a slow tap is better than a missing photo.
     */
    private fun shrinkLegacyThumb(context: Context, cardId: String, legacy: ByteArray): ByteArray {
        var source: Bitmap? = null
        return try {
            source = decodeSampled(highResFile(context, cardId), THUMB_SIZE)
                ?: BitmapFactory.decodeByteArray(legacy, 0, legacy.size)
                ?: return legacy
            encodeThumb(source).also { writeBytes(thumbFile(context, cardId), it) }
        } catch (t: Throwable) {
            Log.w(TAG, "Could not shrink legacy thumbnail", t)
            legacy
        } finally {
            source?.recycle()
        }
    }

    private fun encodeThumb(square: Bitmap): ByteArray =
        encodeThumbUnderBudget { edge, quality -> compressScaled(square, edge, quality) }

    private fun compressScaled(square: Bitmap, edge: Int, quality: Int): ByteArray {
        val scaled = if (square.width != edge || square.height != edge) {
            Bitmap.createScaledBitmap(square, edge, edge, true)
        } else {
            square
        }
        try {
            return compressJpeg(scaled, quality)
        } finally {
            if (scaled !== square) scaled.recycle()
        }
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)) {
            throw IOException("JPEG compression failed")
        }
        return out.toByteArray()
    }

    private fun writeBytes(file: File, bytes: ByteArray) {
        file.parentFile?.mkdirs()
        // Rename into place: the NFC service may read this file while it is being replaced
        val temp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(temp).use { it.write(bytes) }
        if (!temp.renameTo(file)) {
            temp.delete()
            throw IOException("Could not save ${file.name}")
        }
    }
}
