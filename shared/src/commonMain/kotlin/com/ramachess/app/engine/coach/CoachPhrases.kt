package com.ramachess.app.engine.coach

/*
 * The coach's words. Every situation has a bank of alternative wordings; CoachNarrator picks one with a
 * seed made from the position, so the same puzzle always reads the same and different puzzles vary.
 *
 * Rules for anyone adding lines (owner, oct21):
 *   - plain, short English — club players, many not native speakers;
 *   - no raw notation signs: never "=", "+-", "-+", "?!", "!!" as evaluation; say it in words;
 *   - SAN moves inside a sentence are fine ("Nd2+");
 *   - slots in braces are filled by the narrator: {side} the solver's colour, {opp} the opponent
 *     ("Black", "your opponent"...), {move} {reply} SAN, {piece} {sq} {target} {t1} {t2} names and
 *     squares, {n} a number in words, {amount} "a knight", "two pawns", "the exchange".
 */
internal object CoachPhrases {

    // ════════════════════════════════════════════════════════════════════════ INTRO

    val introPuzzle = listOf(
        "{side} to move. Your goal: {goal}.",
        "It is {side}'s move, and you must {goal}.",
        "You play {side}. Find the way to {goal}.",
        "{side} to play and {goal}.",
        "Your turn with the {sideLower} pieces. The task is to {goal}.",
        "Here you are {side}, to move. Can you {goal}?",
        "A new puzzle. {side} moves first, and the aim is to {goal}.",
        "You have the {sideLower} pieces and the move. Your job: {goal}.",
        "{side} is to move here. There is a way to {goal}.",
        "Let us look at this one together. {side} to move, and you want to {goal}.",
        "You are playing {side}. One good idea will let you {goal}.",
        "{side} has the move. Somewhere on this board is a way to {goal}.",
    )
    val introTraining = listOf(
        "This position comes from a real game{topic}. You play {side}, and the aim is to {goal}.",
        "A moment from a master game{topic}. {side} to move – find what the master found.",
        "From a real game{topic}. Put yourself in {side}'s chair and {goal}.",
        "This is a real game{topic}. {side} is to move, and the strong move is there.",
        "Here is a key moment from a game{topic}. You are {side}. Try to {goal}.",
        "A master once stood here as {side}{topic}. What would you play?",
        "Real game, real moment{topic}. {side} to play – the aim is to {goal}.",
        "Imagine you are the grandmaster with {side}{topic}. Your move.",
        "This comes from tournament play{topic}. {side} moves, and you should {goal}.",
        "From the game{topic}. You have {side}. Find the move that keeps control.",
    )
    val introOpening = listOf(
        "We are in the {topic}. You play {side}.",
        "This is the {topic}, with {side} to move.",
        "Opening practice: the {topic}. Your move as {side}.",
        "The {topic} – a well-known line. {side} to play.",
        "You know this one? It is the {topic}. {side} moves now.",
        "Here we have the {topic}. Play the move a strong player would choose for {side}.",
        "Opening: the {topic}. You have the {sideLower} pieces.",
        "We are in {topic} territory. Find {side}'s best move.",
        "The {topic} again. {side} is to move – remember the plan.",
        "This position is from the {topic}. Your turn as {side}.",
    )
    val introEndgame = listOf(
        "An endgame{topic}. {side} to move, and the goal is to {goal}.",
        "Endgame time{topic}. You play {side}. Can you {goal}?",
        "Few pieces, big ideas{topic}. {side} to move and {goal}.",
        "This is an endgame{topic}. Every tempo counts. {side} must {goal}.",
        "Endgame lesson{topic}. {side} to play – the aim is to {goal}.",
        "Here the kings matter as much as the pieces{topic}. {side} to move and {goal}.",
        "A classic endgame{topic}. You have {side}, and you want to {goal}.",
        "Endgames are about precision{topic}. {side} to play and {goal}.",
        "Let us study this ending{topic}. {side} is to move. Goal: {goal}.",
        "An ending with a clear task{topic}: {side} to move and {goal}.",
        "In endgames one tempo decides everything{topic}. {side} to move – {goal}.",
    )
    val introStudy = listOf(
        "A study{topic}. {side} to move and {goal}. There is always a hidden idea in a study.",
        "This is a composed study{topic}. {side} must {goal} – look for the surprise.",
        "Study time{topic}. {side} to play. The solution is beautiful, but not obvious.",
        "A chess study{topic}: {side} to move and {goal}. Normal moves will not do it.",
        "Here is a study{topic}. {side} to play. Expect one special move.",
        "A composer made this position{topic}. {side} to move and {goal}.",
        "Studies hide their idea well{topic}. {side} to move – your task is to {goal}.",
        "An artistic position{topic}. {side} to play and {goal}.",
        "A study{topic}. Every piece is there for a reason. {side} to move and {goal}.",
        "This study{topic} has one clean path. {side} to move and {goal}.",
    )

    val goalWin = listOf("win", "win the game", "turn this into a win", "get a winning position", "find the win")
    val goalDraw = listOf("hold the draw", "save the game", "make a draw", "escape with a draw", "find the draw")
    val goalMate = listOf("give checkmate", "mate the king", "deliver mate", "checkmate the king", "find the mate")

    // ── material ──
    val materialLevel = listOf(
        "Material is level.",
        "Material is equal right now.",
        "Both sides have the same material.",
        "Nobody is ahead in material.",
        "The material is balanced.",
        "Count the pieces: it is equal.",
        "On material, nobody is better.",
        "The material count is even.",
        "Material is the same for both sides.",
        "No one has extra material here.",
        "Material is level, so the position decides.",
        "It is equal in material.",
    )
    val materialUp = listOf(
        "You are {amount} up.",
        "You have {amount} more.",
        "Material: you are {amount} ahead.",
        "You already lead by {amount}.",
        "You are ahead by {amount}.",
        "Count the pieces: you are {amount} up.",
        "On material you are better – {amount} more.",
        "You have an extra {amountBare}.",
        "Your side is {amount} up.",
        "Material is in your favour: {amount} more.",
        "You are up {amount}.",
        "{amount} more for you – that is the material count.",
    )
    val materialDown = listOf(
        "You are {amount} down.",
        "You have {amount} less.",
        "Material: you are {amount} behind.",
        "Your opponent has {amount} more.",
        "You are behind by {amount}.",
        "Count the pieces: you are {amount} down.",
        "On material you are worse – {amount} less.",
        "You are missing {amount}.",
        "Your side is {amount} down, so you need something special.",
        "Material is against you: {amount} less.",
        "You are down {amount}.",
        "{amount} less for you – that is the material count.",
    )

    // the exchange = a rook for a bishop or knight; {rest} = "" or " and a pawn"
    val exchangeUp = listOf(
        "You are the exchange up{rest}.", "You have won the exchange{rest}.", "You have a rook for a minor piece{rest}.",
        "Material: you are up the exchange{rest}.", "You are ahead by the exchange{rest}.", "Your rook against a minor piece: you are the exchange up{rest}.",
        "You have the extra exchange{rest}.", "Count it: you are up the exchange{rest}.", "The exchange is yours{rest}.",
        "You lead by the exchange{rest}.",
    )
    val exchangeDown = listOf(
        "You are the exchange down{rest}.", "You have lost the exchange{rest}.", "You have a minor piece against a rook{rest}.",
        "Material: you are down the exchange{rest}.", "You are behind by the exchange{rest}.", "Your opponent has a rook for your minor piece{rest}.",
        "You are missing the exchange{rest}.", "Count it: you are down the exchange{rest}.", "{opp} is the exchange up{rest}.",
        "You trail by the exchange{rest}.",
    )

