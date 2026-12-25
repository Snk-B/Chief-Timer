package com.snkb.chieftimer.core

import com.snkb.chieftimer.data.QueuedUpgrade
import com.snkb.chieftimer.data.UpgradeQueueStore
import com.snkb.chieftimer.ui.DiagnosticReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditRegressionTest {

    @Test
    fun roadTotalsScaledFactorDoesNotDoubleDiscountActiveSeconds() {
        val totals = RoadTotals(seconds = 10_000L, gold = 1_000L, activeSeconds = 4_000L)
        // Future unstarted seconds = 6_000; at 0.5x = 3_000; + 4_000 active = 7_000.
        val scaled = totals.scaledFactor(0.5)
        assertEquals(7_000L, scaled.seconds)
        assertEquals(4_000L, scaled.activeSeconds)
        assertEquals(500L, scaled.gold)
    }

    @Test
    fun roadToMaxMatchesActiveJobByCurrentLevel() {
        val steps = listOf(
            MaxStep(seconds = 100L, cost = 10L, resource = 0, townHall = 1), // lv 0->1
            MaxStep(seconds = 200L, cost = 20L, resource = 0, townHall = 1), // lv 1->2
            MaxStep(seconds = 400L, cost = 40L, resource = 0, townHall = 1), // lv 2->3
        )
        val data = MaxData(
            maxTownHall = 1,
            items = mapOf(
                1000008 to MaxItem(kind = 'b', category = 'd', steps = steps, counts = listOf(0, 2)),
            ),
        )
        // Two copies: one at lv 2, one upgrading lv 0 -> 1 (export lists owned=[2, 1], upgrading=[0]).
        val export = VillageExport(
            tag = "#TEST",
            timestamp = 1_000L,
            townHallLevel = 1,
            builderHutCount = 2,
            helpers = emptyList(),
            jobs = listOf(
                Job(JobCategory.BUILDER, JobSource.BUILDING, 1000008, currentLevel = 0, remainingAtT0 = 50L, helperLinked = false),
            ),
            ownedLevels = mapOf(1000008 to listOf(2, 1)),
            upgradingLevels = mapOf(1000008 to listOf(0)),
        )
        val road = RoadToMaxCalc.compute(data, export, now = 1_000L, subtractActiveTimers = true)!!
        // Copy at lv 2 needs lv 2->3 (400s, 40g). Copy upgrading lv 0->1 needs 50s active (0g) + lv 1->2 (200s, 20g) + lv 2->3 (400s, 40g).
        assertEquals(1_050L, road.defences.seconds)
        assertEquals(50L, road.defences.activeSeconds)
        assertEquals(100L, road.defences.gold)
    }

    @Test
    fun builderSchedulerMatchesByLevelAndSupportsSuperchargeOnly() {
        val steps = listOf(
            MaxStep(seconds = 1_000L, cost = 100L, resource = 0, townHall = 1),
            MaxStep(seconds = 5_000L, cost = 500L, resource = 0, townHall = 1),
        )
        val scSteps = listOf(
            MaxStep(seconds = 300L, cost = 50L, resource = 0, townHall = 1),
        )
        val data = MaxData(
            maxTownHall = 1,
            items = mapOf(
                1000008 to MaxItem(kind = 'b', category = 'd', steps = steps, counts = listOf(0, 1), superchargeSteps = scSteps),
            ),
        )
        val item = RoadItem(id = 1000008, group = 'd', levels = listOf(0), maxLevel = 2, superchargeLevels = listOf(0), superchargeMax = 1)
        val (scChains, _) = BuilderScheduler.chainsForItems(
            items = listOf(item),
            data = data,
            nameLookup = { "Cannon" },
            includeSupercharge = true,
            superchargeOnly = true,
        )
        assertEquals(1, scChains.size)
        assertEquals(300L, scChains.first().totalSeconds)
        assertEquals(1, scChains.first().levelsLeft)
    }

    @Test
    fun goldPassReduceAppliesReEngagementOnlyToHomeBuilderAndLab() {
        val gp = GoldPassReduction(builderPercent = 20, researchPercent = 10, reEngagement = true)
        assertEquals(400L, gp.reduce(1_000L, JobCategory.BUILDER)) // 0.8 * 0.5 = 0.4
        assertEquals(450L, gp.reduce(1_000L, JobCategory.LAB))     // 0.9 * 0.5 = 0.45
        assertEquals(1_000L, gp.reduce(1_000L, JobCategory.BB_BUILDER))
        assertEquals(1_000L, gp.reduce(1_000L, JobCategory.STAR_LAB))
        assertEquals(0.40, gp.factorForGroup('g'), 0.0001) // Guardians use builder boost
        assertEquals(0.45, gp.factorForGroup('p'), 0.0001)
        assertEquals(1.0, gp.factorForGroup('e'), 0.0001)
    }

    @Test
    fun diagnosticReportRedactsTokensTagsAndNames() {
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTYifQ.signaturePart123"
        val raw = "Player Davidson (#2RYC2UCUJ) failed with Authorization: Bearer secret_token_xyz and $jwt"
        val out = DiagnosticReport.redactPersonalData(raw, playerName = "Davidson", playerTag = "#2RYC2UCUJ")
        assertFalse(out.contains("Davidson"))
        assertFalse(out.contains("2RYC2UCUJ"))
        assertFalse(out.contains("secret_token_xyz"))
        assertFalse(out.contains("signaturePart123"))
        assertTrue(out.contains("<player>"))
        assertTrue(out.contains("#REDACTED"))
        assertTrue(out.contains("Bearer <REDACTED>"))
        assertTrue(out.contains("<JWT_REDACTED>"))
    }

    @Test
    fun upgradeQueueFilterConsumesMatchedActiveJobOnce() {
        val queue = listOf(
            QueuedUpgrade(1000008, targetLevel = 5, name = "Cannon #1", cost = 100L, resource = 0, seconds = 60L),
            QueuedUpgrade(1000008, targetLevel = 5, name = "Cannon #2", cost = 100L, resource = 0, seconds = 60L),
        )
        val export = VillageExport(
            tag = "#TEST",
            timestamp = 1_000L,
            townHallLevel = 5,
            builderHutCount = 2,
            helpers = emptyList(),
            jobs = listOf(Job(JobCategory.BUILDER, JobSource.BUILDING, 1000008, currentLevel = 4, remainingAtT0 = 30L, helperLinked = false)),
            ownedLevels = mapOf(1000008 to listOf(4, 4)),
        )
        val remaining = UpgradeQueueStore.filterRemaining(queue, export)
        assertEquals(1, remaining.size)
        assertEquals("Cannon #2", remaining.first().name)
    }

    @Test
    fun updateCheckRejectsNonDownloadUrlAndParsesDigest() {
        val badJson = """
            {"tag_name":"v4.4.0","assets":[{"name":"ChiefTimer.apk","browser_download_url":"https://github.com/Snk-B/Chief-Timer/raw/main/evil.apk","size":100}]}
        """.trimIndent()
        assertNull(UpdateCheck.parseLatest(badJson))

        val sha = "a".repeat(64)
        val goodJson = """
            {"tag_name":"v4.4.0","assets":[{"name":"ChiefTimer.apk","browser_download_url":"https://github.com/Snk-B/Chief-Timer/releases/download/v4.4.0/ChiefTimer.apk","size":1234,"digest":"sha256:$sha"}]}
        """.trimIndent()
        val info = UpdateCheck.parseLatest(goodJson)
        assertNotNull(info)
        assertEquals(sha, info!!.apkSha256)
    }
}
