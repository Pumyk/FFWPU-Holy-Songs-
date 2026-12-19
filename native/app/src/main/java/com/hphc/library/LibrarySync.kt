package com.hphc.library

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object LibrarySync {
    private const val PERIODIC = 0x4c494201
    private const val ON_OPEN = 0x4c494202
    private const val PREFS = "library_downloads"
    private const val MIN_FREE = 128L * 1024 * 1024
    private const val COOLDOWN = 30L * 60 * 1000
    private val lock = Mutex()

    fun schedule(ctx: Context) {
        val jobs = ctx.getSystemService(JobScheduler::class.java) ?: return
        val service = ComponentName(ctx, LibrarySyncJobService::class.java)
        fun base(id: Int) = JobInfo.Builder(id, service)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
            .setPersisted(true)
            .apply {
                if (Build.VERSION.SDK_INT >= 26) {
                    setRequiresBatteryNotLow(true)
                    setRequiresStorageNotLow(true)
                }
            }
        if (jobs.getPendingJob(PERIODIC) == null) {
            jobs.schedule(base(PERIODIC).setPeriodic(6L * 60 * 60 * 1000, 60L * 60 * 1000).build())
        }
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val elapsed = System.currentTimeMillis() - prefs.getLong("last_successful_check", 0L)
        if (elapsed !in 0 until COOLDOWN && jobs.getPendingJob(ON_OPEN) == null) {
            jobs.schedule(base(ON_OPEN).build())
        }
    }

    suspend fun run(ctx: Context, scheduledNetwork: Network?) = withContext(Dispatchers.IO) {
        lock.withLock {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@withLock
            val usableNetwork = scheduledNetwork ?: cm.activeNetwork ?: return@withLock
            val coroutine = currentCoroutineContext()
            fun unmetered(): Boolean {
                coroutine.ensureActive()
                val caps = cm.getNetworkCapabilities(usableNetwork) ?: return false
                return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }
            if (!unmetered()) return@withLock
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val update = ContentUpdates.refresh(ctx, usableNetwork)
            if (update.checked) {
                prefs.edit().putLong("last_successful_check", System.currentTimeMillis()).apply()
            }
            val books = update.snapshot?.books.orEmpty().filter { Data.cachedRemotePdf(ctx, it) == null }
            for (book in nextBooks(books, prefs.getString("last_attempt_id", null))) {
                // Do not interrupt playback or evict existing reader downloads to prefetch new books.
                if (!unmetered() || ctx.filesDir.usableSpace < MIN_FREE + Data.MAX_PDF_BYTES) break
                Data.pdfFile(ctx, book, network = usableNetwork, stillAllowed = ::unmetered)
                prefs.edit().putString("last_attempt_id", book.id).apply()
            }
        }
    }

    /** Rotate through pending PDFs so a bad URL doesn't starve later books. */
    internal fun nextBooks(books: List<Book>, lastAttempt: String?, limit: Int = 3): List<Book> {
        if (books.isEmpty() || limit <= 0) return emptyList()
        val ordered = books.sortedBy { it.id }
        val begin = if (lastAttempt == null) 0 else ordered.indexOfFirst { it.id > lastAttempt }.coerceAtLeast(0)
        return (ordered.drop(begin) + ordered.take(begin)).take(limit)
    }
}

class LibrarySyncJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val jobs = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val network = if (Build.VERSION.SDK_INT >= 28) params.network else null
        jobs[params.jobId] = scope.launch {
            try {
                LibrarySync.run(this@LibrarySyncJobService, network)
            } finally {
                if (jobs.remove(params.jobId) != null) jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        jobs.remove(params.jobId)?.cancel()
        return true
    }

    override fun onDestroy() {
        jobs.clear()
        scope.cancel()
        super.onDestroy()
    }
}
