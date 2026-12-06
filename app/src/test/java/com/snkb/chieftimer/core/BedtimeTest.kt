package com.snkb.chieftimer.core

import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BedtimeTest {
    private val utc = ZoneOffset.UTC
    private fun at(h: Int, m: Int = 0, day: Int = 14) = LocalDateTime.of(2026, 11, day, h, m).toEpochSecond(ZoneOffset.UTC)
    private val sleep = SleepWindow(23 * 60, 7 * 60)
    private val hour = 3600L

    // Item 1 (building): steps TO level 1..4 take 6 h, 12 h, 14 h, 100 h. Item 2 (hero): 12 h then 16 h. Item 3 (lab): level 2 takes 11.5 h.
    private val data = MaxData.fromJson(
        """{"maxTh":2,"items":{
          "1":{"k":"b","n":null,"l":[[21600,10,0,1],[43200,20,0,1],[50400,30,0,1],[360000,40,0,1]]},
          "2":{"k":"h","n":null,"l":[[43200,5,2,1],[57600,6,2,1]]},
          "3":{"k":"l","n":null,"l":[[0,0,1,1],[41400,7,1,1]]}
        }}""",
    )

    private fun export(owned: Map<Int, List<Int>>, jobs: List<Job> = emptyList()) = VillageExport(
        tag = "#T", timestamp = 0, townHallLevel = 1, builderHutCount = 5, helpers = emptyList(), jobs = jobs, ownedLevels = owned,
    )

    @Test fun sleepWindowKnowsWhenYouAreAsleep() {
        assertTrue(sleep.asleep(at(23, 30), utc))
        assertTrue(sleep.asleep(at(3), utc))
        assertFalse(sleep.asleep(at(7), utc))
        assertFalse(sleep.asleep(at(22, 59), utc))
        assertFalse(SleepWindow(600, 600).asleep(at(3), utc))
        assertEquals(at(7, 0, 15), sleep.nextAwake(at(23, 30), utc))
        assertEquals(at(19, 44), sleep.nextAwake(at(19, 44), utc))
    }

    @Test fun keepsOnlyUpgradesThatRunThroughTheNightAndEndAwake() {
        // Slot free 7:44 pm. Wake is 7:00 am next day (11 h 16 m later).
        val plan = Bedtime.plan(data, export(mapOf(1 to listOf(1), 2 to listOf(1))), PlanSlot.BUILDER, at(19, 44), sleep, utc)!!
        // Building 1 -> 2 takes 12 h (done 7:44 am) and hero 1 -> 2 takes 16 h (done 11:44 am): both in.
        val keys = plan.items.map { it.id to it.level }
        assertTrue((1 to 2) in keys)
        assertTrue((2 to 2) in keys)
        assertEquals(at(7, 44, 15), plan.items.first().finishAt)
        assertEquals(at(7, 0, 15), plan.wakeAt)
    }

    @Test fun dropsUpgradesThatWouldFinishWhileAsleep() {
        // Level 3 -> 4 takes 100 h from 7:44 pm: ends 11:44 pm four days on, asleep. Level 2 -> 3 (14 h) ends 9:44 am.
        val plan = Bedtime.plan(data, export(mapOf(1 to listOf(2))), PlanSlot.BUILDER, at(19, 44), sleep, utc)!!
        // (The hero and the lab item are not owned, so they show up as things to build or unlock: look at item 1 only.)
        assertEquals(listOf(3), plan.items.filter { it.id == 1 }.map { it.level })
        val long = Bedtime.plan(data, export(mapOf(1 to listOf(3))), PlanSlot.BUILDER, at(19, 44), sleep, utc)!!
        assertTrue(long.items.none { it.id == 1 })
    }

    @Test fun anUpgradeAlreadyRunningIsNotOffered() {
        // The export lists the building at level 2 because it is being upgraded to 2 (job target level 2).
        val job = Job(JobCategory.BUILDER, JobSource.BUILDING, 1, 1, 100, false)
        val plan = Bedtime.plan(data, export(mapOf(1 to listOf(2)), listOf(job)), PlanSlot.BUILDER, at(19, 44), sleep, utc)!!
        assertTrue(plan.items.none { it.id == 1 })
    }

    @Test fun slotsOnlyListTheirOwnKind() {
        val e = export(mapOf(1 to listOf(1), 3 to listOf(1)))
        assertTrue(Bedtime.plan(data, e, PlanSlot.LAB, at(19, 44), sleep, utc)!!.items.all { it.id == 3 })
        assertTrue(Bedtime.plan(data, e, PlanSlot.PET, at(19, 44), sleep, utc)!!.items.isEmpty())
    }

    @Test fun aSlotThatFreesWhileYouSleepStartsInTheMorning() {
        // Free at 2 am: starts 7 am, so 12 h is done 7 pm (awake) but the next sleep starts at 11 pm and the wake is next morning: not enough.
        val plan = Bedtime.plan(data, export(mapOf(1 to listOf(1))), PlanSlot.BUILDER, at(2, 0), sleep, utc)!!
        assertEquals(at(7, 0), plan.startAt)
        assertTrue(plan.items.isEmpty())
    }

    @Test fun durationLabelIsShort() {
        assertEquals("12h", Bedtime.durationLabel(12 * hour))
        assertEquals("14h 30m", Bedtime.durationLabel(14 * hour + 1800))
        assertEquals("2d 4h", Bedtime.durationLabel(52 * hour))
        assertEquals("2d", Bedtime.durationLabel(48 * hour))
    }

    // Two defenses (level 2 steps take 12 h) and an army building, paid in Gold, Elixir and Dark Elixir.
    private val mixed = MaxData.fromJson(
        """{"maxTh":2,"items":{
          "10":{"k":"b","c":"d","n":null,"l":[[43200,100,0,1],[43200,900,0,1]]},
          "11":{"k":"b","c":"a","n":null,"l":[[43200,500,1,1],[43200,300,1,1]]},
          "12":{"k":"b","c":"r","n":null,"l":[[43200,50,2,1],[43200,70,2,1]]},
          "13":{"k":"b","c":"p","n":null,"l":[[43200,40,3,1],[43200,60,3,1]]}
        }}""",
    )

    private fun ids(filter: PlanFilter) =
        Bedtime.plan(mixed, export(mapOf(10 to listOf(1), 11 to listOf(1), 12 to listOf(1))), PlanSlot.BUILDER, at(22), sleep, utc, filter = filter)!!.items.map { it.id }

    @Test fun filtersByGroupResourceAndNew() {
        assertEquals(setOf(10, 11, 12, 13), ids(PlanFilter()).toSet())
        assertEquals(listOf(10), ids(PlanFilter(categories = setOf('d'))))
        assertEquals(setOf(10, 13), ids(PlanFilter(categories = setOf('d', 'p'))).toSet())
        assertEquals(setOf(12), ids(PlanFilter(resources = setOf(2))).toSet())
        // Gold or Elixir (resource 3) matches both Gold and Elixir
        assertEquals(setOf(10, 13), ids(PlanFilter(resources = setOf(0))).toSet())
        assertEquals(listOf(13), ids(PlanFilter(onlyNew = true)))
    }

    @Test fun sortsByCost() {
        assertEquals(listOf(10, 11, 12, 13), ids(PlanFilter(sort = PlanSort.COST_HIGH)))
        assertEquals(listOf(13, 12, 11, 10), ids(PlanFilter(sort = PlanSort.COST_LOW)))
    }

    // Builder Base items: 1000034 Builder Hall, 50 BB Building ('B'), 51 BB Machine ('M'), 52 Star Lab Troop ('S', lvl 1 unowned vs owned).
    private val bbData = MaxData.fromJson(
        """{"maxTh":3,"items":{
          "1000034":{"k":"B","n":null,"l":[[0,0,4,1]]},
          "50":{"k":"B","c":"d","n":null,"l":[[43200,100,4,1],[43200,200,4,2],[43200,300,4,3]]},
          "51":{"k":"M","c":"a","n":null,"l":[[43200,50,5,1],[43200,80,5,2]]},
          "52":{"k":"S","c":"a","n":null,"l":[[0,0,5,1],[43200,150,5,2],[43200,250,5,3]]},
          "53":{"k":"S","c":"a","n":null,"l":[[0,0,5,1],[43200,90,5,1]]}
        }}""",
    )

    @Test fun builderBaseUsesTheBuilderHallLevelAndOnlyOwnedTroops() {
        // BH level 2: item 50 can reach level 2 (needs BH 2, not BH 3); item 52 (owned lvl 1) can reach lvl 2; item 53 (unowned) is omitted for S/M.
        val e = export(mapOf(GameIds.BUILDER_HALL to listOf(2), 50 to listOf(1), 52 to listOf(1)))
        val bbPlan = Bedtime.plan(bbData, e, PlanSlot.BB_BUILDER, at(19, 44), sleep, utc)!!
        assertEquals(listOf(50 to 2), bbPlan.items.map { it.id to it.level })

        val starPlan = Bedtime.plan(bbData, e, PlanSlot.STAR_LAB, at(19, 44), sleep, utc)!!
        assertEquals(listOf(52 to 2), starPlan.items.map { it.id to it.level })
    }

    @Test fun homeSlotsIgnoreBuilderBaseItemsAndTheOtherWayAround() {
        val both = MaxData(
            maxTownHall = 3,
            items = data.items + bbData.items,
        )
        val e = export(mapOf(GameIds.BUILDER_HALL to listOf(2), 1 to listOf(1), 50 to listOf(1), 52 to listOf(1)))
        val homeIds = Bedtime.plan(both, e, PlanSlot.BUILDER, at(19, 44), sleep, utc)!!.items.map { it.id }.toSet()
        assertFalse(50 in homeIds || 51 in homeIds || 52 in homeIds)
        val bbIds = Bedtime.plan(both, e, PlanSlot.BB_BUILDER, at(19, 44), sleep, utc)!!.items.map { it.id }.toSet()
        assertTrue(bbIds.all { it >= 50 })
    }

    @Test fun aBuilderHallBeingUpgradedCountsAtItsCurrentLevel() {
        val bhJob = Job(JobCategory.BB_BUILDER, JobSource.BUILDING, GameIds.BUILDER_HALL, 1, 100, false)
        val e = export(mapOf(GameIds.BUILDER_HALL to listOf(2)), listOf(bhJob))
        assertEquals(1, Bedtime.builderHall(e))
    }

    @Test fun builderGoldAndElixirMatchTheGoldAndElixirFilters() {
        val e = export(mapOf(GameIds.BUILDER_HALL to listOf(2), 50 to listOf(1), 51 to listOf(1)))
        val goldIds = Bedtime.plan(bbData, e, PlanSlot.BB_BUILDER, at(19, 44), sleep, utc, filter = PlanFilter(resources = setOf(0)))!!.items.map { it.id }
        assertEquals(listOf(50), goldIds)
        val elixirIds = Bedtime.plan(bbData, e, PlanSlot.BB_BUILDER, at(19, 44), sleep, utc, filter = PlanFilter(resources = setOf(1)))!!.items.map { it.id }
        assertEquals(listOf(51), elixirIds)
    }

    @Test fun goldPassReducesBuilderAndLabButNotPetsOrBuilderBase() {
        val gpData = MaxData.fromJson(
            """{"maxTh":2,"items":{
              "1":{"k":"b","n":null,"l":[[54000,1000,0,1]]},
              "3":{"k":"l","n":null,"l":[[0,0,1,1],[54000,1000,1,1]]},
              "4":{"k":"p","n":null,"l":[[54000,1000,2,1]]}
            }}""",
        )
        val gp = GoldPassReduction(builderPercent = 20, researchPercent = 20)
        val home = export(mapOf(3 to listOf(1)))

        val bItem = Bedtime.plan(gpData, home, PlanSlot.BUILDER, at(19, 44), sleep, utc, goldPass = gp)!!.items.single { it.id == 1 }
        assertEquals(43_200L, bItem.seconds)
        assertEquals(800L, bItem.cost)

        val lItem = Bedtime.plan(gpData, home, PlanSlot.LAB, at(19, 44), sleep, utc, goldPass = gp)!!.items.single { it.id == 3 }
        assertEquals(43_200L, lItem.seconds)
        assertEquals(800L, lItem.cost)

        val pItem = Bedtime.plan(gpData, home, PlanSlot.PET, at(19, 44), sleep, utc, goldPass = gp)!!.items.single { it.id == 4 }
        assertEquals(54_000L, pItem.seconds)
        assertEquals(1000L, pItem.cost)

        val bbExport = export(mapOf(GameIds.BUILDER_HALL to listOf(2), 50 to listOf(1)))
        val bbItem = Bedtime.plan(bbData, bbExport, PlanSlot.BB_BUILDER, at(19, 44), sleep, utc, goldPass = gp)!!.items.single { it.id == 50 }
        assertEquals(43_200L, bbItem.seconds)
        assertEquals(200L, bbItem.cost)
    }
}
