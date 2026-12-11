# Third-party software

Gradle 8.13 wrapper scripts/JAR: Copyright the original authors / Gradle contributors, Apache License 2.0. Retained wrapper headers and license: `gradle/wrapper/LICENSE.gradle`. Source: https://github.com/gradle/gradle/tree/v8.13.0 . Wrapper JAR SHA-256: `81a82aaea5abcc8ff68b3dfcb58b3c3c429378efd98e7433460610fecd7ae45f`, verified against Gradle's published checksum. The distribution checksum is pinned in wrapper properties.

TinySoundFont by Bernhard Schelling, based on SFZero by Steve Folta, is bundled under the MIT license. The upstream header is at revision `853a0a171759f1ddba0de1442133a75912bbeffa`; the KANTA vendor fork includes the hardening patch, quality engine defaults (Catmull-Rom interpolation, modulators, chorus/reverb stages, SF3 fixture), native PCM16 SF2 sample storage with byte-exact rendering, bounded sample-tail reads and controller reset fixes, plus FluidSynth-parity features: multi-voice parametric chorus/reverb, LFO waveforms (random/sine/triangle), poly pressure (CC25), portamento (CC65), sostenuto (CC66), GS key shift (NRPN 127/118), GS SysEx reverb/chorus macros at revision `b7692fe14ad9de8c467f788b02ac39bb8e1ef834`. Exact hashes and source are in `app/src/main/cpp/vendor/PROVENANCE.json`. The vendor directory now includes `tsf_playback.h` (single-owner thread wrapper) and `HARDENING.md`. Copyright notices remain in the header and license, and the complete license is available in My Set inside the app. The native wrapper, validation and scheduling are maintained in this repository. No upstream code or licenses were rewritten. First-party KANTA starter KAR and scenic images are copied byte-identically from recovered first-party resources; their provenance is recorded by the recovery/reconciliation manifests. The owner supplied the score-celebration MP3 and licensed it for KANTA distribution; `party/SOUND_LICENSES.txt` records its source and the KANTA-owner grant. Android framework APIs are system-provided. Server-side compiler/formatter/reference JARs are development tools and are not included in this repository or app.

Camera preview adds AndroidX Activity 1.10.1 and CameraX camera-camera2/camera-lifecycle/camera-view 1.5.3 from Google's Maven repository, under Apache License 2.0. Upstream sources: https://android.googlesource.com/platform/frameworks/support/ . Native application code remains Java/Views; no Compose, Room or DI framework is added.

The build resolves the pinned graph, copies embedded LICENSE/NOTICE resources unchanged into a generated offline runtime-notices.txt asset with dependency coordinates, and preserves upstream packaged metadata. My Set exposes this file separately from TinySoundFont's MIT license. Kotlin, AndroidX and concurrent-future support arrive through those declared dependencies; the CI dependency report records the resolved graph. No upstream library source or copyright header is rewritten. Store/public distribution remains a separate acceptance gate.

Pitch estimation adds the TensorFlow Lite runtime, `org.tensorflow:tensorflow-lite:2.16.1`, from
Maven Central, under Apache License 2.0. The AAR declares no permissions, pulls in no Google
Play services, and carries its upstream `LICENSE`, which the build copies unchanged into the
generated offline `runtime-notices.txt` asset. Upstream sources: https://github.com/tensorflow/tensorflow .

The SPICE pitch model, `app/src/main/assets/spice.tflite` (8,733,770 bytes, SHA-256
`b88f96ffa5d0691a50774f7843ba2356bbddd5fb33981ef1913c9b06afe25e07`), is the model published by
Google Research for the Kaggle "spice" TensorFlow Lite release, described upstream as
"A mobile-compatible pitch extraction model to recognize the dominant pitch in sung audio.
Trained (in a self-supervised way) on the MIR-1k dataset". It is a trained model file used
unchanged; no upstream source or licence text was rewritten, and the file is redistributed under
its upstream terms. Upstream sources: https://www.kaggle.com/models/google/spice . The model is
run locally on the device; no microphone audio leaves the device and no model input is uploaded.

The MKMD decoder (`core/import/MkmdDecoder.java`) is a port of the iOS LegacyCompatibility
MKMD format parser, included for legacy Meg container interoperability. It is a
read-only format decoder: AES-256-CBC decryption (via javax.crypto) and raw DEFLATE
inflation (via java.util.zip.Inflater) with key material supplied at runtime only —
never committed to the repo or CI (Option B per dim-3, Option 3b). The decoder never
touches the ReservationQueue or RenderedPlaybackClock owners. No upstream library
source or copyright header was modified. Meg container payloads remain encrypted; the
decoder is a parser only and does not weaken or bypass any encryption.

stb_vorbis (Ogg Vorbis decoder) by Sean Barrett is bundled as `app/src/main/cpp/stb_vorbis.c`
(v1.22, pinned to nothings/stb revision `d14d46f6b`), under the dual MIT / public-domain
license shown in the file header. It is compiled inside the native wrapper and enables SF3/Ogg
SoundFont banks. Exact hash and pin are in `app/src/main/cpp/vendor/PROVENANCE.json`.

ZXing Core 3.5.4 (Maven Central, Apache License 2.0) decodes Browser Remote QR codes locally. Its upstream license is included in the offline runtime notices. Source: https://github.com/zxing/zxing .
