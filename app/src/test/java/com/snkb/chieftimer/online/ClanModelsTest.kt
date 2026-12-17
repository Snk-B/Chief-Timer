package com.snkb.chieftimer.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClanModelsTest {

    @Test
    fun achievementProgressAndCompletionWork() {
        val done = PlayerAchievement(name = "Gold Grab", stars = 3, value = 100, target = 100)
        assertTrue(done.completed)
        assertEquals(1f, done.progress, 0.001f)

        val partial = PlayerAchievement(name = "Elixir Escapade", stars = 2, value = 50, target = 200)
        assertFalse(partial.completed)
        assertEquals(2, partial.shownStars)
        assertEquals(0.25f, partial.progress, 0.001f)

        val singleStep = PlayerAchievement(name = "Supercell ID", stars = 0, value = 1, target = 1, completionInfo = "Completed!")
        assertTrue(singleStep.completed)
        assertEquals(3, singleStep.shownStars)
        assertEquals(1f, singleStep.progress, 0.001f)

        val pastTarget = PlayerAchievement(name = "Dragon Slayer", stars = 1, value = 2, target = 1)
        assertTrue(pastTarget.completed)
        assertEquals(3, pastTarget.shownStars)
    }

    @Test
    fun clanViewsDecodesProfileClanWarLogRaidsAndGoldPass() {
        val now = 1_700_000_000L
        val cache = OnlineCache(
            docs = mapOf(
                OnlineCache.PLAYER to CachedDoc(
                    """{"tag":"#P1","name":"Snk","townHallLevel":19,"expLevel":250,"trophies":5100,"bestTrophies":5500,"warStars":1400,"donations":800,"donationsReceived":400,"achievements":[{"name":"Gold Grab","stars":3,"value":100,"target":100,"village":"home"}]}""",
                    now,
                ),
                OnlineCache.CLAN to CachedDoc(
                    """{"tag":"#CLAN1","name":"Alpha","clanLevel":22,"members":2,"warWins":100,"warLosses":20,"warTies":2,"warWinStreak":5,"memberList":[{"tag":"#P1","name":"Snk","role":"leader","clanRank":1,"townHallLevel":19,"trophies":5100,"donations":800},{"tag":"#P2","name":"Ace","role":"member","clanRank":2,"townHallLevel":17,"trophies":5300,"donations":1200}]}""",
                    now,
                ),
                OnlineCache.WAR_LOG to CachedDoc(
                    """{"items":[{"result":"win","teamSize":15,"clan":{"name":"Alpha","stars":42},"opponent":{"name":"Beta","stars":38}}]}""",
                    now,
                ),
                OnlineCache.RAID_SEASONS to CachedDoc(
                    """{"items":[{"state":"ended","capitalTotalLoot":950000,"totalAttacks":120,"enemyDistrictsDestroyed":28,"offensiveReward":1100,"defensiveReward":300}]}""",
                    now,
                ),
                OnlineCache.GOLD_PASS to CachedDoc(
                    """{"startTime":"20261201T080000.000Z","endTime":"20270101T080000.000Z"}""",
                    now,
                ),
            ),
        )
        val profile = ClanViews.profile(cache)
        assertNotNull(profile)
        assertEquals(250, profile!!.expLevel)
        assertEquals(1, profile.achievements.size)

        val clan = ClanViews.clan(cache)
        assertNotNull(clan)
        assertEquals(22, clan!!.clanLevel)
        assertEquals(1, ClanViews.warLog(cache).size)
        assertEquals(950000, ClanViews.raidSeasons(cache).first().capitalTotalLoot)
        assertNotNull(ClanViews.goldPass(cache))
    }

    @Test
    fun sortMembersOrdersByRequestedMetric() {
        val members = listOf(
            ClanMember(tag = "#1", name = "A", role = "member", clanRank = 1, townHallLevel = 16, trophies = 4800, donations = 200, donationsReceived = 900, builderBaseTrophies = 3000, expLevel = 180),
            ClanMember(tag = "#2", name = "B", role = "leader", clanRank = 2, townHallLevel = 19, trophies = 5200, donations = 1500, donationsReceived = 300, builderBaseTrophies = 4500, expLevel = 240),
        )
        assertEquals("#1", sortMembers(members, RosterSort.CLAN_RANK).first().tag)
        assertEquals("#2", sortMembers(members, RosterSort.TROPHIES).first().tag)
        assertEquals("#2", sortMembers(members, RosterSort.TOWN_HALL).first().tag)
        assertEquals("#2", sortMembers(members, RosterSort.DONATIONS).first().tag)
        assertEquals("#1", sortMembers(members, RosterSort.RECEIVED).first().tag)
        assertEquals("#2", sortMembers(members, RosterSort.BUILDER_TROPHIES).first().tag)
        assertEquals("#2", sortMembers(members, RosterSort.EXP_LEVEL).first().tag)
        assertEquals("#2", sortMembers(members, RosterSort.ROLE).first().tag)
    }
}
