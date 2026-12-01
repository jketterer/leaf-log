package dev.jketterer.leaflog.domain.models

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.periodUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

data class Tea(
    val id: String,
    val name: String,
    val teaTypeId: String,

    val origin: String? = null,
    val producer: String? = null,
    val purchaseDate: LocalDate? = null,
    val defaultTemperatureCelsius: Double? = null,
    val description: String? = null,
    val photos: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val totalSessions: Int = 0,
    val averageRating: Float? = null,
    val lastBrewedAt: Instant? = null,
    val finishedAt: Instant? = null,
    // When the tea was last saved from its form; null for one quick-added and never filled in
    val editedAt: Instant? = null,

    val userId: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val deletedAt: Instant? = null,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_ONLY,
)

/**
 * How long the tea has been on the shelf: from [Tea.purchaseDate] to [today], or to the day it was
 * finished. Null without a purchase date, or when that date is still ahead.
 */
fun Tea.cellarAge(today: LocalDate, tz: TimeZone): DatePeriod? {
    val bought = purchaseDate ?: return null
    val end = finishedAt?.toLocalDateTime(tz)?.date ?: today
    return if (end < bought) null else bought.periodUntil(end)
}

/** An unfinished tea brewed before, but not in the last 60 days. Never-brewed teas aren't dormant. */
fun Tea.isDormant(now: Instant): Boolean {
    val last = lastBrewedAt ?: return false
    return finishedAt == null && now - last >= DORMANT_AFTER
}

private val DORMANT_AFTER = 60.days

/**
 * A tea quick-added mid-brew and left as it came: never saved from its form, with nothing beyond a
 * name and type, and new enough that asking for the rest still makes sense.
 */
fun Tea.needsDetails(): Boolean =
    editedAt == null && origin == null && producer == null && purchaseDate == null &&
        description == null && photos.isEmpty() && totalSessions <= NEEDS_DETAILS_UNTIL_SESSIONS

private const val NEEDS_DETAILS_UNTIL_SESSIONS = 3
