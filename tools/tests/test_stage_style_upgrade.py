"""Contract for the upgraded Lyrics/Interlude stage-style editors (2026-11-26).

Every control persists through SessionController -> SettingsStore, repaints the
live MiniStagePreview, and is rendered by StageView. Measured device behavior
belongs to the emulator RuntimeChecks walk.
"""
import hashlib
import json
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def src(*parts):
    return (JAVA.joinpath(*parts)).read_text(encoding='utf-8')


class LyricsStyleContractTests(unittest.TestCase):
    def test_font_grid_and_custom_import(self):
        activity = src('MainActivity.java')
        chips = activity.split('private void addLyricsFontChips(', 1)[1].split('\n  }', 1)[0]
        for marker in (
            'kanta.lyrics.font.default',
            'kanta.lyrics.font.grid.',
            'kanta.lyrics.font.import',
            'chooseLyricFont',
            'HorizontalScrollView',
            'fonts.bundledFonts()',
        ):
            self.assertIn(marker, chips)
        # The cell label renders in the face itself, so each design is
        # distinguishable in the two-column grid.
        self.assertIn('chip.setTypeface(face)', chips)
        self.assertNotIn('FONT_CHIP_IDS', activity)
        self.assertNotIn('kanta.visuals.lyrics.font.change', activity)

    def test_lyric_size_slider_drives_stage_and_preview(self):
        # Owner request (2026-12-17): the preset buttons are replaced by a free
        # slider, 20%..200% in 5% steps, default 60%, live in the mini preview.
        activity = src('MainActivity.java')
        self.assertNotIn('pillGroup("kanta.lyrics.size"', activity)
        self.assertNotIn('LYRIC_SIZE_PRESETS', activity)
        size_block = activity.split('size.setTag("kanta.lyrics.size")', 1)[1].split('target.addView(size);', 1)[0]
        self.assertIn('size.setMax(36)', size_block)
        self.assertIn('int percent = 20 + 5 * value;', size_block)
        self.assertIn('session.lyricSize(percent / 100f);', size_block)
        self.assertIn('refreshVisualsPreview()', size_block)
        # The stored scale is bounded to 20..200% on load and set; default is 60%.
        session = src('SessionController.java')
        self.assertIn('Math.max(.2f, Math.min(2f, options.getFloat("lyricScale", .6f)))', session)
        setter = session.split('void lyricSize(float scale)', 1)[1].split('}', 1)[0]
        self.assertIn('Math.max(.2f, Math.min(2f, scale))', setter)
        # The mini stage preview and both renderers read the same user scale.
        self.assertIn('preview.setLyricLines(currentLine, nextLine, fonts.typeface(), session.lyricScale);', activity)
        style = src('stage/StageStyle.java')
        self.assertIn('lyricSizeScale', style)
        lyric = src('stage/LyricStage.java')
        self.assertIn('* style.lyricSizeScale', lyric)
        self.assertIn('session.lyricSizeScale()', src('stage/StagePresenterImpl.java'))

    def test_upcoming_dim_slider_is_chunky(self):
        # Owner request (2026-12-07): the dim slider was too thin to grab.
        activity = src('MainActivity.java')
        dim_block = activity.split('dim.setTag("kanta.lyrics.upcoming.dim")', 1)[1].split('target.addView(dim);', 1)[0]
        self.assertIn('R.drawable.kanta_chunky_slider_track', dim_block)
        self.assertIn('R.drawable.kanta_chunky_slider_thumb', dim_block)
        self.assertIn('setMinimumHeight(dp(56))', dim_block)
        res = ROOT / 'apps/android/app/src/main/res/drawable'
        self.assertTrue((res / 'kanta_chunky_slider_track.xml').is_file())
        self.assertTrue((res / 'kanta_chunky_slider_thumb.xml').is_file())
        track = (res / 'kanta_chunky_slider_track.xml').read_text()
        self.assertIn('18dp', track)

    def test_bundled_font_set_and_provenance(self):
        bundled = src('font/BundledLyricFonts.java')
        fonts_dir = ROOT / 'apps/android/app/src/main/assets/lyric-fonts'
        # The four redundant quick-pick faces are gone from registry, assets and provenance.
        for removed in ('anton', 'sora', 'vt323', 'lora'):
            self.assertNotIn(f'"{removed}-', bundled)
            self.assertFalse((fonts_dir / (removed + '.ttf')).exists())
            self.assertFalse((fonts_dir / (removed + '.OFL.txt')).exists())
        # Every remaining registry option has its face, license and provenance entry.
        # Files are static single-weight instances: the from-data font builder on the
        # CI x86_64 emulator rejects variable (fvar) files at every weight level,
        # while static instances decode on every runtime (real devices included).
        import re
        import struct
        options = re.findall(
            r'new Option\("([a-z0-9]+)-([a-z]+)", "([^"]+)", "([a-z0-9]+)", "([a-z0-9-]+)", 0\)',
            bundled)
        self.assertGreater(len(options), 10)
        provenance = json.loads((fonts_dir / 'PROVENANCE.json').read_text(encoding='utf-8'))

        def sfnt_tags(data):
            if data[:4] not in (b'\x00\x01\x00\x00', b'OTTO', b'ttcf'):
                return None
            ntables = struct.unpack_from('>H', data, 4)[0]
            return [data[12 + i * 16:16 + i * 16].decode('latin1') for i in range(ntables)]

        for option_id, _style, _label, family, asset in options:
            face = fonts_dir / (asset + '.ttf')
            license = fonts_dir / (family + '.OFL.txt')
            self.assertTrue(face.exists() and face.stat().st_size > 10_000, face.name)
            tags = sfnt_tags(face.read_bytes())
            self.assertIsNotNone(tags, face.name + ' must be a valid sfnt')
            self.assertNotIn('fvar', tags, face.name + ' must stay a static instance')
            self.assertIn('SIL OPEN FONT', license.read_text(encoding='utf-8'), face.name)
            fam = provenance['families'][family]
            self.assertEqual(fam[face.name]['sha256'],
                             hashlib.sha256(face.read_bytes()).hexdigest(), face.name)

    def test_lyric_style_controls_and_persistence(self):
        activity = src('MainActivity.java')
        controls = activity.split('private void addLyricsVisualControls(', 1)[1].split('\n  }', 1)[0]
        for tag in (
            'kanta.settings.auto-lyrics',
            'kanta.lyrics.allcaps',
            'kanta.lyrics.bold',
            'kanta.lyrics.outline',
            'kanta.lyrics.color',
            'kanta.lyrics.upcoming.dim',
            'kanta.lyrics.alignment',
            'kanta.lyrics.title',
            'kanta.lyrics.watermark',
            'kanta.lyrics.countdown',
            'kanta.lyrics.reset',
        ):
            self.assertIn(tag, controls)
        store = src('settings/SettingsStore.java')
        for key in (
            'lyric.allCaps', 'lyric.bold', 'lyric.outline', 'lyric.alignment', 'lyric.lines',
            'lyric.showTitle', 'lyric.showWatermark', 'lyric.showCountdown',
            'lyric.activeColor', 'lyric.upcomingOpacity', 'lyric.showUpcoming',
        ):
            self.assertIn('"' + key + '"', store)
        session = src('SessionController.java')
        for accessor in (
            'lyricAllCaps()', 'lyricBold()', 'lyricOutline()', 'lyricActiveColor()',
            'lyricUpcomingOpacity()', 'lyricAlignment()', 'lyricLines()', 'lyricShowTitle()',
            'lyricShowWatermark()', 'lyricShowCountdown()', 'resetLyricStyle()',
        ):
            self.assertIn(accessor, session)
        # Reset goes back to defaults via the store, not a full prefs wipe.
        self.assertIn('settings.clearLyricStyle()', session)
        self.assertIn('public void clearLyricStyle()', store)

    def test_stageview_renders_the_full_style(self):
        stage = src('StageView.java')
        for marker in (
            'session.lyricBold()',
            'session.lyricActiveColor()',
            'session.interludeTextColor()',
            'oneToOneUpper',
            'applyOutline(lyricPaint, session.lyricOutline())',
            'Layout.Alignment.ALIGN_NORMAL : Layout.Alignment.ALIGN_CENTER',
            '"bottom".equals(align)',
            'session.lyricShowTitle() ? dp(52) : dp(34)',
            'drawCountdownDots(canvas, w)',
            'session.countdownRemainingMs()',
            'session.interludeShowWatermark() : session.lyricShowWatermark()',
            'postInvalidateOnAnimation()',
        ):
            self.assertIn(marker, stage)
        # ALL CAPS must keep cue offsets valid: per-character, length-preserving.
        self.assertIn('Character.toUpperCase(out[i])', stage)

    def test_layout_supports_left_alignment(self):
        layout = src('stage/StageLyricLayout.java')
        self.assertIn('.setAlignment(alignment)', layout)
        self.assertIn('Layout.Alignment alignment', layout)

    def test_preview_mirrors_every_style_field(self):
        preview = src('ui/MiniStagePreview.java')
        style = preview.split('public static final class LyricStyle {', 1)[1].split('}', 1)[0]
        for field in ('activeColor', 'upcomingAlpha', 'allCaps', 'bold', 'outline',
                      'alignment', 'showUpcoming', 'showTitle', 'title', 'showWatermark'):
            self.assertIn(field, style)
        self.assertIn('applyLyricStyle', preview)
        self.assertIn('drawArtworkFull', preview)
        activity = src('MainActivity.java')
        refresh = activity.split('private void refreshVisualsPreview()', 1)[1].split(
            '\n  private String', 1)[0]
        for marker in ('MiniStagePreview.LyricStyle style', 'style.activeColor = session.lyricActiveColor()',
                       'style.showWatermark = session.lyricShowWatermark()',
                       'session.interludeTextColor()', 'session.interludeAnimation()',
                       'session.interludeImageScale()', 'session.interludeImagePlacement()'):
            self.assertIn(marker, refresh)


