package com.v2ray.ang.outloop

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.v2ray.ang.R
import com.v2ray.ang.dto.entities.ServersCache
import com.v2ray.ang.dto.entities.SubscriptionUsageInfo
import com.v2ray.ang.extension.toast
import com.v2ray.ang.extension.toastError
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.ui.mobile.main.MainAction
import com.v2ray.ang.ui.mobile.main.MainStatus
import com.v2ray.ang.ui.mobile.main.component.MainDestination
import com.v2ray.ang.util.Utils
import com.v2ray.ang.vm.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

internal val Back = Color(0xFF0F1012)
internal val Ink = Color(0xFFF4F4F2)
internal val Mute = Color(0xFF9A9BA0)
internal val Line = Color(0xFF26282C)
internal val Frame = Color(0xFF3A3C42)
internal val Idle = Color(0xFF5B5D63)
internal val Live = Color(0xFF4ADE9E)

private val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
)
private val Caveat = FontFamily(Font(R.font.caveat_regular))

/** Programmanyň ýeke-täk ýazgy ölçegi. */
internal val Body = TextStyle(
    fontFamily = Manrope,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
    color = Ink,
)

/** Halkanyň çyzylyşy: baş ekranda we açylyş hereketinde şol bir görnüş. */
internal const val RING_START = 298.4f
internal const val RING_SWEEP = 303.2f