    // ── facts ──
    val youInCheck = listOf(
        "Your king is in check, so first you must deal with that.",
        "You are in check right now.",
        "Check! Your king is attacked – that comes first.",
        "Your king is in check. Every move must answer it.",
        "Careful: you are in check.",
        "Your king is under check, so the choice of moves is small.",
        "First things first: your king is in check.",
        "You start in check – look at how to get out of it.",
        "There is a check on your king. Answer it.",
        "Your king is attacked right now.",
    )
    val oppThreatMate = listOf(
        "Watch out: {opp} threatens {move}, and that is mate.",
        "Danger! If it were {opp}'s move, {move} would be checkmate.",
        "{opp} has a big threat: {move} mate.",
        "Your king is in danger – {move} is a mate threat.",
        "Look at {move}. That is mate if you do nothing.",
        "{opp} wants to play {move} with checkmate.",
        "There is a mate threat on your king: {move}.",
        "Be careful: {move} would end the game for {opp}.",
        "{opp} is threatening mate with {move}.",
        "If you play a slow move, {move} is mate.",
        "The threat is {move} mate. Keep that in mind.",
        "Do not forget the threat: {move} and it is checkmate.",
    )
    val yourLoose = listOf(
        "Careful: your {piece} on {sq} is attacked and not safe.",
        "Your {piece} on {sq} is in danger.",
        "Look at your {piece} on {sq} – it can be taken.",
        "Your {piece} on {sq} is hanging.",
        "Your {piece} on {sq} is under attack.",
        "The {piece} on {sq} is your weak point right now.",
        "Your {piece} on {sq} has a problem: it is attacked.",
        "Mind your {piece} on {sq}. It is loose.",
        "One worry: the {piece} on {sq} can be captured.",
        "Your {piece} on {sq} is not defended well enough.",
    )
    val oppLoose = listOf(
        "{opp}'s {piece} on {sq} is loose – nothing protects it well.",
        "Look at the {piece} on {sq}. It is not defended well.",
        "The {piece} on {sq} is a target.",
        "{opp}'s {piece} on {sq} is hanging.",
        "There is a weak piece: the {piece} on {sq}.",
        "The enemy {piece} on {sq} can be attacked with profit.",
        "Notice the {piece} on {sq}: it has no good defender.",
        "The {piece} on {sq} is in trouble.",
        "One enemy piece is loose – the {piece} on {sq}.",
        "{opp} left the {piece} on {sq} without protection.",
        "Loose pieces drop off. The {piece} on {sq} is loose.",
    )
    val youPin = listOf(
        "Your {attacker} pins the {piece} on {sq} to the {back}.",
        "The {piece} on {sq} is pinned by your {attacker}.",
        "There is a pin: the {piece} on {sq} cannot move without losing the {back}.",
        "Your {attacker} holds the {piece} on {sq} in a pin.",
        "The {piece} on {sq} is stuck – pinned against the {back}.",
        "Notice the pin on the {piece} on {sq}.",
        "The {piece} on {sq} is frozen by a pin.",
        "A pinned piece is a weak piece: the {piece} on {sq} is pinned.",
        "Your {attacker} pins the {piece}. Can you attack it again?",
        "The {back} is behind the {piece} on {sq} – that is a pin.",
    )
    val oppPins = listOf(
        "Your {piece} on {sq} is pinned to your {back}.",
        "Careful: the {piece} on {sq} is pinned by the {attacker}.",
        "Your {piece} on {sq} cannot move freely – it is pinned.",
        "The enemy {attacker} pins your {piece} on {sq}.",
        "Your {piece} on {sq} is stuck in a pin.",
        "Remember, your {piece} on {sq} is pinned against the {back}.",
        "There is a pin against you: the {piece} on {sq}.",
        "The {attacker} pins your {piece}. Do not forget it.",
        "Your {piece} on {sq} is not really free – it is pinned.",
        "The {piece} on {sq} is pinned, so it does not defend as much as it seems.",
    )
    val oppBackRank = listOf(
        "{opp}'s king has no escape square on the back rank.",
        "The enemy back rank is weak – the king has no air.",
        "{opp}'s king is locked in by its own pawns.",
        "Look at the back rank: the king has no way out.",
        "The king on the back rank has no luft. That can be deadly.",
        "Back-rank weakness: {opp}'s king cannot escape forward.",
        "{opp}'s king is boxed in on the last rank.",
        "The enemy king has no square to run to on the back rank.",
        "The back rank is a weak spot for {opp}.",
        "{opp} never made room for the king. The back rank is weak.",
    )
    val yourBackRank = listOf(
        "Your own back rank is weak – your king has no escape square.",
        "Careful with your back rank. Your king has no air.",
        "Your king is boxed in by your own pawns.",
        "Your back rank is a weak spot. Keep an eye on it.",
        "Your king has no luft, so back-rank checks are dangerous.",
        "Remember your own back rank – the king cannot escape.",
        "Your king on the back rank has no exit.",
        "Watch your back rank: one check there could be mate.",
        "Your king is stuck on the last rank.",
        "There is no escape square for your king on the back rank.",
    )
    val oppKingOpen = listOf(
        "{opp}'s king has very little cover.",
        "The enemy king is open – few pawns protect it.",
        "{opp}'s king is exposed.",
        "Look at {opp}'s king: there are almost no defenders around it.",
        "The enemy king is out in the open.",
        "{opp}'s king is not safe – its pawn shield is gone.",
        "An open king is a target. {opp}'s king is open.",
        "{opp}'s king lacks shelter.",
        "The king of {opp} stands without pawn cover.",
        "{opp}'s king is weak – few pieces guard it.",
    )
    val kingFewSquares = listOf(
        "{opp}'s king has only {squares} free.",
        "The enemy king can move to only {squares}.",
        "{opp}'s king is short of squares – just {n}.",
        "Count the king's squares: only {n}.",
        "The king of {opp} has just {squares} to use.",
        "{opp}'s king is almost trapped: {squares}.",
        "{opp}'s king has {squares} to escape to.",
        "The enemy king does not have much space – {squares}.",
        "{opp}'s king can only go to {squares}.",
        "Look how little room the king has: {squares}.",
    )
    val kingNoSquares = listOf(
        "{opp}'s king has no free squares at all.",
        "The enemy king cannot move anywhere right now.",
        "{opp}'s king is completely boxed in.",
        "The king of {opp} has zero squares to go.",
        "{opp}'s king has no moves – one check could be mate.",
        "The enemy king is trapped where it stands.",
        "Not one free square for {opp}'s king.",
        "{opp}'s king is stuck: no squares at all.",
        "The enemy king has nowhere to run.",
        "{opp}'s king has no escape squares.",
    )
    val checksAvailable = listOf(
        "You have {n} checks to look at.",
        "There are {n} checks on the board for you.",
        "You can give check in {n} ways.",
        "Count your checks: {n}.",
        "{n} checks are possible. Look at each one.",
        "You have {n} different checks.",
        "There are {n} ways to check the king.",
        "Checks first: you have {n} of them.",
        "You can check the king {n} ways.",
        "{n} checking moves are there for you.",
    )
    val oneCheck = listOf(
        "You have one check available.",
        "There is exactly one check for you.",
        "Only one move gives check.",
        "You can give check in one way.",
        "One check is possible – look at it.",
        "There is a single check on the board.",
        "You have just one check.",
        "One checking move is there.",
        "Only one check exists here.",
        "One check, and only one.",
    )
    val yourPasser = listOf(
        "Your {sq} pawn is a passed pawn, {steps} from promotion.",
        "Your passed pawn on {sq} needs {steps} more to become a queen.",
        "The pawn on {sq} is free to run – {steps} to the last rank.",
        "You have a passed pawn on {sq}. It is {moves} from queening.",
        "Your {sq} pawn has no enemy pawns in its way – {steps} to go.",
        "The passed pawn on {sq} is your trump card: {steps} from promotion.",
        "Watch your pawn on {sq}. In {steps} it can promote.",
        "Your pawn on {sq} is passed, and {moves} from the end.",
        "A passed pawn on {sq}! It needs only {steps}.",
        "The {sq} pawn is close to promotion – {steps}.",
    )
    val yourPasserFree = listOf(
        "And the enemy king is too far away to catch it.",
        "The enemy king cannot catch it in time.",
        "No king can stop it – it is outside the square.",
        "The king is too slow to stop this pawn.",
        "Use the square rule: the king is outside it.",
        "The enemy king will be one step too late.",
        "It cannot be caught by the king.",
        "Nothing can stop it by itself.",
        "The king is out of reach.",
        "It runs free – the king is too far.",
    )
    val oppPasser = listOf(
        "Careful: {opp}'s pawn on {sq} is passed, {steps} from promotion.",
        "{opp} has a dangerous passed pawn on {sq} – {steps} to go.",
        "The enemy pawn on {sq} wants to become a queen – {steps} more.",
        "Watch {opp}'s pawn on {sq}. It is {moves} from queening.",
        "The {sq} pawn is {opp}'s trump: {steps} from promotion.",
        "{opp}'s passed pawn on {sq} is a real danger.",
        "Do not forget the pawn on {sq}. It is {steps} from the end.",
        "The enemy has a passed pawn on {sq} that can run.",
        "{opp}'s pawn on {sq} is free to move forward – {steps}.",
        "A big danger: the passed pawn on {sq}.",
    )
    val pawnRace = listOf(
        "Both sides have a pawn that cannot be caught. It is a pawn race.",
        "This is a pawn race – count the moves for both pawns.",
        "Two runners! Your pawn and {opp}'s pawn both want to queen.",
        "It is a race. Who queens first, and with check?",
        "Pawn race: count carefully, one tempo decides it.",
        "Both pawns run. Count the steps for each side.",
        "A pawn race is on the board. Who arrives first?",
        "Both kings are too far – the pawns race each other.",
        "Count the race: your pawn needs {steps}, {opp}'s needs {msteps}.",
        "A race of pawns. Remember: queening with check can win the race.",
    )
    val oppositionYou = listOf(
        "The kings face each other, and you have the opposition.",
        "You hold the opposition – the other king must give way.",
        "Opposition: the kings stand face to face, and {opp} must move.",
        "You have the opposition. Keep it.",
        "The kings are in opposition and it is {opp} who must step aside.",
        "Notice the kings: you have the opposition.",
        "You own the opposition right now.",
        "Face to face kings – and the move is {opp}'s. That is good for you.",
        "With the opposition, your king can push the other one back.",
        "The opposition is yours at the moment.",
    )
    val oppositionOpp = listOf(
        "The kings face each other, but it is your move – {opp} has the opposition.",
        "{opp} has the opposition now. You need a clever king move.",
        "Opposition: the kings stand face to face, and you must move.",
        "You do not have the opposition. Think about how to win it back.",
        "Your king must give way – {opp} has the opposition.",
        "The kings are in opposition and it is your turn. That is the problem.",
        "Notice the kings: {opp} holds the opposition.",
        "Face to face kings, with you to move. Look for a way around.",
        "You must find a way to take the opposition back.",
        "{opp} owns the opposition right now.",
    )
    val kingMoreActive = listOf(
        "Your king is more active than {opp}'s.",
        "Your king stands better – closer to the action.",
        "In this ending your king is the stronger one.",
        "Your king is in the centre, the other one is far away.",
        "Your king is active. Use it.",
        "Your king is ready to fight; {opp}'s king is passive.",
        "An active king is an extra piece in the endgame – and yours is active.",
        "King activity favours you.",
        "Your king is closer to the centre.",
        "Your king has the better post.",
    )
    val kingLessActive = listOf(
        "{opp}'s king is more active than yours.",
        "The enemy king is better placed – keep that in mind.",
        "Your king is far from the action.",
        "{opp}'s king is in the centre; yours is on the side.",
        "Your king is passive here. Can it join the fight?",
        "King activity favours {opp}.",
        "The enemy king is the stronger one in this ending.",
        "{opp}'s king is closer to the centre.",
        "Your king needs to wake up – the other king is active.",
        "{opp} has the better king.",
    )
    val stalemateChanceDraw = listOf(
        "Your king has no legal moves of its own. If your other pieces were gone, it would be stalemate.",
        "Look at your king: it cannot move. That is a stalemate chance.",
        "Your king is boxed in. A stalemate trick may save you.",
        "Your king has no squares – think about stalemate.",
        "Stalemate is in the air: your king cannot move.",
        "If only your king were left, it could not move. That means stalemate ideas.",
        "Your king has no free squares. Use that for a stalemate.",
        "Your king is stuck – and a stuck king is a stalemate chance.",
        "No moves for your king. Can you get rid of your other pieces?",
        "Remember stalemate: your king has no legal moves.",
    )
    val stalemateDangerWin = listOf(
        "Careful: {opp}'s king has no moves. Do not stalemate it.",
        "Watch for stalemate – the enemy king has no squares.",
        "The enemy king cannot move. Always leave it a move, or give check.",
        "Danger of stalemate! {opp} has almost no moves.",
        "Be careful not to give stalemate.",
        "{opp} has very few moves. A careless move could be stalemate.",
        "Stalemate danger: the enemy king is boxed in.",
        "The enemy king is stuck. Do not throw the win away with stalemate.",
        "Check every move for stalemate – {opp} has no king moves.",
        "One wrong quiet move and it is stalemate.",
    )
    val openingFacts = listOf(
        "You still have {n} pieces at home. Development matters.",
        "{n} of your minor pieces are still undeveloped.",
        "Get your pieces out – {n} still sit on the back rank.",
        "Your development is not finished: {n} minor pieces at home.",
        "Count your undeveloped pieces: {n}.",
        "{n} pieces still wait on the back rank.",
        "Bring out the last {n} pieces soon.",
        "Your army is not ready yet – {n} minor pieces at home.",
        "Development first: {n} pieces are still not playing.",
        "There are {n} sleeping pieces in your camp.",
    )
    val openingKingCentre = listOf(
        "Your king is still in the centre.",
        "You have not castled yet.",
        "Your king still sits on its first square – think about castling.",
        "Castling is still to come for you.",
        "Your king is not safe yet – it is in the middle.",
        "Remember king safety: you have not castled.",
        "The king is still in the centre. Castle soon.",
        "Your king waits in the centre.",
        "King safety: you still need to castle.",
        "No castling yet on your side.",
    )

