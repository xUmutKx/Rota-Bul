package com.xumutkx.rota

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.app.Notification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AlarmJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        Store.init(this)
        job = scope.launch {
            runCatching { checkAll(this@AlarmJob) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean { job?.cancel(); return true }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    companion object {
        private const val ID = 4711
        const val CH = "price"

        fun schedule(ctx: Context) {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            if (Store.alarms.none { it.on }) { js.cancel(ID); return }
            val h = Store.settings.alarmHours.coerceIn(1, 24)
            val info = JobInfo.Builder(ID, ComponentName(ctx, AlarmJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(h * 3600_000L)
                .setPersisted(true)
                .build()
            js.schedule(info)
        }

        suspend fun checkAll(ctx: Context) {
            channel(ctx)
            val list = Store.alarms.toList()
            for (a in list) {
                if (!a.on) continue
                val p = Engine.quickPrice(ctx, a.q) ?: continue
                val idx = Store.alarms.indexOfFirst { it.id == a.id }
                if (idx < 0) continue
                val prev = a.last
                Store.alarms[idx] = a.copy(last = p, checked = System.currentTimeMillis(), hist = a.hist + p)
                Store.record(a.q.mode, a.q.from, a.q.to, a.q.date, p)
                when {
                    p <= a.target -> notify(ctx, a, "Hedef fiyat yakalandı: ${money(p)}", "${a.q.label()} · hedef ${money(a.target)}")
                    prev > 0 && p < prev * 0.98 -> notify(ctx, a, "Fiyat düştü ↓ ${money(p)}", "${a.q.label()} · önce ${money(prev)}")
                    a.rise && prev > 0 && p > prev * 1.05 -> notify(ctx, a, "Fiyat yükseldi ↑ ${money(p)}", "${a.q.label()} · önce ${money(prev)}")
                }
            }
            Store.save()
        }

        private fun channel(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH, "Fiyat alarmları", NotificationManager.IMPORTANCE_HIGH))
        }

        private fun notify(ctx: Context, a: Alarm, title: String, text: String) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val pi = PendingIntent.getActivity(ctx, a.id.toInt(), Intent(ctx, MainActivity::class.java).putExtra("alarm", a.id),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = Notification.Builder(ctx, CH)
                .setSmallIcon(Icon.createWithResource(ctx, R.drawable.ic_fg))
                .setContentTitle(title).setContentText(text)
                .setContentIntent(pi).setAutoCancel(true).build()
            runCatching { nm.notify(a.id.toInt(), n) }
        }
    }
}