private const val SOURCE_URL = "https://github.com/SulikTron/outloop"
private const val PICK_TIMEOUT_MS = 12_000L
private const val PING_EVERY_MS = 60_000L
private const val UPDATE_EVERY_MS = 5 * 60_000L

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
    var code by rememberSaveable { mutableStateOf("") }
    var refreshing by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var reminder by remember { mutableStateOf(false) }
    val spots = remember { mutableStateMapOf<Guide, Rect>() }
    var guide by rememberSaveable {
        val fresh = !OutloopPrefs.guideSeen && MmkvManager.decodeAllServerList().isEmpty()
        mutableStateOf(if (fresh) Guide.Hello else Guide.None)
    }
    val scope = rememberCoroutineScope()
    val t = outloopText(lang)

    fun mark(step: Guide): Modifier = Modifier.onGloballyPositioned { spots[step] = it.boundsInRoot() }

    fun leaveGuide() {
        guide = Guide.None
        OutloopPrefs.guideSeen = true
    }

    fun closeReminder() {
        OutloopExpiry.seen(ui.selectedGroupId, info)
        reminder = false
    }

    fun toggle() {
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
    }

    // Kody täzeleýär. Birikip duran bolsa, iň çalt serwere täzeden birigýär.
    fun refresh() {
        if (refreshing || loading || pick != Pick.None) return
        if (servers.isEmpty()) {
            page = Page.Add
            return
        }
        refreshing = true
        scope.launch {
            try {
                val updated = OutloopImport.refresh(viewModel, ui.selectedGroupId)
                if (updated) context.toast(t.refreshed) else context.toastError(t.failed)
                if (viewModel.uiState.value.isRunning) {
                    if (auto) pick = Pick.Switch else onAction(MainAction.RestartService)
                }
            } finally {
                refreshing = false
            }
        }
    }

    BackHandler(enabled = page != Page.Home || guide != Guide.None || reminder) {
        if (guide != Guide.None) leaveGuide() else if (page == Page.Home) closeReminder()
        page = Page.Home
    }

    // Abuna goşulandan soň baş sahypa.
    var seenAdded by remember { mutableStateOf(addedCount) }
    LaunchedEffect(addedCount) {
        if (addedCount != seenAdded) {
            seenAdded = addedCount
            page = Page.Home
            code = ""
            if (guide == Guide.Submit) guide = if (ui.isRunning) Guide.Refresh else Guide.Connect
        }
    }
    // Öwredijide kod açylmasa, yzyna: kody täzeden kopyalamak.
    LaunchedEffect(importing) {
        if (importing) {
            sending = true
        } else if (sending) {
            sending = false
            if (guide == Guide.Submit) {
                code = ""
                guide = Guide.Copy
            }
        }
    }
    LaunchedEffect(guide, ui.isRunning) {
        if (guide == Guide.Wait && ui.isRunning) {
            delay(1_800)
            page = Page.Home
            guide = Guide.Refresh
        }
    }

    // VPN öçükkä we programma açykka 5 minutda bir sessiz täzeleme.
    LaunchedEffect(ui.isRunning, ui.selectedGroupId) {
        if (ui.isRunning) return@LaunchedEffect
        while (true) {
            if (pick == Pick.None && !refreshing && !starting) {
                OutloopImport.refreshIfOld(viewModel, ui.selectedGroupId, UPDATE_EVERY_MS)
            }
            delay(UPDATE_EVERY_MS)
        }
    }

    // Boş däl toparlar.
    LaunchedEffect(ui.selectedGroupId, ui.groups, servers) {
        withContext(Dispatchers.IO) {
            val filled = ui.groups
                .filter { it.id.isNotEmpty() && MmkvManager.decodeServerList(it.id).isNotEmpty() }
                .map { it.id to it.remarks }
            filledGroups = filled
        }
    }
    // Möhlet her minutda barlanýar. Soňky gün ýatlatma her 5 sagatdan çykýar.
    LaunchedEffect(ui.selectedGroupId, servers) {
        while (true) {
            val usage = withContext(Dispatchers.IO) {
                MmkvManager.decodeSubscription(ui.selectedGroupId)?.usageInfo
            }
            info = usage
            reminder = OutloopExpiry.screenDue(ui.selectedGroupId, usage)
            delay(60_000)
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
        val candidates = withContext(Dispatchers.IO) { MmkvManager.decodeServerList(ui.selectedGroupId) }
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
        } else {
            if (best != null) viewModel.updateSelectedGuid(best)
            onAction(MainAction.RestartService)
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

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Back)
    ) {
        // Ýazgy, düwme, halka we aralyklar ekrana görä bile ulalýar ýa-da kiçelýär.
        val screen = LocalDensity.current
        val scale = minOf(maxWidth / 384.dp, maxHeight / 780.dp).coerceIn(0.84f, 1.35f)
        val scaled = Density(screen.density * scale, screen.fontScale.coerceIn(0.9f, 1.15f))

        CompositionLocalProvider(LocalDensity provides scaled) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                Box(
                    Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxSize()
                        .padding(horizontal = 20.dp)
                ) {
                    when {
                        guide == Guide.Hello -> HelloPage(
                            t = t,
                            onLanguage = {
                                lang = if (lang == "ru") "tk" else "ru"
                                OutloopPrefs.lang = lang
                            },
                            onShow = { guide = Guide.Copy },
                            onSkip = { leaveGuide() },
                        )

                        guide == Guide.Copy -> CopyPage(
                            t = t,
                            onDone = {
                                page = Page.Home
                                guide = Guide.Plus
                            },
                            onSkip = { leaveGuide() },
                        )

                        page == Page.Home && guide == Guide.None && reminder -> ExpiryPage(
                            t = t,
                            onClose = { closeReminder() },
                        )

                        page == Page.Home -> HomePage(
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
                                ?: if (servers.isEmpty()) t.empty else t.auto,
                            spinning = refreshing || loading || pick == Pick.Switch,
                            guide = guide,
                            mark = ::mark,
                            onMenu = { page = Page.Settings },
                            onAdd = { page = Page.Add },
                            onServers = { page = if (servers.isEmpty()) Page.Add else Page.Servers },
                            onRefresh = { refresh() },
                            onToggle = { toggle() },
                        )

                        page == Page.Servers -> ServersPage(
                            t = t,
                            servers = servers,
                            groups = filledGroups,
                            groupId = ui.selectedGroupId,
                            selected = ui.selectedGuid,
                            auto = auto,
                            spinning = refreshing || loading,
                            onBack = { page = Page.Home },
                            onRefresh = { refresh() },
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

                        page == Page.Add -> AddPage(
                            t = t,
                            text = code,
                            onText = { code = it },
                            busy = importing,
                            mark = ::mark,
                            onBack = { page = Page.Home },
                            onSubmit = {
                                (context as? ComponentActivity)?.let { OutloopImport.start(it, viewModel, code) }
                            },
                            onClipboard = {
                                (context as? ComponentActivity)?.let {
                                    OutloopImport.start(it, viewModel, OutloopImport.clipboard(it))
                                }
                            },
                            onQr = { onAction(MainAction.ImportQRcode) },
                            onFile = { onAction(MainAction.ImportConfigLocal) },
                        )

                        else -> SettingsPage(
                            t = t,
                            onBack = { page = Page.Home },
                            onSubscriptions = { onNavigate(MainDestination.Subscriptions) },
                            onApps = { onNavigate(MainDestination.PerAppProxy) },
                            onLanguage = {
                                lang = if (lang == "ru") "tk" else "ru"
                                OutloopPrefs.lang = lang
                            },
                            onHelp = {
                                page = Page.Home
                                guide = Guide.Copy
                            },
                            onLogs = { onNavigate(MainDestination.Logcat) },
                            onSource = { Utils.openUri(context, SOURCE_URL) },
                        )
                    }
                }
            }

            spots[guide]?.let { target ->
                when (guide) {
                    Guide.Plus -> Pointer(target, "2 / 4", t.tapHere, above = false, round = true, halo = true) {
                        page = Page.Add
                        guide = Guide.Paste
                    }

                    Guide.Paste -> Pointer(target, "3 / 4", t.tapPaste, above = false, round = false, halo = true) {
                        val copied = OutloopImport.clipboard(context).trim()
                        if (copied.isEmpty()) {
                            context.toast(t.copyFirst)
                            guide = Guide.Copy
                        } else {
                            code = copied
                            guide = Guide.Submit
                        }
                    }

                    Guide.Submit -> Pointer(target, "3 / 4", t.tapAdd, above = false, round = false, halo = !importing) {
                        if (!importing) {
                            (context as? ComponentActivity)?.let { OutloopImport.start(it, viewModel, code) }
                        }
                    }

                    // Halka baş ekrandaky ýaly galýar, töweregine hiç zat çyzylmaýar.
                    Guide.Connect -> Pointer(target, "4 / 4", t.tapConnect, above = true, round = true, halo = false) {
                        OutloopPrefs.guideSeen = true
                        guide = Guide.Wait
                        if (!ui.isRunning) toggle()
                    }

                    Guide.Refresh -> Pointer(target, t.ready, t.tapRefresh, above = true, round = true, halo = true) {
                        leaveGuide()
                        refresh()
                    }

                    else -> Unit
                }
            }
        }
    }
}

