package com.example.wifiswitch

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

/** App 開啟期間的即時連線（自動重連）。回呼可能在背景執行緒。 */
class MqttLive(
    ctx: Context,
    private val onSnap: (Snapshot) -> Unit,
    private val onConn: (Boolean) -> Unit
) {
    val snap = Snapshot()
    private val prefs = Prefs(ctx)
    private val handler = Handler(Looper.getMainLooper())
    @Volatile private var active = false
    @Volatile private var client: MqttAsyncClient? = null

    fun start() {
        active = true
        connect()
    }

    private fun connect() {
        if (!active) return
        try {
            val c = MqttAsyncClient(
                "ssl://${prefs.host}:${prefs.port}",
                prefs.liveClientId,
                MemoryPersistence()
            )
            client = c
            c.setCallback(object : MqttCallbackExtended {
                override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                    onConn(true)
                    try {
                        c.subscribe(Core.SUB_TOPICS, IntArray(Core.SUB_TOPICS.size))
                        c.publish("cmnd/pump/POWER", ByteArray(0), 0, false)
                        c.publish("cmnd/heater/POWER", ByteArray(0), 0, false)
                    } catch (_: Exception) {}
                }

                override fun connectionLost(cause: Throwable?) {
                    onConn(false)
                }

                override fun messageArrived(topic: String, message: MqttMessage) {
                    Core.apply(snap, topic, String(message.payload, Charsets.UTF_8))
                    onSnap(snap)
                }

                override fun deliveryComplete(token: IMqttDeliveryToken?) {}
            })

            val o = MqttConnectOptions().apply {
                userName = prefs.user
                password = prefs.pass.toCharArray()
                isCleanSession = true
                connectionTimeout = 8
                keepAliveInterval = 30
                isAutomaticReconnect = true
                maxReconnectDelay = 10000
                mqttVersion = MqttConnectOptions.MQTT_VERSION_3_1_1
            }
            c.connect(o, null, object : IMqttActionListener {
                override fun onSuccess(asyncActionToken: IMqttToken?) {}
                override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                    onConn(false)
                    retryLater()
                }
            })
        } catch (e: Exception) {
            onConn(false)
            retryLater()
        }
    }

    private fun retryLater() {
        if (!active) return
        handler.postDelayed({
            if (!active) return@postDelayed
            try { client?.close() } catch (_: Exception) {}
            connect()
        }, 5000)
    }

    /** 送出與網頁版相同的切換指令；尚未連線回傳 false */
    fun toggle(dev: Dev): Boolean {
        val c = client ?: return false
        if (!c.isConnected) return false
        val (topic, payload) = Core.toggleCmd(snap, dev)
        return try {
            c.publish(topic, payload.toByteArray(Charsets.UTF_8), 0, false)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun stop() {
        active = false
        handler.removeCallbacksAndMessages(null)
        val c = client
        client = null
        Thread {
            try { if (c != null && c.isConnected) c.disconnect(0).waitForCompletion(1500) } catch (_: Exception) {}
            try { c?.close() } catch (_: Exception) {}
        }.start()
    }
}
