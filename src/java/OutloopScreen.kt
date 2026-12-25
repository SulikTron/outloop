package com.v2ray.ang.outloop

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.v2ray.ang.R
import com.v2ray.ang.dto.entities.ServersCache
import com.v2ray.ang.dto.entities.SubscriptionUsageInfo
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.ui.mobile.main.MainAction
import com.v2ray.ang.ui.mobile.main.MainStatus
import com.v2ray.ang.ui.mobile.main.component.MainDestination
import com.v2ray.ang.util.Utils
import com.v2ray.ang.vm.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

private val Back = Color(0xFF0F1012)
private val Ink = Color(0xFFF4F4F2)
private val Mute = Color(0xFF9A9BA0)
private val Line = Color(0xFF26282C)
private val Frame = Color(0xFF3A3C42)
private val Idle = Color(0xFF5B5D63)
private val Live = Color(0xFF4ADE9E)

private val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
)
private val Caveat = FontFamily(Font(R.font.caveat_regular))

/** Programmanyň ýeke-täk ýazgy ölçegi. */
private val Body = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
    color = Ink,
)

private const val SOURCE_URL = "https://github.com/SulikTron/outloop"
private const val PICK_TIMEOUT_MS = 12_000L
private const val PING_EVERY_MS = 60_000L

private enum class Page { Home, Servers, Add, Settings }

/** Connect: saýlap birikmek. Switch: birikip durka gowusyna geçmek. */
private enum class Pick { None, Connect, Switch }

