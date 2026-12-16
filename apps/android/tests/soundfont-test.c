#include <assert.h>
#include <stdio.h>
#include <math.h>
#include <string.h>
#include <unistd.h>
#include <pthread.h>
#include <sched.h>
#include "../app/src/main/cpp/soundfont.c"
#include "soundfont-validation-test.h"

static void e8_level_curve_checks(const char* path) {
    FILE* file = fopen(path, "rb");
    assert(file);
    struct tsf_stream stream = {file, tsf_stream_stdio_read, tsf_stream_stdio_skip};
    tsf* synth = tsf_load(&stream);
    fclose(file);
    assert(synth);
    assert(tsf_channel_midi_control(synth, 0, 7, 127));
    assert(tsf_channel_midi_control(synth, 0, 11, 127));
    const float full_gain = tsf_channel_get_volume(synth, 0);
    const float cc7_db_expected = -40.0f * log10f(64.0f / 127.0f);
    const float cc11_db_expected = -40.0f * log10f(8319.0f / 16383.0f);
    const float classic_db_expected = -60.0f * log10f((8192.0f / 16383.0f) * (8319.0f / 16383.0f)) + 40.0f * log10f(16256.0f / 16383.0f);
    assert(tsf_channel_midi_control(synth, 0, 7, 64));
    assert(tsf_channel_midi_control(synth, 0, 11, 127));
    float sf_db = -20.0f * log10f(tsf_channel_get_volume(synth, 0) / full_gain);
    assert(fabsf(sf_db - cc7_db_expected) < 0.02f);
    assert(tsf_channel_midi_control(synth, 0, 7, 127));
    assert(tsf_channel_midi_control(synth, 0, 11, 64));
    sf_db = -20.0f * log10f(tsf_channel_get_volume(synth, 0) / full_gain);
    assert(fabsf(sf_db - cc11_db_expected) < 0.02f);
    assert(tsf_channel_midi_control(synth, 0, 7, 64));
    assert(tsf_channel_midi_control(synth, 0, 11, 64));
    sf_db = -20.0f * log10f(tsf_channel_get_volume(synth, 0) / full_gain);
    assert(fabsf(sf_db - (cc7_db_expected + cc11_db_expected)) < 0.03f);
    assert(tsf_set_compat(synth, TSF_COMPAT_CLASSIC_CURVES));
    float classic_db = -20.0f * log10f(tsf_channel_get_volume(synth, 0) / full_gain);
    assert(fabsf(classic_db - classic_db_expected) < 0.02f);
    assert(tsf_set_compat(synth, 0));
    sf_db = -20.0f * log10f(tsf_channel_get_volume(synth, 0) / full_gain);
    assert(fabsf(sf_db - (cc7_db_expected + cc11_db_expected)) < 0.03f);
    tsf_close(synth);
    assert(atomic_load(&allocated) == 0);
    puts("SoundFont: E8 SF2 CC7/CC11 additive curves and classic compatibility passed");
}

static void budget_checks(void) {
    // The cap is dynamic: a tested 3 GiB floor, and 90% of whatever RAM the
    // kernel reports when that is larger. The live budget must never drop
    // below the floor regardless of what /proc/meminfo says on this host.
    const size_t gib = (size_t)1024u * 1024u * 1024u;
    assert(sf_effective_budget(0) == 3072u * 1024u * 1024u);
    assert(sf_effective_budget(2u * gib) == 3072u * 1024u * 1024u);
    assert(sf_effective_budget(4u * gib) == 4u * gib - 4u * gib / 10);
    assert(sf_effective_budget(16u * gib) == 16u * gib - 16u * gib / 10);
    assert(sf_effective_budget(8u * gib) >= sf_effective_budget(4u * gib));
    assert(current_budget() >= 3072u * 1024u * 1024u);
}

typedef struct AtomicGate {
    _Atomic int arrived;
    _Atomic int released;
} AtomicGate;

static void wait_at(AtomicGate* gate, int participants) {
    int arrived = atomic_fetch_add_explicit(&gate->arrived, 1, memory_order_acq_rel) + 1;
    if (arrived == participants)
        atomic_store_explicit(&gate->released, 1, memory_order_release);
    while (!atomic_load_explicit(&gate->released, memory_order_acquire)) sched_yield();
}

