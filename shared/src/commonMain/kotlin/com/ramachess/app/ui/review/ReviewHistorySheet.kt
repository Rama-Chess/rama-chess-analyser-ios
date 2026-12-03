package com.ramachess.app.ui.review

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ramachess.app.data.AppSettings
import com.ramachess.app.i18n.t
import com.ramachess.app.ui.components.RamaDialogButton
import com.ramachess.app.ui.components.RamaDialogCard
import com.ramachess.app.ui.components.RamaDialogHeader
import com.ramachess.app.ui.theme.*
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import jcompat.lang.format

/** One saved review in the list; [id] is only a stable key for this pop-up's lifetime. */
private class HistItem(val id: Int, val json: JSONObject)
private val histWrites by lazy { jcompat.util.concurrent.Executors.newSingleThreadExecutor() }

private val RowShape = RoundedCornerShape(16.dp)
private val PillShape = RoundedCornerShape(999.dp)

/**
 * The Analyser's Review History pop-up (owner, nov05: "make the pop up professional with User can
 * Delete One Or multiple Game reviews").
 *
 * Each saved review is a card: result badge, players, opening, date / moves / accuracy. Tap = open it
 * on the board. The trash icon deletes one; long-press or "Select" switches on check boxes with
 * "Select all" and "Delete (N)". Every delete is written to storage at once and offers Undo for a few
 * seconds (no system alert). The history lives only in [AppSettings] (one JSON list in its own file; each
 * entry holds its own tree + review), so removing the entry there removes the review completely.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReviewHistorySheet(onOpen: (JSONObject) -> Unit, onDismiss: () -> Unit) {
    // Read off the main thread: 100 reviews, each with its whole tree, froze the screen while it composed.
    val items = remember { mutableStateListOf<HistItem>() }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val read = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val arr = AppSettings.reviewHistory()
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { HistItem(i, it) } }
        }
        items.addAll(read)
        loaded = true
    }
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateMapOf<Int, Boolean>() }
    // Undo: the list as it was before the last delete, plus how many went.
    var undoSnapshot by remember { mutableStateOf<List<HistItem>?>(null) }
    var undoCount by remember { mutableIntStateOf(0) }
    var undoKey by remember { mutableIntStateOf(0) }

    // One queue, so a delete and its Undo stay in order; not this screen's scope, closing it must not lose the write.
    fun persist() { val now = items.toList(); histWrites.execute { AppSettings.replaceReviewHistory(JSONArray().apply { now.forEach { put(it.json) } }) } }
    fun delete(ids: Set<Int>) {
        if (ids.isEmpty()) return
        undoSnapshot = items.toList()
        undoCount = items.count { it.id in ids }
        items.removeAll { it.id in ids }
        persist()
        selected.clear()
        selecting = false
        undoKey++
    }
    fun undo() {
        val snap = undoSnapshot ?: return
        items.clear(); items.addAll(snap)
        persist()
        undoSnapshot = null
    }
    LaunchedEffect(undoKey) {
        if (undoSnapshot != null) { delay(5000); undoSnapshot = null }
    }

    val count = items.size
    val selCount = selected.count { it.value }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        RamaDialogCard(maxWidth = 460.dp) {
            RamaDialogHeader(
                title = t("Review History"),
                subtitle = if (!loaded) t("Loading…") else when (count) {
                    0 -> t("No saved reviews")
                    1 -> t("1 saved review")
                    else -> t("{0} saved reviews", count)
                },
                icon = Icons.Filled.History,
                onClose = onDismiss,
            )
            Spacer(Modifier.height(12.dp))

            if (!loaded) com.ramachess.app.ui.components.SkeletonList(rows = 4)
            else if (count == 0) {
                EmptyState()
            } else {
                // Toolbar: hint / selection count on the left, Select · Select all · Cancel on the right.
                Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (selecting) (if (selCount == 1) t("1 selected") else t("{0} selected", selCount))
                        else t("Tap a game to open its review"),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = if (selecting) RamaDark else IosLabelSecondary,
                            fontWeight = if (selecting) FontWeight.SemiBold else FontWeight.Normal, fontSize = 13.sp,
                        ),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    if (selecting) {
                        val all = selCount == count
                        ToolbarButton(if (all) t("Deselect all") else t("Select all")) {
                            if (all) selected.clear() else items.forEach { selected[it.id] = true }
                        }
                        ToolbarButton(t("Cancel")) { selecting = false; selected.clear() }
                    } else {
                        ToolbarButton(t("Select")) { selecting = true }
                    }
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 2.dp),
                ) {
                    items(items, key = { it.id }) { item ->
                        val isSel = selected[item.id] == true
                        HistoryRow(
                            entry = item.json,
                            selecting = selecting,
                            isSelected = isSel,
                            onClick = {
                                if (selecting) { if (isSel) selected.remove(item.id) else selected[item.id] = true }
                                else if (item.json.optString("tree").isNotBlank()) onOpen(item.json)
                            },
                            onLongClick = { if (!selecting) { selecting = true; selected[item.id] = true } },
                            onDelete = { delete(setOf(item.id)) },
                            modifier = Modifier.animateItemPlacement(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            if (undoSnapshot != null) {
                UndoBar(
                    text = if (undoCount == 1) t("Review deleted") else t("{0} reviews deleted", undoCount),
                    onUndo = { undo() },
                )
                Spacer(Modifier.height(8.dp))
            }
            if (selecting) {
                RamaDialogButton(
                    if (selCount > 0) t("Delete ({0})", selCount) else t("Delete"),
                    onClick = { delete(selected.filterValues { it }.keys.toSet()) },
                    destructive = true, enabled = selCount > 0,
                )
            } else {
                RamaDialogButton(t("Close"), onClick = onDismiss)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(
    entry: JSONObject,
    selecting: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val review = entry.optJSONObject("review")
    val white = review?.optString("white")?.takeIf { it.isNotBlank() }
    val black = review?.optString("black")?.takeIf { it.isNotBlank() }
    val players = if (white != null && black != null) "$white vs $black" else entry.optString("label").ifBlank { t("Game") }
    val result = review?.optString("result")?.trim().orEmpty()
    val opening = review?.optString("opening")?.takeIf { it.isNotBlank() }
    val openable = entry.optString("tree").isNotBlank()

    val meta = buildList {
        dateOf(entry)?.let { add(it) }
        entry.optInt("moves").takeIf { it > 0 }?.let { add(if (it == 1) t("1 move") else t("{0} moves", it)) }
    }.joinToString(" · ")
    val wAcc = entry.optInt("wAcc"); val bAcc = entry.optInt("bAcc")

    val border = if (isSelected) RamaGreen else IosSeparator.copy(alpha = 0.6f)
    Row(
        modifier
            .fillMaxWidth()
            .clip(RowShape)
            .background(if (isSelected) RamaGreen.copy(alpha = 0.08f) else IosGroupedBg)
            .border(if (isSelected) 1.5.dp else 1.dp, border, RowShape)
            .combinedClickable(enabled = selecting || openable, onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = 64.dp)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Icon(
                if (isSelected) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isSelected) t("Selected") else t("Not selected"),
                tint = if (isSelected) RamaGreen else IosLabelTertiary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        ResultBadge(result)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                players,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, color = RamaDark, fontSize = 15.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (opening != null) Text(
                opening,
                style = MaterialTheme.typography.bodySmall.copy(color = IosLabelSecondary, fontSize = 12.5.sp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (meta.isNotBlank()) Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall.copy(color = IosLabelSecondary, fontSize = 12.sp),
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                )
                if (wAcc > 0 || bAcc > 0) {
                    Spacer(Modifier.width(8.dp))
                    AccuracyChip(wAcc, bAcc)
                }
            }
        }
        if (!selecting) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.DeleteOutline, t("Delete review"), tint = IosLabelSecondary, modifier = Modifier.size(21.dp)) }
            if (openable) Icon(Icons.Filled.ChevronRight, null, tint = IosLabelTertiary, modifier = Modifier.size(20.dp))
        }
    }
}

/** A small round badge with the game result: green 1-0 / dark 0-1 / grey draw / a review icon when unknown. */
@Composable
private fun ResultBadge(result: String) {
    val label = when (result) { "1-0" -> "1-0"; "0-1" -> "0-1"; "1/2-1/2", "½-½" -> "½-½"; else -> null }
    val bg = when (label) { "1-0" -> RamaGreen.copy(alpha = 0.14f); "0-1" -> IosFill; null -> RamaGreen.copy(alpha = 0.10f); else -> IosFill }
    val fg = when (label) { "1-0" -> RamaGreen; null -> RamaGreen; else -> RamaDark }
    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(bg), contentAlignment = Alignment.Center) {
        if (label != null) Text(label, color = fg, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 1, textAlign = TextAlign.Center)
        else Icon(Icons.Outlined.Insights, null, tint = fg, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun AccuracyChip(w: Int, b: Int) {
    Box(Modifier.clip(PillShape).background(RamaGreen.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(
            t("Accuracy {0} / {1}", if (w > 0) w else "-", if (b > 0) b else "-"),
            color = RamaGreen, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, maxLines = 1,
        )
    }
}

@Composable
private fun ToolbarButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 40.dp).clip(PillShape).clickable(onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = RamaGreen, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, maxLines = 1) }
}

