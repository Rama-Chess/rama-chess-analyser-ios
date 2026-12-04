// Xiphos 0.6 (GPL-3.0, Milos Tatarevic) inside the app: its own main() renamed (source fetched by fetch-engines.sh,
// patches/xiphos-0.6-portable.patch: compiler builtins instead of x86 asm with -DXIPHOS_PORTABLE).
// main() runs again on every engine switch. Its tables are rebuilt each time (same values); what uci() and
// init_phash() allocate afresh is freed here first, so a restart does not leak (~5 MB each time).
#define main rc_xiphos_main_impl
#include "../xiphos/src/main.c"
#undef main

#include <stdlib.h>

extern void *shared_phash;   // phash.c (phash_item_t *)

int rc_xiphos_main(int argc, char *argv[]) {
    free(shared_phash);
    shared_phash = NULL;
    free(search_settings.sd);
    search_settings.sd = NULL;
    free(search_settings.threads_search_data);   // uci() sets it to NULL and reallocs
    search_settings.threads_search_data = NULL;
    return rc_xiphos_main_impl(argc, argv);
}
