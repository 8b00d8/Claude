package io.github.opendrive.launcher.phone

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class NoticeAction(val label: String, val run: () -> Unit)

/** A message, call or alert, from the iPhone (Bluetooth LE link) or posted on the head unit. */
data class Notice(
    val id: String,
    val source: Source,
    val app: String,
    val appName: String,
    val title: String,
    val text: String,
    val time: Long,
    val call: Boolean = false,
    val actions: List<NoticeAction> = emptyList(),
    val dismiss: (() -> Unit)? = null,
) {
    enum class Source { IPHONE, CAR }

    val isMessage: Boolean
        get() = !call && (app in MESSAGE_APPS || appName.contains("message", true) || appName.contains("sms", true))

    companion object {
        val MESSAGE_APPS = setOf(
            "com.apple.MobileSMS", "net.whatsapp.WhatsApp", "jp.naver.line", "com.facebook.Messenger",
            "ph.telegra.Telegraph", "com.whatsapp", "jp.naver.line.android", "com.facebook.orca",
            "org.telegram.messenger", "com.google.android.apps.messaging",
        )
    }
}

/** Every notice the launcher shows, newest first, plus the one shown as a banner right now. */
object NoticeHub {
    private val _all = MutableStateFlow<List<Notice>>(emptyList())
    val all: StateFlow<List<Notice>> = _all.asStateFlow()

    private val _banner = MutableStateFlow<Notice?>(null)
    val banner: StateFlow<Notice?> = _banner.asStateFlow()

    fun post(n: Notice, banner: Boolean = true) {
        _all.update { list -> (listOf(n) + list.filter { it.id != n.id }).sortedByDescending { it.time }.take(60) }
        if (banner) _banner.value = n
    }

    fun remove(id: String) {
        _all.update { list -> list.filter { it.id != id } }
        if (_banner.value?.id == id) _banner.value = null
    }

    fun dismiss(n: Notice) {
        n.dismiss?.invoke()
        remove(n.id)
    }

    fun clearAll() {
        _all.value.forEach { it.dismiss?.invoke() }
        _all.value = emptyList()
        _banner.value = null
    }

    fun hideBanner() { _banner.value = null }
}
