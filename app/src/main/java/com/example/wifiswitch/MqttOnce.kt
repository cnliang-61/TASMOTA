package com.example.wifiswitch

import android.content.Context
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallback
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.util.UUID

/**
 * 桌面小工具用的「一次性」連線：連線 → 訂閱 → 查詢狀態 → （可選）送出切換指令 → 等回報 → 斷線。
 * 必須在背景執行緒呼叫；連不上會丟出例外。
 */
object MqttOnce {

    fun run(ctx: Context, action: Dev?): Snapshot {
        val prefs = Prefs(ctx)
        val snap = Snapshot()
        val heard = BooleanArray(2) // [加壓馬達, 熱水器] 是否已收到任何回報

        val c = MqttClient(
            "ssl://${prefs.host}:${prefs.port}",
            "android_widget_" + UUID.randomUUID().toString().take(8),
            MemoryPersistence()
        )
        c.setCallback(object : MqttCallback {
            override fun connectionLost(cause: Throwable?) {}
            override fun deliveryComplete(token: IMqttDeliveryToken?) {}
            override fun messageArrived(topic: String, message: MqttMessage) {
                val payload = String(message.payload, Charsets.UTF_8)
                synchronized(snap) {
                    Core.apply(snap, topic, payload)
                    val p = topic.split("/")
                    if (p.size >= 3) {
                        if (p[1] == "pump") heard[0] = true
                        if (p[1] == "heater") heard[1] = true
                    }
                }
            }
        })

        val o = MqttConnectOptions().apply {
            userName = prefs.user
            password = prefs.pass.toCharArray()
            isCleanSession = true
            connectionTimeout = 4
            keepAliveInterval = 20
            isAutomaticReconnect = false
            mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
        }

        try {
            c.connect(o)
            c.subscribe(Core.SUB_TOPICS, IntArray(Core.SUB_TOPICS.size))
            c.publish("cmnd/pump/POWER", ByteArray(0), 0, false)
            c.publish("cmnd/heater/POWER", ByteArray(0), 0, false)
            waitUntil(2000) { synchronized(snap) { heard[0] && heard[1] } }

            if (action != null) {
                val (topic, payload) = synchronized(snap) { Core.toggleCmd(snap, action) }
                val before = synchronized(snap) { Core.disp(snap, Dev.PUMP) }
                c.publish(topic, payload.toByteArray(Charsets.UTF_8), 0, false)
                waitUntil(1500) { synchronized(snap) { Core.disp(snap, Dev.PUMP) } != before }
            }
        } finally {
            try { if (c.isConnected) c.disconnect(1000) } catch (_: Exception) {}
            try { c.close() } catch (_: Exception) {}
        }
        return snap
    }

    private fun waitUntil(timeoutMs: Long, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!cond() && System.currentTimeMillis() < end) Thread.sleep(50)
    }
}
