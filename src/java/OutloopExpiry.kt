package com.v2ray.ang.outloop

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.v2ray.ang.AngApplication
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.dto.entities.SubscriptionUsageInfo
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.util.LogUtil

internal val Warn = Color(0xFFF5B84A)

/** Möhletiň soňky güni: her 5 sagatdan ýatladýar, ekranda we habarnama bilen. */
object OutloopExpiry {
    private const val DAY_SECONDS = 86_400L
    private const val REPEAT_MS = 5 * 60 * 60_000L
    private const val CHANNEL = "outloop_expiry"
    private const val NOTICE_ID = 7105
    private const val SCREEN = "outloop_expiry_screen_"
    private const val NOTICE = "outloop_expiry_notice_"

    fun daysLeft(expireSeconds: Long): Long {
        val left = expireSeconds - System.currentTimeMillis() / 1000
        return if (left <= 0) 0 else (left + DAY_SECONDS - 1) / DAY_SECONDS
    }

    fun lastDay(info: SubscriptionUsageInfo?): Boolean =
        info != null && info.expire > 0 && daysLeft(info.expire) == 1L

    /** Ýatlatma ekrany şu wagt görkezilmelimi. */
    fun screenDue(groupId: String, info: SubscriptionUsageInfo?): Boolean =
        info != null && lastDay(info) && due(SCREEN + groupId, info.expire)

    /** Ulanyjy ýatlatmany gördi: indikisi 5 sagatdan. */
    fun seen(groupId: String, info: SubscriptionUsageInfo?) {
        if (info == null) return
        save(SCREEN + groupId, info.expire)
        save(NOTICE + groupId, info.expire)
        hideNotice()
    }

    /** Her täzelemeden soň çagyrylýar, programma ýapyk wagty hem. */
    fun check(groupId: String) {
        try {
            val info = MmkvManager.decodeSubscription(groupId)?.usageInfo ?: return
            if (lastDay(info)) {
                if (due(NOTICE + groupId, info.expire) && showNotice()) save(NOTICE + groupId, info.expire)
            } else if (!MmkvManager.decodeSettingsString(NOTICE + groupId, "").isNullOrEmpty()) {
                // Möhlet uzaldyldy ýa-da gutardy.
                MmkvManager.encodeSettings(NOTICE + groupId, "")
                hideNotice()
            }
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Outloop: expiry check failed", e)
        }
    }

    // Ýazgy: "möhlet:görkezilen wagty". Möhlet üýtgese, hasap täzeden başlanýar.
    private fun due(key: String, expire: Long): Boolean {
        val saved = MmkvManager.decodeSettingsString(key, "").orEmpty().split(':')
        if (saved.size != 2 || saved[0] != expire.toString()) return true
        val passed = System.currentTimeMillis() - (saved[1].toLongOrNull() ?: 0L)
        return passed < 0 || passed >= REPEAT_MS
    }

    private fun save(key: String, expire: Long) {
        MmkvManager.encodeSettings(key, "$expire:${System.currentTimeMillis()}")
    }

    @SuppressLint("MissingPermission")
    private fun showNotice(): Boolean {
        val context: Context = AngApplication.application
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return false
        val t = outloopText(OutloopPrefs.lang)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, t.expiry, NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context,
                NOTICE_ID,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_name)
            .setContentTitle(t.lastDay)
            .setContentText(t.extend)
            .setStyle(NotificationCompat.BigTextStyle().bigText(t.extend))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTICE_ID, notice)
        return true
    }

    private fun hideNotice() {
        NotificationManagerCompat.from(AngApplication.application).cancel(NOTICE_ID)
    }
}

/** Ýatlatma: doly halka boşalyp, diňe soňky bölegi galýar. */
@Composable
internal fun ExpiryPage(t: OutloopText, onClose: () -> Unit) {
    val clock = remember { Animatable(0f) }
    LaunchedEffect(Unit) { clock.animateTo(4f, tween(4_000, easing = LinearEasing)) }
    val time = clock.value
    val pulse by rememberInfiniteTransition(label = "expiry").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_800, easing = LinearEasing), RepeatMode.Restart),
        label = "pulse",
    )

    Column(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(contentAlignment = Alignment.Center) {
                LastDayRing(time, if (time > 2.8f) pulse else 0f, Modifier.size(200.dp))
                Rise(part(time, 2.1f, 0.6f)) {
                    Text("1 ${t.days}", style = Body, fontWeight = FontWeight.Medium, color = Warn)
                }
            }
            Spacer(Modifier.height(24.dp))
            Rise(part(time, 2.4f, 0.6f)) {
                Text(t.lastDay, style = Body, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
            }
            Rise(part(time, 2.7f, 0.6f)) {
                Text(t.extend, style = Body, color = Mute, textAlign = TextAlign.Center)
            }
        }
        Rise(part(time, 3.1f, 0.6f)) {
            Column(Modifier.fillMaxWidth()) {
                MainButton(t.understood, onClick = onClose)
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun LastDayRing(time: Float, pulse: Float, modifier: Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 52f
        val radius = 19f * unit
        val middle = Offset(size.width / 2f, size.height / 2f + 2f * unit)
        val dot = Offset(middle.x, middle.y - 21f * unit)
        val corner = Offset(middle.x - radius, middle.y - radius)
        val box = Size(radius * 2f, radius * 2f)
        val line = Stroke(width = 2f * unit, cap = StrokeCap.Round)
        val shown = settle(part(time, 0f, 0.5f))
        val spent = smooth(part(time, 0.6f, 1.8f))
        val color = lerp(Live, Warn, spent)

        drawArc(Line, RING_START, RING_SWEEP, false, corner, box, alpha = shown, style = line)
        drawArc(color, RING_START, RING_SWEEP * (1f - 0.88f * spent), false, corner, box, alpha = shown, style = line)
        if (pulse > 0f) {
            drawCircle(
                color = Warn,
                radius = (2.2f + 8f * pulse) * unit,
                center = dot,
                alpha = 0.7f * (1f - pulse),
                style = Stroke(width = 0.6f * unit),
            )
        }
        drawCircle(color, radius = 2.2f * unit * shown, center = dot)
    }
}