typedef struct AllocationRace {
    AtomicGate* barrier;
    void* value;
} AllocationRace;

static void* allocate_race_worker(void* raw) {
    AllocationRace* race = raw;
    wait_at(race->barrier, 2);
    race->value = bounded_malloc(6);
    return NULL;
}

typedef struct CurrentBudgetRace {
    AtomicGate* barrier;
    size_t budget;
} CurrentBudgetRace;

static void* current_budget_worker(void* raw) {
    CurrentBudgetRace* race = raw;
    wait_at(race->barrier, 2);
    race->budget = current_budget();
    return NULL;
}

static void concurrent_budget_cache_checks(void) {
    size_t previous = atomic_load(&cached_budget);
    atomic_store(&cached_budget, 0);
    AtomicGate barrier = { 0, 0 };
    CurrentBudgetRace first = { &barrier, 0 };
    CurrentBudgetRace second = { &barrier, 0 };
    pthread_t a, b;
    assert(pthread_create(&a, NULL, current_budget_worker, &first) == 0);
    assert(pthread_create(&b, NULL, current_budget_worker, &second) == 0);
    assert(pthread_join(a, NULL) == 0);
    assert(pthread_join(b, NULL) == 0);
    assert(first.budget >= MIN_BUDGET && first.budget == second.budget);
    assert(atomic_load(&cached_budget) == first.budget);
    atomic_store(&cached_budget, previous);
    puts("SoundFont: dynamic budget cache initializes once across workers");
}

static void concurrent_allocation_checks(void) {
    assert(atomic_load(&allocated) == 0);
    size_t realBudget = current_budget();
    atomic_store(&cached_budget, 10);
    AtomicGate barrier = { 0, 0 };
    AllocationRace first = { &barrier, NULL };
    AllocationRace second = { &barrier, NULL };
    pthread_t a, b;
    assert(pthread_create(&a, NULL, allocate_race_worker, &first) == 0);
    assert(pthread_create(&b, NULL, allocate_race_worker, &second) == 0);
    assert(pthread_join(a, NULL) == 0);
    assert(pthread_join(b, NULL) == 0);
    assert((first.value != NULL) + (second.value != NULL) == 1);
    assert(atomic_load(&allocated) == 6);
    bounded_free(first.value != NULL ? first.value : second.value);
    assert(atomic_load(&allocated) == 0);
    atomic_store(&cached_budget, realBudget);
    puts("SoundFont: concurrent workers share one process-wide allocation ceiling");
}

typedef struct OpenReasonRace {
    AtomicGate* opened;
    AtomicGate* failed;
    const char* validPath;
    int reason;
} OpenReasonRace;

static void* valid_open_reason_worker(void* raw) {
    OpenReasonRace* race = raw;
    kanta_soundfont* bank = kanta_sf_open(race->validPath);
    assert(bank);
    wait_at(race->opened, 2);
    wait_at(race->failed, 2);
    race->reason = kanta_sf_last_open_reason();
    kanta_sf_close(bank);
    return NULL;
}

static void* invalid_open_reason_worker(void* raw) {
    OpenReasonRace* race = raw;
    wait_at(race->opened, 2);
    assert(kanta_sf_open("/nonexistent/kanta-soundfont-thread-local-test.sf2") == NULL);
    wait_at(race->failed, 2);
    race->reason = kanta_sf_last_open_reason();
    return NULL;
}

static void thread_local_open_reason_checks(const char* validPath) {
    AtomicGate opened = { 0, 0 };
    AtomicGate failed = { 0, 0 };
    OpenReasonRace valid = { &opened, &failed, validPath, -1 };
    OpenReasonRace invalid = { &opened, &failed, validPath, -1 };
    pthread_t a, b;
    assert(pthread_create(&a, NULL, valid_open_reason_worker, &valid) == 0);
    assert(pthread_create(&b, NULL, invalid_open_reason_worker, &invalid) == 0);
    assert(pthread_join(a, NULL) == 0);
    assert(pthread_join(b, NULL) == 0);
    assert(valid.reason == KANTA_SF_OPEN_OK);
    assert(invalid.reason == KANTA_SF_OPEN_UNREADABLE);
    assert(atomic_load(&allocated) == 0);
    puts("SoundFont: open-failure reasons remain isolated across loader threads");
}