private fun fastest(servers: List<String>): String? = servers
    .mapNotNull { guid ->
        val delay = MmkvManager.decodeServerAffiliationInfo(guid)?.testDelayMillis ?: 0L
        if (delay > 0) guid to delay else null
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
    spinning: Boolean,
    guide: Guide,
    mark: (Guide) -> Modifier,
    onMenu: () -> Unit,
    onAdd: () -> Unit,
    onServers: () -> Unit,
    onRefresh: () -> Unit,
    onToggle: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopRow(
            title = if (guide == Guide.Connect) "" else "Outloop",
            leftIcon = R.drawable.ic_menu_24dp,
            onLeft = onMenu,
            rightIcon = R.drawable.ic_add_24dp,
            onRight = onAdd,
            rightModifier = mark(Guide.Plus),
        )
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .alpha(if (guide == Guide.Plus || guide == Guide.Refresh) 0f else 1f),
        ) {
            val ring = minOf(200.dp, maxHeight - 84.dp).coerceAtLeast(88.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Ring(
                    color = if (running) Live else Idle,
                    modifier = mark(Guide.Connect)
                        .size(ring)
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
        }
        if (info != null && (info.total > 0 || info.used > 0)) {
            ValueRow(t.traffic, traffic(info, t))
        }
        if (info != null && info.expire > 0) {
            val days = OutloopExpiry.daysLeft(info.expire)
            ValueRow(t.expiry, "$days ${t.days}", color = if (days <= 1) Warn else Ink)
        } else if (info != null && (info.total > 0 || info.used > 0)) {
            ValueRow(t.expiry, t.unlimited)
        }
        LineRow(onServers) {
            Tap(onRefresh, mark(Guide.Refresh).size(44.dp)) { Spinner(spinning, t.refresh) }
            Spacer(Modifier.width(4.dp))
            Text(server, style = Body, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Glyph(R.drawable.ic_expand_more_24dp, Mute, Modifier.rotate(-90f))
        }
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
    spinning: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onGroup: (String) -> Unit,
    onAuto: () -> Unit,
    onServer: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        TopRow(t.servers, R.drawable.ic_arrow_back_24dp, onBack, R.drawable.ic_refresh_24dp, onRefresh, spinning = spinning)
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
    text: String,
    onText: (String) -> Unit,
    busy: Boolean,
    mark: (Guide) -> Modifier,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
    onClipboard: () -> Unit,
    onQr: () -> Unit,
    onFile: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        TopRow(t.add, R.drawable.ic_arrow_back_24dp, onBack)
        BasicTextField(
            value = text,
            onValueChange = onText,
            textStyle = Body,
            cursorBrush = SolidColor(Live),
            modifier = mark(Guide.Paste)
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
        MainButton(
            text = if (busy) t.adding else t.addButton,
            modifier = mark(Guide.Submit),
            enabled = !busy && text.isNotBlank(),
            busy = busy,
            onClick = onSubmit,
        )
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
    onHelp: () -> Unit,
    onLogs: () -> Unit,
    onSource: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val full = maxHeight
        Column(Modifier.verticalScroll(rememberScrollState())) {
            SettingsRows(t, onBack, onSubscriptions, onApps, onLanguage, onHelp, onLogs, onSource)
            Spacer(Modifier.height((full - 60.dp - 55.dp * 7 - 56.dp).coerceAtLeast(16.dp)))
            Text(
                text = "Created by Anonym",
                fontFamily = Caveat,
                fontSize = 24.sp,
                lineHeight = 36.sp,
                color = Mute,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun SettingsRows(
    t: OutloopText,
    onBack: () -> Unit,
    onSubscriptions: () -> Unit,
    onApps: () -> Unit,
    onLanguage: () -> Unit,
    onHelp: () -> Unit,
    onLogs: () -> Unit,
    onSource: () -> Unit,
) {
    Column {
        TopRow(t.settings, R.drawable.ic_arrow_back_24dp, onBack)
        ActionRow(t.update, t.updateValue)
        ActionRow(t.subscriptions, "", onSubscriptions)
        ActionRow(t.apps, "", onApps)
        ActionRow(t.language, t.languageValue, onLanguage)
        ActionRow(t.help, "", onHelp)
        ActionRow(t.logs, "", onLogs)
        ActionRow(t.source, "GitHub", onSource)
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
            startAngle = RING_START,
            sweepAngle = RING_SWEEP,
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
    rightModifier: Modifier = Modifier,
    spinning: Boolean = false,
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
            Tap(onRight, rightModifier.size(44.dp)) {
                if (rightIcon == R.drawable.ic_refresh_24dp) Spinner(spinning, null) else Glyph(rightIcon, Mute)
            }
        } else {
            Spacer(Modifier.size(44.dp))
        }
    }
}

@Composable
private fun Tap(
    onClick: () -> Unit,
    modifier: Modifier = Modifier.size(44.dp),
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
    ) { content() }
}

@Composable
private fun Glyph(icon: Int, color: Color, modifier: Modifier = Modifier, name: String? = null) {
    Icon(
        painter = painterResource(icon),
        contentDescription = name,
        tint = color,
        modifier = modifier.size(22.dp),
    )
}

/** Täzeleme nyşany: iş gidýärkä aýlanýar. */
@Composable
private fun Spinner(spinning: Boolean, name: String?) {
    if (!spinning) {
        Glyph(R.drawable.ic_refresh_24dp, Mute, name = name)
        return
    }
    val angle by rememberInfiniteTransition(label = "refresh").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "angle",
    )
    Glyph(R.drawable.ic_refresh_24dp, Live, Modifier.rotate(angle), name)
}

/** Esasy düwme: ak. */
@Composable
internal fun MainButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (busy) Frame else Ink)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Glyph(icon, Back)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Body, fontWeight = FontWeight.Medium, color = if (busy) Ink else Back)
    }
}

/** Ikinji düwme: diňe inçe çarçuwa. */
@Composable
internal fun FrameButton(text: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, Frame, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        Text(text, style = Body, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun TextTap(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = Body,
        color = Mute,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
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
private fun ValueRow(name: String, value: String, color: Color = Ink) {
    LineRow {
        Text(name, style = Body, color = Mute)
        Spacer(Modifier.width(16.dp))
        Text(value, style = Body, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
