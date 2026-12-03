// koivisto inside the app: its own main() renamed, nothing else changed (source fetched by fetch-engines.sh).
#define main rc_koivisto_main_impl
#include "../koivisto/src_files/main.cpp"
#undef main

extern "C" int rc_koivisto_main(int argc, char *argv[]) { return rc_koivisto_main_impl(argc, (char **)argv); }