static void allocation_checks(void) {
    assert(atomic_load(&allocated) == 0);
    size_t budget = current_budget();
    // The standalone piano's PCM16 sample payload fits with headroom for metadata.
    assert(budget > (size_t)581742688u + 64u * 1024u * 1024u);
    assert(!bounded_malloc(budget + 1));
    assert(!bounded_malloc(SIZE_MAX));
    assert(atomic_load(&allocated) == 0);

    void* value = bounded_realloc(NULL, 64);
    assert(value && atomic_load(&allocated) == 64);
    memset(value, 0x5a, 64);
    // Simulate other live allocations near the ceiling without allocating GiBs.
    const size_t other = budget - 80;
    atomic_store(&allocated, other + 64);
    assert(!bounded_malloc(17));
    assert(!bounded_realloc(value, 81));
    assert(!bounded_realloc(value, SIZE_MAX));
    assert(atomic_load(&allocated) == other + 64 && ((unsigned char*)value)[0] == 0x5a);
    value = bounded_realloc(value, 80);
    assert(value && atomic_load(&allocated) == budget);
    assert(((unsigned char*)value)[0] == 0x5a);
    assert(!bounded_malloc(1));
    assert(!bounded_realloc(value, 81));
    assert(atomic_load(&allocated) == budget);
    value = bounded_realloc(value, 32);
    assert(value && atomic_load(&allocated) == other + 32);
    bounded_free(value);
    assert(atomic_load(&allocated) == other);
    value = bounded_malloc(80);
    assert(value && atomic_load(&allocated) == budget);
    assert(!bounded_malloc(1));
    bounded_free(value);
    assert(atomic_load(&allocated) == other);
    atomic_store(&allocated, 0); // Retire simulated allocations, not real heap pointers.
    bounded_free(NULL);
    assert(atomic_load(&allocated) == 0);
    puts("SoundFont: dynamic cap (3072 MiB floor), exact boundary, realloc/overflow accounting passed");
}

static double frequency(kanta_soundfont* bank, float tuning) {
    kanta_sf_tune(bank, tuning);
    kanta_sf_midi(bank, 0xb0, 120, 0);
    kanta_sf_midi(bank, 0x90, 69, 110);
    float block[1024];
    int crossings = 0;
    float previous = 0, peak = 0;
    for (int i = 0; i < 100; ++i) {
        kanta_sf_render(bank, block, 512);
        for (int j = 0; j < 512; ++j) {
            float value = block[j * 2];
            assert(isfinite(value) && fabsf(value) <= 1);
            if (fabsf(value) > peak) peak = fabsf(value);
            if (previous < 0 && value >= 0) crossings++;
            previous = value;
        }
    }
    assert(peak > .001f);
    return crossings * 44100.0 / (512 * 100);
}
static double onset_frequency(kanta_soundfont* bank, int settle_blocks, int measure_blocks) {
    float block[1024];
    for (int i = 0; i < settle_blocks; ++i) kanta_sf_render(bank, block, 512);
    int crossings = 0;
    float previous = 0, peak = 0;
    for (int i = 0; i < measure_blocks; ++i) {
        kanta_sf_render(bank, block, 512);
        for (int j = 0; j < 512; ++j) {
            float value = block[j * 2];
            if (fabsf(value) > peak) peak = fabsf(value);
            if (previous < 0 && value >= 0) crossings++;
            previous = value;
        }
    }
    assert(peak > 0.0005f);
    return crossings * 44100.0 / (512 * measure_blocks);
}

