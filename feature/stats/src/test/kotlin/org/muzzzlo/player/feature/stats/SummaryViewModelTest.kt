package org.muzzzlo.player.feature.stats

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.muzzzlo.player.core.model.AppSettings
import org.muzzzlo.player.core.model.BackgroundPaletteRepository
import org.muzzzlo.player.core.model.CalendarPeriod
import org.muzzzlo.player.core.model.DayPart
import org.muzzzlo.player.core.model.DayPartsHighlight
import org.muzzzlo.player.core.model.DayRecordHighlight
import org.muzzzlo.player.core.model.MonthsHighlight
import org.muzzzlo.player.core.model.NewArtistsHighlight
import org.muzzzlo.player.core.model.PeriodSummary
import org.muzzzlo.player.core.model.ReleaseYearHighlight
import org.muzzzlo.player.core.model.Season
import org.muzzzlo.player.core.model.SettingsRepository
import org.muzzzlo.player.core.model.StreakHighlight
import org.muzzzlo.player.core.model.SummaryAlbum
import org.muzzzlo.player.core.model.SummaryArtist
import org.muzzzlo.player.core.model.SummaryRepository
import org.muzzzlo.player.core.model.SummaryTrack
import org.muzzzlo.player.core.model.YearHighlights
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class SummaryViewModelTest {
    private val month = CalendarPeriod.Month(YearMonth.of(2026, 11))
    private val track = SummaryTrack(7, "Hyperballad", listOf("Björk"), 3, plays = 4, playedMs = 600_000)
    private val album = SummaryAlbum(3, "Post", 4, 600_000)
    private val artist = SummaryArtist(1, "Björk", 4, 600_000, image = null)
    private val full =
        PeriodSummary(
            month, true, 4, 1, 600_000,
            listOf(
                track,
            ),
            listOf(album), listOf(artist), favoriteGenre = "Art pop",
        )

    private val defaultPalette = listOf(1, 2, 3, 4)
    private val trackPalette = listOf(5, 6, 7, 8)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private class FakeSummaries(
        private val summaries: Map<CalendarPeriod, PeriodSummary>,
    ) : SummaryRepository {
        override suspend fun summary(period: CalendarPeriod) = summaries[period]

        override fun hasListens(period: CalendarPeriod): Flow<Boolean> = flowOf(period in summaries)
    }

    private val palettes =
        object : BackgroundPaletteRepository {
            override suspend fun paletteOf(trackId: Long) = trackPalette

            override val defaultPalette = this@SummaryViewModelTest.defaultPalette
        }

    private fun settings(dynamicAccent: Boolean): SettingsRepository =
        Proxy.newProxyInstance(
            SettingsRepository::class.java.classLoader,
            arrayOf(SettingsRepository::class.java),
        ) { _, method, _ ->
            if (method.name == "getSettings") {
                flowOf(
                    AppSettings(dynamicAccent = dynamicAccent),
                )
            } else {
                error("Not used: ${method.name}")
            }
        } as SettingsRepository

    private var writeFails = false

    private val writer =
        object : SlideImageWriter {
            override suspend fun write(
                capture: ScreenCapture,
                fileName: String,
            ): String {
                check(!writeFails) { "Software rendering doesn't support hardware bitmaps" }
                return "content://share/$fileName"
            }
        }

    /** A stand-in for a captured screen: the fake writer never looks at it. */
    private val image =
        Proxy.newProxyInstance(ImageBitmap::class.java.classLoader, arrayOf(ImageBitmap::class.java)) { _, _, _ ->
            error("Not used")
        } as ImageBitmap
    private val capture = ScreenCapture(image, image, FitRect(0f, 0f, 1f, 1f))

    private fun viewModel(
        summary: PeriodSummary?,
        key: String? = month.key,
        dynamicAccent: Boolean = true,
        today: String = "2026-12-20",
    ) = SummaryViewModel(
        FakeSummaries(listOfNotNull(summary).associateBy { it.period }),
        palettes,
        settings(dynamicAccent),
        writer,
        Clock.fixed(LocalDate.parse(today).atStartOfDay(ZoneOffset.UTC).toInstant(), ZoneOffset.UTC),
        SavedStateHandle(mapOf(SUMMARY_PERIOD_ARG to key)),
    )

    @Test
    fun `a full summary has every slide in order and the colors of the top track`() =
        runTest {
            val state = viewModel(full).state.value
            assertTrue(state.isLoaded)
            assertEquals(month, state.period)
            assertEquals(
                listOf(
                    SummarySlide.COVER,
                    SummarySlide.TRACKS,
                    SummarySlide.ALBUMS,
                    SummarySlide.ARTISTS,
                    SummarySlide.FINAL,
                ),
                state.slides,
            )
            assertEquals(trackPalette, state.palette)
        }

    @Test
    fun `tops without entries are left out, the cover and the final slide stay`() =
        runTest {
            val gone = full.copy(tracks = listOf(track.copy(trackId = null, albumId = null)), albums = emptyList())
            val state = viewModel(gone).state.value
            assertEquals(
                listOf(SummarySlide.COVER, SummarySlide.TRACKS, SummarySlide.ARTISTS, SummarySlide.FINAL),
                state.slides,
            )
            assertEquals(defaultPalette, state.palette)
        }

    @Test
    fun `a switched off dynamic accent keeps the red palette`() =
        runTest {
            assertEquals(defaultPalette, viewModel(full, dynamicAccent = false).state.value.palette)
        }

    @Test
    fun `a period without listens or an unknown key has no slides`() =
        runTest {
            val empty = viewModel(null).state.value
            assertTrue(empty.isLoaded)
            assertNull(empty.summary)
            assertEquals(emptyList<SummarySlide>(), empty.slides)

            val unknown = viewModel(full, key = "nonsense").state.value
            assertNull(unknown.period)
            assertNull(unknown.summary)
        }

    @Test
    fun `a year that is not open yet has no slides even by its key`() =
        runTest {
            val year = CalendarPeriod.Year(2026)
            val yearSummary = full.copy(period = year)
            assertNull(viewModel(yearSummary, key = year.key, today = "2026-12-13").state.value.summary)
            assertEquals(yearSummary, viewModel(yearSummary, key = year.key, today = "2026-12-14").state.value.summary)
        }

    @Test
    fun `share hands over the picture once and a failed picture does not break the screen`() =
        runTest {
            val viewModel = viewModel(full)
            viewModel.onShare(SummarySlide.TRACKS, capture)
            assertEquals("content://share/wuzzzik-month-2026-11-tracks.png", viewModel.state.value.shareUri)
            viewModel.onShareOpened()
            assertNull(viewModel.state.value.shareUri)

            writeFails = true
            viewModel.onShare(SummarySlide.FINAL, capture)
            assertNull(viewModel.state.value.shareUri)
            assertTrue(!viewModel.state.value.sharing)
        }

    @Test
    fun `the shared file is named after the period and the slide`() {
        assertEquals("wuzzzik-month-2026-11-tracks.png", ShareImage.fileName(month, SummarySlide.TRACKS))
        assertEquals(
            "wuzzzik-season-2026-winter-final.png",
            ShareImage.fileName(CalendarPeriod.SeasonOf(Season.WINTER, 2026), SummarySlide.FINAL),
        )
        assertEquals("wuzzzik-year-2026-cover.png", ShareImage.fileName(CalendarPeriod.Year(2026), SummarySlide.COVER))
    }

    @Test
    fun `the shared picture repeats the screen 1080 wide`() {
        assertEquals(2400, ShareImage.heightFor(screenWidth = 1080, screenHeight = 2400))
        assertEquals(1920, ShareImage.heightFor(screenWidth = 720, screenHeight = 1280))
        assertEquals(2340, ShareImage.heightFor(screenWidth = 1440, screenHeight = 3120))
        assertEquals(
            FitRect(36f, 120f, 1008f, 1500f),
            ShareImage.place(FitRect(48f, 160f, 1344f, 2000f), screenWidth = 1440),
        )
    }

    @Test
    fun `a full year has every slide in order`() {
        val highlights =
            YearHighlights(
                releaseYear = ReleaseYearHighlight(1995, 4, listOf(track)),
                dayParts = DayPartsHighlight(DayPart.EVENING, DayPart.entries.associateWith { 1 }),
                streak = StreakHighlight(3, LocalDate.parse("2026-03-01"), LocalDate.parse("2026-03-03")),
                dayRecord = DayRecordHighlight(track.copy(plays = 2), LocalDate.parse("2026-03-01")),
                newArtists = NewArtistsHighlight(1, listOf(artist)),
                months = MonthsHighlight(YearMonth.of(2026, 3), listOf(YearMonth.of(2026, 3) to 600_000L)),
            )
        val year = full.copy(period = CalendarPeriod.Year(2026), highlights = highlights)
        assertEquals(SummarySlide.entries.toList(), slidesOf(year))
    }

    @Test
    fun `a year shows only the extra slides with data, the parts of the day always`() {
        val highlights =
            YearHighlights(
                releaseYear = null,
                dayParts = DayPartsHighlight(DayPart.NIGHT, DayPart.entries.associateWith { 0 }),
                streak = null,
                dayRecord = null,
                newArtists = null,
                months = null,
            )
        val year = full.copy(period = CalendarPeriod.Year(2026), highlights = highlights, albums = emptyList())
        assertEquals(
            listOf(
                SummarySlide.COVER,
                SummarySlide.TRACKS,
                SummarySlide.ARTISTS,
                SummarySlide.DAY_PARTS,
                SummarySlide.FINAL,
            ),
            slidesOf(year),
        )
    }
}
