package org.muzzzlo.player.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.muzzzlo.player.core.model.CalendarPeriod
import org.muzzzlo.player.core.model.SummaryRepository
import org.muzzzlo.player.core.model.YearSummaryRule
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

private const val STOP_TIMEOUT_MS = 5_000L

/** The periods the summary button of the statistics screen offers (tasks 2.5.13, 2.6.7). */
enum class SummaryKind { WEEK, MONTH, YEAR }

/** The period [steps] periods before the current [kind] of [today]; 0 is the current one. */
fun summaryPeriod(
    kind: SummaryKind,
    today: LocalDate,
    steps: Int,
): CalendarPeriod {
    var period: CalendarPeriod =
        when (kind) {
            SummaryKind.WEEK -> CalendarPeriod.weekOf(today)
            SummaryKind.MONTH -> CalendarPeriod.monthOf(today)
            SummaryKind.YEAR -> CalendarPeriod.yearOf(today)
        }
    repeat(steps) { period = period.previous() }
    return period
}

/** The day [year] opens when it is not open on [today] yet; null once it is open. */
fun opensOn(
    year: CalendarPeriod.Year,
    today: LocalDate,
): LocalDate? = YearSummaryRule.opensOn(year.year).takeUnless { YearSummaryRule.isOpen(year.year, today) }

/**
 * The summary button of the statistics screen.
 *
 * @property canGoNext false on the current period: there is no summary of the future.
 * @property hasListens the period has counted listens; without them the button is off.
 * @property opensOn the day a year that is not open yet opens ([YearSummaryRule]); null for anything open.
 */
data class SummaryPickerState(
    val kind: SummaryKind,
    val period: CalendarPeriod,
    val canGoNext: Boolean,
    val hasListens: Boolean = false,
    val opensOn: LocalDate? = null,
) {
    /** "Open" works: the period has listens and is open. */
    val canOpen: Boolean get() = hasListens && opensOn == null
}

private data class Choice(
    val kind: SummaryKind = SummaryKind.WEEK,
    val steps: Int = 0,
)

/** "Week / Month / Year" and the arrows to past periods of the summary button; the current week by default. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SummaryPickerViewModel
    @Inject
    constructor(
        private val summaries: SummaryRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val choice = MutableStateFlow(Choice())

        val state: StateFlow<SummaryPickerState> =
            choice.flatMapLatest { chosen ->
                val picked = pickerState(chosen)
                summaries.hasListens(picked.period).map { picked.copy(hasListens = it) }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), pickerState(Choice()))

        fun onKindChosen(kind: SummaryKind) = choice.update { Choice(kind) }

        fun onPrevious() = choice.update { it.copy(steps = it.steps + 1) }

        fun onNext() = choice.update { it.copy(steps = (it.steps - 1).coerceAtLeast(0)) }

        private fun pickerState(chosen: Choice): SummaryPickerState {
            val today = LocalDate.now(clock)
            val period = summaryPeriod(chosen.kind, today, chosen.steps)
            return SummaryPickerState(
                kind = chosen.kind,
                period = period,
                canGoNext = chosen.steps > 0,
                opensOn = (period as? CalendarPeriod.Year)?.let { opensOn(it, today) },
            )
        }
    }
