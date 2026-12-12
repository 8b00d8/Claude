package io.github.opendrive.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.opendrive.launcher.R
import io.github.opendrive.launcher.phone.IPhoneLink
import io.github.opendrive.launcher.phone.Notice
import io.github.opendrive.launcher.phone.NoticeHub
import java.text.DateFormat
import java.util.Date

@Composable
fun PhoneScreen(ui: Ui, a: Actions) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth >= 820.dp) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(.95f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PageHeader(stringResource(R.string.phone))
                Dialer(a, Modifier.weight(1f).fillMaxWidth())
            }
            Column(Modifier.weight(1.2f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ConnectionPanel(ui, a)
                MessagesPanel(ui, Modifier.weight(1f).fillMaxWidth())
            }
        } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PageHeader(stringResource(R.string.phone))
            Dialer(a, Modifier.fillMaxWidth().height(560.dp))
            ConnectionPanel(ui, a)
            MessagesPanel(ui, Modifier.fillMaxWidth().height(480.dp))
        }
    }
}

@Composable
private fun ConnectionPanel(ui: Ui, a: Actions) {
    Panel(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // The car's own Bluetooth (calls and music)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Bluetooth, null, tint = if (ui.carPhone != null) C.Accent else C.Dim)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Label(stringResource(R.string.car_bluetooth))
                    Text(ui.carPhone?.name ?: stringResource(R.string.not_connected), style = MaterialTheme.typography.titleMedium, color = C.Text)
                }
                ui.carPhone?.battery?.let { Pill("$it%") }
            }
            Pill(stringResource(R.string.bt_settings), Modifier.clickable { a.go(Page.BLUETOOTH) })
            // Direct iPhone link (Bluetooth LE notifications)
            val st = ui.link
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Ic.Phone, null, tint = if (st == IPhoneLink.Status.CONNECTED) C.Ok else C.Dim)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Label(stringResource(R.string.iphone_link))
                    Text(
                        when (st) {
                            IPhoneLink.Status.CONNECTED -> stringResource(R.string.link_connected, ui.linkName ?: "iPhone")
                            IPhoneLink.Status.CONNECTING -> stringResource(R.string.link_connecting)
                            IPhoneLink.Status.WAITING -> stringResource(R.string.link_waiting)
                            IPhoneLink.Status.NO_PERMISSION -> stringResource(R.string.link_permission)
                            IPhoneLink.Status.BLUETOOTH_OFF -> stringResource(R.string.link_bt_off)
                            IPhoneLink.Status.UNSUPPORTED -> stringResource(R.string.link_unsupported)
                            IPhoneLink.Status.OFF -> stringResource(R.string.link_off)
                        },
                        style = MaterialTheme.typography.titleMedium, color = C.Text,
                    )
                }
            }
            if (st == IPhoneLink.Status.WAITING || st == IPhoneLink.Status.CONNECTING) {
                Text(stringResource(R.string.link_steps), style = MaterialTheme.typography.bodyMedium, color = C.Dim)
            }
            Segmented(
                listOf(stringResource(R.string.off), stringResource(R.string.on)),
                if (st == IPhoneLink.Status.OFF) 0 else 1,
            ) { a.toggle("iphone", it == 1) }
        }
    }
}

@Composable
private fun MessagesPanel(ui: Ui, modifier: Modifier) {
    Panel(modifier, padding = 18.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(stringResource(R.string.messages_alerts), Modifier.weight(1f))
                if (ui.notices.isNotEmpty()) RoundButton(Ic.Clear, stringResource(R.string.clear_all), NoticeHub::clearAll, size = 44.dp)
            }
            if (ui.notices.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Ic.Message, null, Modifier.size(48.dp), tint = C.Dim)
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.no_messages), style = MaterialTheme.typography.bodyLarge, color = C.Dim)
                    }
                }
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(ui.notices, key = { it.id }) { NoticeCard(it) }
            }
        }
    }
}

@Composable
private fun NoticeCard(n: Notice) {
    Column(Modifier.fillMaxWidth().chip(C.Small).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).clip(squircle()).background(if (n.call) C.Ok else C.Accent), contentAlignment = Alignment.Center) {
                Icon(if (n.call) Ic.Call else if (n.isMessage) Ic.Message else Ic.Bell, null, Modifier.size(16.dp), tint = C.OnAccent)
            }
            Spacer(Modifier.width(10.dp))
            Label(n.appName + if (n.source == Notice.Source.IPHONE) " · iPhone" else "", Modifier.weight(1f))
            Label(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(n.time)))
            Spacer(Modifier.width(6.dp))
            Icon(Ic.Close, stringResource(R.string.close), Modifier.size(22.dp).clickable { NoticeHub.dismiss(n) }, tint = C.Dim)
        }
        Spacer(Modifier.height(6.dp))
        if (n.title.isNotEmpty()) Text(n.title, style = MaterialTheme.typography.titleMedium, color = C.Text, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (n.text.isNotEmpty()) Text(n.text, style = MaterialTheme.typography.bodyLarge, color = C.Text.copy(alpha = .85f), maxLines = 4, overflow = TextOverflow.Ellipsis)
        if (n.actions.isNotEmpty()) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            n.actions.forEachIndexed { i, act ->
                Box(
                    Modifier.clip(BtnShape)
                        .background(if (n.call) (if (i == 0) C.Ok else C.Warm) else C.Button)
                        .clickable { act.run() }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) { Text(act.label, style = MaterialTheme.typography.labelLarge, color = if (n.call) Color.White else C.Text) }
            }
        }
    }
}