@Composable
private fun UndoBar(text: String, onUndo: () -> Unit) {
    // An inverse pill (dark on light theme, light on dark theme) like a snackbar, inside the pop-up.
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(RamaDark)
            .heightIn(min = 46.dp).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.DeleteOutline, null, tint = IosCard.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, color = IosCard, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Box(
            Modifier.heightIn(min = 40.dp).clip(PillShape).clickable(onClick = onUndo).padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(t("Undo"), color = RamaGreen, fontWeight = FontWeight.Bold, fontSize = 14.5.sp) }
    }
}

@Composable
private fun EmptyState() {
    Column(Modifier.fillMaxWidth().padding(vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(RamaGreen.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Insights, null, tint = RamaGreen, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(t("No game reviews yet"), color = RamaDark, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            t("Run Game Review on a game and it is saved here, ready to open again."),
            style = MaterialTheme.typography.bodyMedium.copy(color = IosLabelSecondary, fontSize = 14.sp, lineHeight = 20.sp),
            textAlign = TextAlign.Center,
        )
    }
}

/** The game's PGN date when it has one, else the day the review was made. */
private fun dateOf(o: JSONObject): String? {
    val pgn = o.optString("date").trim()
    if (pgn.isNotBlank() && !pgn.contains('?')) {
        runCatching {
            val d = jcompat.text.SimpleDateFormat("yyyy.MM.dd", jcompat.util.Locale.US).apply { isLenient = false }.parse(pgn)
            if (d != null) return jcompat.text.SimpleDateFormat("d MMM yyyy", jcompat.util.Locale.getDefault()).format(d)
        }
        return pgn
    }
    val at = o.optLong("completedAt")
    return if (at > 0) jcompat.text.SimpleDateFormat("d MMM yyyy", jcompat.util.Locale.getDefault()).format(jcompat.util.Date(at)) else null
}
