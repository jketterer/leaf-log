package dev.jketterer.leaflog.presentation.ui.components.vessel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import compose.icons.FeatherIcons
import compose.icons.feathericons.Grid
import dev.jketterer.leaflog.data.local.ImageStorage
import dev.jketterer.leaflog.domain.models.BrewingVessel
import dev.jketterer.leaflog.presentation.ui.components.common.PreviewInstant
import dev.jketterer.leaflog.presentation.ui.theme.LeafLogTheme
import leaf_log.shared.generated.resources.Res
import leaf_log.shared.generated.resources.all_vessels
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** The water a swapped-in [vessel] starts with: its capacity, or [current] when it has none. */
internal fun waterForVessel(current: Double?, vessel: BrewingVessel): Double? =
    vessel.capacityMl?.toDouble() ?: current

/** The vessels a brew can be moved to: the [active] ones, and its [current] one though archived. */
internal fun vesselsToOffer(active: List<BrewingVessel>, current: BrewingVessel?): List<BrewingVessel> =
    if (current == null || active.any { it.id == current.id }) active else active + current

/** How many vessels the chip row shows before the rest wait behind "All vessels". */
private const val CHIP_LIMIT = 5

/**
 * The chips to show from [vessels], which lead with the last brewed in or added: the first few,
 * and the [selected] one at the front when it's further down.
 */
internal fun vesselChips(vessels: List<BrewingVessel>, selected: BrewingVessel?): List<BrewingVessel> {
    val shown = vessels.take(CHIP_LIMIT)
    val picked = vessels.firstOrNull { it.id == selected?.id }
    return if (picked == null || picked in shown) shown else listOf(picked) + shown
}

/**
 * The vessels last brewed in or added, as a row of chips, each with its picture; one tap picks it. The rest are
 * a tap away in [VesselPickerSheet]. Scrolls once they don't fit.
 */
@Composable
fun VesselChipRow(
    vessels: List<BrewingVessel>,
    selectedVessel: BrewingVessel?,
    onVesselSelected: (BrewingVessel) -> Unit,
    modifier: Modifier = Modifier,
    // Null in a preview, where no Koin application is running and resolving would throw.
    imageStorage: ImageStorage? = if (LocalInspectionMode.current) null else koinInject(),
) {
    val listState = rememberLazyListState()
    val chips = vesselChips(vessels, selectedVessel)
    val selectedIndex = chips.indexOfFirst { it.id == selectedVessel?.id }
    var showAll by rememberSaveable { mutableStateOf(false) }

    // A vessel chosen elsewhere (a past brew, a restored form, the sheet) may sit past the edge.
    // Keyed on the vessel too: one picked from the sheet takes the front, where the last one was
    LaunchedEffect(selectedVessel?.id, selectedIndex) {
        if (selectedIndex < 0) return@LaunchedEffect
        // Measured as of the next frame: the row keeps its first chip in place by key, so one
        // just put in front of it lands off the left edge only once laid out
        withFrameNanos { }
        val layout = listState.layoutInfo
        val shown = layout.visibleItemsInfo.any {
            it.index == selectedIndex && it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset
        }
        if (!shown) listState.animateScrollToItem(selectedIndex)
    }

    LazyRow(
        state = listState,
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(chips, key = { _, vessel -> vessel.id }) { index, vessel ->
            FilterChip(
                modifier = Modifier.animateItem(),
                selected = index == selectedIndex,
                onClick = { onVesselSelected(vessel) },
                label = { Text(vessel.name) },
                leadingIcon = { VesselImage(vessel, imageStorage, size = 18.dp, shape = CircleShape) },
            )
        }
        if (chips.size < vessels.size) {
            item(key = "all_vessels") {
                AssistChip(
                    modifier = Modifier.animateItem(),
                    onClick = { showAll = true },
                    label = { Text(stringResource(Res.string.all_vessels)) },
                    trailingIcon = {
                        Icon(FeatherIcons.Grid, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
            }
        }
    }

    if (showAll) {
        VesselPickerSheet(
            vessels = vessels,
            selectedVessel = selectedVessel,
            onVesselSelected = onVesselSelected,
            onDismiss = { showAll = false },
            imageStorage = imageStorage,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun VesselChipRowManyPreview() {
    val vessels = (1..8).map { number ->
        BrewingVessel(
            id = "v$number",
            name = "Gaiwan $number",
            iconName = "gaiwan",
            isSystemDefault = false,
            displayOrder = number,
            createdAt = PreviewInstant,
            updatedAt = PreviewInstant,
        )
    }
    LeafLogTheme {
        VesselChipRow(
            vessels = vessels,
            selectedVessel = vessels[6],
            onVesselSelected = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun VesselChipRowPreview() {
    val vessels = listOf("gaiwan", "kyusu", "mug", "teapot").mapIndexed { index, id ->
        BrewingVessel(
            id = id,
            name = id.replaceFirstChar { it.uppercase() },
            iconName = id,
            isSystemDefault = true,
            displayOrder = index,
            createdAt = PreviewInstant,
            updatedAt = PreviewInstant,
        )
    }
    LeafLogTheme {
        VesselChipRow(
            vessels = vessels,
            selectedVessel = vessels.first(),
            onVesselSelected = {},
            modifier = Modifier.padding(16.dp),
        )
    }
}
