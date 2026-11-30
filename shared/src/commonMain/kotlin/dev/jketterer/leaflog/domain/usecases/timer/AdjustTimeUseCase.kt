package dev.jketterer.leaflog.domain.usecases.timer

import dev.jketterer.leaflog.domain.models.TimerState
import dev.jketterer.leaflog.domain.models.TimerStatus
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The timer's ± buttons. Before Start they change the steep's length, stopping at one second since
 * Start needs a duration. Once started, taking time off skips ahead, as when the tea was poured
 * before Start, so the steep keeps its length; adding time lengthens it. Either way the time left
 * stops at zero, which completes it.
 */
class AdjustTimeUseCase(
    private val clock: Clock,
) {
    operator fun invoke(
        currentState: TimerState,
        adjustment: Duration,
    ): Result<TimerState> {
        val now = clock.now()
        val adjusted = when (currentState.status) {
            TimerStatus.NOT_STARTED -> {
                val length = (currentState.totalDuration + adjustment).coerceAtLeast(1.seconds)
                currentState.copy(totalDuration = length, remainingDuration = length)
            }
            TimerStatus.COMPLETE -> return Result.failure(IllegalStateException("Timer is complete"))
            // The clock stopped at a pause, so time spent paused isn't counted
            else -> if (adjustment < Duration.ZERO) {
                currentState.skippedAhead(-adjustment, now)
            } else {
                currentState.withLength(currentState.totalDuration + adjustment, now)
            }
        }
        return Result.success(adjusted)
    }
}
