package com.paeffgen.vdtank

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Das DingDong: schaut zweimal am Tag nach ablaufenden Garantien. */
class Erinnerung(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val gemeldet = applicationContext.getSharedPreferences("dingdong", Context.MODE_PRIVATE)
        for (g in Buch(applicationContext).garantien()) {
            val art = BonLeser.faellig(g.ende().toEpochDay() - LocalDate.now().toEpochDay()) ?: continue
            val merker = "${g.id}:${g.ende()}:$art"
            if (gemeldet.getBoolean(merker, false)) continue
            val titel = if (art == "bald") "Garantie läuft bald ab" else "Garantie abgelaufen"
            if (melden(applicationContext, merker.hashCode(), titel, "${g.artikel} · ${g.laden} · ${g.ende().format(TAG)}")) {
                gemeldet.edit().putBoolean(merker, true).apply()
            }
        }
        // Neue Version? Nur wenn in den Einstellungen eingeschaltet, je Version eine Meldung
        if (Update.automatisch(applicationContext)) {
            runCatching { Update.suchen(Update.version(applicationContext)) }.getOrNull()?.let { n ->
                val merker = "update:${n.version}"
                if (!gemeldet.getBoolean(merker, false) &&
                    melden(applicationContext, merker.hashCode(), "VD Tank ${n.version} ist da", "Antippen, dann in der App auf die NEU-Karte.")
                ) gemeldet.edit().putBoolean(merker, true).apply()
            }
        }
        return Result.success()
    }

    companion object {
        fun planen(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("garantie", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<Erinnerung>(12, TimeUnit.HOURS).build())
        }

        fun melden(context: Context, nummer: Int, titel: String, text: String): Boolean {
            if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                android.os.Build.VERSION.SDK_INT >= 33) return false
            val dienst = context.getSystemService(NotificationManager::class.java)
            dienst.createNotificationChannel(NotificationChannel("garantie", "Garantie-DingDong", NotificationManager.IMPORTANCE_HIGH))
            val oeffnen = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            dienst.notify(nummer, NotificationCompat.Builder(context, "garantie").setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(titel).setContentText(text).setContentIntent(oeffnen).setAutoCancel(true).build())
            return true
        }
    }
}