    // ── what to look for ──
    val lookForcing = listOf(
        "Look for a forcing move – checks and captures first.",
        "Start with the most forcing moves: checks, captures, threats.",
        "Check every check and every capture first.",
        "Forcing moves first. What happens after a check?",
        "Think checks, captures, threats – in that order.",
        "Begin with the moves your opponent must answer.",
        "Which move leaves {opp} the fewest choices?",
        "The answer is probably forcing. Try checks and captures.",
        "First look at every check, then every capture.",
        "Find the move that gives {opp} no time.",
        "Try the most violent move first.",
        "Look for the move that forces the reply.",
    )
    val lookMate = listOf(
        "The king is the target. Look at every check.",
        "This is about mate – count the king's escape squares.",
        "Find the checks that leave the king no squares.",
        "Go for the king. Which pieces can join the attack?",
        "Mate is the goal. Think about the king's flight squares.",
        "Look at the squares around the king. Which ones can you control?",
        "Every check is a candidate here.",
        "Bring your pieces close to the king and look for the final check.",
        "Think like an attacker: checks first, then quiet moves that cut off the king.",
        "Ask: after which check does the king have no squares?",
        "The king is short of squares. Use that.",
        "Look for a check that cannot be blocked or escaped.",
    )
    val lookDraw = listOf(
        "You are fighting for a draw. Think about stalemate, perpetual check or trading into a drawn ending.",
        "Look for a saving idea: a stalemate trick, a perpetual check, or a fortress.",
        "A draw is a good result here. Can you force stalemate or repeat checks?",
        "Do not try to win – find the move that holds.",
        "Think about the drawing tricks: stalemate and endless checks.",
        "Your task is to survive. Look for checks that never end, or a stalemate.",
        "Often the saving move looks crazy. Think about giving away pieces for stalemate.",
        "Find the defensive idea. The opponent's pawn or king may be the key.",
        "Look for a way to stop the danger at once.",
        "A draw needs precision. Which move keeps everything under control?",
        "Can your king get to a safe corner, or can you force a perpetual?",
        "Ask what the opponent wants – then stop exactly that.",
    )
    val lookEndgame = listOf(
        "Think about the king and the pawns – they decide endgames.",
        "In endgames, count tempi. Which move gains time?",
        "Use your king. In the ending it is a strong piece.",
        "Passed pawns must be pushed. Can yours move?",
        "Think about opposition and the square of the pawn.",
        "Ask: whose pawn queens first?",
        "Activate the king and push the passed pawn – the usual plan.",
        "Every tempo counts. Look for the move that wins time.",
        "Cut off the enemy king if you can.",
        "In this ending, the precise move order matters.",
        "Look for a way to make your pawn unstoppable.",
        "Think about which king reaches the key squares first.",
    )
    val lookOpening = listOf(
        "Think about development, the centre and king safety.",
        "Play the move that develops a piece or fights for the centre.",
        "Remember the main ideas of this opening.",
        "Follow the plan of the opening: centre, development, castle.",
        "A good opening move brings a new piece into play.",
        "Ask: which piece is not working yet?",
        "Fight for the centre squares d4, d5, e4 and e5.",
        "Keep it simple: develop and castle.",
        "Which move do strong players choose here? Think about the plan.",
        "Look for the natural developing move.",
        "Think about the pawn structure – it tells you the plan.",
        "Find the move that keeps the opening theory going.",
    )
    val lookQuiet = listOf(
        "Not every good move is a check. Look for the best square for a piece.",
        "Improve your worst piece.",
        "Look for a move that makes a threat the opponent cannot meet.",
        "Find the plan, not just a move.",
        "Ask: which piece can do more on another square?",
        "Look for the move that prepares a strong threat.",
        "Think about the weak squares in the enemy camp.",
        "Find the move that puts pressure on a weakness.",
        "A quiet move can be the strongest here.",
        "Look for the move that limits the opponent's pieces.",
    )

    // ════════════════════════════════════════════════════════════════════════ WRONG MOVE

