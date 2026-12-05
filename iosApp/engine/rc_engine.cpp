// Rama Chess Analyser engine glue (see rc_engine.h).
//
// Owner dec05: "2 engines must analyse at the same time on iPhone". Each engine has its OWN input and output
// (a "slot"), so any number of engines run side by side, each its main() on a thread with a big stack.
//   - input: a pipe per slot. The engine reads it through its own stdin / std::cin (rc_engine_io.cpp, linked
//     INTO that engine's prelinked object, defines __stdinp / std::cin there) or STDIN_FILENO (prefix macro).
//   - output: the engine's own stdout / std::cout / printf go straight into this file (rc_engine_slot_write),
//     which cuts them into lines; only UCI answers are kept for the app, the rest goes to the log.
// The app's own stdin / stdout are never touched any more.
#include "rc_engine.h"

#include <cerrno>
#include <chrono>
#include <condition_variable>
#include <cstdio>
#include <cstring>
#include <deque>
#include <mutex>
#include <string>

extern "C" {
#include <fcntl.h>
#include <pthread.h>
#include <sys/select.h>
#include <unistd.h>
#ifdef __APPLE__
#include <pthread/qos.h>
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

const int kCount = (int)(sizeof(kEngines) / sizeof(kEngines[0]));

int findIndex(const char *name) {
    if (!name) return -1;
    for (int i = 0; i < kCount; ++i)
        if (std::strcmp(kEngines[i].name, name) == 0) return i;
    return -1;
}

// session id = (counter << 6) | slot: the slot is in the id, so every call finds its engine without a table.
const int kSlotBits = 6;
static_assert(sizeof(kEngines) / sizeof(kEngines[0]) < (1 << 6), "more than 63 engines: widen kSlotBits");

struct Slot {
    std::mutex m;
    std::condition_variable cv;
    long session = 0;             // the open session, 0 = none
    bool alive = false;           // its main() is running
    bool quitting = false;        // told "quit": main() is about to return
    bool uciSent = false;         // some engines answer isready only after "uci"
    bool syncing = false;         // after a re-open: drop old output up to our own "readyok"
    bool searching = false;       // a "go" was sent and its "bestmove" has not come yet
    int gen = 0;                  // launch number: a thread of an older launch never ends the new one
    int inRd = -1, inWr = -1;     // app -> engine pipe
    std::string partial;          // output not yet ended by a newline
    std::deque<std::string> lines;
};
Slot g_slots[64];
std::mutex g_counterMtx;
long g_counter = 0;
int g_log = -1;
thread_local int t_slot = -1;     // the slot whose engine owns this thread (search threads inherit it)
thread_local int t_gen = 0;       // and which launch of it

bool isUciAnswer(const std::string &l) {
    static const char *const words[] = {"id", "uciok", "readyok", "bestmove", "info", "option", "copyprotection", "registration"};
    for (const char *w : words) {
        size_t n = std::strlen(w);
        if (l.compare(0, n, w) == 0 && (l.size() == n || l[n] == ' ')) return true;
    }
    return false;
}

void writeFd(int fd, const char *p, size_t left) {
    while (left > 0 && fd >= 0) {
        ssize_t n = write(fd, p, left);
        if (n <= 0) return;
        p += n;
        left -= (size_t)n;
    }
}

void logLine(const std::string &s) {
    if (g_log < 0) g_log = dup(STDERR_FILENO);
    std::string l = "[rc_engine] " + s + "\n";
    writeFd(g_log, l.data(), l.size());
}

/** One finished output line of slot [i] (called with its mutex held). */
void takeLine(int i, std::string &line) {
    Slot &s = g_slots[i];
    while (!line.empty() && (line.back() == '\r' || line.back() == '\n')) line.pop_back();
    if (line.empty()) return;
    if (!isUciAnswer(line)) { logLine(std::string(kEngines[i].name) + ": " + line); return; }
    if (line.compare(0, 8, "bestmove") == 0) { s.searching = false; s.cv.notify_all(); }   // even when nobody listens
    if (s.session == 0) return;                       // nobody listens: dropped
    if (s.syncing) { if (line == "readyok") s.syncing = false; return; }
    if (s.lines.size() > 20000) s.lines.pop_front(); // a reader that stopped reading never grows memory without end
    s.lines.push_back(std::move(line));
    s.cv.notify_all();
}

/** The engine thread of slot [i] is over (main() returned, or the engine called exit()). */
void announceEnd(int i, int gen) {
    Slot &s = g_slots[i];
    std::lock_guard<std::mutex> lock(s.m);
    if (gen != s.gen) return;   // an older launch of this engine ended late: the running one is not touched
    if (!s.partial.empty()) { std::string l; l.swap(s.partial); takeLine(i, l); }
    logLine(std::string("engine ended: ") + kEngines[i].name);
    s.alive = false;
    s.quitting = false;
    s.searching = false;
    s.cv.notify_all();
}

void *engineThread(void *arg) {
    int i = (int)((intptr_t)arg & 0xff), gen = (int)((intptr_t)arg >> 8);
    t_slot = i;
    t_gen = gen;
#ifdef __APPLE__
    // below the UI (QoS utility): the screen stays smooth, iOS may use the efficiency cores and cool the phone
    pthread_set_qos_class_self_np(QOS_CLASS_UTILITY, 0);
#endif
    char name[32];
    std::snprintf(name, sizeof(name), "%s", kEngines[i].name);
    char *argv[] = {name, nullptr};
    kEngines[i].main(1, argv);
    announceEnd(i, gen);
    return nullptr;
}

/** Starts slot [i]'s main() on a new thread with a fresh input pipe. Called with its mutex held. */
bool launch(int i) {
    Slot &s = g_slots[i];
    if (s.inRd >= 0) close(s.inRd);
    if (s.inWr >= 0) close(s.inWr);
    s.inRd = s.inWr = -1;
    int fds[2];
    if (pipe(fds) != 0) { logLine("pipe failed"); return false; }
    fcntl(fds[1], F_SETFD, FD_CLOEXEC);
    fcntl(fds[0], F_SETFD, FD_CLOEXEC);
    s.inRd = fds[0];
    s.inWr = fds[1];
    s.partial.clear();
    s.lines.clear();
    pthread_attr_t attr;
    pthread_attr_init(&attr);
    pthread_attr_setstacksize(&attr, 16 * 1024 * 1024);
    pthread_t t;
    ++s.gen;
    int rc = pthread_create(&t, &attr, engineThread, (void *)(intptr_t)(i | (s.gen << 8)));
    pthread_attr_destroy(&attr);
    if (rc != 0) return false;
    pthread_detach(t);
    s.alive = true;
    s.quitting = false;
    s.searching = false;
    s.uciSent = false;
    s.syncing = false;
    return true;
}

struct ThreadStart { void *(*start)(void *); void *arg; int slot; int gen; };
void *threadTrampoline(void *p) {
    ThreadStart ts = *static_cast<ThreadStart *>(p);
    delete static_cast<ThreadStart *>(p);
    t_slot = ts.slot;
    t_gen = ts.gen;
    return ts.start(ts.arg);
}

}  // namespace

