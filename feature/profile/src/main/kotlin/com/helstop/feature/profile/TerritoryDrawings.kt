package com.helstop.feature.profile

import androidx.compose.ui.graphics.vector.ImageVector
import com.helstop.core.designsystem.helStopLineDrawing

/**
 * Line drawings of something each **Territory** is known for, by Territory ID. They are HelStop's own
 * and come from the Penpot component *Territory Drawing*.
 */
internal object TerritoryDrawings {
    /** A Territory that has no drawing yet gets a map. */
    fun of(territoryId: String): ImageVector = drawings[territoryId]?.value ?: map

    private val map: ImageVector by drawing(
        "map",
        "M6,13L18,9L30,13L42,9L42,35L30,39L18,35L6,39L6,13M18,9L18,35M30,13L30,39",
    )

    private val drawings: Map<String, Lazy<ImageVector>> = mapOf(
        // Central Station
        "central-helsinki" to drawing(
            "central-helsinki",
            "M4,42L44,42M29,42L29,17L39,17L39,42M31,17L31,12L37,12L37,17M34,12L34,6M29,25L8,25L8,42" +
                "M12.5,42L12.5,36C12.5,32.69 15.19,30 18.5,30C21.81,30 24.5,32.69 24.5,36L24.5,42M31.8,23" +
                "C31.8,21.78 32.78,20.8 34,20.8C35.22,20.8 36.2,21.78 36.2,23" +
                "C36.2,24.22 35.22,25.2 34,25.2C32.78,25.2 31.8,24.22 31.8,23Z",
        ),
        // Ferry
        "suomenlinna-islands" to drawing(
            "suomenlinna-islands",
            "M6,30L42,30L37.5,39L10.5,39L6,30M12,30L12,22L31,22L36,30M17,22L17,15L26,15L26,22M21.5,15" +
                "L21.5,8.5M21.5,9L27.5,9L26,11.5L27.5,14L21.5,14M17,26L20,26M24,26L27,26M6,44" +
                "C9,41.5 12,41.5 15,44C18,46.5 21,46.5 24,44C27,41.5 30,41.5 33,44C36,46.5 39,46.5 42,44",
        ),
        // Church
        "kallio-sornainen" to drawing(
            "kallio-sornainen",
            "M4,42L44,42M17,42L17,17L24,10L31,17L31,42M24,10L24,3.5M21.5,6L26.5,6M17,29L8,29L8,42" +
                "M31,29L40,29L40,42M21.5,27L21.5,22.5C21.5,21.12 22.62,20 24,20" +
                "C25.38,20 26.5,21.12 26.5,22.5L26.5,27L21.5,27M21,42L21,36C21,34.34 22.34,33 24,33" +
                "C25.66,33 27,34.34 27,36L27,42",
        ),
        // Link tower
        "pasila-vallila" to drawing(
            "pasila-vallila",
            "M4,42L44,42M24,3.5L24,11M16.5,11L31.5,11L29.5,19L18.5,19L16.5,11M21,19L21,42M27,19L27,42" +
                "M21,27L27,27M21,35L27,35M21,33L10,33L10,42M27,30L38,30L38,42M33,35.5L33.01,35.5M15,37.5" +
                "L15.01,37.5",
        ),
        // Bridge
        "west-helsinki" to drawing(
            "west-helsinki",
            "M3,32L45,32M13.5,39L13.5,13M34.5,39L34.5,13M3,26C8,24.5 11.5,20 13.5,13" +
                "C17.5,27.5 30.5,27.5 34.5,13C36.5,20 40,24.5 45,26M18.5,21.5L18.5,32M24,24L24,32" +
                "M29.5,21.5L29.5,32M6,44C9,41.5 12,41.5 15,44C18,46.5 21,46.5 24,44C27,41.5 30,41.5 33,44" +
                "C36,46.5 39,46.5 42,44",
        ),
        // Metro train
        "east-helsinki" to drawing(
            "east-helsinki",
            "M18,5L30,5C33.31,5 36,7.69 36,11L36,28C36,30.76 33.76,33 31,33L17,33" +
                "C14.24,33 12,30.76 12,28L12,11C12,7.69 14.69,5 18,5M12,21L36,21M24,11L24,21M12,11L36,11" +
                "M17.5,27L18.5,27M29.5,27L30.5,27M18,33L13,43M30,33L35,43M15.5,38L32.5,38",
        ),
        // Tower and a fir tree
        "espoo-tapiola" to drawing(
            "espoo-tapiola",
            "M4,42L44,42M9,42L9,9L22,9L22,42M13.5,15.5L17.5,15.5M13.5,22L17.5,22M13.5,28.5L17.5,28.5" +
                "M13.5,35L17.5,35M34,42L34,36M34,13L28,22L31,22L26,29L29,29L24.5,36L43.5,36L39,29L42,29" +
                "L37,22L40,22L34,13",
        ),
        // Airplane
        "vantaa" to drawing(
            "vantaa",
            "M31.78,41.68L34.61,38.85L30.72,21.52L37.44,14.81C38.61,13.64 38.61,11.74 37.44,10.56" +
                "C36.26,9.39 34.36,9.39 33.19,10.56L26.47,17.28L9.15,13.39L6.32,16.22L20.11,23.65" +
                "L12.69,31.07L7.74,30.36L5.62,32.48L11.98,36.02L15.51,42.38L17.64,40.26L16.93,35.31" +
                "L24.35,27.89L31.78,41.68",
        ),
    )
}

private fun drawing(name: String, pathData: String): Lazy<ImageVector> = lazy { helStopLineDrawing(name, pathData) }