    val wrongOpen1 = listOf(
        "Not quite.", "Close, but no.", "Hmm, not this one.", "Good try, but no.", "Not the best.",
        "Almost – but there is a problem.", "That does not work here.", "Not this time.", "Let us see why not.",
        "Nice idea, but it fails.", "I see what you want, but no.", "Not quite right.", "That move has a hole.",
        "Wait – there is a problem with that.", "Look again.",
    )
    val wrongOpen2 = listOf(
        "Still not it.", "Not this one either.", "No, again there is a problem.", "Second try, but still no.",
        "That fails too.", "Close, but still not right.", "Still not the move.", "No – this has a hole as well.",
        "Not yet.", "Again, not quite.", "Keep looking – not this one.", "Still a problem here.",
        "That one does not work either.", "Not this time either.", "Let us see why this fails too.",
    )
    val wrongOpen3 = listOf(
        "That is not it either.", "Not this one.", "Still wrong, but do not worry.", "This one fails too.",
        "No luck this time.", "Not quite.", "This is a hard one.", "Again a problem.", "That also fails.",
        "Not the answer.", "Good effort, but no.", "This one is tricky.", "Not right, but you are learning.",
        "Still not it.", "That does not work either.",
    )

    val ifYouPlay = listOf(
        "If you play {move}, {opp} answers {reply}",
        "After {move}, {opp} has {reply}",
        "{move} runs into {reply}",
        "On {move}, {opp} plays {reply}",
        "{move} is met by {reply}",
        "If {move}, then {reply}",
        "Play {move} and {opp} replies {reply}",
        "After {move} comes {reply}",
        "{move} looks fine, but {opp} has the strong answer {reply}",
        "The problem with {move} is {reply}",
        "{move} allows {reply}",
        "Try {move}, and {opp} hits back with {reply}",
        "{opp} waits for {move} – then {reply}",
        "Your {move} gets the answer {reply}",
        "After your {move}, {opp} finds {reply}",
    )

    // reason clauses (after "If you play X, he answers Y –")
    val rForkKing = listOf(
        "a {piece} fork on your king and the {t2} on {sq2}",
        "the {piece} checks your king and attacks your {t2} on {sq2} at the same time",
        "a fork! Check, and your {t2} on {sq2} falls next",
        "the {piece} hits your king and your {t2} together",
        "a double attack on your king and your {t2} on {sq2}",
        "check from the {piece}, and it also attacks the {t2} on {sq2}",
        "your king must move, and then the {t2} on {sq2} is lost",
        "a family fork: king and {t2} at once",
        "the {piece} forks your king and the {t2}",
        "it is check, and the {t2} on {sq2} is hanging behind it",
        "one {piece} jump, two targets: your king and your {t2}",
        "a fork of king and {t2}",
    )
    val rFork = listOf(
        "a {piece} fork on your {t1} on {sq1} and your {t2} on {sq2}",
        "the {piece} attacks your {t1} and your {t2} at the same time",
        "a double attack on the {t1} on {sq1} and the {t2} on {sq2}",
        "a fork! You cannot save both the {t1} and the {t2}",
        "the {piece} hits two of your pieces: the {t1} and the {t2}",
        "two targets for one {piece}: your {t1} and your {t2}",
        "your {t1} and your {t2} are both attacked by the {piece}",
        "a fork, and one of your pieces will fall",
        "the {piece} forks the {t1} on {sq1} and the {t2} on {sq2}",
        "both your {t1} and your {t2} are under attack now",
        "it is a fork: {t1} and {t2}",
        "the {piece} attacks two things at once, and you can only save one",
    )
    val rPin = listOf(
        "it pins your {t1} on {sq1} to your {t2}",
        "now your {t1} on {sq1} is pinned and cannot move",
        "a pin! Your {t1} is stuck in front of your {t2}",
        "your {t1} on {sq1} is pinned against the {t2}",
        "it creates a pin on your {t1}",
        "the {t1} on {sq1} is frozen by a pin",
        "your {t1} cannot move, because the {t2} is behind it",
        "a nasty pin on the {t1}",
        "it pins the {t1}, and a pinned piece is a lost piece here",
        "your {t1} is pinned and will be attacked again",
    )
    val rSkewer = listOf(
        "a skewer: your {t1} on {sq1} must move, and the {t2} behind it is lost",
        "it skewers your {t1} and your {t2}",
        "your {t1} is attacked, and when it moves the {t2} falls",
        "a skewer through the {t1} to the {t2}",
        "the {t1} must step aside, and the {t2} on {sq2} is taken",
        "a skewer! The {t2} behind your {t1} is lost",
        "it attacks your {t1} through to the {t2}",
        "a line attack: {t1} in front, {t2} behind – the {t2} drops",
        "your {t1} runs, and the {t2} is left alone",
        "a skewer on the {t1} and the {t2}",
    )
    val rDiscCheck = listOf(
        "a discovered check – the {disc} gives check and the {piece} is free to do damage",
        "the {piece} moves away and the {disc} gives check",
        "a discovered check from the {disc}",
        "the {piece} steps aside, uncovering a check by the {disc}",
        "suddenly the {disc} is checking your king",
        "a discovered check, and that is very strong",
        "the line opens, and the {disc} checks your king",
        "a hidden check by the {disc}",
        "the {piece} moves with a discovered check",
        "the {disc} was waiting – now it checks your king",
    )
    val rDiscAttack = listOf(
        "a discovered attack – the {disc} now hits your {t1} on {sq1}",
        "the {piece} moves and uncovers an attack on your {t1}",
        "suddenly the {disc} attacks your {t1}",
        "a discovered attack on the {t1} on {sq1}",
        "the line opens and your {t1} is attacked by the {disc}",
        "the {disc} was hiding behind – now it hits your {t1}",
        "a hidden attack by the {disc} on your {t1}",
        "it opens the {disc}'s line to your {t1}",
        "two threats at once: the {piece} and the {disc}",
        "the {disc} joins in and your {t1} is in danger",
    )
    val rTakesHanging = listOf(
        "your {t1} on {sq1} is simply taken",
        "it just takes your {t1} on {sq1}",
        "the {t1} on {sq1} was not protected, and it is gone",
        "your {t1} hangs on {sq1}",
        "{opp} grabs your {t1} for free",
        "the {t1} on {sq1} is lost for nothing",
        "your {t1} was left without defence",
        "the {t1} on {sq1} drops off",
        "{opp} wins your {t1} at once",
        "your {t1} falls – nothing guarded it",
        "a free {t1} for {opp}",
        "you lose the {t1} on {sq1} straight away",
    )
    val rCapture = listOf(
        "it captures your {t1} on {sq1}",
        "your {t1} on {sq1} is taken",
        "{opp} takes the {t1} on {sq1}",
        "the {t1} on {sq1} goes",
        "it wins your {t1}",
        "your {t1} is captured",
        "the {t1} on {sq1} is lost",
        "it removes your {t1}",
        "{opp} collects the {t1}",
        "the {t1} on {sq1} falls",
    )
    val rCheck = listOf(
        "a check, and you have to answer it first",
        "check! Your plan has to wait",
        "it is check, and the initiative goes to {opp}",
        "the check comes first, and your idea is too slow",
        "a check that changes everything",
        "with check – you have no time for your idea",
        "a strong check",
        "check, and you are the one who must react",
        "the check gains a tempo for {opp}",
        "a check that wins time",
    )
    val rMateNow = listOf(
        "and that is checkmate",
        "and it is mate at once",
        "checkmate – the game is over",
        "that is mate on the spot",
        "and your king is mated",
        "mate! Game over",
        "and there is no escape: checkmate",
        "and the game ends with mate",
        "and you are checkmated",
        "and it is checkmate right away",
    )
    val rBackRankMate = listOf(
        "and that is mate on the back rank – your king had no escape square",
        "a back-rank mate! Your own pawns block your king",
        "mate on the last rank – your king has no air",
        "checkmate on the back rank",
        "your king is trapped on the back rank – mate",
        "a classic back-rank mate",
        "the back rank was weak, and now it is mate",
        "mate, because your king has no escape on the back rank",
        "that is the back-rank mate",
        "mate on the first rank – no luft for the king",
    )
    val rQuiet = listOf(
        "a calm move, and your idea simply does not work",
        "and your threat is gone",
        "and everything is covered",
        "a quiet answer that kills your idea",
        "and you have nothing left to attack",
        "and the position holds for {opp}",
        "and your pieces have no way in",
        "a simple reply, and the chance is gone",
        "and {opp} is safe",
        "and your plan has no follow-up",
        "and the danger is over for {opp}",
        "and the key square is covered",
    )

    val rQuietDefend = listOf(
        "a calm move, and your position gets worse",
        "and the danger is still there",
        "a quiet move, and you have no good defence",
        "and your problems are not solved",
        "and {opp} keeps the pressure",
        "and nothing has been saved",
        "a simple move that keeps the threats",
        "and your defence is too slow",
        "and {opp} goes on with the plan",
        "and your king is still in danger",
    )

