// Rama Chess Analyser: the chess engines inside the iPhone app.
// iOS forbids child processes, so each engine's own main() runs on a thread in the app and talks UCI through
// two in-memory pipes (its stdin and stdout). One engine is resident at a time: starting another one sends
// "quit" to the resident engine, waits for its main() to return, then starts the new one on the same pipes.
// Each start() opens a "session"; a reader of an older session gets NULL at once, so an old reader thread can
// never steal the lines of a newer one.
#pragma once
#ifdef __cplusplus
extern "C" {
#endif

/** Starts (or re-opens) the named engine ("stockfish", ...). Returns a session id > 0, 0 = failed. */
long rc_engine_start(const char *name);

/** Sends one UCI line (no newline) to the engine. Ignored for an old session. */
void rc_engine_write_line(long session, const char *line);

/** Blocks for the engine's next line. NULL = this session was stopped (or the engine ended). The text stays
 *  valid until the next call on the same thread. */
const char *rc_engine_read_line(long session);

/** Ends the session: the search is stopped and any waiting reader of it gets NULL. The engine thread stays. */
void rc_engine_stop(long session);

/** Engine code calls this instead of exit() (rc_engine_prefix.h): ends the engine thread, never the app. */
#ifdef __cplusplus
[[noreturn]]
#endif
void rc_engine_fatal(int code);

#ifdef __cplusplus
}
#endif
