package com.pesante.training.data

import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.WorkoutData
import com.pesante.training.domain.checkRecord
import com.pesante.training.domain.checkWorkout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString

/**
 * 기록은 PC 서버에 저장. 화면은 마지막으로 받아 온 목록을 보여 주고, 저장·삭제할 때마다 다시 받아 옴.
 * 입력 검사는 휴대폰에서 먼저 하고(빠른 안내), 서버도 한 번 더 함.
 */
class Repository(val api: ServerApi) {
    private val _records = MutableStateFlow<List<LiftRecordData>?>(null)
    private val _workouts = MutableStateFlow<List<WorkoutData>?>(null)
    /** 날짜 오름차순 */
    val records: StateFlow<List<LiftRecordData>?> = _records
    /** 날짜 내림차순 (최근 먼저) */
    val workouts: StateFlow<List<WorkoutData>?> = _workouts

    suspend fun status(): AuthStatus = json.decodeFromString(api.call("GET", "/api/auth/status"))

    suspend fun login(password: String, setup: Boolean) {
        api.call("POST", if (setup) "/api/auth/setup" else "/api/auth/login", json.encodeToString(PasswordReq(password)))
    }

    suspend fun logout() {
        runCatching { api.call("POST", "/api/auth/logout") }
        api.clearLogin()
        _records.value = null
        _workouts.value = null
    }

    suspend fun refresh() {
        val r = json.decodeFromString<RecordsRes>(api.call("GET", "/api/records")).records.map { it.toData() }
        val w = json.decodeFromString<WorkoutsRes>(api.call("GET", "/api/workouts?limit=10000")).workouts.map { it.toData() }
        _records.value = r
        _workouts.value = w
    }

    /** 추가: 같은 날짜 기록이 있으면 서버가 입력한 칸만 합침. 돌려주는 값: 합쳤는지 */
    suspend fun addRecord(r: LiftRecordData): Boolean {
        val res = json.decodeFromString<RecordRes>(api.call("POST", "/api/records", json.encodeToString(checkRecord(r).toDto())))
        refresh()
        return res.merged
    }

    /** 수정: 보낸 값으로 통째로 바꿈. 이미 기록이 있는 다른 날짜로는 옮길 수 없음 (서버가 거절) */
    suspend fun updateRecord(r: LiftRecordData) {
        api.call("PUT", "/api/records/${r.id}", json.encodeToString(checkRecord(r).toDto()))
        refresh()
    }

    suspend fun deleteRecord(id: Long) {
        api.call("DELETE", "/api/records/$id")
        refresh()
    }

    suspend fun workout(id: Long): WorkoutData? =
        _workouts.value?.firstOrNull { it.id == id }
            ?: json.decodeFromString<WorkoutRes>(api.call("GET", "/api/workouts/$id")).workout.toData()

    /** 저장 (id가 0이면 새로). 돌려주는 값: 저장된 기록 */
    suspend fun saveWorkout(w: WorkoutData): WorkoutData {
        val body = json.encodeToString(checkWorkout(w).toDto())
        val text = if (w.id == 0L) api.call("POST", "/api/workouts", body) else api.call("PUT", "/api/workouts/${w.id}", body)
        val saved = json.decodeFromString<WorkoutRes>(text).workout.toData()
        refresh()
        return saved
    }

    suspend fun deleteWorkout(id: Long) {
        api.call("DELETE", "/api/workouts/$id")
        refresh()
    }

    // ── 백업 (JSON 파일, 서버의 백업 형식 그대로)
    suspend fun exportJson(): String = api.call("GET", "/api/export")

    fun parseBackup(text: String): BackupFile {
        val f = try { json.decodeFromString<BackupFile>(text) } catch (e: Exception) {
            throw com.pesante.training.domain.ValidationException("백업 파일을 읽을 수 없습니다.")
        }
        if (f.app != BACKUP_APP) throw com.pesante.training.domain.ValidationException("이 앱에서 내보낸 백업 파일이 아닙니다.")
        return f
    }

    /** 서버의 기록을 모두 지우고 백업 파일 내용으로 바꿈 (서버가 검사, 하나라도 잘못되면 아무것도 안 바뀜) */
    suspend fun importBackup(text: String) {
        api.call("POST", "/api/import", text)
        refresh()
    }
}
