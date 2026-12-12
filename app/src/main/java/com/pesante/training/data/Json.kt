package com.pesante.training.data

import com.pesante.training.domain.ItemData
import com.pesante.training.domain.Lift
import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.SetData
import com.pesante.training.domain.WorkoutData
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// PC 서버(server/server.js) API의 JSON 형식

@Serializable
data class SetDto(val kg: Double? = null, val reps: Int? = null, val rpe: Double? = null)

@Serializable
data class ItemDto(val name: String, val lift: String? = null, val sets: List<SetDto> = emptyList(), val note: String? = null)

@Serializable
data class RecordDto(
    val id: Long = 0,
    @SerialName("measured_on") val date: String,
    val squat: Double? = null,
    val bench: Double? = null,
    val deadlift: Double? = null,
    val bodyweight: Double? = null,
    val memo: String? = null,
)

@Serializable
data class WorkoutDto(
    val id: Long = 0,
    val date: String,
    val title: String? = null,
    val comment: String? = null,
    val items: List<ItemDto> = emptyList(),
)

@Serializable data class RecordsRes(val records: List<RecordDto>)
@Serializable data class RecordRes(val record: RecordDto, val merged: Boolean = false)
@Serializable data class WorkoutsRes(val workouts: List<WorkoutDto>)
@Serializable data class WorkoutRes(val workout: WorkoutDto)
@Serializable data class AuthStatus(val hasPassword: Boolean, val loggedIn: Boolean)
@Serializable data class PasswordReq(val password: String)
@Serializable data class ErrorRes(val error: String? = null)

/** 백업 파일: 되돌리기 전에 개수를 보여 주려고 읽음 (내용 검사는 서버가 함) */
@Serializable
data class BackupFile(
    val app: String = "",
    val records: List<RecordDto> = emptyList(),
    val workouts: List<WorkoutDto> = emptyList(),
)

const val BACKUP_APP = "pesante-my-management"

val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = true
}

fun ItemData.toDto() = ItemDto(name, lift?.key, sets.map { SetDto(it.kg, it.reps, it.rpe) }, note)
fun ItemDto.toData() = ItemData(name, Lift.of(lift), sets.map { SetData(it.kg, it.reps, it.rpe) }, note)
fun RecordDto.toData() = LiftRecordData(id, date, squat, bench, deadlift, bodyweight, memo)
fun LiftRecordData.toDto() = RecordDto(id, date, squat, bench, deadlift, bodyweight, memo)
fun WorkoutDto.toData() = WorkoutData(id, date, title, comment, items.map { it.toData() })
fun WorkoutData.toDto() = WorkoutDto(id, date, title, comment, items.map { it.toDto() })
