// Rama Chess Analyser engine glue (see rc_engine.h).
//
// Every engine's own main() (renamed, e.g. sf_main.cpp) runs on a thread with a big stack. Its stdin / stdout
// become pipes: the app writes UCI lines into one, a pump thread reads the other. The app itself never reads
// stdin, and anything else the app prints to stdout is filtered out by the pump (only UCI answers pass), so
// taking fd 0 and fd 1 is safe.
//
// One engine is resident at a time (the analyser shows one engine). Switching engines: "quit" to the resident
// one, wait until its main() has returned and the pump has seen the end marker, then start the next engine.
#include "rc_engine.h"

#include <chrono>
#include <condition_variable>
#include <cstdio>
#include <cstring>
#include <deque>
#include <iostream>
#include <mutex>
#include <string>

extern "C" {
#include <fcntl.h>
#include <pthread.h>
#ifdef __APPLE__
#include <pthread/qos.h>
#endif
#ifdef _WIN32   // only for the self-test on the Windows build machine
#include <io.h>
#define pipe(fds) _pipe(fds, 1 << 16, _O_BINARY)
#define dup _dup
#define dup2 _dup2
#define write _write
#define STDIN_FILENO 0
#define STDOUT_FILENO 1
#define STDERR_FILENO 2
typedef int ssize_t_rc;
#else
#include <unistd.h>
typedef ssize_t ssize_t_rc;
#endif
}

// The engines in this build. Each one's main() is renamed in its own wrapper file.
extern "C" int rc_stockfish_main(int argc, char *argv[]);
extern "C" int rc_stockfish_lite_main(int argc, char *argv[]);
extern "C" int rc_berserk_main(int argc, char *argv[]);
extern "C" int rc_clover_main(int argc, char *argv[]);
extern "C" int rc_koivisto_main(int argc, char *argv[]);
extern "C" int rc_caissa_main(int argc, char *argv[]);
extern "C" int rc_plentychess_main(int argc, char *argv[]);
extern "C" int rc_stormphrax_main(int argc, char *argv[]);
extern "C" int rc_sf18_main(int argc, char *argv[]);
extern "C" int rc_sf171_main(int argc, char *argv[]);
extern "C" int rc_ethereal_main(int argc, char *argv[]);
extern "C" int rc_weiss_main(int argc, char *argv[]);
extern "C" int rc_laser_main(int argc, char *argv[]);
extern "C" int rc_arasan_main(int argc, char *argv[]);
extern "C" int rc_rubichess_main(int argc, char *argv[]);
extern "C" int rc_obsidian_main(int argc, char *argv[]);
extern "C" int rc_alexandria_main(int argc, char *argv[]);
extern "C" int rc_seer_main(int argc, char *argv[]);
extern "C" int rc_igel_main(int argc, char *argv[]);
extern "C" int rc_rodent_main(int argc, char *argv[]);
extern "C" int rc_xiphos_main(int argc, char *argv[]);
extern "C" int rc_demolito_main(int argc, char *argv[]);
extern "C" int rc_winter_main(int argc, char *argv[]);
extern "C" int rc_texel_main(int argc, char *argv[]);
extern "C" int rc_marvin_main(int argc, char *argv[]);
extern "C" int rc_patricia_main(int argc, char *argv[]);
extern "C" int rc_halogen_main(int argc, char *argv[]);
extern "C" int rc_smallbrain_main(int argc, char *argv[]);
extern "C" int rc_altair_main(int argc, char *argv[]);
extern "C" int rc_renegade_main(int argc, char *argv[]);
extern "C" int rc_minic_main(int argc, char *argv[]);

