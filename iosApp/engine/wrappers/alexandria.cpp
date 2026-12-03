// alexandria inside the app: its own main() renamed, nothing else changed (source + patch fetched by fetch-engines.sh).
#define main rc_alexandria_main_impl
#include "../alexandria/src/main.cpp"
#undef main

extern "C" int rc_alexandria_main(int argc, char *argv[]) { return rc_alexandria_main_impl(argc, (char **)argv); }