@Composable
fun OutloopScreen(
    viewModel: MainViewModel,
    onAction: (MainAction) -> Unit,
    onNavigate: (MainDestination) -> Unit,
) {
    val context = LocalContext.current
    val ui by viewModel.uiState.collectAsStateWithLifecycle()
    val loading by viewModel.isLoading.collectAsStateWithLifecycle()
    val importing by OutloopImport.busy.collectAsStateWithLifecycle()
    val addedCount by OutloopImport.added.collectAsStateWithLifecycle()
    val serverFlow = remember(ui.selectedGroupId) { viewModel.serversForGroup(ui.selectedGroupId) }
    val servers by serverFlow.collectAsStateWithLifecycle()

    var page by rememberSaveable { mutableStateOf(Page.Home) }
    var lang by remember { mutableStateOf(OutloopPrefs.lang) }
    var auto by remember { mutableStateOf(OutloopPrefs.auto) }
    var pick by remember { mutableStateOf(Pick.None) }
    var starting by remember { mutableStateOf(false) }
    var ping by remember { mutableStateOf<Long?>(null) }
    var info by remember { mutableStateOf<SubscriptionUsageInfo?>(null) }
    var filledGroups by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    val t = outloopText(lang)

    BackHandler(enabled = page != Page.Home) { page = Page.Home }

    // Abuna goşulandan soň baş sahypa.
    var seenAdded by remember { mutableStateOf(addedCount) }
    LaunchedEffect(addedCount) {
        if (addedCount != seenAdded) {
            seenAdded = addedCount
            page = Page.Home
        }
    }

    // Trafik, möhlet we boş däl toparlar.
    LaunchedEffect(ui.selectedGroupId, ui.groups, servers) {
        withContext(Dispatchers.IO) {
            val usage = MmkvManager.decodeSubscription(ui.selectedGroupId)?.usageInfo
            val filled = ui.groups
                .filter { it.id.isNotEmpty() && MmkvManager.decodeServerList(it.id).isNotEmpty() }
                .map { it.id to it.remarks }
            info = usage
            filledGroups = filled
        }
    }
    LaunchedEffect(filledGroups, ui.selectedGroupId) {
        if (filledGroups.isNotEmpty() && filledGroups.none { it.first == ui.selectedGroupId }) {
            onAction(MainAction.SelectGroup(filledGroups.first().first))
        }
    }

    // Hiç zat saýlanmadyk bolsa, birinji serwer.
    LaunchedEffect(servers, ui.selectedGuid, ui.isRunning) {
        if (!ui.isRunning && servers.isNotEmpty() && servers.none { it.guid == ui.selectedGuid }) {
            viewModel.updateSelectedGuid(servers.first().guid)
        }
    }

    // Iň çalt serweri saýlamak.
    LaunchedEffect(pick) {
        if (pick == Pick.None) return@LaunchedEffect
        val candidates = servers
        viewModel.onAction(MainAction.TestRealAllServers)
        val finished = withTimeoutOrNull(PICK_TIMEOUT_MS) {
            viewModel.uiState.first { !it.isTesting }
        }
        if (finished == null) viewModel.cancelAllPing()
        val best = withContext(Dispatchers.IO) { fastest(candidates) }
        if (pick == Pick.Connect) {
            if (best != null) viewModel.updateSelectedGuid(best)
            starting = true
            onAction(MainAction.ToggleService)
        } else if (best != null) {
            onAction(MainAction.SelectServer(best))
        }
        pick = Pick.None
    }
    LaunchedEffect(starting, ui.isRunning) {
        if (ui.isRunning) starting = false
        if (starting) {
            delay(8_000)
            starting = false
        }
    }

    // Birigen wagty ping.
    LaunchedEffect(ui.isRunning) {
        ping = null
        if (!ui.isRunning) return@LaunchedEffect
        delay(1_200)
        while (true) {
            if (pick == Pick.None) onAction(MainAction.TestCurrentServer)
            delay(PING_EVERY_MS)
        }
    }
    LaunchedEffect(ui.status) {
        val status = ui.status
        if (status is MainStatus.ConnectionTest) ping = status.result.delayMillis
    }

    // Serwer sanawy açylanda pingler täzelenýär.
    LaunchedEffect(page, loading, ui.selectedGroupId, servers.size) {
        if (page == Page.Servers && !loading && servers.isNotEmpty() && pick == Pick.None) {
            viewModel.onAction(MainAction.TestRealAllServers)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Back)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp)
    ) {
        when (page) {
            Page.Home -> HomePage(
                t = t,
                running = ui.isRunning,
                title = when {
                    pick == Pick.Connect -> t.choosing
                    starting && !ui.isRunning -> t.connecting
                    ui.isRunning -> t.connected
                    else -> t.connect
                },
                detail = when {
                    pick == Pick.Connect || starting -> ""
                    !ui.isRunning -> if (servers.isEmpty()) t.empty else t.off
                    else -> ping?.let { if (it > 0) "$it ms" else t.dead }.orEmpty()
                },
                info = info,
                server = servers.find { it.guid == ui.selectedGuid }?.profile?.remarks
                    ?: if (auto) t.auto else "",
                onMenu = { page = Page.Settings },
                onAdd = { page = Page.Add },
                onServers = { page = if (servers.isEmpty()) Page.Add else Page.Servers },
                onToggle = {
                    when {
                        pick != Pick.None -> {
                            pick = Pick.None
                            viewModel.cancelAllPing()
                        }

                        ui.isRunning -> onAction(MainAction.ToggleService)
                        servers.isEmpty() -> page = Page.Add
                        auto && servers.size > 1 -> pick = Pick.Connect
                        else -> {
                            starting = true
                            onAction(MainAction.ToggleService)
                        }
                    }
                },
            )

            Page.Servers -> ServersPage(
                t = t,
                servers = servers,
                groups = filledGroups,
                groupId = ui.selectedGroupId,
                selected = ui.selectedGuid,
                auto = auto,
                onBack = { page = Page.Home },
                onRefresh = { if (!loading) onAction(MainAction.UpdateSubscriptions) },
                onGroup = { onAction(MainAction.SelectGroup(it)) },
                onAuto = {
                    auto = true
                    OutloopPrefs.auto = true
                    if (ui.isRunning && pick == Pick.None) pick = Pick.Switch
                    page = Page.Home
                },
                onServer = {
                    auto = false
                    OutloopPrefs.auto = false
                    pick = Pick.None
                    onAction(MainAction.SelectServer(it))
                    page = Page.Home
                },
            )

            Page.Add -> AddPage(
                t = t,
                busy = importing,
                onBack = { page = Page.Home },
                onSubmit = { text ->
                    (context as? ComponentActivity)?.let { OutloopImport.start(it, viewModel, text) }
                },
                onClipboard = {
                    (context as? ComponentActivity)?.let {
                        OutloopImport.start(it, viewModel, OutloopImport.clipboard(it))
                    }
                },
                onQr = { onAction(MainAction.ImportQRcode) },
                onFile = { onAction(MainAction.ImportConfigLocal) },
            )

            Page.Settings -> SettingsPage(
                t = t,
                onBack = { page = Page.Home },
                onSubscriptions = { onNavigate(MainDestination.Subscriptions) },
                onApps = { onNavigate(MainDestination.PerAppProxy) },
                onLanguage = {
                    lang = if (lang == "ru") "tk" else "ru"
                    OutloopPrefs.lang = lang
                },
                onLogs = { onNavigate(MainDestination.Logcat) },
                onSource = { Utils.openUri(context, SOURCE_URL) },
            )
        }
    }
}

