#include <stdlib.h>
#include <stdint.h>
#include <stdio.h>
#include <stddef.h>
#include <fcntl.h>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>
#include "soundfont.h"
#include "sf2-validation.h"

typedef union allocation_header { size_t size; max_align_t alignment; } allocation_header;

// Reason codes for the most recent failed kanta_sf_open; 0 after a success.
#define KANTA_SF_OPEN_OK 0
#define KANTA_SF_OPEN_UNREADABLE 1
#define KANTA_SF_OPEN_ADDRESS_SPACE 2
#define KANTA_SF_OPEN_BAD_STRUCTURE 3
#define KANTA_SF_OPEN_NO_MEMORY 4
static int s_last_open_reason = KANTA_SF_OPEN_OK;
int kanta_sf_last_open_reason(void) { return s_last_open_reason; }
static _Thread_local size_t allocated;
// Floor for the tracked-allocation ceiling: full-tail banks decode to well over
// 1 GiB of floats, so 3 GiB is the minimum headroom a worker gets for samples,
// tables, channels and voice state.
static const size_t MIN_BUDGET = (size_t)3072u * 1024u * 1024u;

// The ceiling is dynamic, not a hard file-size wall: a bank may use up to 90%
// of the RAM the kernel reports as available (10% stays free for the rest of
// the process), never less than MIN_BUDGET. This is still a ceiling on tracked
// allocations, not reserved RAM: malloc/realloc can fail below it, every
// over-ceiling allocation returns NULL, and a bank that does not fit fails the
// load cleanly instead of driving the OOM killer.
size_t sf_effective_budget(size_t available_bytes) {
    if (available_bytes == 0) return MIN_BUDGET;
    size_t headroom = available_bytes / 10;
    size_t dynamic = available_bytes > headroom ? available_bytes - headroom : 0;
    return dynamic > MIN_BUDGET ? dynamic : MIN_BUDGET;
}

static size_t read_available_bytes(void) {
    FILE* file = fopen("/proc/meminfo", "r");
    if (!file) return 0;
    char line[128];
    unsigned long kb = 0;
    int found = 0;
    while (fgets(line, sizeof line, file)) {
        if (sscanf(line, "MemAvailable: %lu", &kb) == 1) { found = 1; break; }
    }
    fclose(file);
    return found ? (size_t)kb * 1024u : 0;
}

static size_t current_budget(void) {
    static size_t cached = 0;
    if (cached == 0) cached = sf_effective_budget(read_available_bytes());
    return cached;
}

static void* bounded_malloc(size_t bytes) {
    size_t budget = current_budget();
    if (bytes > budget - allocated || bytes > SIZE_MAX - sizeof(allocation_header)) return NULL;
    allocation_header* p = malloc(sizeof(*p) + bytes);
    if (!p) return NULL;
    p->size = bytes;
    allocated += bytes;
    return p + 1;
}
static void bounded_free(void* value) {
    if (!value) return;
    allocation_header* p = (allocation_header*)value - 1;
    allocated -= p->size;
    free(p);
}
static void* bounded_realloc(void* value, size_t bytes) {
    if (!value) return bounded_malloc(bytes);
    allocation_header* p = (allocation_header*)value - 1;
    size_t old = p->size;
    size_t budget = current_budget();
    if (bytes > budget - (allocated - old) || bytes > SIZE_MAX - sizeof(*p)) return NULL;
    p = realloc(p, sizeof(*p) + bytes);
    if (!p) return NULL;
    p->size = bytes;
    allocated = allocated - old + bytes;
    return p + 1;
}
#define TSF_MALLOC bounded_malloc
#define TSF_REALLOC bounded_realloc
#define TSF_FREE bounded_free
// stb_vorbis must be included without its include guard so the declarations and
// implementation land in this TU; the macro is defined afterwards so the vendored
// tsf.h compiles its SF3/Ogg path against them.
#include "stb_vorbis.c"
#define STB_VORBIS_INCLUDE_STB_VORBIS_H
// The SF3 path instantiates TSF_ALLOC_GUARD with a constant element size, which trips the
// always-true size_t comparison under -Wtype-limits (gcc) / -Wtautological-constant-compare
// (clang). The guard is semantically sound; the warnings are silenced only for the vendored
// header (CI compiles this TU with -Werror).
#if defined(__GNUC__) || defined(__clang__)
#pragma GCC diagnostic push
#pragma GCC diagnostic ignored "-Wtype-limits"
#if defined(__clang__)
#pragma clang diagnostic ignored "-Wtautological-constant-compare"
#endif
#endif
#define TSF_IMPLEMENTATION
#include "vendor/tsf.h"
#if defined(__GNUC__) || defined(__clang__)
#pragma GCC diagnostic pop
#endif

