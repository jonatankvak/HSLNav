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
    private var defaultResponse: Result<NearbyTransitData> = Result.success(NearbyTransitData(emptyList())),
    queuedResponses: List<Result<NearbyTransitData>> = emptyList(),
) : NearbyTransitRepository {
    private val responseQueue = ArrayDeque(queuedResponses)

    private val _requests = mutableListOf<NearbyTransitRequest>()
    val requests: List<NearbyTransitRequest>
        get() = _requests.toList()

    val forceRefreshCalls: List<Boolean>
        get() = _requests.map(NearbyTransitRequest::forceRefresh)

    fun setDefaultResponse(response: Result<NearbyTransitData>) {
        defaultResponse = response
    }

    fun enqueueResponse(response: Result<NearbyTransitData>) {
        responseQueue.addLast(response)
    }

    fun enqueueResponses(responses: List<Result<NearbyTransitData>>) {
        responseQueue.addAll(responses)
    }

    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): Result<NearbyTransitData> {
        _requests += NearbyTransitRequest(
            latitude = latitude,
            longitude = longitude,
            radiusMeters = radiusMeters,
            forceRefresh = forceRefresh,
        )
        return responseQueue.removeFirstOrNull() ?: defaultResponse
    }
}