namespace {

typedef int (*EngineMain)(int, char **);
struct EngineEntry {
    const char *name;
    EngineMain main;
};
const EngineEntry kEngines[] = {
    {"stockfish", rc_stockfish_main},
    {"stockfish-lite", rc_stockfish_lite_main},
    {"berserk", rc_berserk_main},
    {"clover", rc_clover_main},
    {"koivisto", rc_koivisto_main},
    {"caissa", rc_caissa_main},
    {"plentychess", rc_plentychess_main},
    {"stormphrax", rc_stormphrax_main},
    {"sf18", rc_sf18_main},
    {"sf171", rc_sf171_main},
    {"ethereal", rc_ethereal_main},
    {"weiss", rc_weiss_main},
    {"laser", rc_laser_main},
    {"arasan", rc_arasan_main},
    {"rubichess", rc_rubichess_main},
    {"obsidian", rc_obsidian_main},
    {"alexandria", rc_alexandria_main},
    {"seer", rc_seer_main},
    {"igel", rc_igel_main},
    {"rodent", rc_rodent_main},
    {"xiphos", rc_xiphos_main},
    {"demolito", rc_demolito_main},
    {"winter", rc_winter_main},
    {"texel", rc_texel_main},
    {"marvin", rc_marvin_main},
    {"patricia", rc_patricia_main},
    {"halogen", rc_halogen_main},
    {"smallbrain", rc_smallbrain_main},
    {"altair", rc_altair_main},
    {"renegade", rc_renegade_main},
    {"minic", rc_minic_main},
};

const EngineEntry *findEngine(const char *name) {
    for (const EngineEntry &e : kEngines)
        if (std::strcmp(e.name, name) == 0) return &e;
    return nullptr;
}

// Printed by the engine thread after its main() returned; the pump turns it into "engine gone".
const char kEndMarker[] = "rc-engine-ended-7f3a";

std::once_flag g_once;
bool g_pipesOk = false;
std::mutex g_mtx;
std::condition_variable g_cv;
std::deque<std::string> g_lines;
long g_session = 0;
const EngineEntry *g_resident = nullptr;   // the engine whose main() is running, or null
bool g_engineAlive = false;                // its main() has not ended yet (as seen by the pump)
bool g_uciSent = false;                    // the resident engine has been told "uci" (some answer isready only after it)
bool g_syncing = false;                    // after a re-open: drop old output until our own "readyok"
int g_in[2] = {-1, -1};                    // app -> engine (engine's stdin)
int g_out[2] = {-1, -1};                   // engine -> app (engine's stdout)
int g_log = -1;                            // the app's real stderr, for lines that are not UCI

bool isUciAnswer(const std::string &l) {
    static const char *const words[] = {"id", "uciok", "readyok", "bestmove", "info", "option", "copyprotection", "registration"};
    for (const char *w : words) {
        size_t n = std::strlen(w);
        if (l.compare(0, n, w) == 0 && (l.size() == n || l[n] == ' ')) return true;
    }
    return false;
}

void writeFd(int fd, const char *p, size_t left) {
    while (left > 0) {
        ssize_t_rc n = write(fd, p, (unsigned)left);
        if (n <= 0) return;
        p += n;
        left -= (size_t)n;
    }
}

void writeRaw(const std::string &s) { writeFd(g_in[1], s.data(), s.size()); }

void logLine(const std::string &s) {
    if (g_log < 0) return;
    std::string l = "[rc_engine] " + s + "\n";
    writeFd(g_log, l.data(), l.size());
}

/** Called on the engine thread when its main() is over (returned, or rc_engine_fatal). */
void announceEnd() {
    std::cout.flush();
    std::fflush(stdout);
    std::string l = std::string("\n") + kEndMarker + "\n";
    writeFd(g_out[1], l.data(), l.size());
}

void *engineThread(void *arg) {
    const EngineEntry *e = static_cast<const EngineEntry *>(arg);
#ifdef __APPLE__
    // search threads run below the UI (QoS utility): with every core busy the screen must not freeze
    pthread_set_qos_class_self_np(QOS_CLASS_UTILITY, 0);
#endif
    char name[32];
    std::snprintf(name, sizeof(name), "%s", e->name);
    char *argv[] = {name, nullptr};
    e->main(1, argv);
    announceEnd();
    return nullptr;
}

void *pumpThread(void *) {
    FILE *f = fdopen(g_out[0], "r");
    if (!f) return nullptr;
    static char buf[1 << 16];
    std::string line;
    while (fgets(buf, sizeof(buf), f)) {
        line.append(buf);
        if (line.empty() || line.back() != '\n') continue;   // a very long line: keep reading
        while (!line.empty() && (line.back() == '\n' || line.back() == '\r')) line.pop_back();
        if (line == kEndMarker) {
            std::lock_guard<std::mutex> lock(g_mtx);
            logLine(std::string("engine ended: ") + (g_resident ? g_resident->name : "?"));
            g_engineAlive = false;
            g_resident = nullptr;
            g_cv.notify_all();
            line.clear();
            continue;
        }
        if (!isUciAnswer(line)) {
            if (!line.empty()) logLine("not UCI: " + line);
            line.clear();
            continue;
        }
        std::lock_guard<std::mutex> lock(g_mtx);
        if (g_syncing) {
            if (line == "readyok") g_syncing = false;   // everything before it belonged to an older session
        } else {
            g_lines.push_back(line);
            g_cv.notify_all();
        }
        line.clear();
    }
    std::lock_guard<std::mutex> lock(g_mtx);
    g_pipesOk = false;
    g_engineAlive = false;
    g_cv.notify_all();
    return nullptr;
}

bool openPipes() {
    if (pipe(g_in) != 0 || pipe(g_out) != 0) return false;
    g_log = dup(STDERR_FILENO);
    std::fflush(stdout);
    if (dup2(g_in[0], STDIN_FILENO) < 0 || dup2(g_out[1], STDOUT_FILENO) < 0) return false;
    pthread_t t;
    if (pthread_create(&t, nullptr, pumpThread, nullptr) != 0) return false;
    pthread_detach(t);
    return true;
}

/** Starts [e]'s main() on a new thread. Called with g_mtx held. */
bool launch(const EngineEntry *e) {
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setstacksize(&attr, 16 * 1024 * 1024);
    pthread_t t;
    int rc = pthread_create(&t, &attr, engineThread, const_cast<EngineEntry *>(e));
    pthread_attr_destroy(&attr);
    if (rc != 0) return false;
    pthread_detach(t);
    g_resident = e;
    g_engineAlive = true;
    g_uciSent = false;
    g_syncing = false;
    return true;
}

}  // namespace

