package com.proj.hslnav.core.data.journey

import com.proj.hslnav.core.database.journey.JourneyDurableStore
import com.proj.hslnav.core.model.Journey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

@Singleton
class DefaultJourneyRepository @Inject constructor(
    private val durableStore: JourneyDurableStore,
) : JourneyRepository {
    override fun observeJourneys(): Flow<List<Journey>> = durableStore.observeJourneys()

    override suspend fun getJourneys(): List<Journey> = durableStore.getJourneys()

    override suspend fun getJourneyById(id: String): Journey? = durableStore.getJourneyById(id)

    override suspend fun saveAcceptedJourney(journey: Journey): Result<Unit> =
        resultOf { durableStore.saveAcceptedJourney(journey) }

    override suspend fun resetAllJourneys(): Result<Unit> = resultOf { durableStore.resetAllJourneys() }

    private inline fun resultOf(change: () -> Unit): Result<Unit> = try {
        change()
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }
}
