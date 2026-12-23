package com.example.wifiswitch

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class RefreshWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        SwitchWidget.runAndRender(applicationContext, null)
        return Result.success()
    }
}
