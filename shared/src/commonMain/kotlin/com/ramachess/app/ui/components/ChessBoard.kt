package com.ramachess.app.ui.components

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.ramachess.app.data.AppSettings
import com.ramachess.app.engine.ChessGame
import com.ramachess.app.engine.Piece
import com.ramachess.app.engine.PieceColor
import com.ramachess.app.engine.Square
import com.ramachess.app.ui.theme.BoardThemes
import com.ramachess.app.ui.theme.PieceSets
import kotlin.math.abs
import kotlin.math.hypot

/**
 * [label] draws a small numbered disc beside the shaft — the puzzle coach numbers the moves of
 * the line it is showing (1, 2, 3 …) so the order is readable at a glance.
 */
data class BoardArrow(val from: Square, val to: Square, val color: Color, val label: String? = null)

@Composable
fun ChessBoard(
    game: ChessGame,
    flipped: Boolean = false,
    selectedSquare: Square? = null,
    legalMoves: List<Square> = emptyList(),
    lastMove: Pair<Square, Square>? = null,
    hintMove: Pair<Square, Square>? = null,
    arrows: List<BoardArrow> = emptyList(),
    highlights: Map<Square, Color> = emptyMap(),
    badges: Map<Square, String> = emptyMap(),
    arrowMode: Boolean = false,
    coordinates: Boolean = true,
    animTrigger: Int = 0,
    animMove: Pair<Square, Square>? = null,
    onDrawArrow: (Square, Square) -> Unit = { _, _ -> },
    onToggleHighlight: (Square) -> Unit = {},
    onDragMove: (Square, Square) -> Unit = { _, _ -> },
    // Which squares a drag may lift, and where they may be dropped. Default = the side to move's
    // legal moves. Play-vs-Bots overrides it so the human can also DRAG a premove during the bot's
    // turn (an empty list means "this square can't be picked up").
    dragTargets: ((Square) -> List<Square>)? = null,
    onSquareClick: (Square) -> Unit = {},
    lastMoveTint: Color? = null,
    modifier: Modifier = Modifier
) {
    val boardTheme = BoardThemes.byId(AppSettings.boardThemeId)
    val pieceSetId = AppSettings.pieceSetId
    val animMs = AppSettings.moveAnimMs()

    val lightColor = boardTheme.light
    val darkColor = boardTheme.dark
    // Marks in the board theme's own family (owner nov05), see BoardThemes.boardMarksFor.
    val marks = remember(boardTheme.id) { com.ramachess.app.ui.theme.boardMarksFor(boardTheme) }
    val highlightColor = marks.selected
    val lastMoveColor = lastMoveTint ?: marks.lastMove   // from + to
    val legalMoveColor = marks.legal
    val hintColor = marks.hint
    val checkColor = Color(0xB8FF2D2D)   // king in check — red square, every screen

    // The square of the side-to-move's king when it is in check. Derived here rather than passed in
    // so Play Bots, Offline, Online, Analyser, Training and Practice all show it without wiring.
    //
    // Deliberately NOT remember()ed: Online play reuses ONE ChessGame instance for the whole game and
    // mutates it in place, so (instance, turn) repeats every full move and a cached value would go
    // stale — the red square would stick to the wrong square. Recomputing is cheap next to the
    // 64-square draw loop this composable already runs, and the scan only happens while in check.
    val checkSquare: Square? = if (!game.isInCheck(game.turn)) null else {
        var found: Square? = null
        outer@ for (r in 0..7) for (f in 0..7) {
            val sq = Square(f, r)
            val p = game.getPiece(sq)
            if (p != null && p.type.lowercaseChar() == 'k' && p.color == game.turn) { found = sq; break@outer }
        }
        found
    }

    val currentFlipped by rememberUpdatedState(flipped)
    val currentOnSquareClick by rememberUpdatedState(onSquareClick)
    val currentArrowMode by rememberUpdatedState(arrowMode)
    val currentOnDrawArrow by rememberUpdatedState(onDrawArrow)
    val currentOnToggleHighlight by rememberUpdatedState(onToggleHighlight)
    val currentOnDragMove by rememberUpdatedState(onDragMove)
    val currentDragTargets by rememberUpdatedState(dragTargets)
    val currentGame by rememberUpdatedState(game)
    val density = LocalDensity.current
    val context = LocalContext.current

    // Force a Left-to-Right layout for the board regardless of the device locale. On RTL-locale
    // devices (Arabic/Hebrew/Urdu/Farsi…) Compose mirrors `Modifier.offset`, which flipped the
    // whole board horizontally — the king and queen appeared swapped and the position looked
    // illegal. Pinning LTR keeps the piece coordinates identical on every device.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
    ) {
        val boardSizePx = constraints.maxWidth.toFloat()
        if (boardSizePx <= 0f) return@BoxWithConstraints
        val sqSize = boardSizePx / 8f
        val sqDp = with(density) { sqSize.toDp() }

        // Animate the just-moved piece ONLY when a move is actually played forward (animTrigger
        // increments). Navigation (Back/Next/jump) does NOT animate — it just renders the stored
        // position — so Back never looks like it "replays a move forward" and there's no double anim.
        //
        // The slide progress is reset to 0 SYNCHRONOUSLY the moment a new animTrigger is observed
        // during composition, so the moved piece is rendered at its ORIGIN on the very first frame.
        // Without this, the new position rendered once with progress still at 1f (piece already at the
        // destination) before the effect snapped it back to the origin to slide — which read as the
        // piece "moving twice"/jumping.
        var animProgress by remember { mutableFloatStateOf(1f) }
        var animFrom by remember { mutableStateOf<Square?>(null) }
        var animTo by remember { mutableStateOf<Square?>(null) }
        var animatedTrigger by remember { mutableIntStateOf(0) }
        if (animTrigger != animatedTrigger) {
            animatedTrigger = animTrigger
            // `animMove` (from -> to) lets the caller animate an explicit slide; for Back navigation
            // it's the undone move reversed (to -> from) so the piece glides backward. Falls back to
            // the highlighted last move for simple forward play.
            val lm = animMove ?: lastMove
            if (animTrigger > 0 && lm != null) {
                animFrom = lm.first; animTo = lm.second; animProgress = 0f
            } else {
                animFrom = null; animTo = null; animProgress = 1f
            }
        }
        LaunchedEffect(animTrigger) {
            if (animTrigger > 0 && animFrom != null && animTo != null && animProgress < 1f) {
                androidx.compose.animation.core.animate(
                    initialValue = 0f, targetValue = 1f,
                    animationSpec = tween(animMs, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                ) { value, _ -> animProgress = value }
            }
        }

        // Castling is ONE move but TWO pieces. The animation above slides only the king, so the rook
        // used to teleport to its destination the instant the king started moving — the "bad castling
        // animation". Derive the rook's slide from the king's and render it on the SAME progress, so
        // both pieces glide together. Derived here (not passed in) so every board — Play, Analyser,
        // Online, Training — gets it at once. Also handles the reversed slide used by Undo.
        val castleRook: Pair<Square, Square>? = run {
            val f = animFrom ?: return@run null
            val t = animTo ?: return@run null
            if (f.rank != t.rank) return@run null
            if (game.getPiece(t)?.type?.lowercaseChar() != 'k') return@run null
            if (abs(t.file - f.file) != 2) return@run null
            when {
                t.file == 6 -> Square(7, t.rank) to Square(5, t.rank)   // O-O   : h-rook → f
                t.file == 2 -> Square(0, t.rank) to Square(3, t.rank)   // O-O-O : a-rook → d
                // Undo of a castle: the king glides back to e1/e8, so the rook glides home too.
                t.file == 4 && f.file == 6 -> Square(5, t.rank) to Square(7, t.rank)
                t.file == 4 && f.file == 2 -> Square(3, t.rank) to Square(0, t.rank)
                else -> null
            }
        }

        // ── Drag-and-drop: the picked-up piece follows the finger and legal targets light up. The
        // piece is "lifted" (hidden at its origin) and drawn floating, centered under the pointer,
        // so a user can carry it anywhere and drop it on any legal square (Analyser/Offline/Online).
        var dragFrom by remember { mutableStateOf<Square?>(null) }
        var dragPos by remember { mutableStateOf(Offset.Zero) }
        var dragLegal by remember { mutableStateOf<List<Square>>(emptyList()) }

        // Precise, per-device hit-testing: map a pointer offset to its square using the ACTUAL
        // touch-region size so each square maps exactly to its own bounds (no edge bleed onto the
        // neighbour). Used by both the tap and drag detectors.
        fun offsetToSquare(o: Offset, w: Float, h: Float): Square {
            val cw = w / 8f; val ch = h / 8f
            if (cw <= 0f || ch <= 0f) return Square(0, 0)
            val col = (o.x / cw).toInt().coerceIn(0, 7)
            val row = (o.y / ch).toInt().coerceIn(0, 7)
            val file = if (currentFlipped) 7 - col else col
            val rank = if (currentFlipped) row else 7 - row
            return Square(file, rank)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val sq = offsetToSquare(offset, size.width.toFloat(), size.height.toFloat())
                        if (currentArrowMode) currentOnToggleHighlight(sq) else currentOnSquareClick(sq)
                    }
                }
                .pointerInput(Unit) {
                    var startSq: Square? = null
                    var startOffset = Offset.Zero
                    var current = Offset.Zero
                    detectDragGestures(
                        onDragStart = { o ->
                            val w = size.width.toFloat(); val h = size.height.toFloat()
                            val sq = offsetToSquare(o, w, h)
                            startSq = sq; startOffset = o; current = o
                            // Only lift a piece belonging to the side to move (arrow mode never lifts),
                            // unless the caller supplied its own rule via [dragTargets].
                            if (!currentArrowMode) {
                                val rule = currentDragTargets
                                val targets = if (rule != null) rule(sq) else {
                                    val p = currentGame.getPiece(sq)
                                    if (p != null && p.color == currentGame.turn) currentGame.getLegalMoves(sq)
                                    else emptyList()
                                }
                                if (targets.isNotEmpty()) {
                                    dragFrom = sq
                                    dragPos = o
                                    dragLegal = targets
                                }
                            }
                        },
                        onDrag = { change, _ ->
                            current = change.position
                            if (dragFrom != null) dragPos = change.position
                        },
                        onDragEnd = {
                            val from = startSq
                            val w = size.width.toFloat(); val h = size.height.toFloat()
                            val to = offsetToSquare(current, w, h)
                            val moved = (current - startOffset).getDistance()
                            if (from != null) {
                                if (currentArrowMode) {
                                    if (from != to && moved > (h / 8f) * 0.4f) currentOnDrawArrow(from, to)
                                } else if (from != to) {
                                    currentOnDragMove(from, to)
                                }
                            }
                            startSq = null; dragFrom = null; dragLegal = emptyList()
                        },
                        onDragCancel = { startSq = null; dragFrom = null; dragLegal = emptyList() }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Coordinate text paints (sized to the square so labels scale on every device/board).
                val coordPaintLight = android.graphics.Paint().apply {
                    isAntiAlias = true; textSize = sqSize * 0.22f
                    color = darkColor.toArgb()
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                val coordPaintDark = android.graphics.Paint().apply {
                    isAntiAlias = true; textSize = sqSize * 0.22f
                    color = lightColor.toArgb()
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                for (row in 0..7) {
                    for (col in 0..7) {
                        val isLight = (row + col) % 2 == 0
                        val file = if (flipped) 7 - col else col
                        val rank = if (flipped) row else 7 - row
                        val square = Square(file, rank)

                        var sqColor = if (isLight) lightColor else darkColor
                        if (lastMove != null && (square == lastMove.first || square == lastMove.second)) {
                            sqColor = blend(sqColor, lastMoveColor)
                        }
                        if (hintMove != null && (square == hintMove.first || square == hintMove.second)) {
                            sqColor = blend(sqColor, hintColor)
                        }
                        highlights[square]?.let { sqColor = blend(sqColor, it) }
                        if (square == selectedSquare) sqColor = blend(sqColor, highlightColor)
                        // Painted last so the check warning is never washed out by a last-move or
                        // selection tint sitting on the same square.
                        if (square == checkSquare) sqColor = blend(sqColor, checkColor)

                        val x = col * sqSize
                        val y = row * sqSize
                        drawRect(color = sqColor, topLeft = Offset(x, y), size = Size(sqSize, sqSize))

                        // Legal-move markers: the tapped selection AND the currently-dragged piece.
                        val showDot = square in legalMoves || (dragFrom != null && square in dragLegal)
                        if (showDot) {
                            val center = Offset(x + sqSize / 2, y + sqSize / 2)
                            if (game.getPiece(square) != null) {
                                drawCircle(legalMoveColor, sqSize / 2.2f, center, style = Stroke(width = sqSize * 0.10f))
                            } else {
                                drawCircle(legalMoveColor, sqSize / 6.5f, center)
                            }
                        }

                        // Coordinates INSIDE the board (chess.com style): rank digit on the left
                        // column, file letter on the bottom row, tinted to contrast the square.
                        if (coordinates) {
                            val paint = if (isLight) coordPaintLight else coordPaintDark
                            if (col == 0) {
                                val digit = ('1' + rank).toString()
                                drawContext.canvas.nativeCanvas.drawText(
                                    digit, x + sqSize * 0.06f, y + sqSize * 0.26f, paint
                                )
                            }
                            if (row == 7) {
                                val letter = ('a' + file).toString()
                                val tw = paint.measureText(letter)
                                drawContext.canvas.nativeCanvas.drawText(
                                    letter, x + sqSize - tw - sqSize * 0.06f, y + sqSize - sqSize * 0.08f, paint
                                )
                            }
                        }
                    }
                }
            }

            // Pieces (the lifted/dragged piece is skipped here and drawn floating below).
            for (row in 0..7) {
                for (col in 0..7) {
                    val file = if (flipped) 7 - col else col
                    val rank = if (flipped) row else 7 - row
                    val sq = Square(file, rank)
                    if (sq == dragFrom) continue
                    val piece = game.getPiece(sq) ?: continue
                    val code = pieceCode(piece)
                    // Where this piece slides FROM, if it is part of the move being animated: the
                    // moved piece itself, or the rook of a castle (same progress → they move as one).
                    val slideFrom: Square? = when {
                        animFrom != null && sq == animTo -> animFrom
                        castleRook != null && sq == castleRook.second -> castleRook.first
                        else -> null
                    }
                    val moving = slideFrom != null && animProgress < 1f
                    val fromCol = slideFrom?.let { if (flipped) 7 - it.file else it.file } ?: col
                    val fromRow = slideFrom?.let { if (flipped) it.rank else 7 - it.rank } ?: row
                    fun at(p: Float) = (fromCol * sqSize + (col - fromCol) * sqSize * p) to (fromRow * sqSize + (row - fromRow) * sqSize * p)
                    val drawXY: Pair<Float, Float> = if (moving) at(animProgress) else (col * sqSize) to (row * sqSize)
                    val picked = AppSettings.pieceGrow && sq == selectedSquare && dragFrom == null
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(PieceSets.assetUri(pieceSetId, code)).build(),
                        contentDescription = code,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .offset { IntOffset(drawXY.first.toInt(), drawXY.second.toInt()) }
                            .size(sqDp)
                            .graphicsLayer {
                                // Standard slide only (owner, nov03); a tapped piece (toggle) grows 12% on its square.
                                val k = 1f + (if (picked) 0.12f else 0f)
                                scaleX = k; scaleY = k
                                if (picked) translationY = -size.height * 0.04f
                            }
                    )
                }
            }

            val badgeDp = with(density) { (sqSize * 0.42f).toDp() }
            for ((square, asset) in badges) {
                val col = if (flipped) 7 - square.file else square.file
                val row = if (flipped) square.rank else 7 - square.rank
                AsyncImage(
                    model = ImageRequest.Builder(context).data(asset).build(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .offset { IntOffset((col * sqSize + sqSize * 0.56f).toInt(), (row * sqSize + sqSize * 0.02f).toInt()) }
                        .size(badgeDp)
                )
            }

            if (arrows.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (a in arrows) {
                        drawChessArrow(a.from, a.to, a.color, flipped, sqSize)
                    }
                    for (a in arrows) {
                        val lbl = a.label ?: continue
                        drawArrowLabel(a.from, a.to, lbl, a.color, flipped, sqSize, this)
                    }
                }
            }

            // Floating dragged piece: drawn last (on top), centered under the finger and slightly
            // enlarged so it stays visible beneath the fingertip.
            dragFrom?.let { fromSq ->
                game.getPiece(fromSq)?.let { piece ->
                    // Smooth (owner, oct26): the piece lifts BIG and sits above the fingertip, and a soft circle
                    // marks the square under the finger. Standard / Bounce keep the small lift.
                    val grow = AppSettings.pieceGrow
                    val k = if (grow) 1.4f else 1.0f
                    val rise = if (grow) sqSize * 0.32f else 0f
                    Canvas(Modifier.fillMaxSize()) {
                        // The square under the finger: a soft disc (stronger on a legal square), and the piece's shadow.
                        val c = (dragPos.x / sqSize).toInt().coerceIn(0, 7); val r = (dragPos.y / sqSize).toInt().coerceIn(0, 7)
                        val f = if (flipped) 7 - c else c; val rk = if (flipped) r else 7 - r
                        val legal = Square(f, rk) in dragLegal
                        drawCircle(Color.Black.copy(alpha = if (legal) 0.16f else 0.08f), sqSize * 0.62f, Offset(c * sqSize + sqSize / 2, r * sqSize + sqSize / 2))
                        if (grow) drawOval(Color.Black.copy(alpha = 0.22f),
                            topLeft = Offset(dragPos.x - sqSize * 0.38f, dragPos.y - sqSize * 0.10f), size = Size(sqSize * 0.76f, sqSize * 0.22f))
                    }
                    val liftDp = with(density) { (sqSize * k).toDp() }
                    val half = sqSize * k / 2f
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(PieceSets.assetUri(pieceSetId, pieceCode(piece))).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .offset { IntOffset((dragPos.x - half).toInt(), (dragPos.y - half - rise).toInt()) }
                            .size(liftDp)
                    )
                }
            }
        }
    }
    }
}