private fun fastest(servers: List<ServersCache>): String? = servers
    .mapNotNull { server ->
        val delay = MmkvManager.decodeServerAffiliationInfo(server.guid)?.testDelayMillis ?: 0L
        if (delay > 0) server.guid to delay else null
    }
    .minByOrNull { it.second }
    ?.first

// ---------- Sahypalar ----------

@Composable
private fun HomePage(
    t: OutloopText,
    running: Boolean,
    title: String,
    detail: String,
    info: SubscriptionUsageInfo?,
    server: String,
    onMenu: () -> Unit,
    onAdd: () -> Unit,
    onServers: () -> Unit,
    onToggle: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopRow("Outloop", R.drawable.ic_menu_24dp, onMenu, R.drawable.ic_add_24dp, onAdd)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Ring(
                color = if (running) Live else Idle,
                modifier = Modifier
                    .size(200.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = title,
                        onClick = onToggle,
                    ),
            )
            Spacer(Modifier.height(24.dp))
            Text(title, style = Body, fontWeight = FontWeight.Medium)
            Text(detail, style = Body, color = Mute)
        }
        if (info != null && (info.total > 0 || info.used > 0)) {
            ValueRow(t.traffic, traffic(info, t))
        }
        if (info != null && info.expire > 0) {
            ValueRow(t.expiry, "${daysLeft(info.expire)} ${t.days}")
        }
        ValueRow(t.server, server, onServers)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ServersPage(
    t: OutloopText,
    servers: List<ServersCache>,
    groups: List<Pair<String, String>>,
    groupId: String,
    selected: String?,
    auto: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onGroup: (String) -> Unit,
    onAuto: () -> Unit,
    onServer: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopRow(t.servers, R.drawable.ic_arrow_back_24dp, onBack, R.drawable.ic_refresh_24dp, onRefresh)
        if (groups.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                groups.forEach { (id, name) ->
                    Text(
                        text = name,
                        style = Body,
                        color = if (id == groupId) Ink else Mute,
                        maxLines = 1,
                        modifier = Modifier
                            .clickable { onGroup(id) }
                            .padding(vertical = 14.dp),
                    )
                }
            }
        }
        LazyColumn(Modifier.weight(1f)) {
            item {
                LineRow(onAuto) {
                    Text(t.auto, style = Body, color = if (auto) Live else Ink)
                    if (auto) Glyph(R.drawable.ic_action_done, Live)
                }
            }
            items(servers, key = { it.guid }) { server ->
                val delayMs = server.testDelayMillis
                val chosen = !auto && server.guid == selected
                LineRow({ onServer(server.guid) }) {
                    Text(
                        text = server.profile.remarks,
                        style = Body,
                        color = when {
                            chosen -> Live
                            delayMs < 0 -> Mute
                            else -> Ink
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = when {
                            delayMs > 0 -> "$delayMs ms"
                            delayMs < 0 -> t.dead
                            else -> ""
                        },
                        style = Body,
                        color = Mute,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddPage(
    t: OutloopText,
    busy: Boolean,
    onBack: () -> Unit,
    onSubmit: (String) -> Unit,
    onClipboard: () -> Unit,
    onQr: () -> Unit,
    onFile: () -> Unit,
) {
    var text by remember { mutableStateOf("") }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        TopRow(t.add, R.drawable.ic_arrow_back_24dp, onBack)
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            textStyle = Body,
            cursorBrush = SolidColor(Live),
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .border(1.dp, Frame, RoundedCornerShape(14.dp))
                .padding(16.dp),
            decorationBox = { field ->
                if (text.isEmpty()) Text(t.hint, style = Body, color = Mute)
                field()
            },
        )
        Spacer(Modifier.height(14.dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (busy) Frame else Ink)
                .clickable(enabled = !busy && text.isNotBlank()) { onSubmit(text) },
        ) {
            Text(
                text = if (busy) t.adding else t.addButton,
                style = Body,
                fontWeight = FontWeight.Medium,
                color = if (busy) Ink else Back,
            )
        }
        Spacer(Modifier.height(14.dp))
        IconRow(R.drawable.ic_copy, t.clipboard) { if (!busy) onClipboard() }
        IconRow(R.drawable.ic_scan_24dp, t.qr) { if (!busy) onQr() }
        IconRow(R.drawable.ic_file_24dp, t.file) { if (!busy) onFile() }
    }
}

@Composable
private fun SettingsPage(
    t: OutloopText,
    onBack: () -> Unit,
    onSubscriptions: () -> Unit,
    onApps: () -> Unit,
    onLanguage: () -> Unit,
    onLogs: () -> Unit,
    onSource: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopRow(t.settings, R.drawable.ic_arrow_back_24dp, onBack)
        ActionRow(t.update, t.updateValue)
        ActionRow(t.subscriptions, "", onSubscriptions)
        ActionRow(t.apps, "", onApps)
        ActionRow(t.language, t.languageValue, onLanguage)
        ActionRow(t.logs, "", onLogs)
        ActionRow(t.source, "GitHub", onSource)
        Spacer(Modifier.weight(1f))
        Text(
            text = "Created by Anonym",
            fontFamily = Caveat,
            fontSize = 24.sp,
            color = Mute,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 20.dp),
        )
    }
}

// ---------- Bölekler ----------

/** Logo we birikdirýän düwme: ýokarsy açyk halka we nokat. */
@Composable
private fun Ring(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 52f
        val radius = 19f * unit
        val middle = Offset(size.width / 2f, size.height / 2f + 2f * unit)
        drawArc(
            color = color,
            startAngle = 298.4f,
            sweepAngle = 303.2f,
            useCenter = false,
            topLeft = Offset(middle.x - radius, middle.y - radius),
            size = Size(radius * 2f, radius * 2f),
            style = Stroke(width = 2f * unit, cap = StrokeCap.Round),
        )
        drawCircle(color, radius = 2.2f * unit, center = Offset(middle.x, middle.y - 21f * unit))
    }
}