// ---- called by the engines (rc_engine_io.cpp, rc_engine_prefix.h) --------------------------------------------

extern "C" int rc_engine_slot_index(const char *name) { return findIndex(name); }

extern "C" long rc_engine_slot_read(int i, void *buf, unsigned long n) {
    if (i < 0 || i >= kCount) return 0;
    if (t_slot == i && t_gen != g_slots[i].gen) return 0;   // a thread of an older launch: end of input for it
    int fd = g_slots[i].inRd;
    if (fd < 0) return 0;
    for (;;) {
        ssize_t r = read(fd, buf, n);
        if (r < 0 && errno == EINTR) continue;
        return r < 0 ? 0 : (long)r;
    }
}

extern "C" void rc_engine_slot_write(int i, const char *p, unsigned long n) {
    if (i < 0 || i >= kCount || p == nullptr) return;
    Slot &s = g_slots[i];
    std::lock_guard<std::mutex> lock(s.m);
    if (t_slot == i && t_gen != s.gen) return;   // late output of an older launch
    for (unsigned long k = 0; k < n; ++k) {
        if (p[k] == '\n') { std::string l; l.swap(s.partial); takeLine(i, l); }
        else if (s.partial.size() < (1u << 20)) s.partial += p[k];
    }
}

extern "C" int rc_engine_stdin_fd(const char *name) {
    int i = findIndex(name);
    return i < 0 ? -1 : g_slots[i].inRd;
}

/** select() for engines that poll their input with a fixed fd count (Arasan: select(16, ...)). */
extern "C" int rc_engine_select(int n, fd_set *r, fd_set *w, fd_set *e, struct timeval *t) {
    int top = n;
    for (int fd = 0; fd < FD_SETSIZE; ++fd)
        if ((r && FD_ISSET(fd, r)) || (w && FD_ISSET(fd, w)) || (e && FD_ISSET(fd, e))) top = fd + 1 > top ? fd + 1 : top;
    return select(top, r, w, e, t);
}

// ---- called by the app (rc_engine.h) ----------------------------------------------------------------------

extern "C" long rc_engine_start(const char *name) {
    int i = findIndex(name);
    if (i < 0) return 0;
    Slot &s = g_slots[i];
    std::unique_lock<std::mutex> lock(s.m);
    long id;
    { std::lock_guard<std::mutex> c(g_counterMtx); id = (++g_counter << kSlotBits) | i; }
    s.session = id;   // any reader of an older session of THIS engine gets NULL from now on
    s.lines.clear();
    s.cv.notify_all();
    if (s.alive && !s.quitting) {
        // Re-open the same engine: end the old search and drop its late output up to our own readyok.
        if (s.uciSent) {
            s.syncing = true;
            int fd = s.inWr;
            lock.unlock();
            writeFd(fd, "stop\nisready\n", 13);
        }
        return id;
    }
    if (s.alive && !s.cv.wait_for(lock, std::chrono::seconds(10), [&] { return !s.alive; })) {
        logLine(std::string(name) + " did not quit");
        return 0;
    }
    if (s.session != id) return 0;   // another start() came meanwhile
    if (!launch(i)) return 0;
    return id;
}

