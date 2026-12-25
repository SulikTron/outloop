"""v2rayNG-niň koduna Outloop-y goýýar. Ulanyşy: python3 tools/apply.py <v2rayNG bukjasy>

Her çalşyk takyk bir ýerde tapylmaly. Tapylmasa, ýygnamak düşnükli ýazgy bilen durýar.
"""
import pathlib
import re
import shutil
import sys

here = pathlib.Path(__file__).resolve().parent.parent
app = pathlib.Path(sys.argv[1]).resolve() / "V2rayNG" / "app"
main = app / "src" / "main"
code = main / "java" / "com" / "v2ray" / "ang"


def edit(path, *pairs):
    text = path.read_text(encoding="utf-8")
    for old, new, count in pairs:
        found = text.count(old)
        if found != count:
            sys.exit(f"YALNYS: {path.name}: {count} gerek, {found} tapyldy: {old!r}")
        text = text.replace(old, new)
    path.write_text(text, encoding="utf-8")


# Täze faýllar: ekranlar, şriftler, nyşanlar
shutil.copytree(here / "src" / "java", code / "outloop", dirs_exist_ok=True)
shutil.copytree(here / "src" / "res", main / "res", dirs_exist_ok=True)

# Ady, belgisi, wersiýasy
edit(
    app / "build.gradle.kts",
    ('applicationId = "com.v2ray.ang"', 'applicationId = "com.outloop.vpn"', 1),
    ("versionCode = 768", "versionCode = 2", 1),
    ('versionName = "2.4.8"', 'versionName = "1.1"', 1),
    ('"v2rayNG_${versionName}', '"Outloop_${versionName}', 1),
)
for f in main.glob("res/values*/strings.xml"):
    text = f.read_text(encoding="utf-8")
    text = re.sub(r'(<string name="app_name"[^>]*>)[^<]*', r"\1Outloop", text)
    text = re.sub(r'(<string name="notification_channel_service"[^>]*>)[^<]*', r"\1Outloop", text)
    f.write_text(text, encoding="utf-8")
edit(main / "res/values/ic_launcher_background.xml", ("#FFFFFF", "#0F1012", 1))
edit(
    main / "res/xml/shortcuts.xml",
    ('android:targetPackage="com.v2ray.ang"', 'android:targetPackage="com.outloop.vpn"', 4),
)
edit(main / "AndroidManifest.xml", ('android:scheme="v2rayng"', 'android:scheme="outloop"', 1))
edit(
    code / "util/Utils.kt",
    (
        'BuildConfig.APPLICATION_ID.startsWith("com.v2ray.ang")',
        'BuildConfig.APPLICATION_ID.startsWith("com.outloop.vpn")',
        1,
    ),
)
# Paneller abunanyň görnüşini şu ada görä saýlaýar, şonuň üçin asyl ady galýar
edit(code / "util/HttpUtil.kt", ('"v2rayNG/${BuildConfig.VERSION_NAME}"', '"v2rayNG/2.4.8"', 1))
edit(code / "util/HttpUtil.kt", ("import com.v2ray.ang.BuildConfig\n", "", 1))

# Baş ekran we abuna goşmak
edit(
    code / "ui/mobile/main/MainActivity.kt",
    (
        "import com.v2ray.ang.ui.mobile.main.component.MainScreen\n",
        "import com.v2ray.ang.outloop.OutloopImport\nimport com.v2ray.ang.outloop.OutloopScreen\n",
        1,
    ),
    ("MainScreen(mainViewModel, onAction, onNavigate)", "OutloopScreen(mainViewModel, onAction, onNavigate)", 1),
    (
        "mainViewModel.onAction(MainAction.ImportBatchConfig(text))",
        "OutloopImport.start(this, mainViewModel, text)",
        1,
    ),
    (
        "mainViewModel.onAction(MainAction.ImportBatchConfig(reader.readText()))",
        "OutloopImport.start(this, mainViewModel, reader.readText())",
        1,
    ),
)

