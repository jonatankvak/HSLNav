package com.proj.hslnav.core.database.internal

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The statements that create each table and its indices in the exported schema of [version], by table name. */
internal fun exportedTables(version: Int): Map<String, List<String>> {
    val schemaDir = File(System.getProperty("room.schemaDir") ?: "schemas")
    val file = File(schemaDir, "${HslNavRoomDatabase::class.java.name}/$version.json")
    val database = Json.parseToJsonElement(file.readText()).jsonObject.getValue("database").jsonObject
    return database.getValue("entities").jsonArray.map { it.jsonObject }.associate { table ->
        val name = table.getValue("tableName").jsonPrimitive.content
        val indices = table["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
        name to (listOf(table) + indices).map { it.createSql(name) }
    }
}

private fun JsonObject.createSql(tableName: String): String =
    getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", tableName)
