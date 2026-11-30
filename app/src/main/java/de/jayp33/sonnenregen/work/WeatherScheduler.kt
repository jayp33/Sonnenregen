package de.jayp33.sonnenregen.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import de.jayp33.sonnenregen.data.WeatherStore
import de.jayp33.sonnenregen.notification.AlertKey
import de.jayp33.sonnenregen.notification.AlertWorker
import de.jayp33.sonnenregen.notification.ScheduledAlert
import java.util.concurrent.TimeUnit

object WeatherScheduler {
    private const val PERIODIC_NAME = "weather_periodic"
    private const val ONCE_NAME = "weather_once"
    private const val FREQUENT_NAME = "weather_frequent"

    private fun constraints() = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<WeatherWorker>(15, TimeUnit.MINUTES)
            .setConstraints(constraints())
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun refreshNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<WeatherWorker>()
            .setConstraints(constraints())
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            ONCE_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /**
     * (Re)schedule the optional faster chain for only the notification cities
     * that have an imminent or ongoing condition. Pass [immediately] after a
     * setting change so stale stored data is refreshed right away.
     */
    fun scheduleFrequent(
        context: Context,
        plan: FrequentRefreshPlan,
        immediately: Boolean = false,
        append: Boolean = false,
    ) {
        val workManager = WorkManager.getInstance(context)
        if (!plan.enabled) {
            // From inside the frequent worker the chain simply ends after this
            // run; cancelling the unique work there could cancel the job itself.
            if (!append) workManager.cancelUniqueWork(FREQUENT_NAME)
            return
        }

        val delay = if (immediately) 0L else plan.nextRunInMillis
        val request = OneTimeWorkRequestBuilder<WeatherWorker>()
            .setConstraints(constraints())
            .setInputData(
                workDataOf(
                    WeatherWorker.KEY_FREQUENT to true,
                    WeatherWorker.KEY_CITIES to plan.cities.toTypedArray(),
                ),
            )
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniqueWork(
            FREQUENT_NAME,
            if (append) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /**
     * Re-evaluate the chain from the current settings and stored forecasts.
     * [append] is used from inside the frequent worker itself, where replacing
     * the unique work could cancel the job that is still running.
     */
    suspend fun updateFrequent(
        context: Context,
        immediately: Boolean = false,
        append: Boolean = false,
    ) {
        val store = WeatherStore(context)
        val plan = FrequentRefreshPlanner.plan(
            forecasts = store.forecasts(),
            visibleCities = store.cities() - store.hiddenCities(),
            fiveMinuteEnabled = store.isFrequentRefreshEnabled(),
            minuteEnabled = store.isFrequentRefreshActiveEnabled(),
            notificationsEnabled = store.isEnabled(),
            nowMillis = System.currentTimeMillis(),
        )
        scheduleFrequent(context, plan, immediately, append)
    }

    /** Post an alert at its calculated time, independent of the 15-minute poll. */
    fun scheduleAlert(context: Context, scheduled: ScheduledAlert) {
        val input = workDataOf(
            AlertWorker.KEY_CITY to scheduled.key.city,
            AlertWorker.KEY_KIND to scheduled.key.kind.name,
            AlertWorker.KEY_DISPLAY_NAME to scheduled.alert.displayName,
            AlertWorker.KEY_EVENT_AT to scheduled.eventAtMillis,
            AlertWorker.KEY_LEAD_MINUTES to scheduled.alert.leadMinutes,
            AlertWorker.KEY_ZONE_ID to scheduled.alert.zoneId,
        )
        val delayMillis = maxOf(0L, scheduled.notifyAtMillis - System.currentTimeMillis())
        val request = OneTimeWorkRequestBuilder<AlertWorker>()
            .setInputData(input)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            scheduled.key.workName,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelAlert(context: Context, key: AlertKey) {
        WorkManager.getInstance(context).cancelUniqueWork(key.workName)
    }

    fun cancel(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(PERIODIC_NAME)
        workManager.cancelUniqueWork(ONCE_NAME)
        workManager.cancelUniqueWork(FREQUENT_NAME)
    }
}
