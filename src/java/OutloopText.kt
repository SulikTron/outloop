package com.v2ray.ang.outloop

import com.v2ray.ang.handler.MmkvManager

/** Outloop-yň öz sazlamalary. */
object OutloopPrefs {
    private const val KEY_LANG = "outloop_lang"
    private const val KEY_AUTO = "outloop_auto_select"

    var lang: String
        get() = MmkvManager.decodeSettingsString(KEY_LANG, "tk") ?: "tk"
        set(value) {
            MmkvManager.encodeSettings(KEY_LANG, value)
        }

    var auto: Boolean
        get() = MmkvManager.decodeSettingsBool(KEY_AUTO, true)
        set(value) {
            MmkvManager.encodeSettings(KEY_AUTO, value)
        }
}

/** Ekrandaky ähli ýazgylar: türkmençe we rusça. */
data class OutloopText(
    val connect: String,
    val connecting: String,
    val choosing: String,
    val connected: String,
    val off: String,
    val traffic: String,
    val expiry: String,
    val server: String,
    val days: String,
    val unlimited: String,
    val servers: String,
    val auto: String,
    val dead: String,
    val add: String,
    val hint: String,
    val addButton: String,
    val adding: String,
    val clipboard: String,
    val qr: String,
    val file: String,
    val added: String,
    val failed: String,
    val empty: String,
    val settings: String,
    val update: String,
    val updateValue: String,
    val subscriptions: String,
    val apps: String,
    val language: String,
    val languageValue: String,
    val logs: String,
    val source: String,
)

private val turkmen = OutloopText(
    connect = "Birikmek",
    connecting = "Birikýär",
    choosing = "Serwer saýlanýar",
    connected = "Birikdi",
    off = "Öçük",
    traffic = "Trafik",
    expiry = "Möhlet",
    server = "Serwer",
    days = "gün",
    unlimited = "Çäksiz",
    servers = "Serwerler",
    auto = "Awto saýlaw",
    dead = "Öçük",
    add = "Abuna goşmak",
    hint = "Link ýa-da JSON",
    addButton = "Goşmak",
    adding = "Garaşyň",
    clipboard = "Buferden almak",
    qr = "QR okatmak",
    file = "Faýldan açmak",
    added = "Goşuldy",
    failed = "Açylmady. Linki barlaň",
    empty = "Abuna ýok",
    settings = "Sazlamalar",
    update = "Obnawit",
    updateValue = "15 minut",
    subscriptions = "Abunalar",
    apps = "Programmalar",
    language = "Dil",
    languageValue = "Türkmen",
    logs = "Ýazgylar",
    source = "Açyk kod",
)

private val russian = OutloopText(
    connect = "Подключить",
    connecting = "Подключение",
    choosing = "Выбор сервера",
    connected = "Подключено",
    off = "Выключено",
    traffic = "Трафик",
    expiry = "Срок",
    server = "Сервер",
    days = "дн.",
    unlimited = "Безлимит",
    servers = "Серверы",
    auto = "Автовыбор",
    dead = "Недоступен",
    add = "Добавить подписку",
    hint = "Ссылка или JSON",
    addButton = "Добавить",
    adding = "Подождите",
    clipboard = "Из буфера",
    qr = "Сканировать QR",
    file = "Открыть файл",
    added = "Добавлено",
    failed = "Не открылось. Проверьте ссылку",
    empty = "Нет подписки",
    settings = "Настройки",
    update = "Обновление",
    updateValue = "15 минут",
    subscriptions = "Подписки",
    apps = "Приложения",
    language = "Язык",
    languageValue = "Русский",
    logs = "Журнал",
    source = "Открытый код",
)

fun outloopText(lang: String): OutloopText = if (lang == "ru") russian else turkmen