class InterludeStyleContractTests(unittest.TestCase):
    def test_live_message_and_presets(self):
        activity = src('MainActivity.java')
        controls = activity.split(
            'private void addInterludeVisualControls(LinearLayout root, String selectedPanel)', 1
        )[1].split('\n  private String interludeSizeLabel', 1)[0]
        for marker in (
            'addTextChangedListener',
            'session.setInterludeText(edited.toString())',
            'addQuickMessageChips(target, message)',
        ):
            self.assertIn(marker, controls)
        # Batch F replaces the static preset chips with editable quick messages:
        # built-ins + custom chips live in the helper, tokens resolve per render.
        quick = activity.split('private void addQuickMessageChips(', 1)[1].split(
            '\n  }', 1)[0]
        for marker in (
            'kanta.interlude.preset.add',
            'kanta.interlude.preset',
            'interlude_preset_ready',
            'interlude_preset_birthday',
            'interlude_preset_singer',
            'promptQuickMessageEdit',
            'removeQuickMessage',
        ):
            self.assertIn(marker, quick)
        session = src('SessionController.java')
        for marker in ('resolveInterludeTokens', 'resolvedInterludeText',
                       '{next_song}', '{next_artist}', '{queue_count}', '{time}'):
            self.assertIn(marker, session)
        # The separate Save button is gone; typing is the save.
        self.assertNotIn('kanta.visuals.interlude.save', activity)

    def test_animation_and_image_controls(self):
        activity = src('MainActivity.java')
        controls = activity.split(
            'private void addInterludeVisualControls(LinearLayout root, String selectedPanel)', 1
        )[1].split('\n  private String interludeSizeLabel', 1)[0]
        for marker in (
            'kanta.interlude.color',
            'kanta.interlude.animation',
            'interlude_anim_static',
            'interlude_anim_pulse',
            'interlude_anim_marquee',
            'interlude_size',
            'kanta.visuals.interlude.size.slider',
            'kanta.visuals.interlude.image.scale',
            'kanta.interlude.image.placement',
            'interlude_placement_above',
            'interlude_placement_background',
            'kanta.interlude.up_next',
            'kanta.interlude.visualizer',
            'kanta.interlude.watermark',
            'kanta.visuals.interlude.reset',
        ):
            self.assertIn(marker, controls)
        # Image/video add + remove moved to the workspace's pinned media slots
        # (the former Media tab folded into Message).
        workspace = src('ui', 'InterludeEditorWorkspace.java')
        for marker in ('kanta.visuals.interlude.image.remove', 'kanta.visuals.interlude.image.add',
                       'kanta.visuals.interlude.video.add', 'kanta.visuals.interlude.video.remove'):
            self.assertIn(marker, workspace)
        session = src('SessionController.java')
        for accessor in ('interludeTextColor()', 'interludeAnimation()', 'interludeImageScale()',
                         'interludeImagePlacement()', 'interludeShowUpNext()',
                         'interludeShowVisualizer()', 'interludeShowWatermark()'):
            self.assertIn(accessor, session)
        # Reset interlude also clears the style prefs.
        reset = session.split('public synchronized void resetInterlude()', 1)[1].split('}', 1)[0]
        self.assertIn('settings.clearInterludeStyle()', reset)

    def test_interlude_motion_renders_in_stageview(self):
        stage = src('StageView.java')
        for marker in ('"pulse".equals(anim)', '"marquee".equals(anim)',
                       'session.interludeShowVisualizer()', 'drawVisualizerBars',
                       'session.interludeImageScale()', 'drawInterludeImage'):
            self.assertIn(marker, stage)

    def test_up_next_gate_honors_the_toggle(self):
        surface = src('StageSurface.java')
        self.assertIn('session.interludeShowUpNext()', surface)
        self.assertIn('session.queue.snapshot()', surface)

    def test_countdown_state_is_exposed(self):
        session = src('SessionController.java')
        self.assertIn('private long countdownEndsAt = -1;', session)
        self.assertIn('public synchronized long countdownRemainingMs()', session)