    val afterLine = listOf(
        "After {line}, {outcome}",
        "Then {line}, and {outcome}",
        "The game goes on {line}, and {outcome}",
        "Play continues {line} – {outcome}",
        "Follow it: {line}. Now {outcome}",
        "After {line} {outcome}",
        "Then comes {line}, and {outcome}",
        "If the game goes {line}, {outcome}",
        "From there: {line}. In the end {outcome}",
        "The rest is {line}, and {outcome}",
        "Next is {line} – and {outcome}",
        "Look further: {line}. Then {outcome}",
    )
    val outcomeSentence = listOf(
        "Now {outcome}.",
        "In the end {outcome}.",
        "The result: {outcome}.",
        "That means {outcome}.",
        "So {outcome}.",
        "After that, {outcome}.",
        "The outcome: {outcome}.",
        "And so {outcome}.",
        "Then {outcome}.",
        "In short, {outcome}.",
    )

    // outcomes (no sentence ending)
    val oWinGone = listOf(
        "the position is only equal, so your win is gone",
        "the game is level again – the win has slipped away",
        "the advantage is gone and it is equal",
        "you have nothing more than a draw",
        "your winning chance is gone",
        "the position is equal now, not winning",
        "the win is gone",
        "all your advantage is gone",
        "it is just equal, and the chance has passed",
        "the position is balanced again",
    )
    val oLosing = listOf(
        "you are the one who is losing",
        "the position turns against you",
        "you are lost",
        "now {opp} is winning",
        "it is {opp} who has the winning position",
        "the game turns around – you are losing",
        "you are clearly worse",
        "{opp} takes over and wins",
        "your position falls apart",
        "you will lose this position",
    )
    val oWorse = listOf(
        "you are worse",
        "{opp} is a bit better",
        "the position gets uncomfortable for you",
        "you stand worse",
        "{opp} has the better game",
        "you have to defend for a long time",
        "{opp} gets an edge",
        "you are slightly worse",
        "the balance tips to {opp}",
        "{opp} is more comfortable",
    )
    val oMated = listOf(
        "it is mate in {n} for {opp}",
        "{opp} mates in {n}",
        "your king gets mated in {moves}",
        "mate in {n} follows",
        "you are mated in {n}",
        "checkmate comes in {moves}",
        "it ends in mate in {n}",
        "{opp} has a forced mate in {n}",
        "mate is forced, in {moves}",
        "the king cannot escape: mate in {n}",
    )
    val oMatedNow = listOf(
        "it is checkmate", "you are checkmated", "your king is mated", "the game ends in mate",
        "that is mate", "it is all over – mate", "your king has no escape: mate", "mate, game over",
        "checkmate ends it", "the king is mated",
    )
    val oStalemateSave = listOf(
        "it is stalemate – {opp} escapes with a draw",
        "{opp} has no legal moves and is not in check: stalemate, a draw",
        "the game ends in stalemate, so your win is gone",
        "it is a stalemate draw",
        "{opp} is stalemated – that is only a draw",
        "stalemate! Half a point for {opp}",
        "the king cannot move and there is no check – stalemate",
        "it is a draw by stalemate",
        "stalemate saves {opp}",
        "you stalemate the king, and it is a draw",
    )
    val oYouStalemated = listOf(
        "you stalemate the king yourself – the game is a draw",
        "that is stalemate at once, a draw",
        "{opp} has no legal moves and is not in check: stalemate",
        "it is stalemate, so the win is thrown away",
        "the game ends in stalemate on the spot",
        "stalemate! {opp} is very happy",
        "careful – that is stalemate, only a draw",
        "the enemy king has no moves and no check: stalemate",
        "that move gives stalemate",
        "stalemate ends the game in a draw",
    )
    val oPerpetual = listOf(
        "{opp} gives check after check – a perpetual check, so it is a draw",
        "it is a perpetual check: the checks never stop",
        "{opp} escapes with endless checks",
        "your king cannot hide from the checks – perpetual, a draw",
        "the checks go on and on – a draw by perpetual",
        "{opp} saves the game with perpetual check",
        "that allows a perpetual check",
        "your king is chased forever – a draw",
        "endless checks, and the game is drawn",
        "it ends in perpetual check",
    )
    val oPromotes = listOf(
        "{opp}'s pawn runs through and becomes a queen",
        "the enemy pawn promotes",
        "{opp} gets a new queen",
        "the pawn queens, and the game turns",
        "{opp} makes a queen",
        "the passed pawn reaches the last rank",
        "nothing stops the pawn – a new queen for {opp}",
        "the pawn becomes a queen",
        "{opp}'s pawn queens",
        "the pawn promotes and that decides it",
    )
    val oLosePiece = listOf(
        "you lose the {t1}",
        "you are a {t1} down",
        "the {t1} is gone",
        "you lose material – the {t1}",
        "you drop the {t1}",
        "the {t1} is lost for nothing",
        "you end up without your {t1}",
        "{opp} wins your {t1}",
        "your {t1} is gone",
        "you give away the {t1}",
    )
    val oLoseMaterial = listOf(
        "you lose material",
        "you come out {amount} down",
        "{opp} wins {amount}",
        "you end up {amount} behind",
        "it costs you {amount}",
        "you lose {amount}",
        "the material goes to {opp}",
        "you give away {amount}",
        "{opp} is {amount} up",
        "you are {amount} down",
    )

    // when there is no refutation line from the caller
    val noLineEval = listOf(
        "After {move}, {outcome}.", "With {move}, {outcome}.", "If you play {move}, {outcome}.", "{move} means {outcome}.",
        "Play {move} and {outcome}.", "After your {move}, {outcome}.", "The trouble with {move}: {outcome}.",
        "{move}, and {outcome}.", "On {move}, {outcome}.", "Following {move}, {outcome}.",
    )
    val noLineMate = listOf(
        "{move} allows {reply}, and that is mate.", "After {move}, {opp} has {reply} – checkmate.", "{move}? Then {reply} is mate.",
        "{move} leaves your king open to {reply} mate.", "If you play {move}, {opp} mates with {reply}.",
        "Careful: after {move}, {reply} is checkmate.", "{move} walks into {reply} mate.", "{move} lets {opp} play {reply}, mate.",
        "After {move} the answer {reply} ends the game.", "{move} misses the threat: {reply} mate.",
    )
    val noLineHang = listOf(
        "After {move}, your {piece} on {sq} can simply be taken.", "{move} leaves the {piece} on {sq} hanging.",
        "The {piece} on {sq} is not protected after {move}.", "{move} puts your {piece} where it can be captured.",
        "With {move} you give away the {piece} on {sq}.", "Your {piece} on {sq} is loose after {move}.",
        "After {move}, {opp} just takes the {piece} on {sq}.", "{move} drops the {piece}.",
        "The {piece} on {sq} has no defender after {move}.", "{move} hangs the {piece} on {sq}.",
    )
    val noLineGeneric = listOf(
        "{move} does not do enough here.", "{move} is too slow.", "{move} misses the point of the position.",
        "{move} lets {opp} off the hook.", "After {move}, {opp} is fine.", "{move} gives {opp} time to defend.",
        "{move} is not forcing enough.", "{move} does not change anything.", "{move} misses the key idea.",
        "With {move} the chance goes away.",
    )

    val tail1 = listOf(
        "Try again!", "Have another look.", "You can do it – try again.", "Look once more.", "Try another move.",
        "Think again – you are close.", "Take your time and try again.", "Give it another go.", "One more try.",
        "Look at the board again.", "Keep going.", "Try a different idea.", "Have another go.", "Do not give up.",
        "Another try – look carefully.",
    )
    val tail2 = listOf(
        "Hint: {hint}", "Here is a clue: {hint}", "A small hint: {hint}", "Let me help a little: {hint}",
        "Think about this: {hint}", "Clue: {hint}", "Try this idea: {hint}", "A tip: {hint}",
        "One hint: {hint}", "Look here: {hint}", "Help: {hint}", "Here is a direction: {hint}",
    )
    val tail2Plain = listOf(
        "Look at every check and capture.", "Think about which piece is not working yet.",
        "Look for a more forcing move.", "Ask what {opp} wants – and stop it.",
        "Think about the king.", "Look at the loose pieces.", "Think about the most active move.",
        "Check what each of your pieces can do.", "Try a move that makes a threat.", "Look for the surprise move.",
    )
    val tail3 = listOf(
        "Let me show you the right move: {sol}.", "Here is the answer: {sol}.", "Let me show you – it is {sol}.",
        "The move is {sol}. Look at why it works.", "No problem – the solution is {sol}.",
        "I will show you: {sol}.", "The key was {sol}.", "This one is hard. The move is {sol}.",
        "Watch this: {sol}.", "The answer was {sol}. Remember the idea.",
        "Here it is: {sol}. Study it for a moment.", "Let me help: {sol} is the move.",
    )
    val tail3Plain = listOf(
        "Let me show you the right move.", "Let me show you the answer.", "I will show you the solution.",
        "This one is hard – here is the move.", "Watch the right move now.", "Let me play the right move for you.",
        "Here comes the answer.", "Let us look at the solution together.", "I will show you the key move.",
        "Time to see the answer.",
    )

    // ════════════════════════════════════════════════════════════════════════ RIGHT MOVE

