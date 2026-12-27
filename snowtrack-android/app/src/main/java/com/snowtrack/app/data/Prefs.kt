package com.snowtrack.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Helyi beállítások. Az első indításkor automatikusan generál egy állandó, egyedi UUID-t.
 * Nincs bejelentkezés: az azonosító a készüléken marad, a QR-kód ezt tartalmazza.
 */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("snowtrack_prefs", Context.MODE_PRIVATE)

    val uuid: String = sp.getString(KEY_UUID, null) ?: UUID.randomUUID().toString().also {
        sp.edit().putString(KEY_UUID, it).apply()
    }

    private val _nickname = MutableStateFlow(sp.getString(KEY_NICK, "") ?: "")
    val nickname: StateFlow<String> = _nickname.asStateFlow()

    private val _shareLive = MutableStateFlow(sp.getBoolean(KEY_SHARE, true))
    val shareLive: StateFlow<Boolean> = _shareLive.asStateFlow()

    private val _batterySaver = MutableStateFlow(sp.getBoolean(KEY_SAVER, false))
    val batterySaver: StateFlow<Boolean> = _batterySaver.asStateFlow()

    private val _autoRecord = MutableStateFlow(sp.getBoolean(KEY_AUTO_REC, false))
    val autoRecord: StateFlow<Boolean> = _autoRecord.asStateFlow()

    fun setNickname(value: String) {
        val v = value.trim().take(24)
        sp.edit().putString(KEY_NICK, v).apply()
        _nickname.value = v
    }

    fun setShareLive(value: Boolean) {
        sp.edit().putBoolean(KEY_SHARE, value).apply()
        _shareLive.value = value
    }

    fun setBatterySaver(value: Boolean) {
        sp.edit().putBoolean(KEY_SAVER, value).apply()
        _batterySaver.value = value
    }

    fun setAutoRecord(value: Boolean) {
        sp.edit().putBoolean(KEY_AUTO_REC, value).apply()
        _autoRecord.value = value
    }

    var lastResortKey: String?
        get() = sp.getString(KEY_RESORT, null)
        set(value) {
            sp.edit().putString(KEY_RESORT, value).apply()
        }

    var lastWeatherJson: String?
        get() = sp.getString(KEY_WEATHER, null)
        set(value) {
            sp.edit().putString(KEY_WEATHER, value).apply()
        }

    var lastWeatherLabel: String?
        get() = sp.getString(KEY_WEATHER_LABEL, null)
        set(value) {
            sp.edit().putString(KEY_WEATHER_LABEL, value).apply()
        }

    private companion object {
        const val KEY_UUID = "uuid"
        const val KEY_NICK = "nickname"
        const val KEY_SHARE = "share_live"
        const val KEY_SAVER = "battery_saver"
        const val KEY_AUTO_REC = "auto_record"
        const val KEY_RESORT = "last_resort"
        const val KEY_WEATHER = "weather_json"
        const val KEY_WEATHER_LABEL = "weather_label"
    }
}
