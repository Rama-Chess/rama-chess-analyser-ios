// igel inside the app: its own main() renamed, nothing else changed (source + patch fetched by fetch-engines.sh).
#define main rc_igel_main_impl
#include "../igel/src/main.cpp"
#undef main

extern "C" int rc_igel_main(int argc, char *argv[]) { return rc_igel_main_impl(argc, (const char **)argv); }