    val praiseKey = listOf(
        "{move}! Excellent.", "{move}! Very good.", "Yes! {move}.", "{move}! That is the move.", "Great move: {move}!",
        "{move}! Well found.", "Exactly – {move}!", "{move}! Strong.", "Brilliant, {move}!", "{move}! You found it.",
        "That is it – {move}!", "{move}! Perfect.", "Correct! {move}.", "{move}! Super.", "Beautiful – {move}!",
    )
    val praiseNormal = listOf(
        "{move}, correct.", "Good, {move}.", "Yes, {move}.", "{move} – right.", "Right, {move}.", "{move}. Good.",
        "That is right: {move}.", "{move}, well played.", "Correct, {move}.", "{move}. Nice.", "OK, {move} – good.",
        "{move}, the right move.", "Yes – {move}.", "{move}. That works.", "Good move, {move}.",
    )

    val wMate = listOf(
        "It is checkmate!", "Checkmate – the king has nowhere to go.", "That is mate. Game over.", "Mate! Nothing can stop it.",
        "And it is checkmate.", "Checkmate. Well done.", "The king is mated.", "That ends the game – mate.",
        "Mate! The king has no escape.", "Checkmate on the board.", "A clean mate.", "That is checkmate.",
    )
    val wBackRank = listOf(
        "Mate on the back rank – the king is trapped by its own pawns.", "A back-rank mate! The pawns block their own king.",
        "The king has no air on the back rank. Mate.", "Classic back-rank mate.", "The weak back rank decides – mate.",
        "Mate on the last rank. The king had no escape square.", "The back rank was the weak spot, and now it is mate.",
        "Back-rank mate – the king never made luft.", "The rook finishes it on the back rank.", "The king is boxed in – back-rank mate.",
    )
    val wSmothered = listOf(
        "A smothered mate! The king is blocked by its own pieces.", "Smothered mate – the knight does it alone.",
        "The king is buried by its own army. Smothered mate.", "Knight mate: the king cannot move because its own pieces are in the way.",
        "That is the famous smothered mate.", "Smothered! The king has no room at all.", "The knight mates a king that is choked by its own pieces.",
        "A beautiful smothered mate.", "Only a knight can do this – smothered mate.", "The king is trapped by friends. Smothered mate.",
    )
    val wStalemateDraw = listOf(
        "Stalemate! No legal moves and no check – it is a draw.", "After that it is stalemate, a draw.",
        "The king has no moves and is not in check: stalemate.", "Stalemate saves the game.",
        "That is the drawing trick – stalemate.", "A stalemate draw. Well saved!", "Nothing can move, and there is no check. Draw!",
        "Stalemate – half a point saved.", "The stalemate idea works.", "You escape with stalemate.",
    )
    val wStalemateAfterReply = listOf(
        "The check forces the issue – after {reply} you have no legal moves: stalemate, a draw.",
        "If {opp} takes with {reply}, your king cannot move and you are not in check – stalemate!",
        "After {reply} it is stalemate. A clever save.",
        "{reply} is forced, and then you have no legal moves. Stalemate, draw.",
        "You give the piece away on purpose: after {reply} it is stalemate.",
        "{opp} must take – {reply} – and it is stalemate.",
        "The point: after {reply} you have no move left, and that is a draw.",
        "A stalemate trick! After {reply} your king is stuck but not in check.",
        "{reply} leaves you with no legal moves – stalemate.",
        "After {reply} nothing of yours can move: stalemate saves you.",
    )
    val wPromote = listOf(
        "The pawn becomes a {promo}!", "Promotion – a new {promo}.", "The pawn reaches the end and turns into a {promo}.",
        "A new {promo} is born.", "The pawn promotes to a {promo}.", "Queening time: a new {promo}.",
        "The passed pawn finishes its run: a {promo}.", "Promotion! Now you have a fresh {promo}.",
        "The pawn is a {promo} now.", "That pawn was worth pushing – now it is a {promo}.",
    )
    val wUnderPromote = listOf(
        "An under-promotion! A {promo}, not a queen – the queen would spoil it.",
        "Not a queen – a {promo}. That is the clever point.",
        "Promotion to a {promo}! A queen here would be a mistake.",
        "A {promo} instead of a queen. Very precise.",
        "The pawn becomes a {promo}, on purpose.",
        "Under-promotion to a {promo} – the only way.",
        "Only a {promo} works here. Well seen.",
        "A {promo}! The queen would allow a trick.",
        "Smart: a {promo}, not a queen.",
        "The surprise of the puzzle: a {promo}.",
    )
    val wFork = listOf(
        "The {piece} forks the {t1} on {sq1} and the {t2} on {sq2}.", "A fork! The {piece} hits the {t1} and the {t2}.",
        "Double attack: the {t1} and the {t2} are both attacked.", "One {piece}, two targets: the {t1} and the {t2}.",
        "The {piece} attacks two pieces at once – {t1} and {t2}.", "A fork on the {t1} and the {t2}. One of them falls.",
        "{opp} cannot save both the {t1} and the {t2}.", "The {piece} lands with a fork: {t1} on {sq1}, {t2} on {sq2}.",
        "That is a fork – {t1} and {t2}.", "The {piece} attacks the {t1} and the {t2} together.",
        "Forks win material. The {t1} and the {t2} are both hit.", "A classic {piece} fork.",
    )
    val wForkKing = listOf(
        "Check – and the {piece} also attacks the {t2} on {sq2}. A fork!", "A royal fork: the king and the {t2}.",
        "The {piece} checks the king and hits the {t2}. The {t2} falls next.", "Fork! King and {t2} at the same time.",
        "The king must move, and then the {piece} takes the {t2}.", "A fork with check – the {t2} on {sq2} is lost.",
        "Check plus attack on the {t2}: a perfect fork.", "The {piece} forks king and {t2}.",
        "It is check, and the {t2} is hanging. Fork!", "A family fork – king and {t2}.",
        "Check! And look – the {t2} on {sq2} is attacked too.", "The {piece} attacks the king and the {t2} at once.",
    )
    val wPin = listOf(
        "It pins the {t1} on {sq1} to the {t2}.", "A pin! The {t1} cannot move.", "The {t1} on {sq1} is pinned now.",
        "Your {piece} pins the {t1} against the {t2}.", "The {t1} is frozen – the {t2} stands behind it.",
        "A strong pin on the {t1}.", "The {t1} on {sq1} cannot move without losing the {t2}.", "Pinned! The {t1} is stuck.",
        "The pin on the {t1} is the point.", "Now the {t1} is pinned and can be attacked again.",
    )
    val wSkewer = listOf(
        "A skewer! The {t1} must move, and the {t2} behind it falls.", "It skewers the {t1} and the {t2}.",
        "The {t1} is attacked, and the {t2} is behind it – a skewer.", "Skewer: when the {t1} moves, you take the {t2}.",
        "The {piece} hits the {t1} and goes through to the {t2}.", "A line attack – the {t2} on {sq2} is lost.",
        "The {t1} on {sq1} has to step aside, and the {t2} drops.", "A clean skewer on the {t1} and {t2}.",
        "Through the {t1} to the {t2}: a skewer.", "The {t2} behind the {t1} is the real target.",
    )
    val wDiscCheck = listOf(
        "A discovered check! The {disc} checks, and the {piece} is free.", "The {piece} moves away and the {disc} gives check.",
        "Discovered check – very strong.", "The line opens: check from the {disc}.", "A hidden check by the {disc}.",
        "The {disc} checks while the {piece} does its own work.", "Discovered check, two pieces attack at once.",
        "The {piece} uncovers a check from the {disc}.", "Check from behind! The {disc} was waiting.", "A discovered check.",
    )
    val wDiscAttack = listOf(
        "A discovered attack: now the {disc} hits the {t1} on {sq1}.", "The {piece} moves and the {disc} attacks the {t1}.",
        "Two threats at once – the {piece} and the {disc}.", "The line opens and the {t1} is under fire.",
        "A hidden attack on the {t1} by the {disc}.", "The {disc} joins the attack on the {t1}.",
        "Discovered attack on the {t1}.", "The {piece} steps away and uncovers the {disc}.",
        "Now the {disc} attacks the {t1} too.", "The {disc}'s line is open – the {t1} is in danger.",
    )
    val wDecoy = listOf(
        "A decoy! The piece is a gift that pulls the king to {sq}.", "It drags the king to {sq}, where it is in trouble.",
        "The king is lured to {sq}.", "A decoy sacrifice: the king must come to {sq}.",
        "The point is to bring the king to {sq}.", "After {reply} the king stands on {sq} – a bad square.",
        "The king is forced to {sq}. That is a decoy.", "The sacrifice pulls the king forward to {sq}.",
        "Decoy: the king has to step onto {sq}.", "You lure the king to {sq}.",
    )
    val wDeflect = listOf(
        "A deflection! The {t1} is pulled away and can no longer guard {sq}.",
        "The {t1} takes, but now {sq} is not defended.",
        "The {t1} is deflected – it stops guarding {sq}.",
        "After {reply} the {t1} has left its post, and {sq} is weak.",
        "Deflection: the defender of {sq} is dragged away.",
        "The {t1} was the only guard of {sq}. Now it is gone.",
        "You pull the {t1} away from the defence.",
        "The defender is overloaded and deflected – {sq} is free.",
        "The {t1} cannot do two jobs. {sq} is open now.",
        "A deflection sacrifice. The {t1} leaves {sq}.",
    )
    val wSacrifice = listOf(
        "You give up the {piece} on purpose – a sacrifice!", "A sacrifice! The {piece} is offered for something bigger.",
        "The {piece} can be taken, but that is the idea.", "Brave – the {piece} is left en prise, and it is right.",
        "A real sacrifice of the {piece}.", "You offer the {piece}. Taking it will cost {opp} more.",
        "The {piece} is a gift – with a hook inside.", "Material does not matter now: the {piece} is sacrificed.",
        "Sacrifice! The {piece} goes, the attack comes.", "You throw the {piece} into the fire, and it works.",
        "The {piece} is bait.", "A bold sacrifice of the {piece}.",
    )
    val wCheckForcing = listOf(
        "The check forces the reply.", "With check – {opp} has no time.", "A forcing check.", "Check, and {opp} must answer.",
        "The check keeps {opp} busy.", "A check that drives the king.", "Check! {opp} has few choices.",
        "Forcing play – a check.", "The check gains a tempo.", "A strong check.", "Check first – good habit.",
    )
    val wCheckOnly = listOf(
        "Check, and {opp} has only one reply.", "It is check and there is only one legal answer.",
        "The check leaves just one move.", "Only one way out of this check.", "{opp} is forced – one reply only.",
        "Check, and the reply is forced.", "A check with only one answer.", "No choice for {opp} – the reply is forced.",
        "One legal move left after this check.", "Forced! There is only one answer to the check.",
    )
    val wCaptureFree = listOf(
        "It wins the {t1} for free.", "The {t1} on {sq1} was loose – now it is yours.", "A free {t1}.",
        "You take the {t1}, and nothing takes back.", "The {t1} was hanging – you collect it.", "Free material: the {t1}.",
        "You pick up the {t1} on {sq1}.", "The {t1} falls, and you keep it.", "Clean capture of the {t1}.",
        "The undefended {t1} is gone.",
    )
    val wCapture = listOf(
        "It takes the {t1} on {sq1}.", "You capture the {t1}.", "The {t1} on {sq1} goes.", "A capture of the {t1}.",
        "You remove the {t1}.", "Taking the {t1} is right.", "The {t1} is taken.", "You win the {t1} on {sq1}.",
        "Off goes the {t1}.", "Capture! The {t1}.",
    )
    val wThreatMate = listOf(
        "Now {threat} is mate next.", "The threat is {threat} with checkmate.", "It threatens {threat} mate.",
        "Next comes {threat}, mate – unless {opp} finds a defence.", "Watch out for {threat}: that will be mate.",
        "Quiet, but deadly: {threat} mate is coming.", "It sets up {threat} mate.", "Mate on {threatSq} is threatened.",
        "The idea: {threat} and the king is mated.", "There is no good defence to {threat} mate.",
    )
    val wThreatPiece = listOf(
        "It attacks the {t1} on {sq1}.", "Now the {t1} on {sq1} is under attack.", "The {t1} is attacked and has no good square.",
        "It threatens to take the {t1}.", "The {t1} on {sq1} is in danger now.", "A threat: the {t1} will fall.",
        "The {piece} hits the {t1}.", "With a threat on the {t1}.", "The {t1} is now a target.",
        "It goes after the {t1}.",
    )
    val wPasser = listOf(
        "The passed pawn moves on – {steps} more.", "Push the passed pawn! {n} to go.", "Passed pawns must be pushed – {steps} left.",
        "The pawn runs: {steps} from a queen.", "One step closer to promotion – {n} left.", "The pawn is on its way, {steps} to go.",
        "Forward! The passer needs {steps} more.", "The pawn gets closer to the queening square.", "Your passed pawn marches on.",
        "A strong pawn push – {steps} left.",
    )
    val wPasserFree = listOf(
        "And the king cannot catch it.", "The enemy king is too far.", "Nothing can stop it now.", "The king is outside the square.",
        "It will queen.", "Unstoppable!", "The king is too slow.", "No one can catch this pawn.", "It runs free.",
        "The king will be one step late.",
    )
    val wOpposition = listOf(
        "You take the opposition.", "The kings face each other, and {opp} must give way.", "Opposition! Now {opp} has to step aside.",
        "Your king takes the opposition.", "That is the opposition – the key idea in pawn endings.",
        "Face to face, with {opp} to move. Good.", "The opposition is yours now.", "Your king pushes the other one back.",
        "A key king move: the opposition.", "Now {opp}'s king must give ground.",
    )
    val wZugzwang = listOf(
        "Now {opp} must move, and every move makes it worse – zugzwang.", "Zugzwang! Any move by {opp} weakens the position.",
        "A quiet move that puts {opp} in zugzwang.", "{opp} would like to pass, but cannot. Zugzwang.",
        "Every move now hurts {opp}.", "This creates zugzwang.", "{opp} has only bad moves left.",
        "The quiet move is the strongest: {opp} runs out of good moves.", "Zugzwang – the obligation to move is the problem.",
        "{opp} is in zugzwang.",
    )
    val wQuiet = listOf(
        "A quiet move, but a strong one.", "No check, no capture – just the best square.", "It improves the {piece}.",
        "A calm move that prepares the next blow.", "The {piece} goes to a better square.", "A quiet move with a big idea.",
        "Patience. The {piece} is placed well now.", "It brings the {piece} into the game.", "A useful move for the {piece}.",
        "Strong and quiet.", "Sometimes the quiet move is best.", "It makes the {piece} more active.",
    )
    val wDefends = listOf(
        "It also saves the {t1} on {sq1}.", "And the {t1} is protected now.", "The {t1} on {sq1} is safe again.",
        "It defends the {t1}.", "Now the {t1} is covered.", "Good – the {t1} is no longer hanging.",
        "It guards the {t1} on {sq1}.", "The {t1} gets its protection.", "The loose {t1} is safe.", "Defence first: the {t1} is guarded.",
    )
    val wCastle = listOf(
        "Castling – the king is safe and the rook joins the game.", "The king goes to safety.", "Good, castle and get the king out of the centre.",
        "King safety first: castled.", "The rook comes into play and the king hides.", "Castling, just in time.",
        "The king is safe now.", "A safe king and an active rook.", "Castle – a natural move.", "Your king is tucked away.",
    )
    val wDevelop = listOf(
        "A developing move – the {piece} joins the game.", "The {piece} comes out to a good square.", "Development! The {piece} is active.",
        "One more piece in play: the {piece}.", "The {piece} leaves the back rank.", "Good development of the {piece}.",
        "Bring out the pieces – the {piece} is out.", "The {piece} finds its natural square.", "Natural and strong: develop the {piece}.",
        "The {piece} is ready for action.",
    )
    val wCentre = listOf(
        "The pawn fights for the centre.", "A central pawn move – control of the middle.", "It takes space in the centre.",
        "Centre control, as the opening wants.", "The pawn grabs central squares.", "Classic: a pawn in the centre.",
        "This strengthens your centre.", "More space in the middle of the board.", "The centre matters, and this pawn helps.",
        "A strong central pawn.",
    )
    val wOpeningBook = listOf(
        "That is the main line of the {topic}.", "Book move – this is how the {topic} goes.", "Good, you know the {topic}.",
        "That is theory in the {topic}.", "A normal move in the {topic}.", "Strong players play this in the {topic}.",
        "Exactly the plan of the {topic}.", "That keeps you in the {topic} main line.", "The {topic} wants this move.",
        "Theory agrees with you.",
    )

