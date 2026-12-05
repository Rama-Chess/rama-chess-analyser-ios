// Build check of the engine glue (not part of the app). Runs on the Mac CI machine (and on Windows with
// llvm-mingw). All its output goes to stderr: stdout belongs to the engine once it starts.
//   1. a session answers uci / isready / go with a bestmove
//   2. a re-opened session works and the stopped one reads NULL
//   3. an engine that calls exit() (net file missing) ends only its thread, the test program lives on,
//      and the engine can be started again (its main() runs a second time)
//   4. two engines at once (dec05): Stockfish 19 and Lite search at the same time, each on its own input/output
// Usage: RC_SF_NET=<Stockfish .nnue> RC_SFLITE_NET=<Stockfish Lite .nnue> selftest
// (an environment variable, not an argument: on Windows Stockfish reads the program's real command line)
#include "rc_engine.h"

#include <cctype>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <string>
#include <unistd.h>

static bool waitFor(long s, const char *prefix, std::string *got = nullptr) {
    for (;;) {
        const char *l = rc_engine_read_line(s);
        if (!l) { std::fprintf(stderr, "  (session %ld ended while waiting for '%s')\n", s, prefix); return false; }
        if (std::strncmp(l, "info", 4) != 0 || std::strstr(l, " pv ") == nullptr || std::strstr(l, "depth 1 ")) std::fprintf(stderr, "  < %s\n", l);
        if (std::strncmp(l, prefix, std::strlen(prefix)) == 0) { if (got) *got = l; return true; }
    }
}

static void send(long s, const std::string &l) {
    std::fprintf(stderr, "  > %s\n", l.c_str());
    rc_engine_write_line(s, l.c_str());
}

static bool search(long s, const char *net, int depth) {
    if (net) send(s, std::string("setoption name EvalFile value ") + net);
    send(s, "setoption name Threads value 2");
    send(s, "isready");
    if (!waitFor(s, "readyok")) return false;
    send(s, "position startpos moves e2e4 e7e5");
    send(s, "go depth " + std::to_string(depth));
    std::string bm;
    if (!waitFor(s, "bestmove", &bm)) return false;
    return bm.size() > 12;   // "bestmove g1f3 ..."
}

