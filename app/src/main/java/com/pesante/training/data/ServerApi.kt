package com.pesante.training.data

import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** 서버가 거절한 요청 (message는 서버가 보낸 한국어 안내) */
class ApiException(val status: Int, message: String) : Exception(message)

/** 서버에 닿지 않음 (주소가 틀렸거나 PC가 꺼짐, 와이파이 끊김 등) */
class OfflineException(message: String) : Exception(message)

/**
 * PC 서버와 통신. 로그인 쿠키(sid)는 휴대폰에 저장해 두고 요청마다 보냄.
 * 주소 예: http://192.168.0.10:3100  또는 Tailscale https 주소
 */
class ServerApi(private val prefs: SharedPreferences) {
    var baseUrl: String
        get() = prefs.getString("server_url", "") ?: ""
        set(v) { prefs.edit().putString("server_url", normalize(v)).apply() }

    private var cookie: String?
        get() = prefs.getString("cookie", null)
        set(v) { prefs.edit().putString("cookie", v).apply() }

    fun clearLogin() { cookie = null }

    suspend fun call(method: String, path: String, body: String? = null): String = withContext(Dispatchers.IO) {
        val base = baseUrl
        if (base.isEmpty()) throw OfflineException("서버 주소를 입력해 주세요.")
        val conn = try {
            (URL(base + path).openConnection() as HttpURLConnection)
        } catch (e: Exception) { throw OfflineException("서버 주소가 올바르지 않습니다.") }
        try {
            conn.requestMethod = method
            conn.connectTimeout = 8000
            conn.readTimeout = 20000
            conn.setRequestProperty("Accept", "application/json")
            cookie?.let { conn.setRequestProperty("Cookie", it) }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val status = conn.responseCode
            conn.headerFields["Set-Cookie"]?.firstOrNull { it.startsWith("sid=") }?.let { c ->
                val v = c.substringBefore(';')
                cookie = if (v == "sid=") null else v
            }
            val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            if (status !in 200..299) {
                val msg = runCatching { json.decodeFromString<ErrorRes>(text).error }.getOrNull()
                throw ApiException(status, msg ?: "서버 오류가 발생했습니다. ($status)")
            }
            text
        } catch (e: IOException) {
            throw OfflineException("서버에 연결할 수 없습니다. PC 서버가 켜져 있는지, 같은 와이파이인지 확인해 주세요.")
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        /** '192.168.0.10:3100' → 'http://192.168.0.10:3100' (끝의 / 제거) */
        fun normalize(v: String): String {
            val s = v.trim().trimEnd('/')
            if (s.isEmpty()) return ""
            return if (s.startsWith("http://") || s.startsWith("https://")) s else "http://$s"
        }
    }
}
