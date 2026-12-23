package com.code7.fandeck.ui.feedback

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeedbackRateLimitsTest {
    private var now = 1_000L
    private val limits = FeedbackRateLimits { now }

    @Test
    fun theFirstOfAnEventAlwaysPlays() {
        FeedbackEvent.entries.forEach { assertTrue(FeedbackRateLimits { 0L }.allow(it), it.name) }
    }

    @Test
    fun theSameEventNotTwiceWithin40Ms() {
        assertTrue(limits.allow(FeedbackEvent.TURN))
        now += 39
        assertFalse(limits.allow(FeedbackEvent.TURN))
        now += 1
        assertTrue(limits.allow(FeedbackEvent.TURN))
    }

    @Test
    fun aRefusedEventDoesNotMoveTheWindow() {
        assertTrue(limits.allow(FeedbackEvent.TURN))
        now += 30
        assertFalse(limits.allow(FeedbackEvent.TURN))
        now += 10
        assertTrue(limits.allow(FeedbackEvent.TURN))
    }

    @Test
    fun yearTickAtMostEvery60Ms() {
        assertTrue(limits.allow(FeedbackEvent.YEAR_TICK))
        now += 59
        assertFalse(limits.allow(FeedbackEvent.YEAR_TICK))
        now += 1
        assertTrue(limits.allow(FeedbackEvent.YEAR_TICK))
    }

    @Test
    fun differentEventsDoNotLimitEachOther() {
        assertTrue(limits.allow(FeedbackEvent.PICK_UP))
        assertTrue(limits.allow(FeedbackEvent.PUT_DOWN))
        assertTrue(limits.allow(FeedbackEvent.YEAR_TICK))
        assertTrue(limits.allow(FeedbackEvent.TURN))
    }

    @Test
    fun gapsAreTheContractsNumbers() {
        assertEquals(60L, FeedbackRateLimits.YEAR_TICK_GAP)
        assertEquals(40L, FeedbackRateLimits.SAME_EVENT_GAP)
    }
}
