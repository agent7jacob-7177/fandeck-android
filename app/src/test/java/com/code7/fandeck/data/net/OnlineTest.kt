package com.code7.fandeck.data.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnlineTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(ConnectivityManager::class.java)

    @Test
    fun `no active network is offline, then follows the callback and unregisters`() =
        runTest {
            shadowOf(manager).setDefaultNetworkActive(false)
            shadowOf(manager).setActiveNetworkInfo(null)
            val seen = mutableListOf<Boolean>()
            val job = launch(UnconfinedTestDispatcher(testScheduler)) { onlineFlow(context).toList(seen) }
            val callback = shadowOf(manager).networkCallbacks.single()
            val network =
                org.robolectric.shadows.ShadowNetwork
                    .newInstance(1)
            val internet = ShadowNetworkCapabilities.newInstance()
            shadowOf(internet).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            callback.onCapabilitiesChanged(network, internet)
            callback.onLost(network)
            assertEquals(listOf(false, true, false), seen)
            job.cancel()
            testScheduler.advanceUntilIdle()
            assertTrue(shadowOf(manager).networkCallbacks.isEmpty())
        }
}
