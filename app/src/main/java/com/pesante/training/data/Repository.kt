package com.pesante.training.data

import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.ValidationException
import com.pesante.training.domain.WorkoutData
import com.pesante.training.domain.checkRecord
import com.pesante.training.domain.checkWorkout
import com.pesante.training.domain.mergeRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import java.time.OffsetDateTime

class Repository(private val dao: TrainingDao) {
    val records: Flow<List<LiftRecordData>> = dao.records().map { l -> l.map { it.toData() } }
    val workouts: Flow<List<WorkoutData>> = dao.workouts().map { l -> l.map { it.toData() } }

    /** 추가: 같은 날짜 기록이 있으면 입력한 칸만 합침. 돌려주는 값: 합쳤는지 */
    suspend fun addRecord(r: LiftRecordData): Boolean {
        val c = checkRecord(r)
        val old = dao.recordOn(c.date)
        if (old != null) {
            val m = mergeRecord(old.toData(), c)
            dao.updateRecord(old.copy(squat = m.squat, bench = m.bench, deadlift = m.deadlift, bodyweight = m.bodyweight, memo = m.memo))
            return true
        }
        dao.insertRecord(LiftRecordEntity(date = c.date, squat = c.squat, bench = c.bench, deadlift = c.deadlift, bodyweight = c.bodyweight, memo = c.memo))
        return false
    }

    /** 수정: 보낸 값으로 통째로 바꿈. 이미 기록이 있는 다른 날짜로는 옮길 수 없음 */
    suspend fun updateRecord(r: LiftRecordData) {
        val c = checkRecord(r)
        val clash = dao.recordOn(c.date)
        if (clash != null && clash.id != r.id) throw ValidationException("그 날짜에는 이미 기록이 있습니다.")
        dao.updateRecord(LiftRecordEntity(r.id, c.date, c.squat, c.bench, c.deadlift, c.bodyweight, c.memo))
    }

    suspend fun deleteRecord(id: Long) = dao.deleteRecord(id)

    suspend fun workout(id: Long): WorkoutData? = dao.workout(id)?.toData()

    /** 저장 (id가 0이면 새로). 돌려주는 값: 저장된 기록 */
    suspend fun saveWorkout(w: WorkoutData): WorkoutData {
        val c = checkWorkout(w)
        val e = WorkoutEntity(c.id, c.date, c.title, c.comment, encodeItems(c.items), System.currentTimeMillis())
        return if (c.id == 0L) c.copy(id = dao.insertWorkout(e)) else { dao.updateWorkout(e); c }
    }

    suspend fun deleteWorkout(id: Long) = dao.deleteWorkout(id)

    // ── 백업 (JSON 파일, 웹 버전과 같은 형식)
    suspend fun exportJson(): String {
        val file = BackupFile(
            exportedAt = OffsetDateTime.now().toString(),
            records = dao.allRecords().map { RecordDto(it.date, it.squat, it.bench, it.deadlift, it.bodyweight, it.memo) },
            workouts = dao.allWorkouts().map { w -> WorkoutDto(w.date, w.title, w.comment, decodeItems(w.itemsJson).map { it.toDto() }) },
        )
        return json.encodeToString(file)
    }

    /** 백업 파일 읽기 (검사까지) → 바꿀 내용. 하나라도 잘못되면 예외 */
    fun parseBackup(text: String): BackupFile {
        val f = try { json.decodeFromString<BackupFile>(text) } catch (e: Exception) { throw ValidationException("백업 파일을 읽을 수 없습니다.") }
        if (f.app != BACKUP_APP) throw ValidationException("이 앱에서 내보낸 백업 파일이 아닙니다.")
        if (f.records.map { it.date }.toSet().size != f.records.size) throw ValidationException("백업 파일에 같은 날짜 기록이 두 번 들어 있습니다.")
        return f
    }

    /** 지금 기록을 모두 지우고 백업 파일 내용으로 바꿈 */
    suspend fun importBackup(f: BackupFile) {
        val records = f.records.map {
            val c = checkRecord(LiftRecordData(0, it.date, it.squat, it.bench, it.deadlift, it.bodyweight, it.memo))
            LiftRecordEntity(date = c.date, squat = c.squat, bench = c.bench, deadlift = c.deadlift, bodyweight = c.bodyweight, memo = c.memo)
        }
        val workouts = f.workouts.map { w ->
            val c = checkWorkout(WorkoutData(0, w.date, w.title, w.comment, w.items.map { it.toData() }))
            WorkoutEntity(date = c.date, title = c.title, comment = c.comment, itemsJson = encodeItems(c.items))
        }
        dao.replaceAll(records, workouts)
    }
}