# Habarnama rugsady açylyş hereketiniň üstünden däl-de, birigende soralsyn
edit(
    code / "ui/mobile/main/MainActivity.kt",
    ("        checkAndRequestPermission(PermissionType.POST_NOTIFICATIONS) {}\n", "", 1),
    (
        "        LauncherManager.startService(this)\n",
        "        checkAndRequestPermission(PermissionType.POST_NOTIFICATIONS) {}\n"
        "        LauncherManager.startService(this)\n",
        1,
    ),
)

# Birikip durka gözegçilik: 5 minutlyk täzeleme we beýleki serwere geçmek
edit(
    code / "core/CoreServiceManager.kt",
    (
        "        launchCore(service, vpnInterface)\n        startNetworkMonitor(service)\n",
        "        launchCore(service, vpnInterface)\n        startNetworkMonitor(service)\n"
        "        com.v2ray.ang.outloop.OutloopKeeper.start(service)\n",
        1,
    ),
    (
        "    fun stopCoreLoop(): Boolean {\n",
        "    fun stopCoreLoop(): Boolean {\n        com.v2ray.ang.outloop.OutloopKeeper.stop()\n",
        1,
    ),
    (
        "    /**\n     * Queries and resets all outbound traffic counters",
        '''    /** Restarts the core in place with the selected profile, also when a previous attempt failed. */
    internal fun outloopReload(wanted: () -> Boolean): Boolean {
        if (isReloading) return false
        val service = getService() ?: return false
        return try {
            isReloading = true
            connectionTestScope.coroutineContext.cancelChildren()
            if (isRunning()) coreController.stopLoop()
            if (!wanted()) return false
            launchCore(service, currentVpnInterface, isReload = true)
            if (!wanted()) {
                // The service was stopped while the core was starting.
                coreController.stopLoop()
                NotificationManager.cancelNotification()
                return false
            }
            true
        } catch (e: Exception) {
            LogUtil.e(AppConfig.TAG, "Outloop: reload failed", e)
            false
        } finally {
            isReloading = false
        }
    }

    /** Delay through the running core, or -1. */
    internal fun outloopDelay(): Long {
        for (second in listOf(false, true)) {
            if (!isRunning() || isReloading) return -1L
            val time = try {
                coreController.measureDelay(SettingsManager.getDelayTestUrl(second))
            } catch (_: Exception) {
                -1L
            }
            if (time > 0) return time
        }
        return -1L
    }

    /**
     * Queries and resets all outbound traffic counters''',
        1,
    ),
)

# Trafik we möhlet faýlyň içinden hem okalsyn (Google Drive başlyk ibermeýär)
edit(
    code / "handler/AngConfigManager.kt",
    (
        "            val count = parseConfigViaSub(configText, it.guid, false)\n",
        "            if (usageInfo == null) usageInfo = com.v2ray.ang.outloop.OutloopImport.infoFromBody(configText)\n"
        "            val count = parseConfigViaSub(configText, it.guid, false)\n",
        1,
    ),
    # Her täzelemeden soň: möhletiň soňky güni bolsa habarnama
    (
        "    fun updateConfigViaSub(it: SubscriptionCache): SubscriptionUpdateResult {\n",
        "    fun updateConfigViaSub(it: SubscriptionCache): SubscriptionUpdateResult {\n"
        "        val result = outloopUpdate(it)\n"
        "        com.v2ray.ang.outloop.OutloopExpiry.check(it.guid)\n"
        "        return result\n"
        "    }\n\n"
        "    private fun outloopUpdate(it: SubscriptionCache): SubscriptionUpdateResult {\n",
        1,
    ),
)

# Beýleki ekranlar hem gara bolsun
edit(
    code / "ui/mobile/compose/Theme.kt",
    ('PREF_UI_MODE_NIGHT, "0") ?: "0"', 'PREF_UI_MODE_NIGHT, "2") ?: "2"', 2),
    ("PREF_DYNAMIC_COLOR, true)", "PREF_DYNAMIC_COLOR, false)", 2),
    ("background = Color(0xFF1C1B1F)", "background = Color(0xFF0F1012)", 1),
    ("surface = Color(0xFF1C1B1F)", "surface = Color(0xFF0F1012)", 1),
    ("secondary = Color(0xFFf97910)", "secondary = Color(0xFF4ADE9E)", 2),
)
print("Outloop goyuldy")