    val replyNormal = listOf(
        "{opp} answers {reply}.", "The reply is {reply}.", "{opp} plays {reply}.", "{reply} comes back.",
        "{opp} has to play {reply}.", "Now {reply}.", "{opp} replies {reply}.", "The answer: {reply}.",
        "Then {reply}.", "{reply} is the reply.", "{opp} goes {reply}.", "And {opp} plays {reply}.",
    )
    val replyForced = listOf(
        "{reply} is forced.", "{opp} must play {reply}.", "Only {reply}.", "{opp} has nothing but {reply}.",
        "Forced: {reply}.", "The only move is {reply}.", "{reply} – there is no choice.", "{opp} has to answer {reply}.",
        "No choice: {reply}.", "{opp} is forced into {reply}.",
    )
    val replyTakes = listOf(
        "{opp} takes: {reply}.", "{opp} accepts the offer with {reply}.", "{reply} takes the bait.", "{opp} grabs it with {reply}.",
        "{opp} captures – {reply}.", "The piece is taken: {reply}.", "{reply}, and {opp} takes.", "{opp} cannot resist: {reply}.",
        "{opp} takes with {reply}.", "{reply} – the capture.",
    )
    val nextMate = listOf(
        "And now {next} is mate.", "Next comes {next}, checkmate.", "Now {next} finishes it with mate.", "Then {next} – mate!",
        "Mate follows with {next}.", "The finish: {next} mate.", "And {next} is checkmate next.", "Look: {next} mates.",
        "Now find the mate – it is {next}.", "Next move {next} is mate.",
    )
    val nextMove = listOf(
        "Keep going – the next move matters too.", "Now find the follow-up.", "Do not stop – what is next?",
        "The job is not done yet. Keep going.", "Good. Now the next move.", "Continue – there is more.",
        "Now look for the next strong move.", "And the attack goes on.", "Next move – stay sharp.", "One more good move to find.",
    )

