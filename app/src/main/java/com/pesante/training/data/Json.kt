package com.pesante.training.data

import com.pesante.training.domain.ItemData
import com.pesante.training.domain.Lift
import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.SetData
import com.pesante.training.domain.WorkoutData
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// 훈련 종목 JSON과 백업 파일 형식 (웹 버전 백업 파일과 같은 형식이라 서로 옮길 수 있음)

@Serializable
data class SetDto(val kg: Double? = null, val reps: Int? = null, val rpe: Double? = null)

@Serializable
data class ItemDto(val name: String, val lift: String? = null, val sets: List<SetDto> = emptyList(), val note: String? = null)

@Serializable
data class RecordDto(
    @SerialName("measured_on") val date: String,
    val squat: Double? = null,
    val bench: Double? = null,
    val deadlift: Double? = null,
    val bodyweight: Double? = null,
    val memo: String? = null,
)

@Serializable
data class WorkoutDto(
    val date: String,
    val title: String? = null,
    val comment: String? = null,
    val items: List<ItemDto> = emptyList(),
)

@Serializable
data class BackupFile(
    val app: String = BACKUP_APP,
    val version: Int = 1,
    @SerialName("exported_at") val exportedAt: String = "",
    val records: List<RecordDto> = emptyList(),
    val workouts: List<WorkoutDto> = emptyList(),
)

const val BACKUP_APP = "pesante-my-management"

val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
    prettyPrint = false
}

fun ItemData.toDto() = ItemDto(name, lift?.key, sets.map { SetDto(it.kg, it.reps, it.rpe) }, note)
fun ItemDto.toData() = ItemData(name, Lift.of(lift), sets.map { SetData(it.kg, it.reps, it.rpe) }, note)

fun encodeItems(items: List<ItemData>): String = json.encodeToString(items.map { it.toDto() })
fun decodeItems(s: String): List<ItemData> =
    runCatching { json.decodeFromString<List<ItemDto>>(s) }.getOrDefault(emptyList()).map { it.toData() }

fun LiftRecordEntity.toData() = LiftRecordData(id, date, squat, bench, deadlift, bodyweight, memo)
fun WorkoutEntity.toData() = WorkoutData(id, date, title, comment, decodeItems(itemsJson))
