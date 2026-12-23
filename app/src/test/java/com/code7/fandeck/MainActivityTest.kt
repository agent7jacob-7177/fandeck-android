package com.code7.fandeck

import android.content.Intent
import com.code7.fandeck.ui.navigation.CardLink
import com.code7.fandeck.work.PinnedNotifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityTest {
    private fun intent(
        id: String,
        sport: String? = null,
    ) = Intent().putExtra(PinnedNotifier.EXTRA_ATHLETE_ID, id).apply {
        if (sport != null) putExtra(PinnedNotifier.EXTRA_SPORT, sport)
    }

    @Test
    fun theNotificationExtrasNameTheCardAndItsSport() {
        assertEquals(CardLink("Q615", "soccer"), linkedCard(intent("Q615", "soccer")))
        assertEquals(CardLink("Q213854", "cricket"), linkedCard(intent("Q213854", "cricket")))
    }

    @Test
    fun anAlertWithoutASportStillOpens() {
        assertEquals(CardLink("Q615", null), linkedCard(intent("Q615")))
    }

    @Test
    fun aForgedSportIsIgnoredButTheCardStillOpens() {
        assertEquals(CardLink("Q615", null), linkedCard(intent("Q615", "../../etc")))
        assertEquals(CardLink("Q615", null), linkedCard(intent("Q615", "Soccer")))
        assertEquals(CardLink("Q615", null), linkedCard(intent("Q615", "")))
        assertNull(linkedCard(intent("Q615|Q1", "soccer")))
    }

    @Test
    fun otherIntentsAskForNothing() {
        assertNull(linkedCard(null))
        assertNull(linkedCard(Intent()))
        assertNull(linkedCard(intent("Q615|Q1")))
        assertNull(linkedCard(intent("Q615").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
    }
}
