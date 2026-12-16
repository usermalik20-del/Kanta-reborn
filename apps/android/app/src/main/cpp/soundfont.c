#include <stdlib.h>
#include <stdint.h>
#include <stdio.h>
#include <stddef.h>
#include <stdatomic.h>
#include <fcntl.h>
#include <errno.h>
#include <limits.h>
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
static _Thread_local int s_last_open_reason = KANTA_SF_OPEN_OK;
int kanta_sf_last_open_reason(void) { return s_last_open_reason; }
static _Atomic size_t allocated;
// Floor for the tracked-allocation ceiling. This is one process-wide payload
// budget shared by every synthesis worker, not a separate allowance per bank.
// SF2 samples remain PCM16 in the pinned engine; SF3/Ogg may decode to floats,
// and tables, channels and voice state also consume tracked payload bytes.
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

static _Atomic size_t cached_budget = 0;

static size_t current_budget(void) {
    size_t cached = atomic_load_explicit(&cached_budget, memory_order_acquire);
    if (cached != 0) return cached;
    size_t measured = sf_effective_budget(read_available_bytes());
    size_t expected = 0;
    if (atomic_compare_exchange_strong_explicit(
            &cached_budget, &expected, measured,
            memory_order_acq_rel, memory_order_acquire)) {
        return measured;
    }
    return expected;
}

// Reserve against one shared counter before touching the heap. CAS prevents
// concurrent bank loaders from each observing the same remaining headroom.
static int reserve_budget_bytes(_Atomic size_t* used, size_t budget, size_t bytes) {
    size_t current = atomic_load_explicit(used, memory_order_relaxed);
    for (;;) {
        if (bytes > budget || current > budget - bytes) return 0;
        if (atomic_compare_exchange_weak_explicit(
                used, &current, current + bytes,
                memory_order_acq_rel, memory_order_relaxed)) {
            return 1;
        }
    }
}

static void release_budget_bytes(_Atomic size_t* used, size_t bytes) {
    atomic_fetch_sub_explicit(used, bytes, memory_order_acq_rel);
}