@Composable
private fun TopRow(
    title: String,
    leftIcon: Int,
    onLeft: () -> Unit,
    rightIcon: Int? = null,
    onRight: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tap(onLeft) { Glyph(leftIcon, Mute) }
        Text(title, style = Body, fontWeight = FontWeight.Medium, maxLines = 1)
        if (rightIcon != null) {
            Tap(onRight) { Glyph(rightIcon, Mute) }
        } else {
            Spacer(Modifier.size(44.dp))
        }
    }
}

@Composable
private fun Tap(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
    ) { content() }
}

@Composable
private fun Glyph(icon: Int, color: Color) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(22.dp),
    )
}

@Composable
private fun LineRow(
    onClick: (() -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Line)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = onClick != null) { onClick?.invoke() }
                .height(54.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/** Ady çal, bahasy ak. */
@Composable
private fun ValueRow(name: String, value: String, onClick: (() -> Unit)? = null) {
    LineRow(onClick) {
        Text(name, style = Body, color = Mute)
        Spacer(Modifier.width(16.dp))
        Text(value, style = Body, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Ady ak, bahasy çal. */
@Composable
private fun ActionRow(name: String, value: String, onClick: (() -> Unit)? = null) {
    LineRow(onClick) {
        Text(name, style = Body)
        Text(value, style = Body, color = Mute)
    }
}

@Composable
private fun IconRow(icon: Int, name: String, onClick: () -> Unit) {
    LineRow(onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph(icon, Mute)
            Spacer(Modifier.width(14.dp))
            Text(name, style = Body)
        }
    }
}

// ---------- Hasap ----------

private const val GB = 1024.0 * 1024.0 * 1024.0

private fun traffic(info: SubscriptionUsageInfo, t: OutloopText): String {
    val used = String.format(Locale.US, "%.1f", info.used / GB)
    return if (info.total > 0) {
        "$used / ${String.format(Locale.US, "%.0f", info.total / GB)} GB"
    } else {
        "$used GB / ${t.unlimited}"
    }
}

private fun daysLeft(expireSeconds: Long): Long {
    val left = expireSeconds - System.currentTimeMillis() / 1000
    return if (left <= 0) 0 else (left + 86_399) / 86_400
}
