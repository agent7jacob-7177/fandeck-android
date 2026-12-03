package com.code7.fandeck.work

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.code7.fandeck.FanDeckApp
import com.code7.fandeck.data.model.Athlete
import com.code7.fandeck.data.user.Pin
import com.code7.fandeck.data.user.PinSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PinnedStatsScheduleTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var workManager: WorkManager

    @Before
    fun setup() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        workManager = WorkManager.getInstance(app)
    }

    private fun pin(notify: Boolean) = Pin("Q1", "A", "soccer", 0, notify, null, null, null)

    private fun follow(vararg pins: List<Pin>) = runBlocking { PinnedStatsSchedule.follow(flowOf(*pins), workManager) }

    private fun jobs() = workManager.getWorkInfosForUniqueWork(PinnedStatsSchedule.WORK_NAME).get()

    @Test
    fun enqueuedOnceForTheFirstAlertAndKept() {
        follow(listOf(pin(true)))
        val first = jobs().single()
        follow(listOf(pin(true)))
        assertEquals(first.id, jobs().single().id)
        assertEquals(NetworkType.CONNECTED, first.constraints.requiredNetworkType)
        assertEquals(24 * 60 * 60 * 1000L, first.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun cancelledWhenNoAlertIsLeft() {
        follow(listOf(pin(true)), listOf(pin(false)))
        assertEquals(WorkInfo.State.CANCELLED, jobs().single().state)
    }

    private fun baselines() = workManager.getWorkInfosForUniqueWork(PinnedStatsSchedule.BASELINE_WORK_NAME).get()

    @Test
    fun turningAlertsOnEnqueuesAOneOffBaselineRun() {
        follow(listOf(pin(false)))
        assertEquals(0, baselines().size)
        follow(listOf(pin(false)), listOf(pin(true)), listOf(pin(true)))
        val run = baselines().single()
        assertEquals(NetworkType.CONNECTED, run.constraints.requiredNetworkType)
        assertEquals(null, run.periodicityInfo)
    }

    @Test
    fun aPinThatHasItsSnapshotNeedsNoBaselineRun() {
        follow(listOf(pin(true).copy(snapshot = PinSnapshot())))
        assertEquals(0, baselines().size)
    }

    @Test
    fun theUnpinActionRemovesThePin() =
        runBlocking {
            val users = (app as FanDeckApp).container.userRepository
            users.pin(Athlete(id = "Q1", name = "A", sport = "soccer", reviewed = false), notify = true)
            UnpinReceiver().onReceive(app, Intent().putExtra(PinnedNotifier.EXTRA_ATHLETE_ID, "Q1"))
            withTimeout(5_000) { users.pins.first { it.isEmpty() } }
            Unit
        }
}