class SoundFontBudgetContractTests(unittest.TestCase):
    def test_budget_is_dynamic_with_three_gib_floor(self):
        c = (ROOT / 'apps/android/app/src/main/cpp/soundfont.c').read_text(encoding='utf-8')
        self.assertIn('static const size_t MIN_BUDGET = (size_t)3072u * 1024u * 1024u;', c)
        self.assertNotIn('static const size_t budget =', c)
        for marker in ('#include <stdatomic.h>',
                       'static _Atomic size_t allocated;',
                       'static _Atomic size_t cached_budget = 0;',
                       'static _Thread_local int s_last_open_reason',
                       'size_t sf_effective_budget(size_t available_bytes)',
                       'available_bytes / 10',
                       'dynamic > MIN_BUDGET ? dynamic : MIN_BUDGET',
                       'MemAvailable:',
                       'atomic_compare_exchange_weak_explicit',
                       'reserve_budget_bytes',
                       'current_budget()'):
            self.assertIn(marker, c)
        # Both allocation paths consult the process-wide atomic budget.
        self.assertEqual(c.count('size_t budget = current_budget();'), 1)
        self.assertIn('reserve_budget_bytes(&allocated, current_budget(), additional)', c)
        test = (ROOT / 'apps/android/tests/soundfont-test.c').read_text(encoding='utf-8')
        for marker in ('sf_effective_budget(0) == 3072u * 1024u * 1024u',
                       'sf_effective_budget(2u * gib) == 3072u * 1024u * 1024u',
                       'sf_effective_budget(4u * gib) == 4u * gib - 4u * gib / 10',
                       'current_budget() >= 3072u * 1024u * 1024u',
                       'concurrent_allocation_checks()',
                       'concurrent_budget_cache_checks()',
                       'thread_local_open_reason_checks(argv[1])',
                       'atomic_load(&allocated)',
                       'budget_checks()'):
            self.assertIn(marker, test)

    def test_open_failure_reason_reaches_importer(self):
        # A memory refusal at import time must not be reported as a bad file:
        # the loader records a reason and the importer surfaces it truthfully.
        c = (ROOT / 'apps/android/app/src/main/cpp/soundfont.c').read_text(encoding='utf-8')
        for marker in ('int kanta_sf_last_open_reason(void)',
                       'KANTA_SF_OPEN_NO_MEMORY',
                       'KANTA_SF_OPEN_BAD_STRUCTURE',
                       'KANTA_SF_OPEN_OK'):
            self.assertIn(marker, c)
        self.assertIn(
            'if (!synth) { s_last_open_reason = KANTA_SF_OPEN_NO_MEMORY; return NULL; }', c)
        header = (ROOT / 'apps/android/app/src/main/cpp/soundfont.h').read_text(encoding='utf-8')
        self.assertIn('int kanta_sf_last_open_reason(void);', header)
        jni = (ROOT / 'apps/android/app/src/main/cpp/soundfont-jni.c').read_text(encoding='utf-8')
        self.assertIn('Java_ph_kanta_reborn_NativeSoundFont_openReason', jni)
        java = src('NativeSoundFont.java')
        self.assertIn('static native int openReason();', java)
        self.assertIn('OPEN_NO_MEMORY = 4', java)
        repo = src('LibraryRepository.java')
        self.assertIn('NativeSoundFont.validateFile(temp.getAbsolutePath())', repo)
        self.assertNotIn('NativeSoundFont.open(temp.getAbsolutePath())', repo)
        native = src('NativeSoundFont.java')
        self.assertIn('static native boolean validateFile(String path);', native)

    def test_embedded_stage_receives_the_style(self):
        # The embedded renderer must not hardcode the old white/gold look.
        lyric = (JAVA / 'stage/LyricStage.java').read_text(encoding='utf-8')
        for marker in ('public void setStyle(StageStyle style)',
                       'fadeColor(style.interludeColor, interludeAlpha)',
                       'android.text.Layout.Alignment align',
                       # allCaps is applied per slot line (ping-pong slots).
                       'oneToOneUpper(line)',
                       '"background".equals(style.imagePlacement)',
                       'postInvalidateOnAnimation()'):
            self.assertIn(marker, lyric)
        presenter = (JAVA / 'stage/StagePresenterImpl.java').read_text(encoding='utf-8')
        for marker in ('lyricStage.setStyle(new StageStyle(',
                       'session.lyricActiveColor()',
                       'session.interludeTextSizeSp()',
                       'countdownStage.setVisualsEnabled(session.lyricShowCountdown())',
                       'songTitleHeader(styleSong)',
                       'session.preSongInterludeActive() && !session.interludeShowUpNext()'):
            self.assertIn(marker, presenter)
        import re
        snapshot = (JAVA / 'stage/StageStyle.java').read_text(encoding='utf-8')
        for field in ('activeColor', 'upcomingAlpha', 'allCaps', 'bold', 'outline', 'alignment',
                      'showUpcoming', 'showTitle', 'title', 'interludeColor', 'animation',
                      'interludeSizeSp', 'imageScale', 'imagePlacement'):
            self.assertRegex(
                snapshot, r'public final \w+ ' + field + r';')

    def test_title_header_includes_the_singer(self):
        presenter = (JAVA / 'stage/StagePresenterImpl.java').read_text(encoding='utf-8')
        header = presenter.split('public static String songTitleHeader', 1)[1].split('}', 1)[0]
        self.assertIn('song.title', header)
        self.assertIn('song.artist', header)
        surface = (JAVA / 'stage/StageSongBadge.java').read_text(encoding='utf-8')
        self.assertIn('song.title.trim()', surface)
        self.assertIn('song.artist.trim()', surface)
        self.assertIn('StagePresenterImpl.songTitleHeader(song)',
                      (JAVA / 'MainActivity.java').read_text(encoding='utf-8'))
        self.assertIn('title.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE)', surface)
        activity = (JAVA / 'MainActivity.java').read_text(encoding='utf-8')
        self.assertIn('StagePresenterImpl.songTitleHeader(song)', activity)

    def test_marquee_uses_a_readable_pace(self):
        surface = (JAVA / 'StageView.java').read_text(encoding='utf-8')
        # Seconds, not milliseconds, as the time base; px/s scaled to text size.
        self.assertIn('(now / 1000.0 * speed) % total', surface)
        self.assertNotIn('(double) now * speed', surface)
        lyric = (JAVA / 'stage/LyricStage.java').read_text(encoding='utf-8')
        # Batch F: the readable base pace is kept; the user's Slow/Normal/Fast
        # selector only scales it (0.5x / 1x / 2x).
        self.assertIn('float speed = 30f * density', lyric)
        self.assertIn('(activePaint.getTextSize() / (40f * density)) * speedMul;', lyric)
        self.assertIn('style.marqueeSpeed == 0 ? .5f', lyric)
        self.assertIn('style.marqueeSpeed == 2 ? 2f : 1f', lyric)

    def test_countdown_visual_can_be_disabled(self):
        countdown = (JAVA / 'stage/CountdownStage.java').read_text(encoding='utf-8')
        self.assertIn('public void setVisualsEnabled(boolean enabled)', countdown)
        self.assertIn('if (!visualsEnabled) return;', countdown)

    def test_countdown_visual_defaults_on(self):
        # The sticker countdown is a must in a karaoke app: it must be visible out of
        # the box, not behind an off-by-default toggle users cannot find.
        settings = (JAVA / 'settings/SettingsStore.java').read_text(encoding='utf-8')
        self.assertIn(
            'prefs.getBoolean(KEY_LYRIC_SHOW_COUNTDOWN, true)', settings)
        self.assertNotIn(
            'prefs.getBoolean(KEY_LYRIC_SHOW_COUNTDOWN, false)', settings)


