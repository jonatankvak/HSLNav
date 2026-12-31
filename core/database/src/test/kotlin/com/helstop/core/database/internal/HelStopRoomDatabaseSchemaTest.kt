package com.helstop.core.database.internal

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HelStopRoomDatabaseSchemaTest {
    @Test
    fun exportedSchemaMatchesCurrentVersionAndExpectedTables() {
        val schemaDir = File(System.getProperty("room.schemaDir") ?: "schemas")
        val schemaFile = File(
            schemaDir,
            "${HelStopRoomDatabase::class.java.name}/${HelStopRoomDatabase.VERSION}.json",
        )

        assertTrue(
            "Expected exported Room schema at ${schemaFile.absolutePath}",
            schemaFile.isFile,
        )

        val root = Json.parseToJsonElement(schemaFile.readText()).jsonObject
        val database = root.getValue("database").jsonObject
        val schemaVersion = database.getValue("version").jsonPrimitive.int
        val tableNames = database.getValue("entities")
            .jsonArray
            .map { entity -> entity.jsonObject.getValue("tableName").jsonPrimitive.content }
            .toSet()

        assertEquals(HelStopRoomDatabase.VERSION, schemaVersion)
        assertEquals(
            setOf(
                "journeys",
                "journey_visited_stops",
                "journey_path_points",
                "journey_rides",
                "ongoing_journeys",
                "ongoing_journey_fixes",
                "ongoing_journey_sightings",
                "ongoing_journey_trips",
                "ongoing_journey_offline_periods",
                "ongoing_journey_answers",
                "mode_stop_catalog_locations",
                "nearby_transit_cache_buckets",
                "nearby_transit_cache_items",
            ),
            tableNames,
        )
    }
}
