package com.pesante.training.domain

// 훈련 일지에서 고를 수 있는 기본 종목 (목록에 없는 종목은 이름을 직접 입력)
// lift: 3대 기록 추정 1RM에 함께 집계할 종목
data class Preset(val name: String, val lift: Lift? = null)
data class PresetGroup(val name: String, val items: List<Preset>)

val EXERCISE_GROUPS = listOf(
    PresetGroup("3대 운동", listOf(Preset("스쿼트", Lift.SQUAT), Preset("벤치프레스", Lift.BENCH), Preset("데드리프트", Lift.DEADLIFT))),
    PresetGroup(
        "3대 변형",
        listOf(
            Preset("로우바 스쿼트", Lift.SQUAT), Preset("하이바 스쿼트", Lift.SQUAT), Preset("퍼즈 스쿼트"), Preset("프론트 스쿼트"),
            Preset("퍼즈 벤치프레스"), Preset("클로즈그립 벤치프레스"), Preset("인클라인 벤치프레스"),
            Preset("스모 데드리프트", Lift.DEADLIFT), Preset("루마니안 데드리프트"), Preset("데피싯 데드리프트"),
        ),
    ),
    PresetGroup("하체", listOf("레그프레스", "런지", "불가리안 스플릿 스쿼트", "힙쓰러스트", "레그 익스텐션", "레그컬", "카프 레이즈").map { Preset(it) }),
    PresetGroup("상체 밀기", listOf("오버헤드 프레스", "덤벨 벤치프레스", "딥스", "덤벨 숄더프레스", "사이드 레터럴 레이즈", "푸시업").map { Preset(it) }),
    PresetGroup("상체 당기기", listOf("풀업", "바벨 로우", "덤벨 로우", "랫풀다운", "시티드 로우", "페이스풀").map { Preset(it) }),
    PresetGroup("팔 · 코어", listOf("바벨 컬", "덤벨 컬", "트라이셉스 익스텐션", "플랭크", "행잉 레그레이즈", "앱 롤아웃").map { Preset(it) }),
)

fun presetLift(name: String): Lift? = EXERCISE_GROUPS.flatMap { it.items }.firstOrNull { it.name == name }?.lift
