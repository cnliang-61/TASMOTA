package com.example.wifiswitch

import android.content.Context
import java.util.UUID

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("cfg", Context.MODE_PRIVATE)

    var host: String
        get() = sp.getString("host", "e1b0f900.ala.asia-southeast1.emqxsl.com") ?: ""
        set(v) { sp.edit().putString("host", v).apply() }

    var port: Int
        get() = sp.getInt("port", 8883)
        set(v) { sp.edit().putInt("port", v).apply() }

    var user: String
        get() = sp.getString("user", "") ?: ""
        set(v) { sp.edit().putString("user", v).apply() }

    var pass: String
        get() = sp.getString("pass", "") ?: ""
        set(v) { sp.edit().putString("pass", v).apply() }

    val configured: Boolean
        get() = host.isNotBlank() && user.isNotBlank() && pass.isNotBlank()

    /** App 前景連線用的固定 ClientID（與小工具的一次性連線分開，避免互踢） */
    val liveClientId: String
        get() {
            var id = sp.getString("live_id", null)
            if (id == null) {
                id = "android_app_" + UUID.randomUUID().toString().take(8)
                sp.edit().putString("live_id", id).apply()
            }
            return id
        }

    fun saveSnapshot(s: Snapshot) {
        sp.edit()
            .putString("pp", s.pump.power ?: "")
            .putInt("po", enc(s.pump.online))
            .putString("hp", s.heater.power ?: "")
            .putInt("ho", enc(s.heater.online))
            .apply()
    }

    fun loadSnapshot(): Snapshot {
        val s = Snapshot()
        s.pump.power = sp.getString("pp", "")?.ifEmpty { null }
        s.pump.online = dec(sp.getInt("po", -1))
        s.heater.power = sp.getString("hp", "")?.ifEmpty { null }
        s.heater.online = dec(sp.getInt("ho", -1))
        return s
    }

    private fun enc(b: Boolean?): Int = when (b) {
        true -> 1
        false -> 0
        null -> -1
    }

    private fun dec(i: Int): Boolean? = when (i) {
        1 -> true
        0 -> false
        else -> null
    }
}
