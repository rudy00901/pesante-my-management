package com.pesante.training.domain

import kotlin.math.floor
import kotlin.math.roundToLong

// 3대 기록 · 훈련 계산 (안드로이드에 의존하지 않는 순수 Kotlin → 단위 테스트)
// 1RM 환산은 PESANTE 회원 관리와 같은 공식: Wmax = W0 × (1 + 0.025 × n)
//   - n회 들 수 있는 무게 W0 = 1RM ÷ (1 + 0.025 × n), 2.5kg 단위로 내림 (n회를 해낼 수 있도록)
//   - 1회는 그 무게 그대로 1RM

enum class Lift(val key: String, val label: String, val short: String) {
    SQUAT("squat", "스쿼트", "스쿼트"),
    BENCH("bench", "벤치프레스", "벤치"),
    DEADLIFT("deadlift", "데드리프트", "데드");

    companion object {
        fun of(key: String?): Lift? = entries.firstOrNull { it.key == key }
    }
}

/** 3대 측정 기록 한 줄 (날짜는 YYYY-MM-DD) */
data class LiftRecordData(
    val id: Long,
    val date: String,
    val squat: Double? = null,
    val bench: Double? = null,
    val deadlift: Double? = null,
    val bodyweight: Double? = null,
    val memo: String? = null,
) {
    fun value(l: Lift): Double? = when (l) {
        Lift.SQUAT -> squat
        Lift.BENCH -> bench
        Lift.DEADLIFT -> deadlift
    }
}

data class SetData(val kg: Double? = null, val reps: Int? = null, val rpe: Double? = null) {
    val isEmpty get() = kg == null && reps == null
}

data class ItemData(val name: String, val lift: Lift? = null, val sets: List<SetData> = emptyList(), val note: String? = null)

data class WorkoutData(
    val id: Long,
    val date: String,
    val title: String? = null,
    val comment: String? = null,
    val items: List<ItemData> = emptyList(),
)

fun round1(v: Double): Double = (v * 10).roundToLong() / 10.0
fun floorTo(v: Double, step: Double = 2.5): Double = floor(v / step + 1e-9) * step

/** 세트(무게 × 횟수)로 추정한 1RM. 1회면 그 무게 그대로 */
fun e1rm(kg: Double?, reps: Int?): Double? {
    if (kg == null || reps == null || kg <= 0 || reps <= 0) return null
    return if (reps == 1) kg else round1(kg * (1 + 0.025 * reps))
}

/** 1RM 기준으로 n회 들 수 있는 무게 (2.5kg 단위 내림) */
fun repWeight(oneRm: Double?, reps: Int): Double? {
    if (oneRm == null || oneRm <= 0) return null
    if (reps <= 1) return oneRm
    return floorTo(oneRm / (1 + 0.025 * reps))
}

fun totalOf(r: LiftRecordData): Double? {
    val s = r.squat ?: return null
    val b = r.bench ?: return null
    val d = r.deadlift ?: return null
    return round1(s + b + d)
}

data class LiftStat(
    val best: Double? = null,
    val bestDate: String? = null,
    val latest: Double? = null,
    val latestDate: String? = null,
    val prev: Double? = null,
) {
    /** 지난 측정 대비 변화 (최신 - 직전) */
    val delta: Double? get() = if (latest != null && prev != null) round1(latest - prev) else null
}

data class Summary(val lifts: Map<Lift, LiftStat>, val bodyweight: Double?, val total: Double?) {
    operator fun get(l: Lift): LiftStat = lifts.getValue(l)
    val bodyweightRatio: Double? get() = if (total != null && bodyweight != null && bodyweight > 0) total / bodyweight else null
}

