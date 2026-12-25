package com.v2ray.ang.outloop

import android.app.Service
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import com.v2ray.ang.AppConfig
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.SpeedtestManager
import com.v2ray.ang.helper.MessageHelper
import com.v2ray.ang.util.HttpUtil
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Birikip durka işleýär:
 * - her 5 minutda kody täzeleýär, serwer ýa-da IP üýtgän bolsa, özi täzeden birigýär;
 * - serwer jogap bermese, ilki şol serwere täzeden birigýär, bolmasa beýlekisine geçýär.
 */
object OutloopKeeper {
    private const val UPDATE_MS = 5 * 60_000L
    private const val CHECK_MS = 30_000L
    private const val CHECK_SLEEP_MS = 120_000L
    private const val RECHECK_MS = 3_000L
    private const val REST_MS = 120_000L
    private const val MAX_TRIES = 6

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var job: Job? = null

    fun start(service: Service) {
        stop()
        job = scope.launch {
            try {
                watch(service)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Outloop: keeper stopped", e)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    private suspend fun watch(service: Service) {
        val power = service.getSystemService(Context.POWER_SERVICE) as PowerManager
        var used = fingerprint()
        var nextUpdate = SystemClock.elapsedRealtime() + UPDATE_MS

        while (true) {
            delay(if (power.isInteractive) CHECK_MS else CHECK_SLEEP_MS)

            if (SystemClock.elapsedRealtime() >= nextUpdate) {
                nextUpdate = SystemClock.elapsedRealtime() + UPDATE_MS
                val groupId = selectedGroup()
                val updated = groupId != null && OutloopImport.update(groupId)
                currentCoroutineContext().ensureActive()
                if (updated) tellScreen(service)

                val fresh = fingerprint()
                if (fresh != null && used != null && fresh != used) reload()
                if (fresh != null) used = fresh
            }

            if (alive()) continue
            delay(RECHECK_MS)
            if (alive()) continue
            if (!online()) continue

            val recovered = recover(service)
            fingerprint()?.let { used = it }
            if (!recovered) delay(REST_MS)
        }
    }

    private suspend fun recover(service: Service): Boolean {
        LogUtil.i(AppConfig.TAG, "Outloop: server does not answer, reconnecting")
        // Täzeden birigende domeniň täze IP-si hem alynýar.
        if (reload() && alive()) return true
        if (!OutloopPrefs.auto) return false

        val original = MmkvManager.getSelectServer() ?: return false
        val groupId = selectedGroup() ?: return false
        var trying: String? = null
        var found = false
        try {
            for (guid in others(groupId, original)) {
                currentCoroutineContext().ensureActive()
                // Ulanyjy şu wagt özi başga serwer saýlan bolsa, garyşmaýarys.
                if (MmkvManager.getSelectServer() != (trying ?: original)) {
                    found = true
                    return true
                }
                trying = guid
                MmkvManager.setSelectServer(guid)
                if (reload() && alive()) {
                    found = true
                    LogUtil.i(AppConfig.TAG, "Outloop: switched to another server")
                    tellScreen(service)
                    return true
                }
            }
        } finally {
            if (!found && trying != null && MmkvManager.getSelectServer() == trying) {
                MmkvManager.setSelectServer(original)
            }
        }
        reload()
        return false
    }

    private suspend fun reload(): Boolean {
        val context = currentCoroutineContext()
        val done = CoreServiceManager.outloopReload { context.isActive }
        context.ensureActive()
        return done
    }

    private suspend fun alive(): Boolean {
        val time = CoreServiceManager.outloopDelay()
        currentCoroutineContext().ensureActive()
        return time > 0
    }

    /** Internetiň özi barmy: VPN-siz, göni barlag. */
    private fun online(): Boolean = SpeedtestManager.socketConnectTime("www.google.com", 443, 3_000) >= 0

    private fun others(groupId: String, current: String): List<String> = MmkvManager.decodeServerList(groupId)
        .filter { it != current }
        .sortedBy { guid ->
            val delay = MmkvManager.decodeServerAffiliationInfo(guid)?.testDelayMillis ?: 0L
            when {
                delay > 0 -> delay
                delay == 0L -> Long.MAX_VALUE - 1
                else -> Long.MAX_VALUE
            }
        }
        .take(MAX_TRIES)

    private fun selectedGroup(): String? =
        MmkvManager.getSelectServer()?.let { MmkvManager.decodeServerConfig(it) }?.subscriptionId
            ?.ifEmpty { AppConfig.DEFAULT_SUBSCRIPTION_ID }

    /** Saýlanan serweriň sazlamasy we IP-si. IP tapylmasa null, ýagny deňeşdirip bolmaýar. */
    private fun fingerprint(): String? {
        val guid = MmkvManager.getSelectServer() ?: return null
        val profile = MmkvManager.decodeServerConfig(guid) ?: return null
        val host = profile.server.orEmpty()
        val address = if (host.isEmpty() || Utils.isPureIpAddress(host)) {
            host
        } else {
            HttpUtil.resolveHostToIP(host)?.sorted()?.joinToString() ?: return null
        }
        val plain = profile.copy(subscriptionId = "", addedTime = 0L, description = null)
        return "$plain|${MmkvManager.decodeServerRaw(guid).orEmpty()}|$address"
    }

    private fun tellScreen(service: Service) {
        MessageHelper.sendMsg2UI(service, AppConfig.MSG_SUB_UPDATE_FINISH, "")
    }
}
