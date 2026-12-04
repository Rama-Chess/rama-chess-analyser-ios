// Rodent IV 0.33 (GPL-3.0, Pawel Koziol + Bernhard C. Maerz; based on Sungorus by Pablo Vazquez) inside the app:
// its own main() renamed (source fetched by fetch-engines.sh). patches/rodent-iv-embedded.patch, all behind
// -DRODENT_EMBEDDED: no books / personalities files (built-in default personality at full strength, no opening
// book, the process's working directory is never changed), no GUI process scan, "quit" returns from main()
// instead of exit(), "isready" is answered during a search; plus the search-thread fix of the Android build.
#define main rc_rodent_main_impl
#include "../rodent/sources/src/main.cpp"
#undef main

extern "C" int rc_rodent_main(int argc, char *argv[]) {
    (void)argc; (void)argv;
    // main() runs again on every engine switch. Glob.Init() re-creates the search threads only when more than
    // one is set, so a "Threads" value from the last run would stay: back to one search engine, as at start.
#ifdef USE_THREADS
    if (Engines.size() != 1) {
        Engines.clear();
        Engines.emplace_back(0);
    }
#endif
    return rc_rodent_main_impl();
}
