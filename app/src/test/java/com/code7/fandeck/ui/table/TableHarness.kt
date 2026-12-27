package com.code7.fandeck.ui.table

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.code7.fandeck.data.content.ContentRepository
import com.code7.fandeck.data.content.ContentSource
import com.code7.fandeck.data.model.ContentIndex
import com.code7.fandeck.data.model.Pack
import com.code7.fandeck.data.model.PackRef
import com.code7.fandeck.data.user.Favorite
import com.code7.fandeck.data.user.Interest
import com.code7.fandeck.data.user.InterestDao
import com.code7.fandeck.data.user.InterestKind
import com.code7.fandeck.data.user.InterestRepository
import com.code7.fandeck.data.user.UserDao
import com.code7.fandeck.data.user.UserRepository
import com.code7.fandeck.domain.JavaRandom
import com.code7.fandeck.domain.table.Dealer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.io.files.Path
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files

/**
 * The real table ViewModel over pins and interests kept in memory, so thousands of tables run in
 * seconds. Set `Dispatchers.Main` to an unconfined dispatcher: then every action is done when it
 * returns.
 */
internal class TableHarness(
    private val content: ContentRepository,
    cardCount: Int,
    window: TableWindow,
    seed: Long = 0L,
    pins: FakeUserDao = FakeUserDao(),
) {
    val user: UserRepository
    private val store = ViewModelStore()
    val viewModel: TableViewModel

    init {
        var time = 0L
        user = UserRepository(pins) { ++time }
        val factory =
            viewModelFactory {
                initializer {
                    TableViewModel(
                        content,
                        user,
                        InterestRepository(FakeInterestDao(), io = Dispatchers.Unconfined),
                        Dealer(JavaRandom(seed + 1)),
                        MutableStateFlow(true),
                        cardCount = cardCount,
                        random = JavaRandom(seed + 2),
                        tableWindow = window,
                    )
                }
            }
        viewModel = ViewModelProvider.create(store, factory)[TableViewModel::class]
    }

    fun dealt(): TableUiState.Dealt = viewModel.state.value as TableUiState.Dealt

    fun close() = store.clear()

    companion object {
        val pool = (1..80).map { MovedPinsSamples.athlete(it) }

        fun content(): ContentRepository {
            val json = Json { ignoreUnknownKeys = true }
            val index = ContentIndex(packs = listOf(PackRef("soccer", 1, pool.size, "soccer/pack.json")))
            val pack = Pack(packVersion = 1, sport = "soccer", athletes = pool)
            val files =
                mapOf(
                    "index.json" to json.encodeToString(ContentIndex.serializer(), index),
                    "soccer/pack.json" to json.encodeToString(Pack.serializer(), pack),
                )
            val directory = Files.createTempDirectory("table-harness").toFile()
            directory.deleteOnExit()
            return ContentRepository(
                ContentSource { path -> checkNotNull(files[path]) },
                Path(File(directory, "content").path),
                json,
                Dispatchers.Unconfined,
            ).also { runBlocking { it.load() } }
        }
    }
}

/** The pin columns of `favorites` in memory: what the table reads and writes of [UserDao]. */
internal class FakeUserDao : UserDao {
    private val rows = MutableStateFlow<List<Favorite>>(emptyList())

    private fun change(
        id: String,
        to: (Favorite) -> Favorite,
    ) = rows.update { all -> all.map { if (it.athleteId == id) to(it) else it } }

    override fun favorites(): Flow<List<Favorite>> = rows

    override suspend fun count(): Int = rows.value.size

    override suspend fun isFavorite(id: String): Boolean = find(id) != null

    override suspend fun find(id: String): Favorite? = rows.value.firstOrNull { it.athleteId == id }

    override suspend fun add(favorite: Favorite) {
        rows.update { listOf(favorite) + it }
    }

    override suspend fun remove(favorite: Favorite) = remove(favorite.athleteId)

    override suspend fun remove(id: String) {
        rows.update { all -> all.filter { it.athleteId != id } }
    }

    override suspend fun updatePin(
        id: String,
        name: String,
        sport: String,
        notify: Boolean,
    ) = change(id) { it.copy(name = name, sport = sport, notify = notify) }

    override suspend fun setSlot(
        id: String,
        slot: Int?,
    ) = change(id) { it.copy(slot = slot) }

    override suspend fun setSpot(
        id: String,
        x: Float?,
        y: Float?,
    ) = change(id) { it.copy(spotX = x, spotY = y) }

    override suspend fun setBadge(
        id: String,
        badge: String?,
    ) = change(id) { it.copy(badge = badge) }

    override suspend fun recordedChanges(id: String): String? = find(id)?.recordedChanges

    override suspend fun setRecordedChanges(
        id: String,
        changes: String?,
    ) = change(id) { it.copy(recordedChanges = changes) }

    override suspend fun update(favorite: Favorite) = change(favorite.athleteId) { favorite }

    override suspend fun setSnapshot(
        id: String,
        snapshot: String?,
    ) = change(id) { it.copy(snapshot = snapshot) }
}

private class FakeInterestDao : InterestDao {
    private val rows = MutableStateFlow<List<Interest>>(emptyList())

    override fun all(): Flow<List<Interest>> = rows

    override suspend fun get(
        key: String,
        kind: InterestKind,
    ): Interest? = rows.value.firstOrNull { it.key == key && it.kind == kind }

    override suspend fun put(interest: Interest) {
        rows.update { all -> all.filterNot { it.key == interest.key && it.kind == interest.kind } + interest }
    }

    override suspend fun clear() {
        rows.value = emptyList()
    }
}