static void* bounded_malloc(size_t bytes) {
    size_t budget = current_budget();
    if (bytes > SIZE_MAX - sizeof(allocation_header) ||
        !reserve_budget_bytes(&allocated, budget, bytes)) return NULL;
    allocation_header* p = malloc(sizeof(*p) + bytes);
    if (!p) {
        release_budget_bytes(&allocated, bytes);
        return NULL;
    }
    p->size = bytes;
    return p + 1;
}
static void bounded_free(void* value) {
    if (!value) return;
    allocation_header* p = (allocation_header*)value - 1;
    release_budget_bytes(&allocated, p->size);
    free(p);
}
static void* bounded_realloc(void* value, size_t bytes) {
    if (!value) return bounded_malloc(bytes);
    allocation_header* p = (allocation_header*)value - 1;
    size_t old = p->size;
    if (bytes > SIZE_MAX - sizeof(*p)) return NULL;
    if (bytes > old) {
        size_t additional = bytes - old;
        if (!reserve_budget_bytes(&allocated, current_budget(), additional)) return NULL;
        allocation_header* resized = realloc(p, sizeof(*p) + bytes);
        if (!resized) {
            release_budget_bytes(&allocated, additional);
            return NULL;
        }
        p = resized;
    } else {
        allocation_header* resized = realloc(p, sizeof(*p) + bytes);
        if (!resized) return NULL;
        p = resized;
        if (old > bytes) release_budget_bytes(&allocated, old - bytes);
    }
    p->size = bytes;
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

struct kanta_soundfont { tsf* synth; void* map; size_t mapSize; };

static size_t sf_descriptor_size(int descriptor) {
    struct stat info;
    if (fstat(descriptor, &info) || !S_ISREG(info.st_mode) || info.st_size < 12
        || (uintmax_t)info.st_size > SIZE_MAX) return 0;
    return (size_t)info.st_size;
}

static size_t sf_validate_descriptor(int descriptor, size_t size) {
    void* mapped = mmap(NULL, size, PROT_READ, MAP_PRIVATE, descriptor, 0);
    if (mapped == MAP_FAILED) return 0;
    size_t valid = sf_validate((const unsigned char*)mapped, size);
    munmap(mapped, size);
    return valid;
}

int kanta_sf_validate_fd(int descriptor) {
    size_t size = sf_descriptor_size(descriptor);
    return size && sf_validate_descriptor(descriptor, size);
}

int kanta_sf_validate_file(const char* path) {
    int descriptor = path ? open(path, O_RDONLY | O_CLOEXEC | O_NONBLOCK) : -1;
    if (descriptor < 0) return 0;
    int valid = kanta_sf_validate_fd(descriptor);
    close(descriptor);
    return valid;
}

struct sf_descriptor_stream { int descriptor; size_t offset, size; };

static int sf_descriptor_read(void* data, void* dest, unsigned int count) {
    struct sf_descriptor_stream* source = data;
    if (count > source->size - source->offset || count > INT_MAX) return 0;
    unsigned int total = 0;
    while (total < count) {
        ssize_t n = pread(source->descriptor, (char*)dest + total, count - total,
                          (off_t)source->offset);
        if (n < 0 && errno == EINTR) continue;
        if (n <= 0) break;
        total += (unsigned int)n;
        source->offset += (size_t)n;
    }
    return (int)total;
}

static int sf_descriptor_skip(void* data, unsigned int count) {
    struct sf_descriptor_stream* source = data;
    if (count > source->size - source->offset) return 0;
    source->offset += count;
    return 1;
}

// Second line of defence for every open path: every region must stay inside
// the sample buffer. sampleTotal is the post-decode frame count (the smpl
// frame count on the lazy path), so SF3/Ogg banks (which expand far beyond
// their on-disk size) are bounded by their real sample data.
static int sf_regions_valid(const tsf* synth) {
    for (int p = 0; p < synth->presetNum; ++p) {
        for (int r = 0; r < synth->presets[p].regionNum; ++r) {
            const struct tsf_region* region = &synth->presets[p].regions[r];
            // The Catmull-Rom interpolator reads two frames past the current position;
            // the engine bounds such reads (silence past sampleTotal) and keeps one pad
            // frame, but this wrapper still rejects a region whose end (or loop end)
            // comes within one frame of the sample buffer end, as before the engine
            // bound landed.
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
                return 0;
            }
        }
    }
    return 1;
}

static int sf_prepare(tsf* synth) {
    // Keep modest peak headroom while avoiding the previous -9 dB master cut.
    // Android applies the user volume independently through AudioTrack.
    tsf_set_output(synth, TSF_STEREO_INTERLEAVED, 44100, -3.0f);
    if (!tsf_set_max_voices(synth, 128)) return 0;
    for (int channel = 0; channel < 16; ++channel) {
        if (!tsf_channel_set_presetindex(synth, channel, 0)) return 0;
    }
    tsf_channel_set_presetnumber(synth, 9, 0, 1);
    return 1;
}

