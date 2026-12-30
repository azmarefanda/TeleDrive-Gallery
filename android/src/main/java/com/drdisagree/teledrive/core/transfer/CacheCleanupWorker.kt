package com.drdisagree.teledrive.core.transfer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.domain.repository.CacheRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

class CacheCleanupWorker(
    appContext: Context,
    params: WorkerParameters,
    private val cacheRepository: CacheRepository,
    private val settingsRepository: SettingsRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return runCatching {
            val maxMb = settingsRepository.preferences.first().maxCacheSizeMb.coerceAtLeast(MIN_CACHE_MB)
            val maxBytes = maxMb.toLong() * 1024 * 1024
            cacheRepository.enforceLimit(maxBytes)
            Result.success()
        }.getOrElse { Result.retry() }
    }

    companion object {
        const val UNIQUE_NAME = "cache_cleanup"
        private const val MIN_CACHE_MB = 32
    }
}
