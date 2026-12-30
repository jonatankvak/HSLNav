package com.proj.hslnav.core.database.internal

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.TransitLocation
import com.proj.hslnav.core.model.TransitLocationKind
import com.proj.hslnav.core.model.TransitMode

// How accepted journeys and API caches keep transit values in their columns. Reading them never
// fails on a name that this app version does not know.

private const val MODE_SEPARATOR = ","

internal fun Set<TransitMode>.encodeModesCsv(): String =
    map(TransitMode::name).sorted().joinToString(MODE_SEPARATOR)

/** Leaves out unknown modes. */
internal fun String.decodeModesCsv(): Set<TransitMode> =
    split(MODE_SEPARATOR).mapNotNullTo(linkedSetOf()) { enumValueOrNull<TransitMode>(it.trim()) }

internal fun String.toTransitLocationKind(): TransitLocationKind =
    enumValueOrNull<TransitLocationKind>(this) ?: TransitLocationKind.STOP

internal inline fun <reified T : Enum<T>> enumValueOrNull(name: String): T? =
    enumValues<T>().firstOrNull { it.name == name }

/** The parent **Station** of a **Stop**, or null unless all of its columns are filled. */
internal fun parentStationOrNull(
    id: String?,
    name: String?,
    latitude: Double?,
    longitude: Double?,
    modes: Set<TransitMode>,
): TransitLocation? {
    val position = if (latitude != null && longitude != null) GeoPoint(latitude, longitude) else null
    if (id == null || name == null || position == null) return null
    return TransitLocation(id, name, position, TransitLocationKind.STATION, modes)
}
