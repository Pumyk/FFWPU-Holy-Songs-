package com.hphc.library

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class NewsSnapshot(
    val items: List<NewsItem>,
    val channel: String,
    val lastCheckedAtMillis: Long?,
    val lastSuccessAtMillis: Long?,
    val refreshFailed: Boolean,
    val hasThisWeekEdition: Boolean = false,
)

internal object NewsWeek {
    const val SLOT_EPOCH = 66L * 60 * 60 * 1000 // Jan 3 1970 at 18:00 UTC
    const val WEEK = 7L * 24 * 60 * 60 * 1000
    const val BACKGROUND_RETRY = 2L * 60 * 60 * 1000
    private const val BACKGROUND_WINDOW = 30L * 60 * 60 * 1000
    private const val NO_EDITION_COOLDOWN = 6L * 60 * 60 * 1000
    private const val FAILURE_COOLDOWN = 15L * 60 * 1000
    private const val EDITION_LOOKBACK = 48L * 60 * 60 * 1000

    fun latestSlot(now: Long): Long = now - Math.floorMod(now - SLOT_EPOCH, WEEK)
    fun nextSlot(now: Long): Long = latestSlot(now) + WEEK
    fun jobId(slot: Long): Int = 19000 + Math.floorMod((slot - SLOT_EPOCH) / WEEK, 2L).toInt()
    fun isFresh(now: Long, success: Long): Boolean = success in latestSlot(now)..now
    fun recentlyTried(now: Long, attempt: Long, failed: Boolean): Boolean =
        attempt in latestSlot(now)..now &&
            now - attempt < if (failed) FAILURE_COOLDOWN else NO_EDITION_COOLDOWN

    fun editionMatchesSlot(now: Long, published: Long): Boolean =
        published in (latestSlot(now) - EDITION_LOOKBACK)..now

    fun shouldRetryJob(now: Long, slot: Long): Boolean =
        slot == latestSlot(now) && now - slot < BACKGROUND_WINDOW
}

/** Retain the last usable edition list even when either provider or connectivity fails. */
object NewsRefresh {
    private val mutex = Mutex()
    private val state = MutableStateFlow<NewsSnapshot?>(null)
    val updates = state.asStateFlow()

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("news_refresh", Context.MODE_PRIVATE)

    fun cached(ctx: Context): NewsSnapshot {
        val prefs = prefs(ctx)
        val digest = prefs.getString("digest", null)?.let(Data::decodeNews)
        val (items, channel) = digest?.takeIf { it.items.isNotEmpty() }?.let { it.items to it.channel }
            ?: Data.bundledNews(ctx)
        return NewsSnapshot(
            items,
            channel,
            prefs.getLong("attempt", 0).takeIf { it > 0 },
            prefs.getLong("success", 0).takeIf { it > 0 },
            prefs.getBoolean("failed", false),
            NewsWeek.isFresh(System.currentTimeMillis(), prefs.getLong("weekly", 0)),
        )
    }

    suspend fun refresh(ctx: Context, force: Boolean = false): NewsSnapshot =
        refreshInternal(ctx.applicationContext, force, ignoreCooldown = false)

    internal suspend fun refreshFromJob(ctx: Context): NewsSnapshot =
        refreshInternal(ctx.applicationContext, force = false, ignoreCooldown = true)

    private suspend fun refreshInternal(
        ctx: Context, force: Boolean, ignoreCooldown: Boolean,
    ): NewsSnapshot = withContext(Dispatchers.IO) {
        mutex.withLock {
            val now = System.currentTimeMillis()
            val current = cached(ctx)
            val lastSuccess = current.lastSuccessAtMillis ?: 0L
            val lastAttempt = current.lastCheckedAtMillis ?: 0L
            if (!force && (current.hasThisWeekEdition ||
                    (!ignoreCooldown && NewsWeek.recentlyTried(now, lastAttempt, current.refreshFailed)))) {
                return@withLock current
            }
            if (!Data.isOnline(ctx)) return@withLock current

            val live = Data.fetchOfficialNews()
            // The digest supplies archive editions outside YouTube's limited feed window.
            // Retrieve it only on first run, or when the live feed fails.
            val fallback = if (live == null || lastSuccess == 0L) Data.fetchNewsDigest() else null
            val combined = (live.orEmpty() + fallback?.items.orEmpty() + current.items)
                .distinctBy { it.id }
                .sortedByDescending { it.date }
                .take(24)
            val channel = fallback?.channel ?: current.channel
            val sourceReached = live != null || fallback != null
            // A healthy feed can still be waiting for this week's edition. Most editions
            // are dated this Saturday but are published before our evening job, often on Friday.
            val hasEdition = combined.any {
                val published = Data.newsTimestampMillis(it.date) ?: 0L
                NewsWeek.editionMatchesSlot(now, published)
            }
            val edit = prefs(ctx).edit()
                .putLong("attempt", now)
                .putBoolean("failed", !sourceReached)
            if (live != null || fallback != null) {
                val digest = JSONObject()
                    .put("channel", JSONObject().put("title", channel))
                    .put("items", JSONArray().apply {
                        combined.forEach {
                            put(JSONObject().put("id", it.id).put("title", it.title)
                                .put("date", it.date).put("views", it.views))
                        }
                    })
                edit.putString("digest", digest.toString())
            }
            if (sourceReached) edit.putLong("success", now)
            if (hasEdition) edit.putLong("weekly", now)
            edit.commit() // Background job should not report completion before disk persistence.
            cached(ctx).also { state.value = it }
        }
    }

    /** 19:00 WAT is 18:00 UTC, regardless of the phone's selected time zone. */
    fun schedule(ctx: Context) {
        val scheduler = ctx.getSystemService(JobScheduler::class.java) ?: return
        val now = System.currentTimeMillis()
        val next = NewsWeek.nextSlot(now)
        val id = NewsWeek.jobId(next)
        val pending = scheduler.getPendingJob(id)
        if (pending?.extras?.getLong("slot_at") == next) return
        val extras = android.os.PersistableBundle().apply { putLong("slot_at", next) }
        val result = scheduler.schedule(
            JobInfo.Builder(id, ComponentName(ctx, NewsRefreshJobService::class.java))
                .setExtras(extras)
                .setMinimumLatency(next - now)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(NewsWeek.BACKGROUND_RETRY, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build(),
        )
        if (result != JobScheduler.RESULT_SUCCESS) Log.w("HphcNews", "Unable to schedule news refresh")
    }
}

class NewsRefreshJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        // Queue next Saturday even if this attempt is deferred or needs to retry.
        NewsRefresh.schedule(this)
        running[params.jobId] = scope.launch {
            val snapshot = NewsRefresh.refreshFromJob(this@NewsRefreshJobService)
            running.remove(params.jobId)
            val now = System.currentTimeMillis()
            val requestedSlot = params.extras.getLong("slot_at")
            jobFinished(
                params,
                NewsWeek.shouldRetryJob(now, requestedSlot) && !snapshot.hasThisWeekEdition,
            )
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running.remove(params.jobId)?.cancel()
        return NewsWeek.shouldRetryJob(System.currentTimeMillis(), params.extras.getLong("slot_at"))
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
