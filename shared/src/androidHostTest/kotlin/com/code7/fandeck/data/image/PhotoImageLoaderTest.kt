package com.code7.fandeck.data.image

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import com.code7.fandeck.data.wikidata.fanDeckUserAgent
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File

/** Photos are fetched with the FanDeck User-Agent (Wikimedia answers 403 without one), from a local server. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PhotoImageLoaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer()
    private val userAgent = fanDeckUserAgent("1.2.3")

    @Before
    fun setUp() {
        server.start()
    }

    @After
    fun tearDown() {
        server.close()
    }

    @Test
    fun aPhotoRequestCarriesTheFanDeckUserAgent() =
        runTest {
            server.enqueue(MockResponse.Builder().body(Buffer().write(png())).build())
            val cacheDir = folder.newFolder()
            val result = execute(server.url("/thumb/messi.jpg").toString(), cacheDir)

            val request = server.takeRequest()
            assertEquals(userAgent, request.headers["User-Agent"])
            assertTrue("expected a decoded photo, got $result", result is SuccessResult)
            assertTrue(File(cacheDir, PhotoImageLoader.DISK_CACHE_DIR).exists())
        }

    /** The header replaces any User-Agent already on the request, OkHttp's own included. */
    @Test
    fun theUserAgentIsSetEvenWhenARefusalFollows() =
        runTest {
            server.enqueue(
                MockResponse
                    .Builder()
                    .code(403)
                    .body("Please set a user-agent")
                    .build(),
            )
            val result = execute(server.url("/thumb/missing.jpg").toString(), folder.newFolder())

            assertEquals(userAgent, server.takeRequest().headers["User-Agent"])
            assertTrue(result is ErrorResult)
        }

    /**
     * Android 8.0 dies in native code when a hardware bitmap cannot be allocated (task 3477). The
     * request's setting is checked: Robolectric decodes into a software bitmap either way.
     */
    @Test
    @Config(sdk = [26])
    fun onAndroid80NoRequestAsksForAHardwareBitmap() =
        runTest {
            assertFalse(photoResult().request.allowHardware)
        }

    @Test
    @Config(sdk = [27])
    fun onNewerAndroidRequestsStillAllowHardwareBitmaps() =
        runTest {
            assertTrue(photoResult().request.allowHardware)
        }

    @Test
    fun onlyAndroid80GoesWithoutHardwareBitmaps() {
        assertEquals(listOf(26), (26..37).filterNot(::hardwareBitmapsAreSafe))
    }

    @Test
    fun theClientKeepsAtMostThreeRequestsPerHost() {
        val client = photoOkHttpClient()
        assertEquals(PhotoImageLoader.MAX_REQUESTS_PER_HOST, client.dispatcher.maxRequestsPerHost)
    }

    private suspend fun photoResult(): SuccessResult {
        server.enqueue(MockResponse.Builder().body(Buffer().write(png())).build())
        return execute(server.url("/thumb/messi.jpg").toString(), folder.newFolder()) as SuccessResult
    }

    private suspend fun execute(
        url: String,
        cacheDir: File,
    ) = PhotoImageLoader
        .create(ApplicationProvider.getApplicationContext(), userAgent, cacheDir)
        .execute(ImageRequest.Builder(ApplicationProvider.getApplicationContext()).data(url).build())

    private fun png(): ByteArray {
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        return ByteArrayOutputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.toByteArray()
        }
    }
}
