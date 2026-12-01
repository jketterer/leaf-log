package dev.jketterer.leaflog.presentation.ui.components.vessel

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import dev.jketterer.leaflog.data.local.ImageStorage
import dev.jketterer.leaflog.domain.models.BrewingVessel

/** The vessel's photo cropped to [shape], or its icon when it has none or there's no [imageStorage]. */
@Composable
internal fun VesselImage(
    vessel: BrewingVessel,
    imageStorage: ImageStorage?,
    size: Dp,
    shape: Shape = MaterialTheme.shapes.small,
    tint: Color = LocalContentColor.current,
) {
    if (vessel.imagePath != null && imageStorage != null) {
        AsyncImage(
            model = imageStorage.resolveImagePath(vessel.imagePath),
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(shape),
            contentScale = ContentScale.Crop,
        )
    } else {
        Icon(
            painter = VesselIconHelper.getIconForVessel(vessel.iconName),
            contentDescription = null,
            modifier = Modifier.size(size),
            tint = tint,
        )
    }
}

object VesselIconHelper {
    @Composable
    fun getIconForVessel(iconName: String?): Painter {
        return when (iconName) {
            "gaiwan" -> rememberVectorPainter(VesselIcons.Gaiwan)
            "teapot" -> rememberVectorPainter(VesselIcons.Teapot)
            "ic_french_press" -> rememberVectorPainter(VesselIcons.FrenchPress)
            "mug" -> rememberVectorPainter(VesselIcons.Mug)
            "kyusu" -> rememberVectorPainter(VesselIcons.Kyusu)
            "generic" -> rememberVectorPainter(VesselIcons.TeaCup)
            else -> rememberVectorPainter(VesselIcons.Mug)
        }
    }

    fun getAllIcons(): List<VesselIconOption> {
        return listOf(
            VesselIconOption("gaiwan", "Gaiwan") { rememberVectorPainter(VesselIcons.Gaiwan) },
            VesselIconOption("teapot", "Teapot") { rememberVectorPainter(VesselIcons.Teapot) },
            VesselIconOption(
                "ic_french_press",
                "French Press"
            ) { rememberVectorPainter(VesselIcons.FrenchPress) },
            VesselIconOption("kyusu", "Kyusu") { rememberVectorPainter(VesselIcons.Kyusu) },
            VesselIconOption("mug", "Mug") { rememberVectorPainter(VesselIcons.Mug) },
            VesselIconOption("generic", "Tea Cup") { rememberVectorPainter(VesselIcons.TeaCup) },
        )
    }
}

data class VesselIconOption(
    val iconName: String,
    val displayName: String,
    val painter: @Composable () -> Painter,
)
