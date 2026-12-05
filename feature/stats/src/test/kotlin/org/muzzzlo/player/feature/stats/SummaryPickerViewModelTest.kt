package org.muzzzlo.player.feature.stats

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.CalendarPeriod
import org.muzzzlo.player.core.model.PeriodSummary
import org.muzzzlo.player.core.model.SummaryRepository
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class SummaryPickerViewModelTest {
    private val today = LocalDate.parse("2027-01-06")
    private val clock = Clock.fixed(today.atStartOfDay(ZoneOffset.UTC).plusHours(10).toInstant(), ZoneOffset.UTC)
    private val withListens = MutableStateFlow<Set<CalendarPeriod>>(emptySet())

    private val summaries =
        object : SummaryRepository {
            override suspend fun summary(period: CalendarPeriod): PeriodSummary? = null

            override fun hasListens(period: CalendarPeriod): Flow<Boolean> = withListens.map { period in it }
        }

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `steps back go over the new year`() {
        assertEquals(CalendarPeriod.weekOf(today), summaryPeriod(SummaryKind.WEEK, today, 0))
        assertEquals(CalendarPeriod.Week(LocalDate.parse("2026-12-28")), summaryPeriod(SummaryKind.WEEK, today, 1))
        assertEquals(CalendarPeriod.Month(YearMonth.of(2026, 11)), summaryPeriod(SummaryKind.MONTH, today, 2))
    }

    @Test
    fun `the current week by default, arrows back and forth, no step into the future`() =
        runTest {
            val viewModel = SummaryPickerViewModel(summaries, clock)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }

            assertEquals(SummaryKind.WEEK, viewModel.state.value.kind)
            assertEquals(CalendarPeriod.weekOf(today), viewModel.state.value.period)
            assertFalse(viewModel.state.value.canGoNext)

            viewModel.onNext()
            assertEquals(CalendarPeriod.weekOf(today), viewModel.state.value.period)

            viewModel.onPrevious()
            viewModel.onPrevious()
            assertEquals(CalendarPeriod.weekOf(today).previous().previous(), viewModel.state.value.period)
            assertTrue(viewModel.state.value.canGoNext)

            viewModel.onKindChosen(SummaryKind.MONTH)
            assertEquals(CalendarPeriod.monthOf(today), viewModel.state.value.period)
            assertFalse(viewModel.state.value.canGoNext)
        }

    @Test
    fun `open is off for a period without listens`() =
        runTest {
            val viewModel = SummaryPickerViewModel(summaries, clock)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
            assertFalse(viewModel.state.value.hasListens)

            withListens.value = setOf(CalendarPeriod.weekOf(today).previous())
            assertFalse(viewModel.state.value.hasListens)
            viewModel.onPrevious()
            assertTrue(viewModel.state.value.hasListens)
        }

    @Test
    fun `the year that is not open yet says when it opens, past years open`() =
        runTest {
            val december = LocalDate.parse("2026-12-05")
            val early = Clock.fixed(december.atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC)
            val viewModel = SummaryPickerViewModel(summaries, early)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
            withListens.value = setOf(CalendarPeriod.Year(2026), CalendarPeriod.Year(2025))

            viewModel.onKindChosen(SummaryKind.YEAR)
            assertEquals(CalendarPeriod.Year(2026), viewModel.state.value.period)
            assertEquals(LocalDate.parse("2026-12-14"), viewModel.state.value.opensOn)
            assertTrue(viewModel.state.value.hasListens)
            assertFalse(viewModel.state.value.canOpen)

            viewModel.onPrevious()
            assertEquals(CalendarPeriod.Year(2025), viewModel.state.value.period)
            assertNull(viewModel.state.value.opensOn)
            assertTrue(viewModel.state.value.canOpen)
        }

    @Test
    fun `in january the current year is the new one and not open`() {
        assertEquals(CalendarPeriod.Year(2027), summaryPeriod(SummaryKind.YEAR, today, 0))
        assertEquals(LocalDate.parse("2027-12-01"), opensOn(CalendarPeriod.Year(2027), today))
        assertNull(opensOn(CalendarPeriod.Year(2026), today))
        assertNull(opensOn(CalendarPeriod.Year(2027), LocalDate.parse("2027-12-01")))
    }
}
