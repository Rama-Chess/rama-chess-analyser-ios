// Rama Chess Analyser - GPL-3.0. The side menu (owner dec03): the ☰ icon beside "Rama Chess Analyser" opens it.
// Pieces & Board, Pro (all engines) + Restore Purchases, Engines, Credits & Licences, Source, More apps, Light / Dark mode.
// No sign-in: the Apple ID is the account, the notes are backed up in the user's own iCloud.
package com.ramachess.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ramachess.app.data.AppSettings
import com.ramachess.app.data.Subscription
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.theme.*

/** Open / closed, set by the ☰ icon in the Analyser's title row; drawn over everything by AnalyserAppRoot. */
object SideMenuState { var isOpen by mutableStateOf(false) }

const val SOURCE_URL = "https://github.com/Rama-Chess/rama-chess-analyser-ios"
const val MORE_APPS_URL = "https://apps.apple.com/app/id6834439663"

@Composable
fun SideMenu(open: Boolean, onClose: () -> Unit, onEngines: () -> Unit, onCredits: () -> Unit) {
    var showPieces by remember { mutableStateOf(false) }
    var showPro by remember { mutableStateOf(false) }
    val uri = LocalUriHandler.current

    AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose))
    }
    AnimatedVisibility(open, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) {
        Column(Modifier.fillMaxHeight().width(300.dp).background(RamaWhite)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
            .statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Chess Analyser", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = RamaDark)
                    Text(if (Subscription.active) t("Pro · every engine") else t("Free · 2 engines"), fontSize = 13.sp,
                        color = if (Subscription.active) RamaGreen else IosLabelSecondary)
                }
                Box(Modifier.size(36.dp).clip(CircleShape).background(IosFill).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, t("Close"), tint = RamaDark, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(14.dp))

            MenuGroup {
                MenuRow(Icons.Filled.GridOn, t("Pieces & Board"), t("Piece set and board colours")) { showPieces = true }
            }
            Spacer(Modifier.height(12.dp))
            MenuGroup {
                if (Subscription.active) {
                    MenuRow(Icons.Filled.WorkspacePremium, t("Pro is active"), t("Manage or cancel in the App Store"), tint = RamaGreen) { Subscription.manage() }
                } else {
                    MenuRow(Icons.Filled.WorkspacePremium, t("Get Pro · all engines, 5 at once"),
                        t("{0} · up to 5 engines at once, all cores", Subscription.storePrice ?: Subscription.PRICE_TEXT), tint = RamaGreen) { showPro = true }
                }
                MenuDivider()
                MenuRow(Icons.Filled.Restore, t("Restore Purchases"), t("Bought before? Get Pro back on this iPhone")) {
                    Subscription.busy = true; Subscription.restore()
                }
                Subscription.lastError?.let {
                    Text(it, color = RamaRed, fontSize = 12.sp, modifier = Modifier.padding(start = 48.dp, end = 12.dp, bottom = 8.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            MenuGroup {
                MenuRow(Icons.Filled.Memory, t("Engines"), t("Download, delete, storage")) { onClose(); onEngines() }
                MenuDivider()
                MenuRow(Icons.Filled.Gavel, t("Credits & Licences"), t("The engines' authors and licences")) { onClose(); onCredits() }
                MenuDivider()
                MenuRow(Icons.Filled.Code, t("Source code"), t("Open source (GPL-3.0) on GitHub")) { uri.openUri(SOURCE_URL) }
                MenuDivider()
                // owner dec05: "add more apps option" - Rama Chess on the App Store (its page lists our other apps too)
                MenuRow(Icons.Filled.Apps, t("More apps"), t("Rama Chess: play bots, puzzles, online games")) { runCatching { uri.openUri(MORE_APPS_URL) } }
            }
            Spacer(Modifier.height(12.dp))
            MenuGroup {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.DarkMode, null, tint = RamaDark, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Text(t("Appearance"), color = RamaDark, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("light" to t("Light"), "dark" to t("Dark"), "system" to t("Auto")).forEach { (id, label) ->
                        val on = AppSettings.themeMode == id
                        Box(Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp))
                            .background(if (on) RamaGreen else IosFill).clickable { AppSettings.setTheme(id) },
                            contentAlignment = Alignment.Center) {
                            Text(label, color = if (on) Color.White else RamaDark, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Cloud, null, tint = IosLabelSecondary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(t("Your saved games and notes are backed up in your iCloud. No account needed."),
                    color = IosLabelSecondary, fontSize = 12.sp, lineHeight = 16.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showPieces) PiecesBoardDialog(onDismiss = { showPieces = false })
    if (showPro) UpgradeDialog(feature = t("Every engine"), onDismiss = { showPro = false })
}

@Composable
private fun MenuGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(IosCard).border(0.5.dp, IosSeparator, RoundedCornerShape(14.dp)), content = content)
}

@Composable
private fun MenuDivider() = Box(Modifier.padding(start = 48.dp).fillMaxWidth().height(0.5.dp).background(IosSeparator))

@Composable
private fun MenuRow(icon: ImageVector, title: String, sub: String?, tint: Color = RamaDark, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = RamaDark, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, color = IosLabelSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Filled.ChevronRight, null, tint = IosLabelSecondary, modifier = Modifier.size(18.dp))
    }
}

/** Pick the board colours and the piece set; the board changes at once. */
@Composable
fun PiecesBoardDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    RamaDialog(title = t("Pieces & Board"), icon = Icons.Filled.GridOn, onDismiss = onDismiss) {
        Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            Text(t("Board"), color = RamaDark, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            BoardThemes.all.chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { b ->
                        val on = AppSettings.boardThemeId == b.id
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                            .border(if (on) 3.dp else 0.5.dp, if (on) RamaGreen else IosSeparator, RoundedCornerShape(8.dp))
                            .clickable { AppSettings.setBoardTheme(b.id) }) {
                            Column(Modifier.fillMaxSize()) {
                                Row(Modifier.weight(1f)) { Box(Modifier.weight(1f).fillMaxHeight().background(b.light)); Box(Modifier.weight(1f).fillMaxHeight().background(b.dark)) }
                                Row(Modifier.weight(1f)) { Box(Modifier.weight(1f).fillMaxHeight().background(b.dark)); Box(Modifier.weight(1f).fillMaxHeight().background(b.light)) }
                            }
                            if (on) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(18.dp)
                                .clip(CircleShape).background(RamaGreen))
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(t("Pieces"), color = RamaDark, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            PieceSets.all.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        val on = AppSettings.pieceSetId == p.id
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(IosFill)
                            .border(if (on) 3.dp else 0.dp, if (on) RamaGreen else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable { AppSettings.setPieceSet(p.id) }.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row {
                                AsyncImage(model = ImageRequest.Builder(ctx).data(PieceSets.assetUri(p.id, "wN")).build(), contentDescription = null, modifier = Modifier.size(28.dp))
                                AsyncImage(model = ImageRequest.Builder(ctx).data(PieceSets.assetUri(p.id, "bK")).build(), contentDescription = null, modifier = Modifier.size(28.dp))
                            }
                            Text(p.label, color = RamaDark, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