extern "C" long rc_engine_start(const char *name) {
    if (name == nullptr) return 0;
    const EngineEntry *e = findEngine(name);
    if (!e) return 0;
    std::call_once(g_once, [] { g_pipesOk = openPipes(); });
    std::unique_lock<std::mutex> lock(g_mtx);
    if (!g_pipesOk) return 0;
    ++g_session;   // any reader of an older session gets NULL from now on
    g_lines.clear();
    g_cv.notify_all();

    if (g_engineAlive && g_resident == e) {
        // Re-open the same engine: end the old search and drop its late output up to our own readyok.
        // Not before "uci" - some engines answer isready only once a "uci" has told them the protocol.
        if (g_uciSent) {
            g_syncing = true;
            writeRaw("stop\nisready\n");
        }
        return g_session;
    }
    if (g_engineAlive) {
        // Another engine is resident: let its main() return first (they share the pipes).
        logLine(std::string("switching ") + g_resident->name + " -> " + e->name);
        writeRaw("stop\nquit\n");
        if (!g_cv.wait_for(lock, std::chrono::seconds(10), [] { return !g_engineAlive; })) {
            logLine("the old engine did not quit");
            return 0;
        }
        g_lines.clear();
    }
    if (!launch(e)) return 0;
    return g_session;
}

extern "C" void rc_engine_write_line(long session, const char *line) {
    if (line == nullptr) return;
    std::lock_guard<std::mutex> lock(g_mtx);
    if (session != g_session || !g_engineAlive) return;
    std::string l(line);
    if (l == "quit") l = "stop";   // the engine stays resident; only a switch to another engine ends it
    if (l == "uci") g_uciSent = true;
    writeRaw(l + "\n");
}

extern "C" const char *rc_engine_read_line(long session) {
    thread_local std::string out;
    std::unique_lock<std::mutex> lock(g_mtx);
    g_cv.wait(lock, [&] { return session != g_session || !g_engineAlive || !g_lines.empty(); });
    if (session != g_session || g_lines.empty()) return nullptr;
    out = std::move(g_lines.front());
    g_lines.pop_front();
    return out.c_str();
}

extern "C" void rc_engine_stop(long session) {
    std::lock_guard<std::mutex> lock(g_mtx);
    if (session != g_session) return;
    ++g_session;   // no session is open until the next start
    g_lines.clear();
    if (g_engineAlive) writeRaw("stop\n");
    g_cv.notify_all();
}

extern "C" void rc_engine_fatal(int code) {
    logLine("engine called exit(" + std::to_string(code) + "): only its thread ends");
    // Only the engine's main thread ends cleanly here; a search thread that fails leaves the engine stuck,
    // and the next start() of another engine reports the failure instead of closing the app.
    announceEnd();
    pthread_exit(nullptr);
}

// Engine threads get 8 MB of stack, as on Linux / Android (rc_engine_prefix.h routes pthread_create here).
// A thread that asks for its own size keeps it.
extern "C" int rc_pthread_create(pthread_t *thread, const pthread_attr_t *attr, void *(*start)(void *), void *arg) {
    if (attr) return pthread_create(thread, attr, start, arg);
    pthread_attr_t big;
    pthread_attr_init(&big);
    pthread_attr_setstacksize(&big, 8 * 1024 * 1024);
#ifdef __APPLE__
    // owner dec05 "engines heat up": search threads run at QoS utility (below the UI), so iOS may place them on the
    // efficiency cores and slow them when the phone gets warm, instead of every core flat out at full clock.
    pthread_attr_set_qos_class_np(&big, QOS_CLASS_UTILITY, 0);
#endif
    int rc = pthread_create(thread, &big, start, arg);
    pthread_attr_destroy(&big);
    return rc;
}