class InterludeFadeAndFixedRowsTests(unittest.TestCase):
    def test_session_exposes_countdown_window(self):
        session = src('SessionController.java')
        self.assertIn('private long countdownTotalMs = 0;', session)
        self.assertIn('public synchronized long countdownTotalMs()', session)
        self.assertEqual(
            session.count('countdownTotalMs = countdownSeconds * 1000L;'), 2)
        self.assertIn('countdownTotalMs = 0;', session)

    def test_interlude_fades_across_the_countdown(self):
        surface = src('StageView.java')
        for marker in ('interludeFadeAlpha()', 'boolean interludeVisible',
                       'fadeColor(session.interludeTextColor(), interludeAlpha)',
                       'drawInterludeImage(canvas, w, h, width, lyricHeight, interludeAlpha)',
                       'session.countdownTotalMs()'):
            self.assertIn(marker, surface)
        lyric = src('stage/LyricStage.java')
        for marker in ('public void setCountdownFade(long startMs, long durationMs)',
                       'countdownFadeDurationMs',
                       'fadeColor(style.interludeColor, interludeAlpha)',
                       'withAlpha(canvas, interludeAlpha'):
            self.assertIn(marker, lyric)
        presenter = src('stage/StagePresenterImpl.java')
        self.assertIn('lyricStage.setCountdownFade(android.os.SystemClock.elapsedRealtime(),', presenter)
        self.assertEqual(presenter.count('lyricStage.setCountdownFade(-1, 0);'), 2)

    def test_lyric_rows_are_fixed_and_cross_fade(self):
        # The sung line dissolves in place; the waiting line never moves up.
        for path, ref in [('StageView.java', 'float refHeight = font * 2.4f + dp(18);'),
                          ('stage/LyricStage.java',
                           'float refHeight = activePaint.getTextSize() * 2.4f + 16 * density;')]:
            source = src(path)
            self.assertIn(ref, source)
            self.assertIn('LINE_FADE_MS = 450', source)
            self.assertIn('ghostLyrics', source)
            self.assertIn('float fadeIn', source)
            self.assertIn('withAlpha', source)
        # The sung line fades out while the successor fades in at the same anchor.
        surface = src('StageView.java')
        self.assertIn('withAlpha(canvas, 1f - fadeIn,', surface)
        self.assertIn('() -> ghostLyrics.draw(canvas, ghostX, ghostTop, 0, 0)', surface)

    def test_marquee_time_base_is_seconds(self):
        lyric = src('stage/LyricStage.java')
        self.assertIn('(((now / 1000.0) * speed) % span)', lyric)
        self.assertNotIn('(float) (now / 1000.0) * speed % span', lyric)
        surface = src('StageView.java')
        self.assertIn('(now / 1000.0 * speed) % total', surface)

    def test_score_sound_runs_to_completion(self):
        # The celebration no longer stops at the song boundary; only Stop /
        # focus loss / leaving the app silences it.
        session = src('SessionController.java')
        start_local = session.split('private void startLocal(ReservationQueue.Entry entry', 1)[1].split('\n  }', 1)[0]
        # A new start never cuts a running per-score reveal track.
        self.assertNotIn('party.playScoreTrack(', start_local)
        self.assertIn('runs to natural completion across the song boundary', session)
        # One owner-supplied reveal track per result band, named by the band's
        # minimum presented score; each must be a real MP3 in the party assets.
        for name in ('score-100.mp3', 'score-90.mp3', 'score-80.mp3', 'score-65.mp3', 'score-50.mp3'):
            asset = ROOT / 'apps/android/app/src/main/assets/party' / name
            self.assertTrue(asset.exists(), name)
            data = asset.read_bytes()
            self.assertGreater(len(data), 30_000)
            self.assertTrue(data[:3] == b'ID3' or (data[0] == 0xFF and (data[1] & 0xE0) == 0xE0), name)

if __name__ == '__main__':
    unittest.main()
