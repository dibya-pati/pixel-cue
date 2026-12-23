package com.pixelcue.app.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixelcue.app.data.MetadataEnricher
import kotlin.math.abs

private val PlaceholderPalettes = listOf(
    listOf(Color(0xFF0077A8), Color(0xFF25D1DA)),
    listOf(Color(0xFF1A3A5C), Color(0xFF00A8E1)),
    listOf(Color(0xFF264E70), Color(0xFF47CACC)),
    listOf(Color(0xFF1B2B4B), Color(0xFF3A86FF))
)

@Composable
fun ArtworkThumbnail(
    artworkUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    cornerRadius: Dp = 14.dp
) {
    var bitmap by remember(artworkUrl) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(artworkUrl) {
        bitmap = if (artworkUrl.isNullOrBlank()) {
            null
        } else {
            MetadataEnricher.loadArtworkBitmap(artworkUrl)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape),
        contentAlignment = Alignment.Center
    ) {
        Crossfade(
            targetState = bitmap,
            animationSpec = tween(durationMillis = 280),
            label = "ArtworkCrossfade"
        ) { loadedBitmap ->
            if (loadedBitmap != null) {
                Image(
                    bitmap = loadedBitmap.asImageBitmap(),
                    contentDescription = "Album artwork for $title",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                VinylPlaceholderArtwork(title = title)
            }
        }
    }
}

@Composable
private fun VinylPlaceholderArtwork(title: String) {
    val palette = remember(title) {
        val index = abs(title.hashCode()) % PlaceholderPalettes.size
        PlaceholderPalettes[index]
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = palette
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerRadius = size.minDimension * 0.39f

            // Subtle vinyl disc silhouette & grooves
            drawCircle(
                color = Color(0x38061018),
                radius = outerRadius,
                center = center
            )
            drawCircle(
                color = Color(0x33FFFFFF),
                radius = outerRadius * 0.82f,
                center = center,
                style = Stroke(width = size.minDimension * 0.025f)
            )
            drawCircle(
                color = Color(0x28FFFFFF),
                radius = outerRadius * 0.62f,
                center = center,
                style = Stroke(width = size.minDimension * 0.02f)
            )

            // Crisp music note glyph in center
            val noteStroke = size.minDimension * 0.065f
            val stemX = center.x + size.minDimension * 0.045f
            val stemTopY = center.y - size.minDimension * 0.16f
            val stemBottomY = center.y + size.minDimension * 0.10f

            val notePath = Path().apply {
                moveTo(stemX, stemBottomY)
                lineTo(stemX, stemTopY)
                lineTo(stemX + size.minDimension * 0.13f, stemTopY + size.minDimension * 0.055f)
            }
            drawPath(
                path = notePath,
                color = Color.White,
                style = Stroke(
                    width = noteStroke,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            drawCircle(
                color = Color.White,
                radius = size.minDimension * 0.082f,
                center = Offset(stemX - size.minDimension * 0.055f, stemBottomY + size.minDimension * 0.01f)
            )
        }
    }
}