    // ════════════════════════════════════════════════════════════════════════ FINISHED

    val finishGreat = listOf(
        "Puzzle solved! Perfect work.", "Excellent – you solved it cleanly.", "Brilliant solving!", "All correct. Great job.",
        "Solved, and very well.", "Perfect! You saw the whole idea.", "Top work – no mistakes.", "Superb – that was clean.",
        "You nailed it.", "Wonderful solving.", "That is how a master does it.", "Clean and correct. Well done.",
    )
    val finishGood = listOf(
        "Solved! Good job.", "Done – well played.", "You got there. Nice work.", "Solved, with a little help. Good.",
        "Puzzle complete. Good effort.", "Well done – you found it.", "Good solving.", "Done. The idea is yours now.",
        "Nice, you solved it.", "You made it. Good.", "Complete – good work.", "Solved. Keep it up.",
    )
    val finishWeak = listOf(
        "Done. That one was hard – try it again later.", "Finished. Mistakes help you learn the pattern.",
        "Complete. Remember the idea for next time.", "That was a tough one. Now you know the trick.",
        "Done – the next one will go better.", "You got through it. Learn the key idea and move on.",
        "Finished. Play it again tomorrow to make it stick.", "Hard puzzle! Now the pattern is in your memory.",
        "Done. Every wrong try teaches something.", "Complete. Look at the line once more.",
        "Not easy – but now you have seen it.", "Finished. Practice makes the pattern stick.",
    )
    val finishFast = listOf(
        "And fast – only {secs}.", "Quick! {secs}.", "Speedy solving: {secs}.", "In just {secs}.",
        "That was quick – {secs}.", "{secs}. Very fast.", "Lightning fast: {secs}.", "Only {secs} needed.",
        "Fast work – {secs}.", "Done in {secs}.",
    )
    val finishSlow = listOf(
        "You took your time – {n} minutes. That is fine.", "{n} minutes of thinking. Careful work.", "It took {n} minutes, but you got there.",
        "{n} minutes – patience pays.", "A long think, {n} minutes. Good.", "Slow and steady: {n} minutes.",
        "{n} minutes. Hard puzzles need time.", "You spent {n} minutes. Worth it.", "Thinking time: {n} minutes.", "After {n} minutes, solved.",
    )
    val finishLine = listOf(
        "The main line was {line}.", "The whole line: {line}.", "Remember the line: {line}.", "It went {line}.",
        "The solution: {line}.", "Here is the full line: {line}.", "The key moves: {line}.", "Line to remember: {line}.",
        "The moves were {line}.", "The full solution: {line}.",
    )
    val finishIdea = listOf(
        "The key idea: {idea}.", "Remember the idea: {idea}.", "Main theme: {idea}.", "The lesson here: {idea}.",
        "What to take away: {idea}.", "The pattern: {idea}.", "The big idea was {idea}.", "Keep this in mind: {idea}.",
        "The trick was {idea}.", "Learn this pattern: {idea}.",
    )

    // ════════════════════════════════════════════════════════════════════════ HINTS

    val hintMate = listOf(
        "there is a mate on the board.", "look for checkmate.", "the king can be mated.", "find the mate.",
        "the king has no escape – find the check.", "mate is possible right now.", "think checkmate.", "the game can end now.",
        "a checking move ends it.", "go for mate.",
    )
    val hintCheck = listOf(
        "start with a check.", "the answer is a check.", "look at the checks.", "it begins with check.", "a check is the key.",
        "check the king.", "think about checking moves.", "one of the checks works.", "forcing play: a check.",
        "try the checks first.",
    )
    val hintCapture = listOf(
        "something can be taken.", "the answer is a capture.", "look at the captures.", "take something.",
        "a capture starts it.", "there is a piece to take.", "material is there to grab.", "look for what you can capture.",
        "it starts with a capture.", "find the right capture.",
    )
    val hintFork = listOf(
        "look for a double attack.", "find a fork.", "one piece can attack two things.", "think about a fork.",
        "a double attack wins.", "two targets, one move.", "find the square that hits two pieces.", "a fork is hidden here.",
        "look for a move that attacks twice.", "attack two pieces at once.",
    )
    val hintPin = listOf(
        "look for a pin.", "a pin is the idea.", "pin a piece to the king.", "use a pin.", "think about pins and lines.",
        "a piece can be pinned.", "find the pin.", "line up on the king.", "something can be frozen by a pin.", "think pin.",
    )
    val hintSkewer = listOf(
        "look for a skewer.", "attack through one piece to the next.", "a skewer wins material.", "think about lines and skewers.",
        "find the skewer.", "hit the big piece, win the one behind it.", "use a line attack.", "a skewer is possible.",
        "line up two enemy pieces.", "think skewer.",
    )
    val hintPromote = listOf(
        "think about promotion.", "the pawn wants to become a queen.", "push the pawn.", "a pawn is the hero.",
        "promotion is the key.", "make a new piece.", "the pawn can go all the way.", "look at your most advanced pawn.",
        "promote.", "the pawn decides it.",
    )
    val hintStalemate = listOf(
        "think about stalemate.", "can you make your king have no moves?", "a stalemate trick saves you.",
        "give your pieces away – stalemate.", "stalemate is the idea.", "look for a stalemate.", "no moves can be good for you.",
        "the drawing trick is stalemate.", "what if you had no legal moves?", "a stalemate defence works.",
    )
    val hintSacrifice = listOf(
        "do not be afraid to give up material.", "a sacrifice is the key.", "offer a piece.", "think about a sacrifice.",
        "material is less important than the attack.", "give something to get more.", "a bold sacrifice works.",
        "the best move looks like a mistake.", "sacrifice!", "offer a piece the opponent must take.",
    )
    val hintQuiet = listOf(
        "the answer is a quiet move.", "no check, no capture – just a strong square.", "think about a calm, strong move.",
        "improve a piece.", "a quiet move with a threat.", "patience – a quiet move.", "find the best square for a piece.",
        "it is not a check or a capture.", "a positional move is the answer.", "the move makes a threat.",
    )
    val hintKing = listOf(
        "use your king.", "the king must move.", "the king is the key piece.", "a king move is the answer.",
        "activate your king.", "the king goes first.", "think about the king.", "move the king.",
        "the king leads the way.", "your king has the move.",
    )
    val hintOpposition = listOf(
        "take the opposition.", "think about the opposition.", "kings face to face.", "the opposition decides.",
        "put your king in front of the other king.", "win the opposition.", "a king move for the opposition.",
        "opposition is the key.", "the kings must stand face to face.", "think about key squares and opposition.",
    )
    val hintPiece = listOf(
        "Use your {piece} on {sq}.", "The {piece} on {sq} is the piece to move.", "Look at your {piece} on {sq}.",
        "The {piece} on {sq} has the move.", "Your {piece} on {sq} is the hero.", "Move the {piece} from {sq}.",
        "The {piece} on {sq} does the job.", "It is a {piece} move – the one on {sq}.", "Think about the {piece} on {sq}.",
        "The answer starts with the {piece} on {sq}.",
    )
    val hintSquare = listOf(
        "The {piece} goes to {sq}.", "Put the {piece} on {sq}.", "{sq} is the square.", "Play the {piece} to {sq}.",
        "The key square is {sq}.", "Move the {piece} to {sq}.", "Look at {sq} – the {piece} goes there.",
        "The target square: {sq}.", "{sq} for the {piece}.", "The {piece} lands on {sq}.",
    )

    // ════════════════════════════════════════════════════════════════════════ EVAL WORDS

    val evalEqual = "the position is equal"
    val evalSlight = "{side} is a little better"
    val evalClear = "{side} is clearly better"
    val evalWinning = "{side} is winning"
    val evalCrushing = "{side} is completely winning"
    val evalMate = "{side} mates in {n}"
    val evalMateOne = "{side} mates in one move"
    val evalMated = "{side} is checkmated"
}
