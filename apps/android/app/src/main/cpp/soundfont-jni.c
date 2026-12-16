#include <jni.h>
#include <stdint.h>
#include "soundfont.h"

JNIEXPORT jlong JNICALL Java_ph_kanta_reborn_NativeSoundFont_open(JNIEnv* env, jclass cls, jstring path) {
    (void)cls;
    const char* value = (*env)->GetStringUTFChars(env, path, NULL);
    if (!value) return 0;
    kanta_soundfont* result = kanta_sf_open(value);
    (*env)->ReleaseStringUTFChars(env, path, value);
    return (jlong)(intptr_t)result;
}

JNIEXPORT jboolean JNICALL Java_ph_kanta_reborn_NativeSoundFont_validateFile(JNIEnv* env, jclass cls, jstring path) {
    (void)cls;
    const char* value = (*env)->GetStringUTFChars(env, path, NULL);
    if (!value) return JNI_FALSE;
    int valid = kanta_sf_validate_file(value);
    (*env)->ReleaseStringUTFChars(env, path, value);
    return valid ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL Java_ph_kanta_reborn_NativeSoundFont_openFd(JNIEnv* env, jclass cls, jint descriptor) {
    (void)env; (void)cls;
    return (jlong)(intptr_t)kanta_sf_open_fd(descriptor);
}

JNIEXPORT jboolean JNICALL Java_ph_kanta_reborn_NativeSoundFont_validateFd(JNIEnv* env, jclass cls, jint descriptor) {
    (void)env; (void)cls;
    return kanta_sf_validate_fd(descriptor) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jint JNICALL Java_ph_kanta_reborn_NativeSoundFont_openReason(JNIEnv* env, jclass cls) {
    (void)env; (void)cls;
    return (jint)kanta_sf_last_open_reason();
}
JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_close(JNIEnv* env, jclass cls, jlong id) {
    (void)env; (void)cls; kanta_sf_close((kanta_soundfont*)(intptr_t)id);
}
JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_resetChannels(JNIEnv* env, jclass cls, jlong id) {
    (void)env; (void)cls; kanta_sf_reset_channels((kanta_soundfont*)(intptr_t)id);
}
JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_midi(JNIEnv* env, jclass cls, jlong id, jint status, jint a, jint b) {
    (void)env; (void)cls; kanta_sf_midi((kanta_soundfont*)(intptr_t)id, status, a, b);
}
JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_tune(JNIEnv* env, jclass cls, jlong id, jfloat pitch) {
    (void)env; (void)cls; kanta_sf_tune((kanta_soundfont*)(intptr_t)id, pitch);
}
JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_render(JNIEnv* env, jclass cls, jlong id, jfloatArray array, jint offset, jint frames) {
    (void)cls;
    if (frames < 0 || frames > 4096 || offset < 0 || offset > (*env)->GetArrayLength(env, array) - frames * 2) return;
    jfloat* samples = (*env)->GetFloatArrayElements(env, array, NULL);
    if (!samples) return;
    kanta_sf_render((kanta_soundfont*)(intptr_t)id, samples + offset, frames);
    (*env)->ReleaseFloatArrayElements(env, array, samples, 0);
}
JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_renderShort(JNIEnv* env, jclass cls, jlong id, jshortArray array, jint offset, jint frames) {
    (void)cls;
    if (frames < 0 || frames > 4096 || offset < 0 || offset > (*env)->GetArrayLength(env, array) - frames * 2) return;
    jshort* samples = (*env)->GetShortArrayElements(env, array, NULL);
    if (!samples) return;
    kanta_sf_render_short((kanta_soundfont*)(intptr_t)id, samples + offset, frames);
    (*env)->ReleaseShortArrayElements(env, array, samples, 0);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setChorus(JNIEnv* env, jclass cls, jlong id, jint nrVoices, jfloat level, jfloat speedHz, jfloat depthMs, jint type) {
    (void)env; (void)cls;
    kanta_sf_set_chorus((kanta_soundfont*)(intptr_t)id, nrVoices, level, speedHz, depthMs, type);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setReverbParams(JNIEnv* env, jclass cls, jlong id, jfloat roomsize, jfloat damping, jfloat width, jfloat level) {
    (void)env; (void)cls;
    kanta_sf_set_reverb_params((kanta_soundfont*)(intptr_t)id, roomsize, damping, width, level);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setReverbPreset(JNIEnv* env, jclass cls, jlong id, jint preset) {
    (void)env; (void)cls;
    kanta_sf_set_reverb_preset((kanta_soundfont*)(intptr_t)id, preset);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setReverbPredelay(JNIEnv* env, jclass cls, jlong id, jfloat milliseconds) {
    (void)env; (void)cls;
    kanta_sf_set_reverb_predelay((kanta_soundfont*)(intptr_t)id, milliseconds);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setLimiter(JNIEnv* env, jclass cls, jlong id, jboolean enabled, jfloat thresholdDb) {
    (void)env; (void)cls;
    kanta_sf_set_limiter((kanta_soundfont*)(intptr_t)id, enabled == JNI_TRUE, thresholdDb);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setChorusPreset(JNIEnv* env, jclass cls, jlong id, jint preset) {
    (void)env; (void)cls;
    kanta_sf_set_chorus_preset((kanta_soundfont*)(intptr_t)id, preset);
}

JNIEXPORT jint JNICALL Java_ph_kanta_reborn_NativeSoundFont_sysexGs(JNIEnv* env, jclass cls, jlong id, jbyteArray data, jint length) {
    (void)env; (void)cls;
    if (!data || length < 1) return 0;
    jbyte* bytes = (*env)->GetByteArrayElements(env, data, NULL);
    if (!bytes) return 0;
    int handled = kanta_sf_sysex_gs((kanta_soundfont*)(intptr_t)id, (const unsigned char*)bytes, length);
    (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
    return handled;
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_keyPressure(JNIEnv* env, jclass cls, jlong id, jint channel, jint key, jint pressure) {
    (void)env; (void)cls;
    kanta_sf_key_pressure((kanta_soundfont*)(intptr_t)id, channel, key, pressure);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setSostenuto(JNIEnv* env, jclass cls, jlong id, jint channel, jboolean on) {
    (void)env; (void)cls;
    kanta_sf_set_sostenuto((kanta_soundfont*)(intptr_t)id, channel, on);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setKeyShift(JNIEnv* env, jclass cls, jlong id, jint channel, jint semitones) {
    (void)env; (void)cls;
    kanta_sf_set_keyshift((kanta_soundfont*)(intptr_t)id, channel, semitones);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_channelPressure(JNIEnv* env, jclass cls, jlong id, jint channel, jint pressure) {
    (void)env; (void)cls;
    kanta_sf_channel_pressure((kanta_soundfont*)(intptr_t)id, channel, pressure);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_getChorusParams(JNIEnv* env, jclass cls, jlong id, jintArray nrVoices, jfloatArray level, jfloatArray speedHz, jfloatArray depthMs, jintArray type) {
    (void)env; (void)cls;
    if (!nrVoices || !level || !speedHz || !depthMs || !type) return;
    int nv[1]; float lv[1], sh[1], dm[1]; int tp[1];
    kanta_sf_get_chorus_params((kanta_soundfont*)(intptr_t)id, nv, lv, sh, dm, tp);
    (*env)->SetIntArrayRegion(env, nrVoices, 0, 1, nv);
    (*env)->SetFloatArrayRegion(env, level, 0, 1, lv);
    (*env)->SetFloatArrayRegion(env, speedHz, 0, 1, sh);
    (*env)->SetFloatArrayRegion(env, depthMs, 0, 1, dm);
    (*env)->SetIntArrayRegion(env, type, 0, 1, tp);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_getReverbParams(JNIEnv* env, jclass cls, jlong id, jfloatArray roomsize, jfloatArray damping, jfloatArray width, jfloatArray level) {
    (void)env; (void)cls;
    if (!roomsize || !damping || !width || !level) return;
    float rs[1], dm[1], wd[1], lv[1];
    kanta_sf_get_reverb_params((kanta_soundfont*)(intptr_t)id, rs, dm, wd, lv);
    (*env)->SetFloatArrayRegion(env, roomsize, 0, 1, rs);
    (*env)->SetFloatArrayRegion(env, damping, 0, 1, dm);
    (*env)->SetFloatArrayRegion(env, width, 0, 1, wd);
    (*env)->SetFloatArrayRegion(env, level, 0, 1, lv);
}

JNIEXPORT jlong JNICALL Java_ph_kanta_reborn_NativeSoundFont_openLazy(JNIEnv* env, jclass cls, jstring path, jint flags) {
    (void)cls;
    const char* value = (*env)->GetStringUTFChars(env, path, NULL);
    if (!value) return 0;
    kanta_soundfont* result = kanta_sf_open_lazy(value, flags);
    (*env)->ReleaseStringUTFChars(env, path, value);
    return (jlong)(intptr_t)result;
}

JNIEXPORT jlong JNICALL Java_ph_kanta_reborn_NativeSoundFont_openLazyFd(JNIEnv* env, jclass cls, jint descriptor, jint flags) {
    (void)env; (void)cls;
    return (jlong)(intptr_t)kanta_sf_open_lazy_fd(descriptor, flags);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_setLazyCacheLimit(JNIEnv* env, jclass cls, jlong id, jlong maxBytes) {
    (void)env; (void)cls;
    kanta_sf_set_lazy_cache_limit((kanta_soundfont*)(intptr_t)id, (size_t)maxBytes);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_prefetchPreset(JNIEnv* env, jclass cls, jlong id, jint presetIndex) {
    (void)env; (void)cls;
    kanta_sf_prefetch_preset((kanta_soundfont*)(intptr_t)id, presetIndex);
}

JNIEXPORT void JNICALL Java_ph_kanta_reborn_NativeSoundFont_prefetchProgram(JNIEnv* env, jclass cls, jlong id, jint program) {
    (void)env; (void)cls;
    kanta_sf_prefetch_program((kanta_soundfont*)(intptr_t)id, program);
}