static void portamento_neutral_checks(const char* path) {
    // The "Later" karaoke file enables the E7 portamento switch (CC65=127)
    // with a long CC5/CC37 glide time on its whistle channel; the original
    // engine (the one the SHUB corpus is authored against) ignores portamento
    // entirely, and KANTA must keep doing so. Each sub-check renders a note
    // that an un-neutralized engine would glide from A4 (440 Hz) and asserts
    // a direct A5 (~880 Hz) onset. A live glide, a silent second voice, or a
    // dead note all read below the threshold, so the check negation-proofs
    // the neutralization.
    {
        // CC65 switch path: source note held, destination glides from fromKey.
        kanta_soundfont* bank = kanta_sf_open(path);
        assert(bank);
        kanta_sf_midi(bank, 0xb0, 7, 127);
        kanta_sf_midi(bank, 0xb0, 11, 127);
        kanta_sf_midi(bank, 0xb0, 65, 127);
        kanta_sf_midi(bank, 0xb0, 5, 127);
        kanta_sf_midi(bank, 0xb0, 37, 127);
        kanta_sf_midi(bank, 0x90, 69, 110);
        float settle[1024];
        for (int i = 0; i < 8; ++i) kanta_sf_render(bank, settle, 512);
        kanta_sf_midi(bank, 0x90, 81, 110);
        kanta_sf_midi(bank, 0x80, 69, 0);
        double onset = onset_frequency(bank, 4, 12);
        assert(onset > 700.0 && onset < 990.0);
        kanta_sf_close(bank);
        assert(atomic_load(&allocated) == 0);
    }
    {
        // CC84 one-shot path: no CC65, no sounding source — an un-neutralized
        // engine still glides the next note-on from the nominal source key.
        kanta_soundfont* bank = kanta_sf_open(path);
        assert(bank);
        kanta_sf_midi(bank, 0xb0, 7, 127);
        kanta_sf_midi(bank, 0xb0, 11, 127);
        kanta_sf_midi(bank, 0xb0, 5, 127);
        kanta_sf_midi(bank, 0xb0, 37, 127);
        kanta_sf_midi(bank, 0xb0, 84, 69);
        kanta_sf_midi(bank, 0x90, 81, 110);
        double onset = onset_frequency(bank, 4, 12);
        assert(onset > 700.0 && onset < 990.0);
        kanta_sf_close(bank);
        assert(atomic_load(&allocated) == 0);
    }
    puts("SoundFont: E7 portamento CC65/CC84 neutralization and direct note onset passed");
}

static void open_reason_checks(void) {
    // A failed open must leave a truthful reason the importer can surface.
    assert(kanta_sf_open("/nonexistent/kanta-soundfont-test.sf2") == NULL);
    assert(kanta_sf_last_open_reason() == KANTA_SF_OPEN_UNREADABLE);
}