/** 3대 측정 기록 요약 (records: 날짜 오름차순). 3대 합계 = 종목별 최고 기록의 합 */
fun liftSummary(records: List<LiftRecordData>): Summary {
    val lifts = Lift.entries.associateWith { l ->
        val vals = records.filter { it.value(l) != null }
        var best: Double? = null
        var bestDate: String? = null
        for (r in vals) {
            val v = r.value(l)!!
            if (best == null || v > best) { best = v; bestDate = r.date }
        }
        LiftStat(
            best = best, bestDate = bestDate,
            latest = vals.lastOrNull()?.value(l), latestDate = vals.lastOrNull()?.date,
            prev = vals.getOrNull(vals.size - 2)?.value(l),
        )
    }
    val bw = records.lastOrNull { it.bodyweight != null }?.bodyweight
    val total = if (lifts.values.all { it.best != null }) round1(lifts.values.sumOf { it.best!! }) else null
    return Summary(lifts, bw, total)
}

/** 각 측정 기록이 그 종목의 이전 최고를 넘었는지 (첫 기록은 비교 대상이 없어 PR 아님) → (기록 id, 종목) 집합 */
fun prMarks(records: List<LiftRecordData>): Set<Pair<Long, Lift>> {
    val marks = mutableSetOf<Pair<Long, Lift>>()
    for (l in Lift.entries) {
        var best: Double? = null
        for (r in records) {
            val v = r.value(l) ?: continue
            if (best != null && v > best) marks += r.id to l
            if (best == null || v > best) best = v
        }
    }
    return marks
}

data class WorkoutStats(val exercises: Int, val sets: Int, val volume: Double)

/** 훈련 한 번의 요약: 종목 수, 세트 수, 볼륨(무게 × 횟수 합) */
fun workoutStats(w: WorkoutData): WorkoutStats {
    var sets = 0
    var volume = 0.0
    for (it in w.items) for (s in it.sets) {
        sets++
        if (s.kg != null && s.reps != null) volume += s.kg * s.reps
    }
    return WorkoutStats(w.items.size, sets, round1(volume))
}

data class E1rmSource(val value: Double, val kg: Double, val reps: Int, val date: String, val workoutId: Long)

/** 훈련 일지에서 3대 종목의 최고 추정 1RM */
fun bestE1rmFromWorkouts(workouts: List<WorkoutData>): Map<Lift, E1rmSource?> {
    val out = Lift.entries.associateWith<Lift, E1rmSource?> { null }.toMutableMap()
    for (w in workouts) for (it in w.items) {
        val l = it.lift ?: continue
        for (s in it.sets) {
            val v = e1rm(s.kg, s.reps) ?: continue
            val cur = out[l]
            if (cur == null || v > cur.value) out[l] = E1rmSource(v, s.kg!!, s.reps!!, w.date, w.id)
        }
    }
    return out
}

/** 한 종목의 세트 중 가장 높은 추정 1RM (3대로 집계하는 종목만) */
fun itemBestE1rm(item: ItemData): Double? =
    if (item.lift == null) null else item.sets.mapNotNull { e1rm(it.kg, it.reps) }.maxOrNull()

/** 훈련에서 3대 종목 1회 성공 무게가 지금 최고 기록을 넘은 것 (3대 기록에 추가할지 물어볼 때) */
fun newSinglePrs(w: WorkoutData, summary: Summary): List<Pair<Lift, Double>> = Lift.entries.mapNotNull { l ->
    val top = w.items.filter { it.lift == l }.flatMap { it.sets }.filter { it.reps == 1 && it.kg != null }.maxOfOrNull { it.kg!! }
        ?: return@mapNotNull null
    val best = summary[l].best
    if (best == null || top > best) l to top else null
}

/** 숫자 표시: 정수면 소수점 없이, 아니면 소수 첫째 자리 */
fun fmtNum(v: Double?): String {
    if (v == null) return "–"
    val r = round1(v)
    return if (r == floor(r)) r.toLong().toString() else String.format(java.util.Locale.US, "%.1f", r)
}

fun fmtKg(v: Double?): String = if (v == null) "–" else "${fmtNum(v)}kg"

fun fmtVolume(v: Double): String = when {
    v <= 0 -> "–"
    v >= 1000 -> String.format(java.util.Locale.US, "%.1ft", v / 1000)
    else -> "${v.roundToLong()}kg"
}
