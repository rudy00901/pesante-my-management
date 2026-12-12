package com.pesante.training.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    private val records = listOf(
        LiftRecordData(1, "2026-10-01", squat = 100.0, bench = 70.0, deadlift = 130.0, bodyweight = 75.0),
        LiftRecordData(2, "2026-11-01", squat = 110.0, bench = 70.0, deadlift = null, bodyweight = 76.0),
        LiftRecordData(3, "2026-12-01", squat = 105.0, bench = 75.0, deadlift = 140.0),
    )

    private val workouts = listOf(
        WorkoutData(
            1, "2026-12-02", items = listOf(
                ItemData("스쿼트", Lift.SQUAT, listOf(SetData(100.0, 5), SetData(100.0, 5))),
                ItemData("레그프레스", null, listOf(SetData(200.0, 10), SetData(null, 12))),
            ),
        ),
        WorkoutData(
            2, "2026-12-05", items = listOf(
                ItemData("로우바 스쿼트", Lift.SQUAT, listOf(SetData(115.0, 1))),
                ItemData("벤치프레스", Lift.BENCH, listOf(SetData(80.0, 3))),
            ),
        ),
    )

    @Test fun e1rm_oneRepIsWeight_nRepsLinear() {
        assertEquals(100.0, e1rm(100.0, 1)!!, 0.0)
        assertEquals(112.5, e1rm(100.0, 5)!!, 0.0)
        assertEquals(125.0, e1rm(100.0, 10)!!, 0.0)
        assertNull(e1rm(null, 5))
        assertNull(e1rm(100.0, 0))
    }

    @Test fun repWeight_matchesPesanteExamples() {
        // PESANTE 회원 관리 README 예시: PR 120kg → 5회 105 · 10회 95 · 15회 85
        assertEquals(120.0, repWeight(120.0, 1)!!, 0.0)
        assertEquals(105.0, repWeight(120.0, 5)!!, 0.0)
        assertEquals(95.0, repWeight(120.0, 10)!!, 0.0)
        assertEquals(85.0, repWeight(120.0, 15)!!, 0.0)
        assertNull(repWeight(null, 5))
    }

    @Test fun summary_bestLatestPrevAndTotal() {
        val s = liftSummary(records)
        assertEquals(LiftStat(110.0, "2026-11-01", 105.0, "2026-12-01", 110.0), s[Lift.SQUAT])
        assertEquals(-5.0, s[Lift.SQUAT].delta!!, 0.0)
        assertEquals(130.0, s[Lift.DEADLIFT].prev!!, 0.0)
        assertEquals(110.0 + 75.0 + 140.0, s.total!!, 0.0)
        assertEquals(76.0, s.bodyweight!!, 0.0)
        assertNull(liftSummary(emptyList()).total)
    }

    @Test fun prMarks_onlyWhenBeatingPreviousBest() {
        assertEquals(setOf(2L to Lift.SQUAT, 3L to Lift.BENCH, 3L to Lift.DEADLIFT), prMarks(records))
    }

    @Test fun workoutStats_countsSetsAndVolume() {
        assertEquals(WorkoutStats(2, 4, 100.0 * 5 * 2 + 200.0 * 10), workoutStats(workouts[0]))
    }

    @Test fun bestE1rm_fromWorkouts() {
        val e = bestE1rmFromWorkouts(workouts)
        assertEquals(115.0, e[Lift.SQUAT]!!.value, 0.0) // 100×5 = 112.5 < 115×1
        assertEquals(2L, e[Lift.SQUAT]!!.workoutId)
        assertEquals(86.0, e[Lift.BENCH]!!.value, 0.0) // 80 × 1.075
        assertNull(e[Lift.DEADLIFT])
    }

    @Test fun newSinglePrs_whenSingleBeatsBest() {
        val s = liftSummary(records)
        assertEquals(listOf(Lift.SQUAT to 115.0), newSinglePrs(workouts[1], s))
        assertEquals(emptyList<Pair<Lift, Double>>(), newSinglePrs(workouts[0], s))
        assertEquals(listOf(Lift.SQUAT to 115.0), newSinglePrs(workouts[1], liftSummary(emptyList())))
    }

    @Test fun formatting() {
        assertEquals("112.5", fmtNum(112.5))
        assertEquals("100", fmtNum(100.0))
        assertEquals("–", fmtNum(null))
        assertEquals("1.2t", fmtVolume(1234.0))
        assertEquals("240kg", fmtVolume(240.0))
    }
}

class ValidationTest {
    private val today = java.time.LocalDate.parse("2026-12-12")

    @Test fun record_rejectsBadValues() {
        fun bad(r: LiftRecordData) = try { checkRecord(r, today); false } catch (e: ValidationException) { true }
        assertTrue(bad(LiftRecordData(0, "2026-12-01", squat = 900.0)))
        assertTrue(bad(LiftRecordData(0, "2999-01-01", squat = 100.0)))
        assertTrue(bad(LiftRecordData(0, "2026-02-30", squat = 100.0)))
        assertTrue(bad(LiftRecordData(0, "2026-12-01")))
        assertEquals(112.5, checkRecord(LiftRecordData(0, "2026-12-01", squat = 112.54), today).squat!!, 0.0)
    }

    @Test fun record_mergeKeepsBlankFields() {
        val old = LiftRecordData(1, "2026-12-01", squat = 120.0, bench = 80.0)
        val m = mergeRecord(old, LiftRecordData(0, "2026-12-01", deadlift = 150.0))
        assertEquals(LiftRecordData(1, "2026-12-01", squat = 120.0, bench = 80.0, deadlift = 150.0), m)
    }

    @Test fun workout_dropsEmptySetsAndRequiresContent() {
        val w = checkWorkout(
            WorkoutData(0, "2026-12-03", title = "  ", items = listOf(
                ItemData(" 스쿼트 ", Lift.SQUAT, listOf(SetData(100.0, 5), SetData(null, null))),
            )), today,
        )
        assertEquals("스쿼트", w.items[0].name)
        assertEquals(1, w.items[0].sets.size)
        assertNull(w.title)
        val empty = try { checkWorkout(WorkoutData(0, "2026-12-03"), today); false } catch (e: ValidationException) { true }
        assertTrue(empty)
    }
}
