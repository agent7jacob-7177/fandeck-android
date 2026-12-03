package com.code7.fandeck

import android.content.Intent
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
    private fun intent(id: String) = Intent().putExtra(PinnedNotifier.EXTRA_ATHLETE_ID, id)

    @Test
    fun theNotificationExtraNamesTheCard() {
        assertEquals("Q615", linkedCard(intent("Q615")))
    }

    @Test
    fun otherIntentsAskForNothing() {
        assertNull(linkedCard(null))
        assertNull(linkedCard(Intent()))
        assertNull(linkedCard(intent("Q615|Q1")))
        assertNull(linkedCard(intent("Q615").addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
    }
}
