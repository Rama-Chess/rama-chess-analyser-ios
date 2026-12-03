// Rama Chess Analyser - GPL-3.0. The subscribe sheet: Rama Chess Analyser Pro, Rs 199 a month (App Store auto-renew).
package com.ramachess.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramachess.app.data.Subscription
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.theme.*

@Composable
fun UpgradeDialog(
    feature: String,
    onDismiss: () -> Unit,
    message: String? = null,
    suggest: String = "max",
) {
    // Closes by itself once the store says the subscription is active.
    LaunchedEffect(Subscription.active) { if (Subscription.active) onDismiss() }
    val uri = LocalUriHandler.current
    val price = Subscription.storePrice ?: Subscription.PRICE_TEXT
    RamaDialog(
        title = t("Rama Chess Analyser Pro"),
        subtitle = message ?: t("{0} is part of Pro", feature),
        icon = Icons.Filled.WorkspacePremium,
        onDismiss = onDismiss,
        gold = true,
        primary = (if (Subscription.busy) t("Please wait…") else t("Subscribe · {0}", price)) to {
            if (!Subscription.busy) { Subscription.busy = true; Subscription.purchase() }
        },
        primaryEnabled = !Subscription.busy,
        secondary = t("Restore purchase") to { Subscription.restore() },
    ) {
        listOf(
            t("Leela Chess Zero and every other engine"),
            t("Every CPU core of your phone"),
            t("Maximum hash memory your phone allows"),
            t("Several engines at the same time"),
        ).forEach { line ->
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, null, tint = RamaGreen, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(line, color = RamaDark, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(t("Free: Stockfish with 2 threads and 256 MB."), color = IosLabelSecondary, fontSize = 13.sp)
        Subscription.lastError?.let { Text(it, color = RamaRed, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp)) }
        Spacer(Modifier.height(8.dp))
        // App Store rule 3.1.2: price, period, auto-renew, and the terms + privacy links next to the button.
        Text(t("{0}, renews every month until cancelled. Cancel any time in your Apple ID settings, at least 24 hours before the period ends.", price),
            color = IosLabelSecondary, fontSize = 11.sp, lineHeight = 15.sp)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(t("Terms of Use"), color = RamaGreenAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { runCatching { uri.openUri("https://www.apple.com/legal/internet-services/itunes/dev/stdeula/") } })
            Text(t("Privacy Policy"), color = RamaGreenAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { runCatching { uri.openUri("https://ramachess.com/privacy/") } })
            Text(t("Source code"), color = RamaGreenAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { runCatching { uri.openUri("https://ramachess.com/analyser-source/") } })
        }
    }
}
