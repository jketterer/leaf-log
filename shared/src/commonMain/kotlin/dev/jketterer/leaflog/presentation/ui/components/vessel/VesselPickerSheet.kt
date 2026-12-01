package dev.jketterer.leaflog.presentation.ui.components.vessel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.jketterer.leaflog.data.local.ImageStorage
import dev.jketterer.leaflog.domain.models.BrewingVessel
import dev.jketterer.leaflog.presentation.ui.components.common.PreviewInstant
import dev.jketterer.leaflog.presentation.ui.components.common.SectionHeader
import dev.jketterer.leaflog.presentation.ui.components.common.SheetPreviewContainer
import dev.jketterer.leaflog.presentation.ui.components.common.formatVolume
import dev.jketterer.leaflog.presentation.ui.components.common.rememberExpandedSheetState
import dev.jketterer.leaflog.presentation.ui.theme.LeafLogTheme
import kotlinx.coroutines.launch
import leaf_log.shared.generated.resources.Res
import leaf_log.shared.generated.resources.all_vessels
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Every vessel in a grid, for when the chip row shows only the latest few; one tap picks it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VesselPickerSheet(
    vessels: List<BrewingVessel>,
    selectedVessel: BrewingVessel?,
    onVesselSelected: (BrewingVessel) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    imageStorage: ImageStorage? = if (LocalInspectionMode.current) null else koinInject(),
) {
    val sheetState = rememberExpandedSheetState()
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
    ) {
        VesselPickerContent(
            vessels = vessels,
            selectedVessel = selectedVessel,
            onVesselSelected = { vessel ->
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    onVesselSelected(vessel)
                    onDismiss()
                }
            },
            imageStorage = imageStorage,
        )
    }
}

@Composable
private fun VesselPickerContent(
    vessels: List<BrewingVessel>,
    selectedVessel: BrewingVessel?,
    onVesselSelected: (BrewingVessel) -> Unit,
    imageStorage: ImageStorage?,
) {
    Column {
        SectionHeader(
            title = stringResource(Res.string.all_vessels),
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(vessels, key = { it.id }) { vessel ->
                VesselTile(
                    vessel = vessel,
                    selected = vessel.id == selectedVessel?.id,
                    onClick = { onVesselSelected(vessel) },
                    imageStorage = imageStorage,
                )
            }
        }
    }
}

@Composable
private fun VesselTile(
    vessel: BrewingVessel,
    selected: Boolean,
    onClick: () -> Unit,
    imageStorage: ImageStorage?,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        border = BorderStroke(1.dp, if (selected) colors.secondary else colors.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            VesselImage(vessel, imageStorage, size = 40.dp, tint = colors.primary)
            Text(
                text = vessel.name,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            vessel.capacityMl?.let {
                Text(
                    text = formatVolume(it.toDouble()),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VesselPickerContentPreview() {
    val vessels = listOf(
        "Gaiwan" to 120, "Teapot" to 400, "Kyusu" to 250, "Mug" to 350, "Shiboridashi" to 90,
        "Yixing zini" to 150, "Glass pitcher" to null, "Travel tumbler" to 450,
    ).mapIndexed { index, (name, capacity) ->
        BrewingVessel(
            id = name,
            name = name,
            iconName = listOf("gaiwan", "teapot", "kyusu", "mug")[index % 4],
            capacityMl = capacity,
            isSystemDefault = false,
            displayOrder = index,
            createdAt = PreviewInstant,
            updatedAt = PreviewInstant,
        )
    }
    LeafLogTheme {
        SheetPreviewContainer {
            VesselPickerContent(
                vessels = vessels,
                selectedVessel = vessels[5],
                onVesselSelected = {},
                imageStorage = null,
            )
        }
    }
}