static void lazy_checks(const char* path) {
    // The lazy open maps the bank and parses metadata only: sample bytes are
    // read on demand from the mapping, so output must be bit-identical to the
    // eager open, non-silent, and fully released on close.
    kanta_soundfont* eager = kanta_sf_open(path);
    kanta_soundfont* lazy = kanta_sf_open_lazy(path, 0);
    assert(eager && lazy);
    assert(kanta_sf_last_open_reason() == KANTA_SF_OPEN_OK);

    struct kanta_soundfont* raw = (struct kanta_soundfont*)lazy;
    struct tsf* synth = raw->synth;
    assert(synth->lazy && synth->fontSamples16 && !synth->fontSamples);
    assert(raw->map && raw->mapSize > 0);

    // Adversarial prefetch calls: clamped budget, out-of-range preset index,
    // unknown program — none may crash or change the audio.
    kanta_sf_set_lazy_cache_limit(lazy, 4096);
    kanta_sf_prefetch_preset(lazy, 0);
    kanta_sf_prefetch_preset(lazy, 1 << 30);
    kanta_sf_prefetch_program(lazy, 0);
    kanta_sf_prefetch_program(lazy, 127);
    kanta_sf_set_lazy_cache_limit(lazy, 0);

    // A fresh identical sequence on both banks must render bit-identically.
    // Both start idle, so every state transition (including the release
    // tail) is driven by the same input.
    kanta_sf_midi(eager, 0xb0, 120, 0);
    kanta_sf_midi(lazy, 0xb0, 120, 0);
    kanta_sf_midi(eager, 0x90, 69, 110);
    kanta_sf_midi(lazy, 0x90, 69, 110);
    float a[1024], b[1024];
    int nonzero = 0;
    for (int block = 0; block < 200; ++block) {
        if (block == 100) {
            kanta_sf_midi(eager, 0x80, 69, 0);
            kanta_sf_midi(lazy, 0x80, 69, 0);
        }
        kanta_sf_render(eager, a, 512);
        kanta_sf_render(lazy, b, 512);
        assert(memcmp(a, b, 1024 * sizeof(float)) == 0);
        if (block == 50) for (int i = 0; i < 1024; ++i) if (a[i] != 0.0f) nonzero++;
    }
    assert(nonzero > 512);

    // Both banks now share the identical state history: the tone measured
    // through the mapping must be the same 440 Hz as the decoded one.
    double lbase = frequency(lazy, 0);
    double ebase = frequency(eager, 0);
    assert(lbase > 430 && lbase < 450 && lbase == ebase);

    // The descriptor variant must outlive the descriptor (private mapping).
    int fd = open(path, O_RDONLY | O_CLOEXEC);
    assert(fd >= 0);
    kanta_soundfont* lazyFd = kanta_sf_open_lazy_fd(fd, 0);
    assert(lazyFd && kanta_sf_last_open_reason() == KANTA_SF_OPEN_OK);
    close(fd);
    double fdbase = frequency(lazyFd, 0);
    assert(fdbase > 430 && fdbase < 450);
    kanta_sf_close(lazyFd);

    // A non-SF2 image is refused with a structure reason, never a crash.
    char bad[] = "/tmp/kanta-sf-lazy-XXXXXX";
    int bfd = mkstemp(bad);
    assert(bfd >= 0);
    unsigned char junk[64];
    memset(junk, 'A', sizeof junk);
    assert(write(bfd, junk, sizeof junk) == (ssize_t)sizeof junk && close(bfd) == 0);
    assert(!kanta_sf_open_lazy(bad, 0));
    assert(kanta_sf_last_open_reason() == KANTA_SF_OPEN_BAD_STRUCTURE);
    unlink(bad);

    kanta_sf_midi(eager, 0xb0, 120, 0);
    kanta_sf_midi(lazy, 0xb0, 120, 0);
    kanta_sf_close(eager);
    kanta_sf_close(lazy);
    assert(atomic_load(&allocated) == 0);
    puts("SoundFont: lazy (mapped) open — bit-identical, non-silent; descriptor and failure paths passed");
}

