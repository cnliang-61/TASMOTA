package com.example.wifiswitch

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private var live: MqttLive? = null
    private var connected = false
    private var lastSnap: Snapshot = Snapshot.offline()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        findViewById<View>(R.id.boxPump).setOnClickListener { toggle(Dev.PUMP) }
        findViewById<View>(R.id.boxHeater).setOnClickListener { toggle(Dev.HEATER) }
        findViewById<View>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        if (!prefs.configured) startActivity(Intent(this, SettingsActivity::class.java))
    }

    override fun onStart() {
        super.onStart()
        connected = false
        lastSnap = prefs.loadSnapshot()
        render(lastSnap)
        if (!prefs.configured) {
            setConn("⚪ 請先到「設定」填入連線資訊")
            return
        }
        setConn("🟡 連線中…")
        live = MqttLive(
            applicationContext,
            { s -> runOnUiThread { onSnap(s) } },
            { ok -> runOnUiThread { onConn(ok) } }
        ).also { it.start() }
    }

    override fun onStop() {
        live?.stop()
        live = null
        super.onStop()
    }

    private fun toggle(dev: Dev) {
        val ok = live?.toggle(dev) ?: false
        if (!ok) Toast.makeText(this, "請先連線至 Broker！", Toast.LENGTH_SHORT).show()
    }

    private fun onSnap(s: Snapshot) {
        lastSnap = s
        if (connected) render(s)
        prefs.saveSnapshot(s)
        SwitchWidget.render(applicationContext, s, null, true)
    }

    private fun onConn(ok: Boolean) {
        connected = ok
        if (ok) {
            setConn("🟢 已連線")
            render(live?.snap ?: lastSnap)
        } else {
            setConn("🔴 未連線，重新連線中…")
            render(Snapshot.offline())
        }
    }

    private fun setConn(text: String) {
        findViewById<TextView>(R.id.conn).text = text
    }

    private fun render(s: Snapshot) {
        bind(Dev.PUMP, R.id.iconPump, R.id.textPump, s)
        bind(Dev.HEATER, R.id.iconHeater, R.id.textHeater, s)
    }

    private fun bind(dev: Dev, iconId: Int, textId: Int, s: Snapshot) {
        val d = Core.disp(s, dev)
        findViewById<ImageView>(iconId).setImageResource(Ui.icon(d))
        findViewById<TextView>(textId).apply {
            text = Ui.label(d)
            setTextColor(Ui.color(d))
        }
    }
}
