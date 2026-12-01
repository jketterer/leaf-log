package dev.jketterer.leaflog.presentation.ui.components.vessel

import dev.jketterer.leaflog.domain.models.BrewingVessel
import dev.jketterer.leaflog.presentation.ui.components.common.PreviewInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class VesselChipRowTest {

    private fun vessel(id: String = "v", capacityMl: Int? = null) = BrewingVessel(
        id = id,
        name = "Gaiwan",
        iconName = null,
        capacityMl = capacityMl,
        isSystemDefault = false,
        displayOrder = 0,
        createdAt = PreviewInstant,
        updatedAt = PreviewInstant,
    )

    @Test
    fun `a vessel's capacity replaces the water`() {
        assertEquals(120.0, waterForVessel(200.0, vessel(capacityMl = 120)))
    }

    @Test
    fun `a vessel with no capacity leaves the water`() {
        assertEquals(200.0, waterForVessel(200.0, vessel(capacityMl = null)))
    }

    @Test
    fun `an archived vessel a brew is in is offered after the active ones`() {
        val active = listOf(vessel("a"), vessel("b"))

        assertEquals(listOf("a", "b", "archived"), vesselsToOffer(active, vessel("archived")).map { it.id })
    }

    @Test
    fun `an active vessel a brew is in is offered once`() {
        val active = listOf(vessel("a"), vessel("b"))

        assertEquals(listOf("a", "b"), vesselsToOffer(active, vessel("b")).map { it.id })
    }

    @Test
    fun `the chips are the first five vessels`() {
        val vessels = (1..7).map { vessel("v$it") }

        assertEquals(listOf("v1", "v2", "v3", "v4", "v5"), vesselChips(vessels, vessels[2]).map { it.id })
    }

    @Test
    fun `a vessel picked from further down leads the chips`() {
        val vessels = (1..7).map { vessel("v$it") }

        assertEquals(listOf("v7", "v1", "v2", "v3", "v4", "v5"), vesselChips(vessels, vessels[6]).map { it.id })
    }
}
