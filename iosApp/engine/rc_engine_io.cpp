// Linked INTO every engine's prelinked object (build-engines.sh), compiled with -DRC_ENGINE_NAME="<engine>".
// It DEFINES, for that engine only, the I/O symbols the engine's code refers to: stdin / stdout (__stdinp,
// __stdoutp), std::cin / std::cout, printf, puts, putchar, getchar, vprintf. `ld -r` binds the engine's
// references to these definitions and then makes them local, so every engine talks through its own slot in
// rc_engine.cpp and several engines run at the same time (owner dec05). The app's real stdio is untouched.
// stderr stays the real one (log).
#include <cstdarg>
#include <cstdio>
#include <istream>
#include <ostream>
#include <streambuf>

#ifndef RC_ENGINE_NAME
#error "compile with -DRC_ENGINE_NAME=\"<engine>\""
#endif

extern "C" int rc_engine_slot_index(const char *name);
extern "C" long rc_engine_slot_read(int slot, void *buf, unsigned long n);
extern "C" void rc_engine_slot_write(int slot, const char *p, unsigned long n);

namespace {

int slot() {
    static const int s = rc_engine_slot_index(RC_ENGINE_NAME);
    return s;
}

int readFn(void *, char *b, int n) { return (int)rc_engine_slot_read(slot(), b, n > 0 ? 1 : 0); }   // 1 byte: select() pollers see the rest
int writeFn(void *, const char *b, int n) { rc_engine_slot_write(slot(), b, (unsigned long)n); return n; }

FILE *makeFile(bool input) {
    FILE *f = input ? funopen(nullptr, readFn, nullptr, nullptr, nullptr) : funopen(nullptr, nullptr, writeFn, nullptr, nullptr);
    if (f) setvbuf(f, nullptr, _IONBF, 0);   // the slot itself cuts lines; unbuffered = nothing waits in a FILE
    return f;
}

struct OutBuf : std::streambuf {
    int_type overflow(int_type c) override {
        if (!traits_type::eq_int_type(c, traits_type::eof())) { char ch = traits_type::to_char_type(c); rc_engine_slot_write(slot(), &ch, 1); }
        return traits_type::not_eof(c);
    }
    std::streamsize xsputn(const char *s, std::streamsize n) override { rc_engine_slot_write(slot(), s, (unsigned long)n); return n; }
};

struct InBuf : std::streambuf {
    char ch = 0;
    int_type underflow() override {
        if (rc_engine_slot_read(slot(), &ch, 1) <= 0) return traits_type::eof();
        setg(&ch, &ch, &ch + 1);
        return traits_type::to_int_type(ch);
    }
};

OutBuf g_outBuf;
InBuf g_inBuf;

}  // namespace

// The engine's stdin / stdout (stdio.h: #define stdin __stdinp).
#undef getchar
#undef putchar
extern "C" {
FILE *__stdinp = makeFile(true);
FILE *__stdoutp = makeFile(false);

int vprintf(const char *fmt, va_list ap) { return vfprintf(__stdoutp, fmt, ap); }
int printf(const char *fmt, ...) {
    va_list ap;
    va_start(ap, fmt);
    int r = vfprintf(__stdoutp, fmt, ap);
    va_end(ap);
    return r;
}
int puts(const char *s) {
    if (fputs(s, __stdoutp) < 0) return EOF;
    return fputc('\n', __stdoutp) == EOF ? EOF : 1;
}
int putchar(int c) { return fputc(c, __stdoutp); }
int getchar(void) { return fgetc(__stdinp); }
}

// The engine's std::cin / std::cout (libc++ symbols std::__1::cin / std::__1::cout).
std::istream rc_engine_cin __asm__("__ZNSt3__13cinE"){&g_inBuf};
std::ostream rc_engine_cout __asm__("__ZNSt3__14coutE"){&g_outBuf};
