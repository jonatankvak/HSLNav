package com.proj.hslnav.core.data.nearby

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.NearbyTransitData
import com.proj.hslnav.core.model.NearbyTransitItem
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.network.NetworkFailure
import com.proj.hslnav.core.network.NetworkTransitLocation
import com.proj.hslnav.core.network.NetworkTransitLocationKind
import com.proj.hslnav.core.network.NetworkTransitMode
import com.proj.hslnav.core.network.nearby.NearbyTransitRemoteSource
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

class DefaultNearbyTransitRepository @Inject constructor(
    private val remoteSource: NearbyTransitRemoteSource,
    private val bundledAssetSource: BundledNearbyTransitAssetSource,
) : NearbyTransitRepository {

    override suspend fun getNearbyTransit(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        forceRefresh: Boolean,
    ): Result<NearbyTransitData> {
        validateQuery(latitude, longitude, radiusMeters)?.let { return Result.failure(it) }

        return try {
            val response = remoteSource.getNearbyTransit(latitude, longitude, radiusMeters, forceRefresh)
            Result.success(
                NearbyTransitData(
                    items = response.items.map { item ->
                        NearbyTransitItem(
                            location = item.location.toDomain(),
                            walkingDistanceMeters = item.walkingDistanceMeters,
                            parentStation = item.parentStation?.toDomain(),
                        )
                    },
                ),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: NetworkFailure.Configuration) {
            Result.success(bundledAssetSource.getNearbyTransit(latitude, longitude, radiusMeters))
        } catch (error: NetworkFailure) {
            Result.failure(error.toDataFailure())
        } catch (error: IllegalArgumentException) {
            Result.failure(NearbyTransitFailure.InvalidResponse(error))
        }
    }
}

private fun validateQuery(latitude: Double, longitude: Double, radiusMeters: Int): NearbyTransitFailure.InvalidQuery? =
    when {
        !latitude.isFinite() || latitude !in -90.0..90.0 -> NearbyTransitFailure.InvalidQuery(
            "Latitude must be finite and between -90 and 90.",
        )
        !longitude.isFinite() || longitude !in -180.0..180.0 -> NearbyTransitFailure.InvalidQuery(
            "Longitude must be finite and between -180 and 180.",
        )
        radiusMeters !in 1..5_000 -> NearbyTransitFailure.InvalidQuery(
            "Radius must be between 1 and 5000 metres.",
        )
        else -> null
    }

private fun NetworkFailure.toDataFailure(): NearbyTransitFailure = when (this) {
    is NetworkFailure.Configuration -> NearbyTransitFailure.Configuration(this)
    is NetworkFailure.Transport -> NearbyTransitFailure.Connection(this)
    is NetworkFailure.Http -> when (statusCode) {
        401, 403 -> NearbyTransitFailure.Authorization(statusCode, this)
        429 -> NearbyTransitFailure.RateLimited(retryAfterSeconds, this)
        in 400..499 -> NearbyTransitFailure.RequestRejected(statusCode, this)
        else -> NearbyTransitFailure.Connection(this)
    }
    is NetworkFailure.GraphQl,
    is NetworkFailure.InvalidPayload,
    -> NearbyTransitFailure.InvalidResponse(this)
}

private fun NetworkTransitLocation.toDomain() = TransitLocation(
    id = id,
    name = name,
    position = GeoPoint(latitude, longitude),
    kind = when (kind) {
        NetworkTransitLocationKind.STOP -> TransitLocationKind.STOP
        NetworkTransitLocationKind.STATION -> TransitLocationKind.STATION
    },
    modes = modes.mapTo(linkedSetOf()) { mode ->
        when (mode) {
            NetworkTransitMode.BUS -> TransitMode.BUS
            NetworkTransitMode.TRAM -> TransitMode.TRAM
            NetworkTransitMode.SUBWAY -> TransitMode.METRO
            NetworkTransitMode.RAIL -> TransitMode.TRAIN
            NetworkTransitMode.FERRY -> TransitMode.FERRY
            NetworkTransitMode.OTHER -> TransitMode.OTHER
        }
    },
)
