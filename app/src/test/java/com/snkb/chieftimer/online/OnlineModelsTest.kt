package com.snkb.chieftimer.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineModelsTest {

    @Test
    fun normalizeTagAddsHashUppercasesAndTrims() {
        assertEquals("#ABC123", CocClient.normalizeTag(" abc123 "))
        assertEquals("#XYZ9", CocClient.normalizeTag("#xyz9"))
        assertEquals("#007", CocClient.normalizeTag("oo7"))
        assertEquals("#", CocClient.normalizeTag("   "))
    }

    @Test
    fun rankedZonesPromoteStayDemoteAndFloor() {
        // Tier 10 (105_000_010): 35% promote, 10% demote -> in group of 100: <=35 promote, >90 demote
        assertEquals(RankedZone.PROMOTE, RankedZones.zone(105_000_010, rank = 1, groupSize = 100, townHall = 16))
        assertEquals(RankedZone.STAY, RankedZones.zone(105_000_010, rank = 50, groupSize = 100, townHall = 16))
        // TH16 floor is 20 -> tier 10 <= 20 so cannot demote
        assertEquals(RankedZone.STAY, RankedZones.zone(105_000_010, rank = 99, groupSize = 100, townHall = 16))
        // TH10 floor is 4 -> tier 10 > 4 so rank 99 demotes
        assertEquals(RankedZone.DEMOTE, RankedZones.zone(105_000_010, rank = 99, groupSize = 100, townHall = 10))
    }

    @Test
    fun warViewHandlesNoKeyAndActiveWar() {
        val noKey = WarView.build("Snk", OnlineCache(), hasKey = false, now = 1_700_000_000L)
        assertEquals(WarView.NO_KEY, noKey.message)
        assertNull(noKey.stats)

        val warJson = """
            {
              "state": "inWar",
              "teamSize": 15,
              "attacksPerMember": 2,
              "startTime": "20231114T200000.000Z",
              "endTime": "20231115T200000.000Z",
              "clan": {
                "tag": "#CLAN1",
                "name": "Alpha",
                "stars": 30,
                "destructionPercentage": 85.5,
                "attacks": 18,
                "members": [
                  {"tag": "#P1", "name": "Snk", "mapPosition": 1, "attacks": []}
                ]
              },
              "opponent": {
                "tag": "#CLAN2",
                "name": "Beta",
                "stars": 28,
                "destructionPercentage": 81.0,
                "attacks": 16,
                "members": []
              }
            }
        """.trimIndent()
        val cache = OnlineCache(
            docs = mapOf(
                OnlineCache.PLAYER to CachedDoc("""{"tag":"#P1","name":"Snk","townHallLevel":17,"clan":{"tag":"#CLAN1","name":"Alpha"}}""", 1_700_000_000L),
                OnlineCache.WAR to CachedDoc(warJson, 1_700_000_000L),
            ),
            lastAttemptAt = 1_700_000_000L,
            lastSuccessAt = 1_700_000_000L,
        )
        val active = WarView.build("Snk", cache, hasKey = true, now = 1_700_000_000L)
        assertNotNull(active.stats)
        assertEquals("30 : 28", active.stats!!.scoreText)
        assertTrue(active.stats!!.leading)
        assertEquals(2, active.stats!!.myAttacksLeft)
    }

    @Test
    fun warNoticesFiresOnceWithinTwoHourWindow() {
        val now = 1_700_000_000L
        val endTime = java.time.Instant.ofEpochSecond(now + 3600L)
            .atOffset(java.time.ZoneOffset.UTC)
            .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss.SSSX"))
        val warJson = """
            {
              "state": "inWar",
              "teamSize": 15,
              "attacksPerMember": 2,
              "startTime": "20231114T200000.000Z",
              "endTime": "$endTime",
              "clan": {
                "tag": "#CLAN1",
                "name": "Alpha",
                "stars": 10,
                "destructionPercentage": 40.0,
                "attacks": 5,
                "members": [{"tag": "#P1", "name": "Snk", "mapPosition": 1, "attacks": []}]
              },
              "opponent": {"tag": "#CLAN2", "name": "Beta", "stars": 9, "destructionPercentage": 35.0, "attacks": 4, "members": []}
            }
        """.trimIndent()
        val cache = OnlineCache(
            docs = mapOf(
                OnlineCache.PLAYER to CachedDoc("""{"tag":"#P1","name":"Snk","townHallLevel":17,"clan":{"tag":"#CLAN1","name":"Alpha"}}""", now),
                OnlineCache.WAR to CachedDoc(warJson, now),
            ),
            lastAttemptAt = now,
            lastSuccessAt = now,
        )
        val store = OnlineStore(byTag = mapOf("#P1" to cache))
        val first = WarNotices.check(store, mapOf("#P1" to "Snk"), now)
        assertEquals(1, first.notices.size)
        val second = WarNotices.check(first.store, mapOf("#P1" to "Snk"), now + 60)
        assertEquals(0, second.notices.size)
    }
}