int main(int argc, char **argv) {
    (void)argc; (void)argv;
    const char *net = std::getenv("RC_SF_NET");
    if (!net || !*net) { std::fprintf(stderr, "usage: RC_SF_NET=<stockfish.nnue> selftest\n"); return 2; }

    std::fprintf(stderr, "1. first session\n");
    long s1 = rc_engine_start("stockfish");
    if (s1 <= 0) { std::fprintf(stderr, "FAIL: start\n"); return 1; }
    send(s1, "uci");
    if (!waitFor(s1, "uciok")) { std::fprintf(stderr, "FAIL: uciok\n"); return 1; }
    if (!search(s1, net, 12)) { std::fprintf(stderr, "FAIL: search 1\n"); return 1; }

    std::fprintf(stderr, "2. re-opened session\n");
    rc_engine_stop(s1);
    if (rc_engine_read_line(s1) != nullptr) { std::fprintf(stderr, "FAIL: stopped session still reads\n"); return 1; }
    long s2 = rc_engine_start("stockfish");
    if (s2 <= s1) { std::fprintf(stderr, "FAIL: restart\n"); return 1; }
    if (!search(s2, net, 10)) { std::fprintf(stderr, "FAIL: search 2\n"); return 1; }

    std::fprintf(stderr, "3. engine exit() must not end the program\n");
    send(s2, "setoption name EvalFile value /no/such/net.nnue");
    send(s2, "isready");
    waitFor(s2, "readyok");
    send(s2, "position startpos");
    send(s2, "go depth 5");
    if (waitFor(s2, "bestmove")) { std::fprintf(stderr, "FAIL: searched without a net\n"); return 1; }
    long s3 = rc_engine_start("stockfish");
    if (s3 <= 0) { std::fprintf(stderr, "FAIL: start after exit\n"); return 1; }
    send(s3, "uci");
    if (!waitFor(s3, "uciok")) { std::fprintf(stderr, "FAIL: uciok after exit\n"); return 1; }
    if (!search(s3, net, 10)) { std::fprintf(stderr, "FAIL: search after exit\n"); return 1; }

    std::fprintf(stderr, "4. TWO engines at the same time: Stockfish 19 + Stockfish Lite search together (owner dec05)\n");
    const char *liteNet = std::getenv("RC_SFLITE_NET");
    if (liteNet && *liteNet) {
        long s4 = rc_engine_start("stockfish-lite");
        if (s4 <= 0) { std::fprintf(stderr, "FAIL: start lite\n"); return 1; }
        send(s4, "uci");
        if (!waitFor(s4, "uciok")) { std::fprintf(stderr, "FAIL: lite uciok\n"); return 1; }
        send(s4, std::string("setoption name EvalFile value ") + liteNet);
        send(s4, "isready");
        if (!waitFor(s4, "readyok")) { std::fprintf(stderr, "FAIL: lite readyok\n"); return 1; }
        // both go at once; each answer must come on its own session
        send(s3, "position startpos moves d2d4");
        send(s4, "position startpos moves c2c4");
        send(s3, "go depth 14");
        send(s4, "go depth 14");
        std::string b3, b4;
        if (!waitFor(s4, "bestmove", &b4)) { std::fprintf(stderr, "FAIL: lite bestmove while Stockfish searches\n"); return 1; }
        if (!waitFor(s3, "bestmove", &b3)) { std::fprintf(stderr, "FAIL: Stockfish lost its session when Lite started\n"); return 1; }
        std::fprintf(stderr, "  together: SF19 %s | Lite %s\n", b3.c_str(), b4.c_str());
        if (!search(s4, liteNet, 10)) { std::fprintf(stderr, "FAIL: lite search\n"); return 1; }
        send(s4, "quit");   // a removed panel: the engine stops and frees its hash, stays resident
        rc_engine_stop(s4);
        long s5 = rc_engine_start("stockfish");
        if (s5 <= 0) { std::fprintf(stderr, "FAIL: back to stockfish\n"); return 1; }
        send(s5, "uci");
        if (!waitFor(s5, "uciok")) { std::fprintf(stderr, "FAIL: uciok after switch\n"); return 1; }
        if (!search(s5, net, 10)) { std::fprintf(stderr, "FAIL: search after switch\n"); return 1; }
    } else {
        std::fprintf(stderr, "  (RC_SFLITE_NET not set: skipped)\n");
    }

    std::fprintf(stderr, "4b. several C engines START at the same moment (Ethereal + Weiss share table names: dec05 crash)\n");
    {
        const char *names[] = {"ethereal", "weiss", "berserk", "xiphos"};
        long ss[4];
        for (int k = 0; k < 4; ++k) {   // all four restarted from nothing at once: no quit first, a fresh launch each
            ss[k] = rc_engine_start(names[k]);
            if (ss[k] <= 0) { std::fprintf(stderr, "FAIL: start %s\n", names[k]); return 1; }
            send(ss[k], "uci");
        }
        for (int k = 0; k < 4; ++k) if (!waitFor(ss[k], "uciok")) { std::fprintf(stderr, "FAIL: %s uciok\n", names[k]); return 1; }
        const char *bnet = std::getenv("RC_NET_BERSERK");
        if (bnet && *bnet) send(ss[2], std::string("setoption name EvalFile value ") + bnet);
        for (int k = 0; k < 4; ++k) { send(ss[k], "isready"); }
        for (int k = 0; k < 4; ++k) if (!waitFor(ss[k], "readyok")) { std::fprintf(stderr, "FAIL: %s readyok\n", names[k]); return 1; }
        for (int k = 0; k < 4; ++k) { send(ss[k], "position startpos moves e2e4"); send(ss[k], "go depth 12"); }
        for (int k = 0; k < 4; ++k) if (!waitFor(ss[k], "bestmove")) { std::fprintf(stderr, "FAIL: %s bestmove together\n", names[k]); return 1; }
    }

    std::fprintf(stderr, "4c. Hash / Threads / ucinewgame sent WHILE Clover searches (owner dec05 crash: HashTable::save)\n");
    {
        const char *cnet = std::getenv("RC_NET_CLOVER");
        long sc = rc_engine_start("clover");
        send(sc, "uci");
        if (!waitFor(sc, "uciok")) { std::fprintf(stderr, "FAIL: clover uciok\n"); return 1; }
        if (cnet && *cnet && std::strcmp(cnet, "-") != 0) send(sc, std::string("setoption name EvalFile value ") + cnet);
        send(sc, "setoption name Threads value 2");
        send(sc, "isready");
        if (!waitFor(sc, "readyok")) { std::fprintf(stderr, "FAIL: clover readyok\n"); return 1; }
        for (int k = 0; k < 6; ++k) {
            send(sc, "position startpos moves e2e4 e7e5");
            send(sc, "go infinite");
            usleep(150 * 1000);
            send(sc, std::string("setoption name Hash value ") + (k % 2 ? "16" : "64"));   // used to free the table under the search
            send(sc, "ucinewgame");
            send(sc, "setoption name Threads value " + std::to_string(1 + k % 2));
        }
        send(sc, "position startpos");
        send(sc, "go depth 10");
        if (!waitFor(sc, "bestmove")) { std::fprintf(stderr, "FAIL: clover after changes during search\n"); return 1; }
        send(sc, "quit");
    }

    std::fprintf(stderr, "5. the other engines (net from RC_NET_<ENGINE>), then back to Stockfish\n");
    // name, net option, second net option ("" = none). Net paths: RC_NET_<NAME> (and RC_NET2_<NAME>);
    // RC_NET_<NAME>=- : the engine has no net (hand-made evaluation)
    struct Other { const char *name, *opt, *opt2; };
    const Other others[] = {
        {"berserk", "EvalFile", ""}, {"clover", "EvalFile", ""}, {"koivisto", "EvalFile", ""},
        {"caissa", "EvalFile", ""}, {"plentychess", "EvalFile", ""}, {"stormphrax", "EvalFile", ""},
        {"sf18", "EvalFile", "EvalFileSmall"}, {"sf171", "EvalFile", "EvalFileSmall"},
        {"ethereal", "", ""}, {"weiss", "", ""}, {"laser", "", ""},
        {"arasan", "NNUE file", ""}, {"rubichess", "NNUENetpath", ""},
        {"obsidian", "EvalFile", ""}, {"alexandria", "EvalFile", ""}, {"seer", "QuantizedWeights", ""}, {"igel", "EvalFile", ""},
        {"rodent", "", ""}, {"xiphos", "", ""}, /* demolito: off, arm64 crash in pos_see */ {"winter", "", ""}, {"texel", "", ""},
        {"marvin", "", ""}, {"patricia", "", ""}, {"smallbrain", "", ""}, {"altair", "", ""},
        {"halogen", "EvalFile", ""}, {"renegade", "EvalFile", ""}, {"minic", "NNUEFile", ""},
    };
    for (const Other &o : others) {
        std::string up;
        for (const char *c = o.name; *c; ++c) up += (char)std::toupper((unsigned char)*c);
        const char *onet = std::getenv(("RC_NET_" + up).c_str());
        const char *onet2 = std::getenv(("RC_NET2_" + up).c_str());
        if (!onet || !*onet) { std::fprintf(stderr, "  (RC_NET_%s not set: %s skipped)\n", up.c_str(), o.name); continue; }
        std::fprintf(stderr, "-- %s\n", o.name);
        long s = rc_engine_start(o.name);
        if (s <= 0) { std::fprintf(stderr, "FAIL: start %s\n", o.name); return 1; }
        send(s, "uci");
        if (!waitFor(s, "uciok")) { std::fprintf(stderr, "FAIL: %s uciok\n", o.name); return 1; }
        if (*o.opt && std::strcmp(onet, "-") != 0) send(s, std::string("setoption name ") + o.opt + " value " + onet);
        if (*o.opt2 && onet2 && *onet2) send(s, std::string("setoption name ") + o.opt2 + " value " + onet2);
        if (!search(s, nullptr, 10)) { std::fprintf(stderr, "FAIL: %s search\n", o.name); return 1; }
        send(s, "quit");   // stops it and frees its hash (it stays resident)
        rc_engine_stop(s);
    }
    {
        long s6 = rc_engine_start("stockfish");
        send(s6, "uci");
        if (!waitFor(s6, "uciok") || !search(s6, net, 8)) { std::fprintf(stderr, "FAIL: stockfish after the others\n"); return 1; }
    }

    if (rc_engine_start("no-such-engine") != 0) { std::fprintf(stderr, "FAIL: unknown engine started\n"); return 1; }
    std::fprintf(stderr, "PASS\n");
    // The engines are still resident (as in the app, which never exits by itself): end without running the
    // static destructors under their running threads.
    std::_Exit(0);
}
