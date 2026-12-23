package com.example.wifiswitch

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class SwitchWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val p = Prefs(context)
        render(context, p.loadSnapshot(), null, p.configured)
        refreshSoon(context, 0)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val dev: Dev? = when (intent.action) {
            ACTION_PUMP -> Dev.PUMP
            ACTION_HEATER -> Dev.HEATER
            ACTION_REFRESH -> null
            else -> return
        }
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                runAndRender(app, dev)
            } catch (_: Throwable) {
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        const val ACTION_PUMP = "com.example.wifiswitch.TOGGLE_PUMP"
        const val ACTION_HEATER = "com.example.wifiswitch.TOGGLE_HEATER"
        const val ACTION_REFRESH = "com.example.wifiswitch.REFRESH"

        private val NET = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** 用 WorkManager 排一次狀態更新（delaySec>0 用於等熱水器開機後再更新） */
        fun refreshSoon(ctx: Context, delaySec: Long) {
            val req = OneTimeWorkRequestBuilder<RefreshWorker>()
                .setConstraints(NET)
                .setInitialDelay(delaySec, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniqueWork(
                if (delaySec > 0) "refresh_later" else "refresh_now",
                ExistingWorkPolicy.REPLACE,
                req
            )
        }

        /** 連線 → （切換）→ 更新小工具畫面。必須在背景執行緒呼叫。 */
        fun runAndRender(ctx: Context, dev: Dev?) {
            val p = Prefs(ctx)
            if (!p.configured) {
                render(ctx, p.loadSnapshot(), null, false)
                return
            }
            if (dev != null) render(ctx, p.loadSnapshot(), dev, true)
            val snap = try {
                MqttOnce.run(ctx, dev)
            } catch (e: Throwable) {
                Snapshot.offline()
            }
            p.saveSnapshot(snap)
            render(ctx, snap, null, true)
            if (dev != null) refreshSoon(ctx, 18)
        }

        fun render(ctx: Context, snap: Snapshot, busy: Dev?, configured: Boolean) {
            val v = RemoteViews(ctx.packageName, R.layout.widget_switch)
            bind(ctx, v, Dev.PUMP, snap, busy, configured,
                R.id.iconPump, R.id.textPump, R.id.boxPump, R.id.titlePump, ACTION_PUMP)
            bind(ctx, v, Dev.HEATER, snap, busy, configured,
                R.id.iconHeater, R.id.textHeater, R.id.boxHeater, R.id.titleHeater, ACTION_HEATER)
            AppWidgetManager.getInstance(ctx)
                .updateAppWidget(ComponentName(ctx, SwitchWidget::class.java), v)
        }

        private fun bind(
            ctx: Context, v: RemoteViews, dev: Dev, snap: Snapshot, busy: Dev?, configured: Boolean,
            iconId: Int, textId: Int, boxId: Int, titleId: Int, action: String
        ) {
            val grey = Disp.OFFLINE
            val (label, color, icon) = when {
                !configured -> Triple("未設定", Ui.color(grey), Ui.icon(grey))
                busy == dev -> Triple("處理中", Ui.color(grey), Ui.icon(grey))
                else -> {
                    val d = Core.disp(snap, dev)
                    Triple(Ui.label(d), Ui.color(d), Ui.icon(d))
                }
            }
            v.setTextViewText(textId, label)
            v.setTextColor(textId, color)
            v.setImageViewResource(iconId, icon)
            v.setOnClickPendingIntent(boxId, if (configured) broadcast(ctx, action, 1) else settings(ctx))
            v.setOnClickPendingIntent(titleId, if (configured) broadcast(ctx, ACTION_REFRESH, 3) else settings(ctx))
        }

        private fun broadcast(ctx: Context, action: String, req: Int): PendingIntent {
            val i = Intent(ctx, SwitchWidget::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun settings(ctx: Context): PendingIntent {
            val i = Intent(ctx, SettingsActivity::class.java)
            return PendingIntent.getActivity(
                ctx, 9, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
