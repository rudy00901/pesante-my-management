package com.pesante.training.domain

import java.time.LocalDate
import java.time.format.DateTimeParseException

/** 입력이 잘못됐을 때: message는 화면에 그대로 보여 줌 */
class ValidationException(message: String) : Exception(message)

private fun fail(msg: String): Nothing = throw ValidationException(msg)

const val MAX_ITEMS = 30
const val MAX_SETS = 30

fun checkDate(d: String, today: LocalDate = LocalDate.now()): String {
    val date = try { LocalDate.parse(d) } catch (e: DateTimeParseException) { fail("날짜를 골라 주세요.") }
    if (date.isAfter(today)) fail("미래 날짜는 기록할 수 없습니다.")
    return date.toString()
}

fun checkNum(v: Double?, min: Double, max: Double, label: String): Double? {
    if (v == null) return null
    if (v.isNaN() || v < min || v > max) fail("${label}은(는) ${fmtNum(min)}~${fmtNum(max)} 사이로 입력해 주세요.")
    return round1(v)
}

private fun String?.clean(max: Int): String? = this?.trim()?.take(max)?.ifEmpty { null }

/** 3대 측정 기록 검사 → 저장할 값 (비운 칸은 null) */
fun checkRecord(r: LiftRecordData, today: LocalDate = LocalDate.now()): LiftRecordData {
    val out = r.copy(
        date = checkDate(r.date, today),
        squat = checkNum(r.squat, 0.0, 600.0, "스쿼트"),
        bench = checkNum(r.bench, 0.0, 600.0, "벤치프레스"),
        deadlift = checkNum(r.deadlift, 0.0, 600.0, "데드리프트"),
        bodyweight = checkNum(r.bodyweight, 20.0, 300.0, "체중"),
        memo = r.memo.clean(500),
    )
    if (out.squat == null && out.bench == null && out.deadlift == null && out.bodyweight == null && out.memo == null) {
        fail("기록을 하나 이상 입력해 주세요.")
    }
    return out
}

/** 같은 날짜 기록이 있으면 입력한 칸만 바꾸고 비운 칸은 그대로 (PESANTE 회원 관리와 같은 방식) */
fun mergeRecord(old: LiftRecordData, new: LiftRecordData) = old.copy(
    squat = new.squat ?: old.squat,
    bench = new.bench ?: old.bench,
    deadlift = new.deadlift ?: old.deadlift,
    bodyweight = new.bodyweight ?: old.bodyweight,
    memo = new.memo ?: old.memo,
)

/** 훈련 기록 검사 → 저장할 값 (빈 세트는 뺌) */
fun checkWorkout(w: WorkoutData, today: LocalDate = LocalDate.now()): WorkoutData {
    if (w.items.size > MAX_ITEMS) fail("종목은 한 번에 ${MAX_ITEMS}개까지 기록할 수 있습니다.")
    val items = w.items.map { it ->
        val name = it.name.clean(40) ?: fail("종목 이름을 입력해 주세요.")
        val sets = it.sets.take(MAX_SETS).map { s ->
            SetData(
                kg = checkNum(s.kg, 0.0, 600.0, "무게"),
                reps = s.reps?.also { r -> if (r < 0 || r > 1000) fail("횟수는 0~1000 사이로 입력해 주세요.") },
                rpe = checkNum(s.rpe, 1.0, 10.0, "RPE"),
            )
        }.filterNot { it.isEmpty }
        ItemData(name, it.lift, sets, it.note.clean(200))
    }
    val comment = w.comment.clean(2000)
    if (items.isEmpty() && comment == null) fail("종목을 하나 이상 추가하거나 메모를 입력해 주세요.")
    return w.copy(date = checkDate(w.date, today), title = w.title.clean(40), comment = comment, items = items)
}
