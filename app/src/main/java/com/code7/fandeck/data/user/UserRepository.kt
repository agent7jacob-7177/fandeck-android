package com.code7.fandeck.data.user

import com.code7.fandeck.data.model.Athlete
import kotlinx.coroutines.flow.Flow

class UserRepository(
    private val dao: UserDao,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    val favorites: Flow<List<Favorite>> = dao.favorites()

    suspend fun toggleFavorite(athlete: Athlete): Boolean {
        if (dao.isFavorite(athlete.id)) {
            dao.remove(athlete.id)
            return false
        }
        dao.add(
            Favorite(
                athleteId = athlete.id,
                name = athlete.name,
                sport = athlete.sport,
                addedAt = now(),
            ),
        )
        return true
    }
}
