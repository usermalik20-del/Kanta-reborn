#pragma once
#include <stdint.h>
typedef struct kanta_soundfont kanta_soundfont;
kanta_soundfont* kanta_sf_open(const char* path);
/* Validate RIFF/SF2 structure without decoding sample data or allocating the synth. */
int kanta_sf_validate_file(const char* path);
/* Descriptor remains owned by the caller; neither entry point changes its offset. */
int kanta_sf_validate_fd(int descriptor);
kanta_soundfont* kanta_sf_open_fd(int descriptor);
/* Reason for the most recent open on the calling thread; 0 after success.
 * 1 unreadable, 2 address space, 3 bad structure, 4 not enough memory. */
int kanta_sf_last_open_reason(void);
void kanta_sf_close(kanta_soundfont* bank);
void kanta_sf_reset_channels(kanta_soundfont* bank);
void kanta_sf_midi(kanta_soundfont* bank, int status, int a, int b);
void kanta_sf_tune(kanta_soundfont* bank, float semitones);
void kanta_sf_render(kanta_soundfont* bank, float* samples, int frames);
void kanta_sf_render_short(kanta_soundfont* bank, int16_t* samples, int frames);

void kanta_sf_set_chorus(kanta_soundfont* bank, int nr_voices, float level, float speed_hz, float depth_ms, int type);
void kanta_sf_set_reverb_params(kanta_soundfont* bank, float roomsize, float damping, float width, float level);
void kanta_sf_set_reverb_preset(kanta_soundfont* bank, int preset);
void kanta_sf_set_reverb_predelay(kanta_soundfont* bank, float milliseconds);
void kanta_sf_set_limiter(kanta_soundfont* bank, int enabled, float threshold_db);
void kanta_sf_set_chorus_preset(kanta_soundfont* bank, int preset);
int kanta_sf_sysex_gs(kanta_soundfont* bank, const unsigned char* data, int len);
void kanta_sf_key_pressure(kanta_soundfont* bank, int channel, int key, int pressure);
void kanta_sf_set_sostenuto(kanta_soundfont* bank, int channel, int flag_sostenuto);
void kanta_sf_set_keyshift(kanta_soundfont* bank, int channel, int semitones);
void kanta_sf_channel_pressure(kanta_soundfont* bank, int channel, int pressure);
void kanta_sf_get_chorus_params(kanta_soundfont* bank, int* nr_voices, float* level, float* speed_hz, float* depth_ms, int* type);
void kanta_sf_get_reverb_params(kanta_soundfont* bank, float* roomsize, float* damping, float* width, float* level);

/* Lazy loading flags (reserved; the lazy open is always sample-lazy) */
#define KANTA_SF_LOAD_LAZY_SAMPLES   0x01
#define KANTA_SF_LOAD_PREFETCH_NEXT  0x02

/* Open a SoundFont with lazy sample loading from a file path. The bank is
 * mapped read-only and metadata-only: the smpl chunk is never decoded or
 * copied, and sample bytes are read on demand from the mapping, so playback
 * is bit-identical to the eager open. PCM16 banks only (SF3/Ogg and corrupt
 * images return NULL with a reason). The mapping is owned by the returned
 * bank and released by kanta_sf_close. */
kanta_soundfont* kanta_sf_open_lazy(const char* path, int flags);
/* Same as kanta_sf_open_lazy from an already-open descriptor (descriptor is
 * not retained; the private mapping outlives it). */
kanta_soundfont* kanta_sf_open_lazy_fd(int descriptor, int flags);
/* Set the advisory prefetch budget in bytes (0 = unlimited) */
void kanta_sf_set_lazy_cache_limit(kanta_soundfont* bank, size_t max_bytes);
/* Warm the sample pages a preset will read (no-op on eager banks) */
void kanta_sf_prefetch_preset(kanta_soundfont* bank, int preset_index);
/* Warm the sample pages for one bank-0 program (resolves the preset index) */
void kanta_sf_prefetch_program(kanta_soundfont* bank, int program);
