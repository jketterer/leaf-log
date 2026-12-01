package dev.jketterer.leaflog.presentation.ui.screens.sessionreview

import dev.jketterer.leaflog.domain.models.BrewingVessel
import dev.jketterer.leaflog.domain.models.SessionWithSteeps
import dev.jketterer.leaflog.domain.models.SteepTag
import dev.jketterer.leaflog.domain.models.TastingTag
import dev.jketterer.leaflog.domain.models.Tea
import dev.jketterer.leaflog.domain.models.needsDetails
import dev.jketterer.leaflog.domain.usecases.session.VsBest
import dev.jketterer.leaflog.presentation.ui.components.session.TeaHeaderInfo

data class SessionReviewState(
    val session: SessionWithSteeps? = null,
    val tea: Tea? = null,
    /** From the route until the session loads, so the header shows on the first frame. */
    val header: TeaHeaderInfo? = null,
    val vessel: BrewingVessel? = null,
    /** The best session's vessel, for a vessel difference to name. */
    val bestVessel: BrewingVessel? = null,
    val vsBest: VsBest? = null,
    val vocabulary: List<TastingTag> = emptyList(),
    // The session's note, apart from each steep's
    val notes: String = "",
    // The steep row being edited
    val editingSteepId: String? = null,
    val editRating: Float = 0f,
    val editNotes: String = "",
    // Shown as tapped, ahead of the write
    val editTags: List<SteepTag> = emptyList(),
    val isLoading: Boolean = true,
) {
    /** A quick-added tea, never filled in, gets a card asking for the rest. */
    val asksForDetails: Boolean
        get() = tea?.needsDetails() == true
}
