package com.v2ray.ang.outloop

import com.v2ray.ang.handler.MmkvManager

/** Outloop-yň öz sazlamalary. */
object OutloopPrefs {
    private const val KEY_LANG = "outloop_lang"
    private const val KEY_AUTO = "outloop_auto_select"
    private const val KEY_GUIDE = "outloop_guide_seen"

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

    var guideSeen: Boolean
        get() = MmkvManager.decodeSettingsBool(KEY_GUIDE, false)
        set(value) {
            MmkvManager.encodeSettings(KEY_GUIDE, value)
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
    val refresh: String,
    val refreshed: String,
    val welcome: String,
    val question: String,
    val show: String,
    val know: String,
    val skip: String,
    val copyTitle: String,
    val copyText: String,
    val copied: String,
    val copyFirst: String,
    val tapHere: String,
    val tapPaste: String,
    val tapAdd: String,
    val tapConnect: String,
    val ready: String,
    val tapRefresh: String,
    val help: String,
    val otherLanguage: String,
    val lastDay: String,
    val extend: String,
    val understood: String,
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
    add = "Kod goşmak",
    hint = "Kody şu ýere goýuň",
    addButton = "Goşmak",
    adding = "Garaşyň",
    clipboard = "Buferden almak",
    qr = "QR okatmak",
    file = "Faýldan açmak",
    added = "Goşuldy",
    failed = "Açylmady. Kody barlaň",
    empty = "Kod ýok",
    settings = "Sazlamalar",
    update = "Obnawit",
    updateValue = "5 minut",
    subscriptions = "Kodlar",
    apps = "Programmalar",
    language = "Dil",
    languageValue = "Türkmen",
    logs = "Ýazgylar",
    source = "Açyk kod",
    refresh = "Täzelemek",
    refreshed = "Täzelendi",
    welcome = "Hoş geldiňiz",
    question = "Kody nädip goýmaly?",
    show = "Görkez",
    know = "Özüm bilýärin",
    skip = "Geç",
    copyTitle = "Koduňyzy kopyalaň",
    copyText = "Satyn alan koduňyza basyp saklaň,\nsoň «Kopyala» saýlaň",
    copied = "Kopyaladym",
    copyFirst = "Ilki kody kopyalaň",
    tapHere = "Şu ýere basyň",
    tapPaste = "Basyň, kod özi goýulýar",
    tapAdd = "Indi «Goşmak» basyň",
    tapConnect = "Birikmek üçin basyň",
    ready = "Taýýar",
    tapRefresh = "Haýallasa, şuny basyň",
    help = "Nädip ulanmaly?",
    otherLanguage = "Русский",
    lastDay = "Siziň 1 günüňiz galypdyr. Uzaltmalymy?",
    extend = "Eger uzaltmaly bolsa, admin bilen habarlaşyň!",
    understood = "Düşündim",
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
    add = "Добавить код",
    hint = "Вставьте код сюда",
    addButton = "Добавить",
    adding = "Подождите",
    clipboard = "Из буфера",
    qr = "Сканировать QR",
    file = "Открыть файл",
    added = "Добавлено",
    failed = "Не открылось. Проверьте код",
    empty = "Нет кода",
    settings = "Настройки",
    update = "Обновление",
    updateValue = "5 минут",
    subscriptions = "Коды",
    apps = "Приложения",
    language = "Язык",
    languageValue = "Русский",
    logs = "Журнал",
    source = "Открытый код",
    refresh = "Обновить",
    refreshed = "Обновлено",
    welcome = "Добро пожаловать",
    question = "Как вставить код?",
    show = "Показать",
    know = "Я знаю",
    skip = "Пропустить",
    copyTitle = "Скопируйте код",
    copyText = "Нажмите и удерживайте купленный код,\nзатем выберите «Копировать»",
    copied = "Скопировал",
    copyFirst = "Сначала скопируйте код",
    tapHere = "Нажмите сюда",
    tapPaste = "Нажмите, код вставится сам",
    tapAdd = "Теперь нажмите «Добавить»",
    tapConnect = "Нажмите, чтобы подключиться",
    ready = "Готово",
    tapRefresh = "Если медленно, нажмите сюда",
    help = "Как пользоваться?",
    otherLanguage = "Türkmençe",
    lastDay = "У вас остался 1 день. Продлить?",
    extend = "Если нужно продлить, напишите админу!",
    understood = "Понятно",
)

fun outloopText(lang: String): OutloopText = if (lang == "ru") russian else turkmen
