package com.code7.fandeck.work

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.SportConfig
import com.code7.fandeck.data.user.Pin
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PinnedNotifierTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val json = Json { ignoreUnknownKeys = true }
    private val sports: List<SportConfig> =
        json.decodeFromString(ContentIndex.serializer(), fixture("multi_sport/index_example.json")).sports
    private val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private lateinit var notifier: PinnedNotifier

    @Before
    fun setup() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier = PinnedNotifier(app, sports)
    }

    private fun fixture(name: String): String = javaClass.getResource("/fixtures/$name")!!.readText()

    private fun body(notification: Notification): String =
        notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun title(notification: Notification): String? = notification.extras.getString(Notification.EXTRA_TITLE)

    private fun pin(
        id: String,
        name: String,
        sport: String,
    ) = Pin(
        athleteId = id,
        name = name,
        sport = sport,
        addedAt = 0L,
        notify = true,
        snapshot = null,
        slot = null,
        badge = null,
    )

    @Test
    fun aRiseOfTheTotalsAndANewClubHaveTheirTexts() {
        val changes =
            listOf(
                StatsChange.TeamAdded("Real Madrid CF"),
                StatsChange.TotalChanged("appearances", 401, 402),
                StatsChange.TotalChanged("goals", 97, 99),
            )
        notifier.post(pin("Q1", "A Player", "soccer"), changes)

        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals("A Player has new numbers", title(posted))
        assertEquals("New team: Real Madrid CF\n402 appearances (+1)\n99 goals (+2)", body(posted))
        assertEquals("+2 goals", notifier.badge(changes))
    }

    @Test
    fun countKeyShowsDifferenceInLineAndBadge() {
        val changes = listOf(StatsChange.CareerStatChanged("Test", "runs", "9016", "9230"))
        notifier.post(pin("Q213854", "Virat Kohli", "cricket"), changes)

        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals("Virat Kohli has new numbers", title(posted))
        assertEquals("Test: 9,230 runs (+214)", body(posted))
        assertEquals("+214 runs", notifier.badge(changes))
    }

    @Test
    fun averageKeyShowsOldToNewWithoutDifferenceAndUpdatesBadge() {
        val changes = listOf(StatsChange.CareerStatChanged("NBA", "points_per_game", "26.8", "27.0"))
        notifier.post(pin("Q36159", "LeBron James", "basketball"), changes)

        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals("LeBron James has new numbers", title(posted))
        assertEquals("NBA: Points per game 26.8 → 27.0", body(posted))
        assertEquals("Updated", notifier.badge(changes))
    }

    @Test
    fun recordKeyShowsOldToNewWithoutDifference() {
        val changes = listOf(StatsChange.CareerStatChanged("Singles", "win_loss", "329-70", "335-71"))
        notifier.post(pin("Q85518537", "Carlos Alcaraz", "tennis"), changes)

        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals("Singles: Won–lost 329–70 → 335–71", body(posted))
        assertEquals("Updated", notifier.badge(changes))
    }

    @Test
    fun halfNumberCountKeyShowsHalfDelta() {
        val changes = listOf(StatsChange.CareerStatChanged("NFL", "sacks", "130.5", "132"))
        notifier.post(pin("Q1", "Myles Garrett", "american_football"), changes)

        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals("NFL: 132 sacks (+1.5)", body(posted))
        assertEquals("+1.5 sacks", notifier.badge(changes))
    }

    @Test
    fun sharedKeyNameUsesScopeAndSportProfileLabel() {
        val cricketChange = listOf(StatsChange.CareerStatChanged("ODI", "batting_average", "58.20", "58.74"))
        val baseballChange = listOf(StatsChange.CareerStatChanged("MLB", "batting_average", ".291", ".295"))

        notifier.post(pin("Q213854", "Virat Kohli", "cricket"), cricketChange)
        notifier.post(pin("Q2", "Aaron Judge", "baseball"), baseballChange)

        val posted = shadowOf(notifications).allNotifications.associateBy { title(it) }
        assertEquals("ODI average 58.20 → 58.74", body(posted.getValue("Virat Kohli has new numbers")))
        assertEquals("MLB: Batting average .291 → .295", body(posted.getValue("Aaron Judge has new numbers")))
    }

    @Test
    fun keyNoProfileNamesIsNotAnnounced() {
        val unprofiled =
            listOf(
                StatsChange.CareerStatChanged("Ranking", "current_ranking", "3", "2"),
                StatsChange.CareerStatChanged("ODI", "bowling_average", "25.0", "24.5"),
            )
        notifier.post(pin("Q85518537", "Carlos Alcaraz", "tennis"), unprofiled)

        assertEquals(0, shadowOf(notifications).size())
        assertEquals("", notifier.badge(unprofiled))
    }

    @Test
    fun unprofiledKeyIsSkippedWhileProfiledKeyIsAnnounced() {
        val mixed =
            listOf(
                StatsChange.CareerStatChanged("Ranking", "current_ranking", "3", "2"),
                StatsChange.CareerStatChanged("Singles", "australian_open_titles", "1", "2"),
            )
        notifier.post(pin("Q85518537", "Carlos Alcaraz", "tennis"), mixed)

        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals("Singles: 2 Australian Open titles (+1)", body(posted))
        assertEquals("+1 Australian Open titles", notifier.badge(mixed))
    }

    @Test
    fun soccerNotificationsAreUnchanged() {
        val changes =
            listOf(
                StatsChange.StatsChanged(
                    "FC Barcelona",
                    listOf(StatValue("appearances", 520, 1), StatValue("goals", 474, 2)),
                ),
            )
        notifier.post(pin("Q615", "Lionel Messi", "soccer"), changes)

        val posted = shadowOf(notifications).allNotifications.single()
        assertEquals("Lionel Messi has new numbers", title(posted))
        assertEquals("FC Barcelona: 520 appearances (+1), 474 goals (+2)", body(posted))
        assertEquals("+2 goals", notifier.badge(changes))
    }

    @Test
    fun theAlertAndItsOpenActionCarryTheAthleteAndTheSport() {
        val changes = listOf(StatsChange.CareerStatChanged("Test", "runs", "9016", "9230"))
        notifier.post(pin("Q213854", "Virat Kohli", "cricket"), changes)

        val posted = shadowOf(notifications).allNotifications.single()
        val tap = shadowOf(posted.contentIntent).savedIntent
        val open = shadowOf(posted.actions.first().actionIntent).savedIntent
        for (intent in listOf(tap, open)) {
            assertEquals("Q213854", intent.getStringExtra(PinnedNotifier.EXTRA_ATHLETE_ID))
            assertEquals("cricket", intent.getStringExtra(PinnedNotifier.EXTRA_SPORT))
        }
    }

    @Test
    fun onlyWhatTheAlertNamesIsAnnounced() {
        val pin = pin("Q85518537", "Carlos Alcaraz", "tennis")
        assertEquals(
            false,
            notifier.announces(pin, StatsChange.CareerStatChanged("Ranking", "current_ranking", "3", "2")),
        )
        assertEquals(
            true,
            notifier.announces(pin, StatsChange.CareerStatChanged("Singles", "australian_open_titles", "1", "2")),
        )
    }
}