/**
 * The numbered disc on a coach arrow — same idea as the website's `badge()`: a filled circle with a
 * white ring, set BESIDE the shaft (offset along its perpendicular) so it never hides the arrow,
 * and clamped inside the board so an edge-to-edge move keeps its number on screen.
 */
private fun drawArrowLabel(
    from: Square, to: Square, label: String, colour: Color,
    flipped: Boolean, sqSize: Float, scope: DrawScope
) {
    val a = centerOf(from, flipped, sqSize)
    val b = centerOf(to, flipped, sqSize)
    val dx = b.x - a.x; val dy = b.y - a.y
    val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
    val nx = -dy / len; val ny = dx / len                       // perpendicular to the shaft
    val r = sqSize * 0.21f
    val off = sqSize * 0.25f
    val board = sqSize * 8f
    val cx = (a.x + dx * 0.5f + nx * off).coerceIn(r + 1f, board - r - 1f)
    val cy = (a.y + dy * 0.5f + ny * off).coerceIn(r + 1f, board - r - 1f)
    scope.drawCircle(colour.copy(alpha = 1f), r, Offset(cx, cy))
    scope.drawCircle(Color.White, r, Offset(cx, cy), style = Stroke(width = sqSize * 0.035f))
    val paint = android.graphics.Paint().apply {
        isAntiAlias = true
        color = android.graphics.Color.WHITE
        textSize = r * 1.25f
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textAlign = android.graphics.Paint.Align.CENTER
    }
    val baseline = cy - (paint.descent() + paint.ascent()) / 2f
    scope.drawContext.canvas.nativeCanvas.drawText(label, cx, baseline, paint)
}