kanta_soundfont* kanta_sf_open_fd(int descriptor) {
    size_t size = sf_descriptor_size(descriptor);
    if (!size) { s_last_open_reason = KANTA_SF_OPEN_UNREADABLE; return NULL; }
    // Map only for structure validation; then stream samples without reopening the URI
    // provider's file by pathname or altering the caller's descriptor offset.
    void* mapped = mmap(NULL, size, PROT_READ, MAP_PRIVATE, descriptor, 0);
    if (mapped == MAP_FAILED) { s_last_open_reason = KANTA_SF_OPEN_ADDRESS_SPACE; return NULL; }
    size_t sample_count = sf_validate((const unsigned char*)mapped, size);
    munmap(mapped, size);
    if (!sample_count) { s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE; return NULL; }

    struct sf_descriptor_stream source = { descriptor, 0, size };
    struct tsf_stream stream = { &source, sf_descriptor_read, sf_descriptor_skip };
    // sf_validate returns the frame count for PCM or the sentinel 1 for SF3.
    tsf* synth = tsf_load_internal(&stream, sample_count > 1);

    if (!synth) { s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY; return NULL; }
    if (tsf_get_presetcount(synth) == 0) { tsf_close(synth); s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE; return NULL; }

    if (!sf_regions_valid(synth)) {
        tsf_close(synth);
        s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE;
        return NULL;
    }
    if (!sf_prepare(synth)) { tsf_close(synth); s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY; return NULL; }

    kanta_soundfont* result = malloc(sizeof(*result));
    if (!result) { tsf_close(synth); s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY; return NULL; }
    result->synth = synth;
    result->map = NULL;
    result->mapSize = 0;
    s_last_open_reason = KANTA_SF_OPEN_OK;
    return result;
}

