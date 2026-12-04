// rubichess inside the app: its own main() renamed (source fetched by fetch-engines.sh,
// patches/rubichess-20240817-alloc-threads-null-cache.patch applied).
#define main rc_rubichess_main_impl
#include "../rubichess/src/main.cpp"
#undef main

extern "C" int rc_rubichess_main(int argc, char *argv[]) {
    // In the app main() runs again after every engine switch, but RubiChess keeps its state in globals
    // (en, NnueCurrentArch, NnueReady) and registers its options only once: on a 2nd run no defaults were set
    // again, NnueInit() dropped the net while NnueReady still said "net loaded", and the same NNUENetpath did
    // not load it again (unchanged value) -> the search read a null net. So start every run from a clean state.
    using namespace rubichess;
    en.searchWaitStop();          // no search thread of an older run may still run
    en.Threads = 0;
    en.allocThreads();            // frees the old run's search threads (nothing on the first run)
    en.Hash = 0;                  // as on the first run (a Hash callback before "Threads" would divide by 0 threads)
    NnueRemove();
    NnueReady = NnueDisabled;
    en.ucioptions = ucioptions_t();   // Register() sets every default again (Threads, Hash, NNUENetpath, ...)
    return rc_rubichess_main_impl(argc, argv);
}