private fun centerOf(sq: Square, flipped: Boolean, sqSize: Float): Offset {
    val col = if (flipped) 7 - sq.file else sq.file
    val row = if (flipped) sq.rank else 7 - sq.rank
    return Offset(col * sqSize + sqSize / 2, row * sqSize + sqSize / 2)
}

/**
 * The site-wide arrow, ported 1:1 from ramachess.com's `rc-arrow-module.js`.
 *
 * The website draws the arrow from the analysis videos (ANALYSIS-RULES 10.2a): chess.com
 * proportions, a real point, and knight moves L-shaped with the LONG leg travelled first and a
 * squared-off elbow. The numbers below are that module's ARROW_DEFAULTS, unchanged.
 *
 * The important part is that shaft and head are ONE closed polygon sharing an outline, filled
 * once. Drawing a line plus a separate triangle — which is what this used to do — overlaps them,
 * and with a translucent colour the overlap double-darkens into a visible seam at the base of
 * the head.
 */
// The arrow's numbers and outline live in ArrowShape (shared with the videos, owner nov03).

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChessArrow(
    from: Square, to: Square, color: Color, flipped: Boolean, sqSize: Float
) {
    val a = centerOf(from, flipped, sqSize)
    val b = centerOf(to, flipped, sqSize)
    val pts = ArrowShape.outline(a.x, a.y, b.x, b.y, sqSize, ArrowShape.kind(from.file, from.rank, to.file, to.rank)) ?: return
    val path = Path().apply {
        moveTo(pts[0], pts[1])
        var i = 2
        while (i + 1 < pts.size) { lineTo(pts[i], pts[i + 1]); i += 2 }
        close()
    }
    // One fill, at the website's opacity. Callers pass their colour at whatever alpha suits their
    // screen; the site draws every arrow at 0.60, so the alpha is normalised here.
    drawPath(path, color.copy(alpha = ArrowShape.ALPHA))
}

private fun pieceCode(piece: Piece): String {
    val c = if (piece.color == PieceColor.WHITE) "w" else "b"
    return c + piece.type.uppercaseChar()
}

private fun blend(base: Color, overlay: Color): Color {
    val al = overlay.alpha
    return Color(
        red = base.red * (1 - al) + overlay.red * al,
        green = base.green * (1 - al) + overlay.green * al,
        blue = base.blue * (1 - al) + overlay.blue * al,
        alpha = 1f
    )
}