kanta_soundfont* kanta_sf_open(const char* path) {
    int descriptor = path ? open(path, O_RDONLY | O_CLOEXEC | O_NONBLOCK) : -1;
    if (descriptor < 0) { s_last_open_reason = KANTA_SF_OPEN_UNREADABLE; return NULL; }
    kanta_soundfont* bank = kanta_sf_open_fd(descriptor);
    close(descriptor);
    return bank;
}
void kanta_sf_close(kanta_soundfont* bank) {
    if (!bank) return;
    // The lazy path keeps the bank mapped for on-demand sample reads; the
    // mapping is private and outlives the source descriptor, so it is
    // released here, after the engine is gone.
    if (bank->map) munmap(bank->map, bank->mapSize);
    tsf_close(bank->synth);
    free(bank);
}
void kanta_sf_reset_channels(kanta_soundfont* bank) {
    if (!bank || !bank->synth) return;
    tsf_reset_channels(bank->synth);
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
        case 0xb0:
            if (a == 65 || a == 84) {
                /* E7 portamento is intentionally unsupported in KANTA: the SHUB
                 * song corpus is authored for the original engine, which ignores
                 * the CC65 switch and CC84 one-shot. Files such as "Later" set
                 * CC65=127 with a long CC5 glide time on a lead channel, which
                 * the E7 engine renders as a sustained howl that the reference
                 * karaoke arrangement does not have. CC5/CC37 time data still
                 * reaches the engine (harmless state) so no other behavior
                 * changes. */
                break;
            }
            if (a == 6 || a == 38) {
                /* RPN 0 pitch-bend sensitivity is semitone-based. Keep malformed
                 * files from turning a normal bend into an extreme glide. */
                struct tsf_channel* c = bank->synth->channels
                    ? &bank->synth->channels->channels[channel] : NULL;
                if (a == 6 && c && c->midiRPN == 0 && b > 24) b = 24;
            }
            tsf_channel_midi_control(bank->synth, channel, a, b);
            break;
        case 0xc0: tsf_channel_program_change(bank->synth, channel, a); break;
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

void kanta_sf_render_short(kanta_soundfont* bank, int16_t* samples, int frames) {
    if (!bank || !samples || frames < 0 || frames > 4096) return;
    tsf_render_short(bank->synth, (short*) samples, frames * 2, 0);
}

kanta_soundfont* kanta_sf_open_lazy(const char* path, int flags) {
    if (!path) { s_last_open_reason = KANTA_SF_OPEN_UNREADABLE; return NULL; }
    int descriptor = open(path, O_RDONLY | O_CLOEXEC | O_NONBLOCK);
    if (descriptor < 0) { s_last_open_reason = KANTA_SF_OPEN_UNREADABLE; return NULL; }
    kanta_soundfont* bank = kanta_sf_open_lazy_fd(descriptor, flags);
    close(descriptor);
    return bank;
}

kanta_soundfont* kanta_sf_open_lazy_fd(int descriptor, int flags) {
    (void)flags;
    size_t size = sf_descriptor_size(descriptor);
    if (!size || size > 0xFFFFFFFFu) { s_last_open_reason = KANTA_SF_OPEN_UNREADABLE; return NULL; }

    // Map the whole bank once. Structure validation and metadata parsing run
    // against the mapping, and the engine then reads sample bytes on demand
    // from it (never decoded or copied): open cost is metadata-only, and
    // sample memory is page-faulted by the kernel instead of allocated.
    void* mapped = mmap(NULL, size, PROT_READ, MAP_PRIVATE, descriptor, 0);
    if (mapped == MAP_FAILED) { s_last_open_reason = KANTA_SF_OPEN_ADDRESS_SPACE; return NULL; }

    size_t frame_count = sf_validate((const unsigned char*)mapped, size);
    if (!frame_count || frame_count == 1) {
        // Corrupt image, or an SF3/Ogg bank: the lazy path is PCM16-only
        // (raw sample reads), so refuse it; the eager path decodes SF3.
        munmap(mapped, size);
        s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE;
        return NULL;
    }

    size_t offset = 0, sample_size = 0;
    if (!tsf_find_smpl(mapped, size, &offset, &sample_size) || sample_size < 4u) {
        munmap(mapped, size);
        s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE;
        return NULL;
    }

    struct sf_descriptor_stream source = { descriptor, 0, size };
    struct tsf_stream stream = { &source, sf_descriptor_read, sf_descriptor_skip };
    tsf* synth = tsf_load_lazy_mapped(&stream, 1, (const tsf_u8*)mapped + offset, sample_size);
    if (!synth) {
        munmap(mapped, size);
        s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY;
        return NULL;
    }
    if (tsf_get_presetcount(synth) == 0 || !sf_regions_valid(synth)) {
        tsf_close(synth);
        munmap(mapped, size);
        s_last_open_reason = KANTA_SF_OPEN_BAD_STRUCTURE;
        return NULL;
    }
    if (!sf_prepare(synth)) {
        tsf_close(synth);
        munmap(mapped, size);
        s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY;
        return NULL;
    }

    kanta_soundfont* result = malloc(sizeof(*result));
    if (!result) {
        tsf_close(synth);
        munmap(mapped, size);
        s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY;
        return NULL;
    }
    result->synth = synth;
    result->map = mapped;
    result->mapSize = size;
    s_last_open_reason = KANTA_SF_OPEN_OK;
    return result;
}

void kanta_sf_set_lazy_cache_limit(kanta_soundfont* bank, size_t max_bytes) {
    if (bank && bank->synth) tsf_set_lazy_cache_limit(bank->synth, max_bytes);
}

void kanta_sf_prefetch_preset(kanta_soundfont* bank, int preset_index) {
    if (bank && bank->synth) tsf_prefetch_preset(bank->synth, preset_index);
}

void kanta_sf_prefetch_program(kanta_soundfont* bank, int program) {
    if (!bank || !bank->synth) return;
    int index = tsf_resolve_preset(bank->synth, 0, 0, program, 0);
    if (index >= 0) tsf_prefetch_preset(bank->synth, index);
}

void kanta_sf_set_chorus(kanta_soundfont* bank, int nr_voices, float level, float speed_hz, float depth_ms, int type) {
    if (!bank) return;
    if (nr_voices < 1) nr_voices = 1;
    if (nr_voices > 8) nr_voices = 8;
    if (!(level > 0.0f)) level = 0.0f; else if (level > 1.0f) level = 1.0f;
    if (speed_hz < 0.05f) speed_hz = 0.05f; else if (speed_hz > 10.0f) speed_hz = 10.0f;
    if (depth_ms < 0.0f) depth_ms = 0.0f; else if (depth_ms > 50.0f) depth_ms = 50.0f;
    if (type != 1) type = 0;
    tsf_set_chorus(bank->synth, nr_voices, level, speed_hz, depth_ms, type);
}

void kanta_sf_set_reverb_params(kanta_soundfont* bank, float roomsize, float damping, float width, float level) {
    if (!bank) return;
    if (roomsize < 0.0f) roomsize = 0.0f; else if (roomsize > 1.0f) roomsize = 1.0f;
    if (damping < 0.0f) damping = 0.0f; else if (damping > 1.0f) damping = 1.0f;
    if (width < 0.0f) width = 0.0f; else if (width > 100.0f) width = 100.0f;
    if (!(level > 0.0f)) level = 0.0f; else if (level > 1.0f) level = 1.0f;
    tsf_set_reverb_params(bank->synth, roomsize, damping, width, level);
}

void kanta_sf_set_reverb_preset(kanta_soundfont* bank, int preset) {
    if (!bank) return;
    if (preset < 0 || preset > 7) return;
    tsf_set_reverb_preset(bank->synth, preset);
}

void kanta_sf_set_reverb_predelay(kanta_soundfont* bank, float milliseconds) {
    if (!bank || !isfinite(milliseconds)) return;
    if (milliseconds < 0.0f) milliseconds = 0.0f;
    else if (milliseconds > 100.0f) milliseconds = 100.0f;
    tsf_set_reverb_predelay(bank->synth, milliseconds);
}

void kanta_sf_set_limiter(kanta_soundfont* bank, int enabled, float threshold_db) {
    if (!bank || !isfinite(threshold_db)) return;
    if (threshold_db < -60.0f) threshold_db = -60.0f;
    else if (threshold_db > 0.0f) threshold_db = 0.0f;
    tsf_set_limiter(bank->synth, enabled != 0, threshold_db);
}

void kanta_sf_set_chorus_preset(kanta_soundfont* bank, int preset) {
    if (!bank) return;
    if (preset < 0 || preset > 7) return;
    tsf_set_chorus_preset(bank->synth, preset);
}

int kanta_sf_sysex_gs(kanta_soundfont* bank, const unsigned char* data, int len) {
    if (!bank || !data || len < 1) return 0;
    return tsf_sysex_gs(bank->synth, data, len);
}

void kanta_sf_key_pressure(kanta_soundfont* bank, int channel, int key, int pressure) {
    if (!bank) return;
    if (channel < 0 || channel > 15) return;
    if (key < 0 || key > 127) return;
    if (pressure < 0) pressure = 0; else if (pressure > 127) pressure = 127;
    tsf_channel_key_pressure(bank->synth, channel, key, pressure);
}

void kanta_sf_set_sostenuto(kanta_soundfont* bank, int channel, int flag_sostenuto) {
    if (!bank) return;
    if (channel < 0 || channel > 15) return;
    tsf_channel_set_sostenuto(bank->synth, channel, flag_sostenuto);
}

void kanta_sf_set_keyshift(kanta_soundfont* bank, int channel, int semitones) {
    if (!bank) return;
    if (channel < 0 || channel > 15) return;
    if (semitones < -24) semitones = -24; else if (semitones > 24) semitones = 24;
    tsf_channel_set_file_part_transpose(bank->synth, channel, semitones);
}

void kanta_sf_channel_pressure(kanta_soundfont* bank, int channel, int pressure) {
    if (!bank) return;
    if (channel < 0 || channel > 15) return;
    if (pressure < 0) pressure = 0; else if (pressure > 127) pressure = 127;
    tsf_channel_set_pressure(bank->synth, channel, pressure);
}

void kanta_sf_get_chorus_params(kanta_soundfont* bank, int* nr_voices, float* level, float* speed_hz, float* depth_ms, int* type) {
    if (!bank) return;
    tsf_get_chorus_params(bank->synth, nr_voices, level, speed_hz, depth_ms, type);
}

void kanta_sf_get_reverb_params(kanta_soundfont* bank, float* roomsize, float* damping, float* width, float* level) {
    if (!bank) return;
    tsf_get_reverb_params(bank->synth, roomsize, damping, width, level);
}
