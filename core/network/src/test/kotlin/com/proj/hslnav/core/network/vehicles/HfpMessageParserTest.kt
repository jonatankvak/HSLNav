package com.proj.hslnav.core.network.vehicles

import com.proj.hslnav.core.model.GeoPoint
import com.proj.hslnav.core.model.LiveVehicleId
import com.proj.hslnav.core.model.TransitMode
import com.proj.hslnav.core.model.VehiclePositionSource
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class HfpMessageParserTest {
    @Test
    fun mapsRecordedTramMessage() {
        val position = parseHfpPosition(
            topic = "/hfp/v2/journey/ongoing/vp/tram/0040/00446/1003/2/Olympiaterm./21:20/1171444/0/60;24/19/92/16",
            payload = """{"VP":{"desi":"3","dir":"2","oper":40,"veh":446,"tst":"2026-12-23T19:27:08.256Z",""" +
                """"tsi":1798054028,"spd":8.02,"hdg":66,"lat":60.191756,"long":24.926232,"acc":0.60,"dl":-127,""" +
                """"odo":1625,"drst":0,"oday":"2026-12-23","jrn":4346,"line":31,"start":"21:20","loc":"GPS",""" +
                """"stop":null,"route":"1003","occu":0}}""",
        )

        assertEquals(
            NetworkVehiclePosition(
                vehicleId = LiveVehicleId(operatorId = 40, vehicleNumber = 446),
                mode = TransitMode.TRAM,
                routeName = "3",
                tripKey = NetworkTripKey(
                    "HSL:1003",
                    directionId = 1,
                    LocalDate.of(2026, 12, 23),
                    departureSeconds = 76_800,
                ),
                position = GeoPoint(60.191756, 24.926232),
                source = VehiclePositionSource.GPS,
                recordedAtEpochMillis = Instant.parse("2026-12-23T19:27:08.256Z").toEpochMilli(),
                currentStopId = null,
                nextStopId = "HSL:1171444",
            ),
            position,
        )
    }

    @Test
    fun mapsRecordedMetroMessageWithNumericStopAndMissingMeasurements() {
        val position = parseHfpPosition(
            topic = "/hfp/v2/journey/ongoing/vp/metro/0050/00213/31M1/2/Kivenlahti/20:42/2441604/3/60;24/16/49/90",
            payload = """{"VP":{"desi":"M1","dir":"2","oper":50,"veh":213,"tst":"2026-12-23T19:27:56Z",""" +
                """"tsi":1798054076,"spd":11.91,"hdg":242,"lat":60.14961968,"long":24.69062801,"acc":null,""" +
                """"dl":null,"odo":null,"drst":null,"oday":"2026-12-23","start":"20:42","loc":"MAN",""" +
                """"stop":2441604,"route":"31M1","occu":0,"seq":1}}""",
        )

        assertNotNull(position)
        assertEquals(TransitMode.METRO, position?.mode)
        assertEquals("HSL:31M1", position?.tripKey?.routeId)
        assertEquals("HSL:2441604", position?.currentStopId)
        assertEquals(VehiclePositionSource.MANUAL, position?.source)
    }

    @Test
    fun vehicleIsIdentifiedByItsOwnerNotTheOperatorRunningTheTrip() {
        val position = parse(topicOperator = "0018", payloadOperator = 6)

        assertEquals(LiveVehicleId(operatorId = 18, vehicleNumber = 7), position?.vehicleId)
    }

    @Test
    fun feedModesMapToTransportModes() {
        val modes = listOf("bus", "ubus", "robot", "tram", "train", "metro", "ferry", "hovercraft")
            .map { parse(mode = it)?.mode }

        assertEquals(
            listOf(
                TransitMode.BUS,
                TransitMode.BUS,
                TransitMode.BUS,
                TransitMode.TRAM,
                TransitMode.COMMUTER_RAIL,
                TransitMode.METRO,
                TransitMode.FERRY,
                TransitMode.OTHER,
            ),
            modes,
        )
    }

    @Test
    fun variantIsRemovedFromRouteIds() {
        fun routeIds(vararg feedIds: String) = feedIds.map { parse(route = it)?.tripKey?.routeId }

        assertEquals(listOf("HSL:1001H"), routeIds("1001H6"))
        assertEquals(List(4) { "HSL:100H" }, routeIds("100H", "100HA3", "100HM3", "100HE4"))
    }

    @Test
    fun routeIdsWithoutAVariantAreKept() {
        val routeIds = listOf("2550", "1001H", "31M2", "31M1B", "2246KT")

        assertEquals(routeIds.map { "HSL:$it" }, routeIds.map { parse(route = it)?.tripKey?.routeId })
    }

    @Test
    fun startTimesCountFromTheOperatingDayAcrossMidnight() {
        // Helsinki is UTC+2 on these dates.
        assertEquals(85_800, departure(start = "23:50", recordedAt = "2026-12-23T22:15:00Z"))
        assertEquals(88_200, departure(start = "00:30", recordedAt = "2026-12-23T22:45:00Z"))
        assertEquals("before departure", 88_200, departure(start = "00:30", recordedAt = "2026-12-23T22:20:00Z"))
        assertEquals(18_000, departure(start = "05:00", recordedAt = "2026-12-23T03:10:00Z"))
    }

    @Test
    fun missingNextStopIsNull() {
        assertNull(parse(nextStop = "EOL")?.nextStopId)
        assertNull(parse(nextStop = "")?.nextStopId)
    }

    @Test
    fun unusableMessagesAreIgnored() {
        assertNull("no position", parse(latitude = "null"))
        assertNull("impossible position", parse(latitude = "160.0"))
        assertNull("unknown source", parse(source = "N/A"))
        assertNull("bad direction", parse(direction = "3"))
        assertNull("bad timestamp", parse(recordedAt = "yesterday"))
        assertNull("extreme timestamp overflow", parse(recordedAt = "+1000000000-01-01T00:00:00Z"))
        assertNull("bad operating day", parse(operatingDay = "not-a-date"))
        assertNull("bad start", parse(start = "25:99"))
        assertNull("blank routeId", parse(route = "   "))
        assertNull("blank routeName", parse(routeName = " "))
        assertNull("negative operatorId", parse(topicOperator = "-1"))
        assertNull("negative vehicleNumber", parse(topicVehicle = "-7"))
        assertNull("not JSON", parseHfpPosition(TOPIC_PREFIX, "{"))
        assertNull("other event", parseHfpPosition(TOPIC_PREFIX, """{"DOO":{"desi":"3"}}"""))
    }

    private fun departure(start: String, recordedAt: String) =
        parse(start = start, recordedAt = recordedAt)?.tripKey?.departureSeconds

    private fun parse(
        mode: String = "bus",
        topicOperator: String = "0018",
        topicVehicle: String = "00007",
        payloadOperator: Int = 18,
        route: String = "2550",
        routeName: String = "550",
        direction: String = "1",
        nextStop: String = "1130106",
        latitude: String = "60.17",
        source: String = "GPS",
        start: String = "12:00",
        recordedAt: String = "2026-12-23T10:05:00Z",
        operatingDay: String = "2026-12-23",
    ) = parseHfpPosition(
        topic = "$TOPIC_PREFIX/$mode/$topicOperator/$topicVehicle/" +
            "$route/$direction/Malmi/$start/$nextStop/2/60;24/19/73/44",
        payload = """{"VP":{"desi":"$routeName","dir":"$direction","oper":$payloadOperator,"veh":7,""" +
            """"tst":"$recordedAt","lat":$latitude,"long":24.93,"oday":"$operatingDay","start":"$start",""" +
            """"loc":"$source","stop":null,"route":"$route"}}""",
    )

    private companion object {
        const val TOPIC_PREFIX = "/hfp/v2/journey/ongoing/vp"
    }
}