int main(int argc, char** argv) {
    assert(argc == 2);
    budget_checks();
    allocation_checks();
    concurrent_budget_cache_checks();
    open_reason_checks();
    thread_local_open_reason_checks(argv[1]);
    concurrent_allocation_checks();
    int fixture = open(argv[1], O_RDONLY | O_CLOEXEC);
    assert(fixture >= 0);
    char unlinked[] = "/tmp/kanta-sf-descriptor-XXXXXX";
    int descriptor = mkstemp(unlinked);
    assert(descriptor >= 0 && unlink(unlinked) == 0);
    char buffer[4096];
    ssize_t count;
    while ((count = read(fixture, buffer, sizeof buffer)) > 0)
        assert(write(descriptor, buffer, (size_t)count) == count);
    assert(count == 0 && close(fixture) == 0);
    off_t offset = lseek(descriptor, 2, SEEK_SET);
    assert(offset == 2 && kanta_sf_validate_fd(descriptor));
    kanta_soundfont* linked = kanta_sf_open_fd(descriptor);
    assert(linked && lseek(descriptor, 0, SEEK_CUR) == offset);
    kanta_sf_close(linked);
    assert(close(descriptor) == 0);
    assert(!kanta_sf_validate_fd(-1) && !kanta_sf_open_fd(-1));
    kanta_soundfont* bank = kanta_sf_open(argv[1]);
    assert(bank);
    // A successful open resets the reason so a later failure is never stale.
    assert(kanta_sf_last_open_reason() == KANTA_SF_OPEN_OK);

    // Engine pin 99ef916: the validated SF2 fast path keeps the smpl chunk in its
    // native 16-bit PCM (one pad frame) and renders byte-exact against the
    // float-backed load of the same bank.
    {
        struct kanta_soundfont* raw = (struct kanta_soundfont*)bank;
        struct tsf* pcm = raw->synth;
        assert(pcm->fontSamples16 && !pcm->fontSamples);
        assert(pcm->fontSamples16[pcm->sampleTotal] == 0);
        FILE* probe = fopen(argv[1], "rb");
        assert(probe && fseek(probe, 0, SEEK_END) == 0);
        size_t probe_size = (size_t)ftell(probe);
        rewind(probe);
        unsigned char* probe_bytes = malloc(probe_size);
        assert(probe_bytes && fread(probe_bytes, 1, probe_size, probe) == probe_size);
        fclose(probe);
        size_t frames = sf_validate(probe_bytes, probe_size);
        assert(frames > 1 && pcm->sampleTotal == (unsigned)frames);
        free(probe_bytes);
        FILE* reference_file = fopen(argv[1], "rb");
        assert(reference_file);
        struct tsf_stream reference_stream = {reference_file, tsf_stream_stdio_read, tsf_stream_stdio_skip};
        struct tsf* reference = tsf_load(&reference_stream);
        assert(reference && reference->fontSamples && !reference->fontSamples16);
        assert(reference->sampleTotal == pcm->sampleTotal);
        fclose(reference_file);
        for (int mode = TSF_STEREO_INTERLEAVED; mode <= TSF_MONO; ++mode) {
            tsf_reset(pcm); tsf_reset(reference);
            tsf_set_output(pcm, (enum TSFOutputMode)mode, 44100, -9.0f);
            tsf_set_output(reference, (enum TSFOutputMode)mode, 44100, -9.0f);
            assert(tsf_set_max_voices(pcm, 128) && tsf_set_max_voices(reference, 128));
            tsf_set_effects(pcm, 1, 1); tsf_set_effects(reference, 1, 1);
            assert(tsf_channel_set_presetindex(pcm, 0, 0) && tsf_channel_set_presetindex(reference, 0, 0));
            tsf_channel_set_reverb(pcm, 0, 0.4f); tsf_channel_set_reverb(reference, 0, 0.4f);
            tsf_channel_set_chorus(pcm, 0, 0.3f); tsf_channel_set_chorus(reference, 0, 0.3f);
            assert(tsf_channel_note_on(pcm, 0, 65, 0.8f) && tsf_channel_note_on(reference, 0, 65, 0.8f));
            float a[1024], b[1024];
            for (int block = 0; block < 150; ++block) {
                if (block == 50) {
                    tsf_channel_set_pitchwheel(pcm, 0, 9000);
                    tsf_channel_set_pitchwheel(reference, 0, 9000);
                }
                if (block == 100) {
                    tsf_channel_note_off(pcm, 0, 65);
                    tsf_channel_note_off(reference, 0, 65);
                }
                tsf_render_float(pcm, a, 512, 0);
                tsf_render_float(reference, b, 512, 0);
                size_t bytes = (mode == TSF_MONO ? 512 : 1024) * sizeof(float);
                assert(memcmp(a, b, bytes) == 0);
            }
        }
        tsf_close(reference);
        // tsf_reset does not restore the output mode: return to the wrapper's
        // stereo configuration before the frequency checks render.
        tsf_set_output(pcm, TSF_STEREO_INTERLEAVED, 44100, -9.0f);
        tsf_reset(pcm);
        assert(!pcm->fontSamples && pcm->fontSamples16 && allocated > 0);
    }
    double base = frequency(bank, 0), raised = frequency(bank, 12);
    assert(base > 430 && base < 450);
    assert(raised > 860 && raised < 900);
    kanta_sf_tune(bank, NAN);
    kanta_sf_midi(bank, -1, 128, 255);
    kanta_sf_close(bank);
    assert(atomic_load(&allocated) == 0);

    e8_level_curve_checks(argv[1]);
    portamento_neutral_checks(argv[1]);
    lazy_checks(argv[1]);

    // SF3/Ogg regression: the minimal compressed bank must open, render the same
    // 440 Hz tone and reject every truncation (path is repo-root relative, as in CI).
    kanta_soundfont* sf3 = kanta_sf_open("apps/android/tests/data/tone.sf3");
    assert(sf3);
    {
        // One-time diagnostic (permanent, cheap): surface the post-decode sample
        // accounting and the region the looped SF3 note will render with.
        struct kanta_soundfont* raw = (struct kanta_soundfont*)sf3;
        struct tsf* synth = raw->synth;
        struct tsf_region* r0 = &synth->presets[0].regions[0];
        fprintf(stderr,
                "SF3 diag: synth=%p fontSamples=%p voices=%p sampleTotal=%u presetRegions=%d "
                "region offset=%d end=%d loop=%d..%d mode=%d voices=%d/%d [108]=%g "
                "[26460..26463]=%g %g %g %g\n",
                (void*)synth, (void*)synth->fontSamples, (void*)synth->voices,
                synth->sampleTotal, synth->presets[0].regionNum, r0->offset, r0->end,
                r0->loop_start, r0->loop_end, r0->loop_mode, synth->voiceNum,
                synth->maxVoiceNum, synth->fontSamples[108], synth->fontSamples[26460],
                synth->fontSamples[26461], synth->fontSamples[26462], synth->fontSamples[26463]);
    }
    double sf3_base = frequency(sf3, 0);
    assert(sf3_base > 430 && sf3_base < 450);
    kanta_sf_close(sf3);
    assert(atomic_load(&allocated) == 0);
    FILE* sf3_file = fopen("apps/android/tests/data/tone.sf3", "rb");
    assert(sf3_file);
    assert(fseek(sf3_file, 0, SEEK_END) == 0);
    size_t sf3_size = (size_t)ftell(sf3_file);
    rewind(sf3_file);
    unsigned char* sf3_bytes = malloc(sf3_size);
    assert(sf3_bytes && fread(sf3_bytes, 1, sf3_size, sf3_file) == sf3_size);
    fclose(sf3_file);
    assert(sf_validate(sf3_bytes, sf3_size));
    for (size_t cut = 0; cut < sf3_size; cut += 17) assert(!sf_validate(sf3_bytes, cut));
    free(sf3_bytes);

    FILE* file = fopen(argv[1], "rb");
    assert(file);
    assert(fseek(file, 0, SEEK_END) == 0);
    size_t size = (size_t)ftell(file);
    rewind(file);
    unsigned char* original = malloc(size);
    unsigned char* mutation = malloc(size);
    assert(original && mutation && fread(original, 1, size, file) == size);
    fclose(file);
    assert(sf_validate(original, size));
    validation_compatibility_checks(original, size);
    for (size_t cut = 0; cut < size; cut += 17) assert(!sf_validate(original, cut));
    char path[] = "/tmp/kanta-sf-test-XXXXXX";
    int fd = mkstemp(path);
    assert(fd >= 0);
    close(fd);
    const char* bad_tables[] = {"phdr", "pbag", "inst", "ibag", "pgen", "igen"};
    const size_t field_offsets[] = {24, 0, 20, 0, 2, 2};
    for (size_t test = 0; test < 6; ++test) {
        memcpy(mutation, original, size);
        size_t pos;
        for (pos = 12; pos + 40 < size; ++pos) if (!memcmp(mutation + pos, bad_tables[test], 4)) break;
        assert(pos + 40 < size);
        size_t field = pos + 8 + field_offsets[test];
        if (test >= 4) { mutation[pos + 8] = test == 4 ? 41 : 53; mutation[pos + 9] = 0; }
        mutation[field] = mutation[field + 1] = 255;
        assert(!sf_validate(mutation, size));
    }
    unsigned seed = 29;
    for (int test = 0; test < 2000; ++test) {
        memcpy(mutation, original, size);
        for (int n = 0; n < 4; ++n) {
            seed = seed * 1664525u + 1013904223u;
            size_t offset = seed % size;
            mutation[offset] ^= (unsigned char)(1u << ((seed >> 24) & 7));
        }
        file = fopen(path, "wb");
        assert(file && fwrite(mutation, 1, size, file) == size);
        fclose(file);
        bank = kanta_sf_open(path);
        if (bank) {
            kanta_sf_midi(bank, 0x90, test % 128, 127);
            float block[1024];
            kanta_sf_render(bank, block, 512);
            kanta_sf_close(bank);
        }
        assert(atomic_load(&allocated) == 0);
    }
    unlink(path);
    free(mutation);
    free(original);
    printf("SoundFont: audible tone %.1f Hz, transposed %.1f Hz; truncation and 2000 mutation checks passed\n", base, raised);
    return 0;
}
