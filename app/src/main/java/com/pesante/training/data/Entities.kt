package com.pesante.training.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 3대 측정 기록. 같은 날짜 기록은 한 줄 (입력한 칸만 합침) */
@Entity(tableName = "records", indices = [Index(value = ["date"], unique = true)])
data class LiftRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val squat: Double? = null,
    val bench: Double? = null,
    val deadlift: Double? = null,
    val bodyweight: Double? = null,
    val memo: String? = null,
)

/** 훈련 일지 하루치. items = [{ name, lift, sets:[{kg,reps,rpe}], note }] JSON */
@Entity(tableName = "workouts", indices = [Index(value = ["date"])])
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: String,
    val title: String? = null,
    val comment: String? = null,
    @ColumnInfo(name = "items_json") val itemsJson: String = "[]",
    @ColumnInfo(name = "updated_at") val updatedAt: Long = System.currentTimeMillis(),
)
