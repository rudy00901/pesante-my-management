package com.pesante.training

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pesante.training.data.AppDatabase
import com.pesante.training.data.BackupFile
import com.pesante.training.data.Repository
import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.ValidationException
import com.pesante.training.domain.WorkoutData
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repository(AppDatabase.get(app).dao())

    /** 날짜 오름차순 */
    val records: StateFlow<List<LiftRecordData>?> = repo.records.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** 날짜 내림차순 (최근 먼저) */
    val workouts: StateFlow<List<WorkoutData>?> = repo.workouts.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 화면 아래 안내 문구 (스낵바) */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()
    fun say(msg: String) { _messages.trySend(msg) }

    /** 실행하고, 입력 오류면 안내 문구. 성공하면 onOk */
    fun <T> run(block: suspend () -> T, onOk: (T) -> Unit = {}) {
        viewModelScope.launch {
            try { onOk(block()) } catch (e: ValidationException) { say(e.message ?: "입력을 확인해 주세요.") } catch (e: Exception) {
                say("저장하지 못했습니다: ${e.message}")
            }
        }
    }

    fun parseBackup(text: String): BackupFile? = try { repo.parseBackup(text) } catch (e: ValidationException) { say(e.message!!); null }
}
