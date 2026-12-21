package com.proj.hslnav.core.database.internal

internal fun Set<String>.encodeModesCsv(): String =
    asSequence()
        .map(String::trim)
        .filter(String::isNotBlank)
        .distinct()
        .sorted()
        .joinToString(",")

internal fun String.decodeModesCsv(): Set<String> =
    split(',')
        .asSequence()
        .map(String::trim)
        .filter(String::isNotBlank)
        .toCollection(linkedSetOf())