extern "C" void rc_engine_write_line(long session, const char *line) {
    if (line == nullptr || session <= 0) return;
    int i = (int)(session & ((1 << kSlotBits) - 1));
    if (i >= kCount) return;
    Slot &s = g_slots[i];
    std::string l(line);
    int fd;
    {
        std::unique_lock<std::mutex> lock(s.m);
        if (session != s.session || !s.alive || s.quitting) return;
        if (l == "uci") s.uciSent = true;
        // "quit" does NOT end the engine: several engines end badly when their main() returns (Altair: a joinable
        // std::thread in ~UCI -> std::terminate = the whole app). It stays resident, stops, and gives its hash back.
        if (l == "quit") l = "setoption name Hash value 1";   // the stop comes from the rule below
        fd = s.inWr;
        // owner dec05 crash (Clover HashTable::save): many engines free / rebuild their hash, threads or board on
        // setoption / ucinewgame / position WHILE their search threads still run. So an engine that is searching is
        // told "stop" first and gets up to 3 s to answer bestmove before it reads anything but stop / isready.
        if (s.searching && l != "stop" && l != "isready") {
            lock.unlock();
            writeFd(fd, "stop\n", 5);
            lock.lock();
            s.cv.wait_for(lock, std::chrono::seconds(3), [&] { return !s.searching || session != s.session || !s.alive; });
            if (session != s.session || !s.alive) return;
            s.searching = false;   // no bestmove in 3 s (an engine that could not search): go on anyway
        }
        if (l.compare(0, 2, "go") == 0 && (l.size() == 2 || l[2] == ' ')) s.searching = true;
    }
    l += "\n";
    writeFd(fd, l.data(), l.size());   // outside the lock: the engine may be printing right now
}

extern "C" const char *rc_engine_read_line(long session) {
    thread_local std::string out;
    if (session <= 0) return nullptr;
    int i = (int)(session & ((1 << kSlotBits) - 1));
    if (i >= kCount) return nullptr;
    Slot &s = g_slots[i];
    std::unique_lock<std::mutex> lock(s.m);
    s.cv.wait(lock, [&] { return session != s.session || !s.alive || !s.lines.empty(); });
    if (session != s.session || s.lines.empty()) return nullptr;
    out = std::move(s.lines.front());
    s.lines.pop_front();
    return out.c_str();
}

extern "C" void rc_engine_stop(long session) {
    if (session <= 0) return;
    int i = (int)(session & ((1 << kSlotBits) - 1));
    if (i >= kCount) return;
    Slot &s = g_slots[i];
    int fd = -1;
    {
        std::lock_guard<std::mutex> lock(s.m);
        if (session != s.session) return;
        s.session = 0;   // no session is open until the next start
        s.lines.clear();
        if (s.alive && !s.quitting) fd = s.inWr;
        s.cv.notify_all();
    }
    if (fd >= 0) writeFd(fd, "stop\n", 5);
}

extern "C" void rc_engine_fatal(int code) {
    int i = t_slot;
    logLine("engine " + std::string(i >= 0 ? kEngines[i].name : "?") + " called exit(" + std::to_string(code) + "): only its thread ends");
    // Only the engine's own thread ends here; a search thread that fails leaves that engine stuck, the next
    // start() of it then waits for its end and reports the failure instead of closing the app.
    if (i >= 0) announceEnd(i, t_gen);
    pthread_exit(nullptr);
}

// Engine threads get 8 MB of stack, as on Linux / Android (rc_engine_prefix.h routes pthread_create here),
// run below the UI, and know their engine's slot (for rc_engine_fatal). A thread that asks for its own size keeps it.
extern "C" int rc_pthread_create(pthread_t *thread, const pthread_attr_t *attr, void *(*start)(void *), void *arg) {
    ThreadStart *ts = new ThreadStart{start, arg, t_slot, t_gen};
    pthread_attr_t big;
    const pthread_attr_t *use = attr;
    if (!attr) {
        pthread_attr_init(&big);
        pthread_attr_setstacksize(&big, 8 * 1024 * 1024);
#ifdef __APPLE__
        pthread_attr_set_qos_class_np(&big, QOS_CLASS_UTILITY, 0);
#endif
        use = &big;
    }
    int rc = pthread_create(thread, use, threadTrampoline, ts);
    if (!attr) pthread_attr_destroy(&big);
    if (rc != 0) delete ts;
    return rc;
}
