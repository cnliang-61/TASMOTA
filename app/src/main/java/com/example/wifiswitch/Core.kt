package com.example.wifiswitch

import org.json.JSONObject

enum class Dev { PUMP, HEATER }
enum class Disp { ON, OFF, OFFLINE }

class DeviceInfo {
    @Volatile var power: String? = null
    @Volatile var online: Boolean? = null
}

class Snapshot {
    val pump = DeviceInfo()
    val heater = DeviceInfo()

    companion object {
        fun offline(): Snapshot = Snapshot().also {
            it.pump.online = false
            it.heater.online = false
        }
    }
}

/** 與網頁版 index.html「即時控制」頁相同的主題、指令與狀態判斷邏輯 */
object Core {
    val SUB_TOPICS = arrayOf(
        "stat/pump/+", "stat/heater/+",
        "tele/pump/LWT", "tele/pump/STATE",
        "tele/heater/LWT", "tele/heater/STATE"
    )

    fun apply(s: Snapshot, topic: String, payload: String) {
        val p = topic.split("/")
        if (p.size < 3) return
        val info = when (p[1]) {
            "pump" -> s.pump
            "heater" -> s.heater
            else -> return
        }
        val last = p[2]
        if (p[0] == "tele" && last == "LWT") {
            info.online = payload.trim().equals("online", ignoreCase = true)
            return
        }
        val power = parsePower(last, payload) ?: return
        info.power = power
    }

    private fun parsePower(last: String, payload: String): String? {
        val text = payload.trim()
        if (text.isEmpty()) return null
        if (last == "POWER" || last == "POWER1") return text.uppercase()
        return try {
            val j = JSONObject(text)
            val v: String? = when {
                j.has("POWER") -> j.getString("POWER")
                j.has("POWER1") -> j.getString("POWER1")
                else -> j.optJSONObject("StatusSTS")?.let { if (it.has("POWER")) it.getString("POWER") else null }
            }
            v?.uppercase()
        } catch (e: Exception) {
            null
        }
    }

    private fun own(i: DeviceInfo): Disp = when {
        i.online == false -> Disp.OFFLINE
        i.power == "ON" -> Disp.ON
        i.power == "OFF" -> Disp.OFF
        else -> Disp.OFFLINE
    }

    /** 熱水器在上游加壓馬達沒開時，一律顯示「關閉」（與網頁版相同） */
    fun disp(s: Snapshot, dev: Dev): Disp {
        val pump = own(s.pump)
        return when (dev) {
            Dev.PUMP -> pump
            Dev.HEATER -> if (pump != Disp.ON) Disp.OFF else own(s.heater)
        }
    }

    /** 回傳 (topic, payload)；指令字串與網頁版 togglePump()/toggleHeater() 完全相同 */
    fun toggleCmd(s: Snapshot, dev: Dev): Pair<String, String> {
        val on = disp(s, dev) == Disp.ON
        val payload = when (dev) {
            Dev.PUMP ->
                if (on) "POWER OFF; PulseTime1 0"
                else "PulseTime1 0; POWER ON"
            Dev.HEATER ->
                if (on) "POWER OFF; Delay 100; POWER ON"
                else "PulseTime1 0; POWER ON; Delay 110; Publish cmnd/heater/POWER ON"
        }
        return "cmnd/pump/Backlog" to payload
    }
}

object Ui {
    fun label(d: Disp) = when (d) {
        Disp.ON -> "開啟"
        Disp.OFF -> "關閉"
        Disp.OFFLINE -> "離線"
    }

    fun color(d: Disp): Int = when (d) {
        Disp.ON -> 0xFF00964B.toInt()
        Disp.OFF -> 0xFFFF0000.toInt()
        Disp.OFFLINE -> 0xFF7B8483.toInt()
    }

    fun icon(d: Disp): Int = when (d) {
        Disp.ON -> R.drawable.ic_power_green
        Disp.OFF -> R.drawable.ic_power_red
        Disp.OFFLINE -> R.drawable.ic_power_grey
    }
}