struct kanta_soundfont { tsf* synth; };

int kanta_sf_validate_file(const char* path) {
    struct stat info;
    if (!path || stat(path, &info) || !S_ISREG(info.st_mode) || info.st_size < 12
        || (uintmax_t)info.st_size > SIZE_MAX) return 0;
    size_t size = (size_t)info.st_size;
    int descriptor = open(path, O_RDONLY | O_CLOEXEC);
    if (descriptor < 0) return 0;
    void* mapped = mmap(NULL, size, PROT_READ, MAP_PRIVATE, descriptor, 0);
    close(descriptor);
    if (mapped == MAP_FAILED) return 0;
    size_t valid = sf_validate((const unsigned char*)mapped, size);
    munmap(mapped, size);
    return valid != 0;
}

kanta_soundfont* kanta_sf_open(const char* path) {
    struct stat info;
    if (!path || stat(path, &info) || !S_ISREG(info.st_mode) || info.st_size < 12
        || (uintmax_t)info.st_size > SIZE_MAX) {
        s_last_open_reason = KANTA_SF_OPEN_UNREADABLE;
        return NULL;
    }

    // Validate the cross-table references before the third-party loader dereferences them. The
    // file is mapped for this rather than read, so a large bank costs address space instead of
    // a heap copy that has to fit in RAM, and the validator only faults in the directory and
    // the sample headers. This also returns the sample count the region check below needs; the
    // pinned loader keeps no such count of its own.
    size_t size = (size_t)info.st_size;
    int descriptor = open(path, O_RDONLY | O_CLOEXEC);
    if (descriptor < 0) { s_last_open_reason = KANTA_SF_OPEN_UNREADABLE; return NULL; }
    void* mapped = mmap(NULL, size, PROT_READ, MAP_PRIVATE, descriptor, 0);
    close(descriptor);
    if (mapped == MAP_FAILED) { s_last_open_reason = KANTA_SF_OPEN_ADDRESS_SPACE; return NULL; }
    size_t sample_count = sf_validate((const unsigned char*)mapped, size);
    munmap(mapped, size);
    if (!sample_count) { s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE; return NULL; }

    // The sample data is streamed into the loader instead of being read into a second copy of
    // the whole file.
    FILE* file = fopen(path, "rb");
    if (!file) { s_last_open_reason = KANTA_SF_OPEN_UNREADABLE; return NULL; }
    struct tsf_stream stream = {
        .data = file,
        .read = (int(*)(void*, void*, unsigned int))&tsf_stream_stdio_read,
        .skip = (int(*)(void*, unsigned int))&tsf_stream_stdio_skip
    };
    // sf_validate returns the frame count for PCM or the sentinel 1 for SF3.
    // Reuse the in-place PCM converter even when Vorbis support is compiled in.
    tsf* synth = tsf_load_internal(&stream, sample_count > 1);
    fclose(file);

    if (!synth) { s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY; return NULL; }
    if (tsf_get_presetcount(synth) == 0) { tsf_close(synth); s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE; return NULL; }

    // Second line of defence: every decoded region must stay inside the decoded sample
    // buffer. sampleTotal is the post-decode frame count, so SF3/Ogg banks (which expand
    // far beyond their on-disk size) are bounded by their real sample data.
    for (int p = 0; p < synth->presetNum; ++p) {
        for (int r = 0; r < synth->presets[p].regionNum; ++r) {
            struct tsf_region* region = &synth->presets[p].regions[r];
            // The Catmull-Rom interpolator reads two floats past the current position while
            // the loader keeps only one pad float after the decoded buffer, so a region
            // whose end (or loop end) comes within one float of the buffer end cannot be
            // rendered safely and must be rejected instead of reading past the pad.
            // Loop points cannot escape the sample buffer: the loader clamps
            // loop_start/loop_end to [0, end] and a loop is only enabled when
            // start < end, so a disabled loop (start >= end) or a loop ending
            // exactly at the region end (both occur in professional banks) is
            // memory-safe. Only the region end can reach the buffer end:
            // reject it, with the two extra floats Catmull-Rom reads ahead.
            if (region->offset >= region->end ||
                (long)region->end + 2 > (long)synth->sampleTotal ||
                (region->loop_mode && region->loop_start < region->loop_end &&
                 region->loop_end > region->end)) {
                tsf_close(synth);
                s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE;
                return NULL;
            }
        }
    }

    tsf_set_output(synth, TSF_STEREO_INTERLEAVED, 44100, -9.0f);
    if (!tsf_set_max_voices(synth, 128)) { tsf_close(synth); s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY; return NULL; }
    for (int channel = 0; channel < 16; ++channel) {
        if (!tsf_channel_set_presetindex(synth, channel, 0)) { tsf_close(synth); s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY; return NULL; }
    }
    tsf_channel_set_presetnumber(synth, 9, 0, 1);

    kanta_soundfont* result = malloc(sizeof(*result));
    if (!result) { tsf_close(synth); s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY; return NULL; }
    result->synth = synth;
    s_last_open_reason = KANTA_SF_OPEN_OK;
    return result;
}
void kanta_sf_close(kanta_soundfont* bank) {
    if (bank) { tsf_close(bank->synth); free(bank); }
}
void kanta_sf_midi(kanta_soundfont* bank, int status, int a, int b) {
    if (!bank || status < 0x80 || status > 0xef || a < 0 || a > 127 || b < 0 || b > 127) return;
    int channel = status & 15;
    switch (status & 0xf0) {
        case 0x80: tsf_channel_note_off(bank->synth, channel, a); break;
        case 0x90:
            if (b) tsf_channel_note_on(bank->synth, channel, a, b / 127.0f);
            else tsf_channel_note_off(bank->synth, channel, a);
            break;
        case 0xb0: tsf_channel_midi_control(bank->synth, channel, a, b); break;
        case 0xc0: tsf_channel_set_presetnumber(bank->synth, channel, a, channel == 9); break;
        case 0xe0: tsf_channel_set_pitchwheel(bank->synth, channel, (b << 7) | a); break;
        default: break;
    }
}
void kanta_sf_tune(kanta_soundfont* bank, float semitones) {
    if (!bank || !isfinite(semitones)) return;
    if (semitones < -12) semitones = -12;
    if (semitones > 12) semitones = 12;
    for (int channel = 0; channel < 16; ++channel)
        tsf_channel_set_tuning(bank->synth, channel, channel == 9 ? 0 : semitones);
}
void kanta_sf_render(kanta_soundfont* bank, float* samples, int frames) {
    if (!bank || !samples || frames < 0 || frames > 4096) return;
    tsf_render_float(bank->synth, samples, frames, 0);
    for (int i = 0; i < frames * 2; ++i) {
        float value = samples[i];
        samples[i] = !isfinite(value) ? 0 : value > 1 ? 1 : value < -1 ? -1 : value;
    }
}
