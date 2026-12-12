package com.pesante.training.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TrainingDao {
    // 3대 측정 기록
    @Query("SELECT * FROM records ORDER BY date, id")
    fun records(): Flow<List<LiftRecordEntity>>

    @Query("SELECT * FROM records ORDER BY date, id")
    suspend fun allRecords(): List<LiftRecordEntity>

    @Query("SELECT * FROM records WHERE date = :date LIMIT 1")
    suspend fun recordOn(date: String): LiftRecordEntity?

    @Insert
    suspend fun insertRecord(r: LiftRecordEntity): Long

    @Update
    suspend fun updateRecord(r: LiftRecordEntity)

    @Query("DELETE FROM records WHERE id = :id")
    suspend fun deleteRecord(id: Long)

    // 훈련 일지
    @Query("SELECT * FROM workouts ORDER BY date DESC, id DESC")
    fun workouts(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts ORDER BY date, id")
    suspend fun allWorkouts(): List<WorkoutEntity>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun workout(id: Long): WorkoutEntity?

    @Insert
    suspend fun insertWorkout(w: WorkoutEntity): Long

    @Update
    suspend fun updateWorkout(w: WorkoutEntity)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkout(id: Long)

    @Query("DELETE FROM records")
    suspend fun clearRecords()

    @Query("DELETE FROM workouts")
    suspend fun clearWorkouts()

    /** 백업 되돌리기: 모두 지우고 한 번에 넣음 (중간에 실패하면 아무것도 바뀌지 않음) */
    @Transaction
    suspend fun replaceAll(records: List<LiftRecordEntity>, workouts: List<WorkoutEntity>) {
        clearRecords()
        clearWorkouts()
        records.forEach { insertRecord(it) }
        workouts.forEach { insertWorkout(it) }
    }
}
