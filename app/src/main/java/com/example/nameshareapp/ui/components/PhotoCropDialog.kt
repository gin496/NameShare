package com.example.nameshareapp.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.nameshareapp.data.CardPhotoStorage
import com.example.nameshareapp.data.PhotoCropSpec
import com.example.nameshareapp.ui.theme.NameShareShapes
import com.example.nameshareapp.ui.theme.NameShareTheme
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Pure-Compose interactive circular photo crop and preview dialog.
 * Supports pinch-to-zoom (1f..4f) and drag-to-pan clamped strictly to the circle boundary
 * so no blank gaps appear inside the avatar circle.
 */
@Composable
fun PhotoCropDialog(
    sourceUri: Uri,
    initialCrop: PhotoCropSpec = PhotoCropSpec(),
    onCancel: () -> Unit,
    onConfirm: (PhotoCropSpec) -> Unit
) {
    val colors = NameShareTheme.colors
    val context = LocalContext.current
    val density = LocalDensity.current

    var bitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(sourceUri) { mutableStateOf(false) }

    var zoom by remember(sourceUri) { mutableFloatStateOf(initialCrop.zoom.coerceIn(1f, 4f)) }
    var offsetX by remember(sourceUri) { mutableFloatStateOf(0f) }
    var offsetY by remember(sourceUri) { mutableFloatStateOf(0f) }
    var viewportPx by remember(sourceUri) { mutableFloatStateOf(0f) }
    var initializedOffsets by remember(sourceUri) { mutableStateOf(false) }

    LaunchedEffect(sourceUri) {
        loadFailed = false
        val decoded = withContext(Dispatchers.IO) {
            // Catches Throwable on purpose: an oversized image can end in OutOfMemoryError
            try {
                CardPhotoStorage.decodeUprightBitmap(context, sourceUri)
            } catch (t: Throwable) {
                Log.w("PhotoCropDialog", "Could not decode selected image", t)
                null
            }
        }
        if (decoded != null) {
            bitmap = decoded
        } else {
            loadFailed = true
        }
    }

    val loadedBitmap = bitmap
    val imageBitmap = remember(loadedBitmap) { loadedBitmap?.asImageBitmap() }

    // Restore pan offsets once both bitmap and viewport size are known
    LaunchedEffect(loadedBitmap, viewportPx) {
        val bmp = loadedBitmap ?: return@LaunchedEffect
        if (viewportPx <= 0f || initializedOffsets) return@LaunchedEffect
        val shortSide = min(bmp.width, bmp.height).toFloat()
        val dispW = viewportPx * (bmp.width / shortSide) * zoom
        val dispH = viewportPx * (bmp.height / shortSide) * zoom
        val maxOffX = ((dispW - viewportPx) / 2f).coerceAtLeast(0f)
        val maxOffY = ((dispH - viewportPx) / 2f).coerceAtLeast(0f)
        offsetX = ((0.5f - initialCrop.centerX) * dispW).coerceIn(-maxOffX, maxOffX)
        offsetY = ((0.5f - initialCrop.centerY) * dispH).coerceIn(-maxOffY, maxOffY)
        initializedOffsets = true
    }

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(NameShareShapes.Dialog)
                .background(colors.cardSurface)
                .border(1.dp, colors.cardTopEdge, NameShareShapes.Dialog)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Crop Photo",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.label
                )
                TextAction(
                    text = "Reset",
                    onClick = {
                        zoom = 1f
                        offsetX = 0f
                        offsetY = 0f
                    },
                    modifier = Modifier.offset(x = 8.dp),
                    fontWeight = FontWeight.Medium
                )
            }

            Text(
                text = "Pinch to zoom, drag to move",
                color = colors.labelSecondary,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Square crop viewport with dimmed overlay and circular cutout
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(NameShareShapes.Group)
                    .background(Color.Black)
                    .clipToBounds()
                    .onSizeChanged { viewportPx = it.width.toFloat() }
                    .pointerInput(loadedBitmap, viewportPx) {
                        val bmp = loadedBitmap ?: return@pointerInput
                        if (viewportPx <= 0f) return@pointerInput
                        val shortSide = min(bmp.width, bmp.height).toFloat()
                        val baseW = viewportPx * (bmp.width / shortSide)
                        val baseH = viewportPx * (bmp.height / shortSide)

                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val nextZoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                            val dispW = baseW * nextZoom
                            val dispH = baseH * nextZoom
                            val maxOffX = ((dispW - viewportPx) / 2f).coerceAtLeast(0f)
                            val maxOffY = ((dispH - viewportPx) / 2f).coerceAtLeast(0f)
                            val nextOffX = (offsetX + pan.x).coerceIn(-maxOffX, maxOffX)
                            val nextOffY = (offsetY + pan.y).coerceIn(-maxOffY, maxOffY)
                            zoom = nextZoom
                            offsetX = nextOffX
                            offsetY = nextOffY
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    loadFailed -> {
                        Text(
                            text = "Couldn't open this photo. Try a different one.",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 15.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                    imageBitmap != null && loadedBitmap != null && viewportPx > 0f -> {
                        val shortSide = min(loadedBitmap.width, loadedBitmap.height).toFloat()
                        val baseWDp = with(density) { (viewportPx * (loadedBitmap.width / shortSide)).toDp() }
                        val baseHDp = with(density) { (viewportPx * (loadedBitmap.height / shortSide)).toDp() }

                        Image(
                            bitmap = imageBitmap,
                            contentDescription = "Photo to crop",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .requiredWidth(baseWDp)
                                .requiredHeight(baseHDp)
                                .graphicsLayer {
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = offsetX
                                    translationY = offsetY
                                }
                        )
                    }
                    else -> {
                        CircularProgressIndicator(
                            color = colors.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Dimmed scrim with exact circular cutout + thin ring border
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                ) {
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawRect(color = Color.Black.copy(alpha = 0.58f))
                    drawCircle(
                        color = Color.Transparent,
                        radius = radius,
                        center = center,
                        blendMode = BlendMode.Clear
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.90f),
                        radius = radius - 0.75.dp.toPx(),
                        center = center,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PillButton(text = "Cancel", onClick = onCancel, modifier = Modifier.weight(1f))
                PillButton(
                    text = "Use Photo",
                    style = PillStyle.PRIMARY,
                    enabled = loadedBitmap != null && viewportPx > 0f,
                    modifier = Modifier.weight(1.3f),
                    onClick = {
                        val bmp = loadedBitmap ?: return@PillButton
                        val shortSide = min(bmp.width, bmp.height).toFloat()
                        val dispW = viewportPx * (bmp.width / shortSide) * zoom
                        val dispH = viewportPx * (bmp.height / shortSide) * zoom
                        val spec = PhotoCropSpec(
                            zoom = zoom.coerceIn(1f, 4f),
                            centerX = (0.5f - offsetX / dispW).coerceIn(0f, 1f),
                            centerY = (0.5f - offsetY / dispH).coerceIn(0f, 1f)
                        )
                        onConfirm(spec)
                    }
                )
            }
        }
    }
}
