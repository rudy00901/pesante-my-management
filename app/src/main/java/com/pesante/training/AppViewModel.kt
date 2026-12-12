package com.pesante.training

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pesante.training.data.ApiException
import com.pesante.training.data.BackupFile
import com.pesante.training.data.OfflineException
import com.pesante.training.data.Repository
import com.pesante.training.data.ServerApi
import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.ValidationException
import com.pesante.training.domain.WorkoutData
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** 서버 연결 상태 */
sealed interface Conn {
    data object Checking : Conn
    /** 서버 주소가 없거나 바꾸는 중 */
    data object NeedServer : Conn
    /** 서버에 닿았고 로그인 필요 (hasPassword=false면 처음 비밀번호 정하기) */
    data class NeedLogin(val hasPassword: Boolean) : Conn
    data object Ready : Conn
    /** 서버에 닿지 않음 */
    data class Offline(val message: String) : Conn
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val api = ServerApi(app.getSharedPreferences("settings", Context.MODE_PRIVATE))
    val repo = Repository(api)

    val records: StateFlow<List<LiftRecordData>?> = repo.records
    val workouts: StateFlow<List<WorkoutData>?> = repo.workouts

    private val _conn = MutableStateFlow<Conn>(Conn.Checking)
    val conn: StateFlow<Conn> = _conn

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    /** 화면 아래 안내 문구 (스낵바) */
    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()
    fun say(msg: String) { _messages.trySend(msg) }

    init { check() }

    /** 서버 상태 확인 → 로그인돼 있으면 기록 받아 오기 */
    fun check() {
        if (api.baseUrl.isEmpty()) { _conn.value = Conn.NeedServer; return }
        viewModelScope.launch {
            if (_conn.value !is Conn.Ready) _conn.value = Conn.Checking
            try {
                val st = repo.status()
                if (!st.loggedIn) { _conn.value = Conn.NeedLogin(st.hasPassword); return@launch }
                repo.refresh()
                _conn.value = Conn.Ready
            } catch (e: OfflineException) {
                _conn.value = Conn.Offline(e.message ?: "서버에 연결할 수 없습니다.")
            } catch (e: ApiException) {
                _conn.value = if (e.status == 401) Conn.NeedLogin(true) else Conn.Offline(e.message ?: "서버 오류")
            } catch (e: Exception) {
                _conn.value = Conn.Offline("서버 응답을 읽지 못했습니다. 주소가 이 앱의 서버가 맞는지 확인해 주세요.")
            }
        }
    }

    /** 앱으로 돌아올 때 등: 다른 기기(PC 웹 화면)에서 바꾼 기록도 받아 옴. 실패해도 조용히 */
    fun refreshQuietly() {
        if (_conn.value is Conn.Checking) return
        if (_conn.value !is Conn.Ready) { check(); return }
        viewModelScope.launch { runCatching { repo.refresh() } }
    }

    fun setServer(url: String) {
        if (ServerApi.normalize(url).ifEmpty { ServerApi.DEFAULT_SERVER } != api.baseUrl) api.clearLogin()
        api.baseUrl = url
        check()
    }

    fun changeServer() { _conn.value = Conn.NeedServer }

    fun login(password: String, setup: Boolean) = run({ repo.login(password, setup) }) { check() }

    fun logout() = viewModelScope.launch {
        repo.logout()
        check()
    }

    /** 실행하고, 오류면 안내 문구. 성공하면 onOk. 로그인이 풀렸으면 로그인 화면으로 */
    fun <T> run(block: suspend () -> T, onOk: (T) -> Unit = {}) {
        viewModelScope.launch {
            _busy.value = true
            try {
                onOk(block())
            } catch (e: ValidationException) {
                say(e.message ?: "입력을 확인해 주세요.")
            } catch (e: ApiException) {
                if (e.status == 401 && _conn.value is Conn.Ready) { say("다시 로그인해 주세요."); check() } else say(e.message ?: "서버 오류")
            } catch (e: OfflineException) {
                say(e.message ?: "서버에 연결할 수 없습니다.")
            } catch (e: Exception) {
                say("처리하지 못했습니다: ${e.message}")
            } finally {
                _busy.value = false
            }
        }
    }

    fun parseBackup(text: String): BackupFile? = try { repo.parseBackup(text) } catch (e: ValidationException) { say(e.message!!); null }
}
