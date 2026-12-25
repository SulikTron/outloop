package com.v2ray.ang.outloop

import android.content.Context
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.v2ray.ang.AppConfig
import com.v2ray.ang.dto.entities.SubscriptionCache
import com.v2ray.ang.dto.entities.SubscriptionItem
import com.v2ray.ang.dto.entities.SubscriptionUsageInfo
import com.v2ray.ang.extension.toast
import com.v2ray.ang.extension.toastError
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.SubscriptionInfoParser
import com.v2ray.ang.handler.SubscriptionUpdater
import com.v2ray.ang.ui.mobile.main.MainAction
import com.v2ray.ang.util.Base64Util
import com.v2ray.ang.util.LogUtil
import com.v2ray.ang.util.Utils
import com.v2ray.ang.vm.MainViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Abuna linkini, konfigi ýa-da Xray JSON-y goşýar. */
object OutloopImport {
    private const val UPDATE_MINUTES = 15L

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Her üstünlikli goşmakdan soň artýar, ekran şondan soň baş sahypa gaýdýar. */
    private val _added = MutableStateFlow(0)
    val added: StateFlow<Int> = _added.asStateFlow()

    fun start(activity: ComponentActivity, viewModel: MainViewModel, raw: String) {
        if (_busy.value) return
        _busy.value = true
        activity.lifecycleScope.launch {
            val text = outloopText(OutloopPrefs.lang)
            try {
                val groupId = withContext(Dispatchers.IO) { add(raw.trim()) }
                if (groupId == null) {
                    activity.toastError(text.failed)
                } else {
                    viewModel.setupGroupTab(forceRefresh = true).join()
                    viewModel.onAction(MainAction.SelectGroup(groupId))
                    activity.toast(text.added)
                    _added.value += 1
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                LogUtil.e(AppConfig.TAG, "Outloop: import failed", e)
                activity.toastError(text.failed)
            } finally {
                _busy.value = false
            }
        }
    }

    /** ⟳ düwmesi: kody täzeleýär. @return täzelendimi. */
    suspend fun refresh(viewModel: MainViewModel, groupId: String): Boolean {
        val updated = withContext(Dispatchers.IO) { update(groupId) }
        if (updated) viewModel.setupGroupTab(forceRefresh = true).join()
        return updated
    }

    /** VPN öçükkä sessiz täzeleme. Birikip durka muny OutloopKeeper edýär. */
    suspend fun refreshIfOld(viewModel: MainViewModel, groupId: String, olderThanMs: Long) {
        val last = withContext(Dispatchers.IO) { MmkvManager.decodeSubscription(groupId)?.lastUpdated }
            ?: return
        if (System.currentTimeMillis() - last >= olderThanMs) refresh(viewModel, groupId)
    }

    fun update(groupId: String): Boolean {
        val item = MmkvManager.decodeSubscription(groupId) ?: return false
        if (item.url.isEmpty()) return false
        return AngConfigManager.updateConfigViaSub(SubscriptionCache(groupId, item)).configCount > 0
    }

    /** @return serwerleriň düşen topary, bolmasa null. */
    private fun add(value: String): String? {
        if (value.isEmpty()) return null
        if (Utils.isValidSubUrl(value) && !value.contains('\n')) return addUrl(directLink(value))

        val (count, _) = AngConfigManager.importBatchConfig(value, "", true)
        return if (count > 0) AppConfig.DEFAULT_SUBSCRIPTION_ID else null
    }

    private fun addUrl(url: String): String? {
        val existing = MmkvManager.decodeSubscriptions().find { it.subscription.url == url }
        val id = existing?.guid ?: Utils.getUuid()
        if (existing == null) {
            MmkvManager.encodeSubscription(
                id,
                SubscriptionItem(
                    remarks = Uri.parse(url).host ?: "Outloop",
                    url = url,
                    autoUpdate = true,
                    updateInterval = UPDATE_MINUTES,
                ),
            )
        }

        val item = MmkvManager.decodeSubscription(id) ?: return null
        val result = AngConfigManager.updateConfigViaSub(SubscriptionCache(id, item))
        if (result.configCount <= 0) {
            if (existing == null) MmkvManager.removeSubscription(id)
            return null
        }

        MmkvManager.decodeSubscription(id)?.let { saved ->
            val title = saved.usageInfo?.title
            if (existing == null && !title.isNullOrBlank()) {
                saved.remarks = title
                MmkvManager.encodeSubscription(id, saved)
            }
        }
        SubscriptionUpdater.syncOne(subId = id)
        return id
    }

    /** Drive we Docs-yň adaty "paýlaşmak" linkini faýlyň öz linkine öwürýär. */
    internal fun directLink(url: String): String {
        Regex("""^https://drive\.google\.com/file/d/([\w-]+)""").find(url)?.let {
            return "https://drive.google.com/uc?export=download&id=${it.groupValues[1]}"
        }
        Regex("""^https://drive\.google\.com/open\?id=([\w-]+)""").find(url)?.let {
            return "https://drive.google.com/uc?export=download&id=${it.groupValues[1]}"
        }
        Regex("""^https://docs\.google\.com/document/d/([\w-]+)""").find(url)?.let {
            return "https://docs.google.com/document/d/${it.groupValues[1]}/export?format=txt"
        }
        return url
    }

    /** Trafik we möhlet HTTP başlygynda bolmasa, faýlyň içindäki "#" setirlerden alýar. */
    fun infoFromBody(body: String): SubscriptionUsageInfo? {
        val plain = if (body.contains("://") || body.contains('{')) body else Base64Util.decode(body)
        val fields = HashMap<String, String>()
        plain.lineSequence().take(40).forEach { line ->
            val value = line.trim()
            if (!value.startsWith("#")) return@forEach
            val key = value.drop(1).substringBefore(':', "").trim().lowercase()
            if (key.isNotEmpty()) fields[key] = value.substringAfter(':').trim()
        }
        return SubscriptionInfoParser.parse(
            userInfo = fields["subscription-userinfo"],
            profileTitle = fields["profile-title"],
            supportUrl = fields["support-url"],
            webPageUrl = fields["profile-web-page-url"],
        )
    }

    fun clipboard(context: Context): String =
        Utils.getClipboard(context).takeIf { it != "null" }.orEmpty()
}
