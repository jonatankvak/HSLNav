package com.proj.hslnav.core.testing.fakes

import com.proj.hslnav.core.data.nearby.NearbyTransitRepository
import com.proj.hslnav.core.model.NearbyTransitData

data class NearbyTransitRequest(
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Int,
    val forceRefresh: Boolean,
)

class FakeNearbyTransitRepository(
    defaultResponse: Result<NearbyTransitData> = Result.success(NearbyTransitData(emptyList())),
    queuedResponses: List<Result<NearbyTransitData>> = emptyList(),
) : NearbyTransitRepository {
    private val lock = Any()
    private var defaultResponse: Result<NearbyTransitData> = defaultResponse
    private val responseQueue = ArrayDeque(queuedResponses)

    private val _requests = mutableListOf<NearbyTransitRequest>()
    val requests: List<NearbyTransitRequest>
        get() = synchronized(lock) { _requests.toList() }

    val forceRefreshCalls: List<Boolean>
        get() = synchronized(lock) { _requests.map(NearbyTransitRequest::forceRefresh) }

    fun setDefaultResponse(response: Result<NearbyTransitData>) {
        synchronized(lock) {
            defaultResponse = response
        }
    }

    fun enqueueResponse(response: Result<NearbyTransitData>) {
        synchronized(lock) {
            responseQueue.addLast(response)
        }
    }

    fun enqueueResponses(responses: List<Result<NearbyTransitData>>) {
        synchronized(lock) {
            responseQueue.addAll(responses)
        }
    }

    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): Result<NearbyTransitData> = synchronized(lock) {
        _requests += NearbyTransitRequest(
            latitude = latitude,
            longitude = longitude,
            radiusMeters = radiusMeters,
            forceRefresh = forceRefresh,
        )
        responseQueue.removeFirstOrNull() ?: defaultResponse
    }
}
