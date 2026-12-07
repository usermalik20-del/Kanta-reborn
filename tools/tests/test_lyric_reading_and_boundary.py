"""Lyric readability and the constant Up-next boundary (2026-12-07).

Owner feedback: the stage font was too large on their screen, long cues were hard
to read because the upcoming line crowded the block beneath them, and with an
empty queue the lyrics dropped below the Up-next strip's boundary. The base
size is now purely a function of the screen (density, never the system font
scale), the sung line is never reduced for the upcoming line's sake, and the
Up-next strip keeps its resting height as a constant boundary.
"""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "apps/android/app/src/main/java/ph/kanta/reborn"


def src(*parts):
    return (JAVA.joinpath(*parts)).read_text(encoding="utf-8")


def test_base_size_is_screen_relative_not_font_scaled():
    layout = src("stage/StageLyricLayout.java")
    preferred = layout.split("public static float preferredSize(", 1)[1].split("\n  }", 1)[0]
    # Density converts the screen-proportional size to pixels; the system
    # accessibility font scale must never inflate the stage font.
    assert "COMPLEX_UNIT_DIP" in preferred
    assert "COMPLEX_UNIT_SP" not in layout
    # The screen-proportional formula itself is unchanged.
    assert "widthDp / 8.3f" in preferred
    assert "widthDp / 10f" in preferred


def test_sung_line_is_never_reduced_for_the_upcoming_line():
    layout = src("stage/StageLyricLayout.java")
    fit = layout.split(
        "public static StageLyricLayout fit(String text, TextPaint style, String preview,", 1
    )[1]
    fit = fit.split("private static StaticLayout fitLine", 1)[0]
    assert "The sung line keeps its fitted size" in fit
    # The upcoming line is a fraction of the sung line (its base ratio), so it is
    # always smaller than the cue it previews — the emulator StageLyricLayoutChecks
    # require current > next, which this ratio preserves.
    assert "float ratio = previewStyle.getTextSize() / style.getTextSize();" in fit
    assert "fitLine(preview, previewStyle, fullSize * ratio, width, remaining, alignment);" in fit
    # The sung line keeps whatever the full block needs; no shrink-then-floor
    # dance for the preview's benefit anymore.
    assert "int remaining = height - full.getHeight() - gap;" in fit
    assert "size < fullSize * .82f" not in fit
    assert "previewBudget" not in fit
    # And the preview drops out entirely when its readable minimum would not fit.
    assert "!fits(minimum, width, remaining)) return new StageLyricLayout(full, null, 0);" in fit


def test_up_next_boundary_holds_with_an_empty_queue():
    presenter = src("stage/StagePresenterImpl.java")
    insets = presenter.split("private void updateTickerInsets()", 1)[1].split("\n  }", 1)[0]
    # Visible ticker: its measured height. Hidden ticker (empty queue): the
    # strip's resting height, so the boundary never moves.
    assert "upNextTicker.getMeasuredHeight()" in insets
    assert "tickerRestingHeight()" in insets
    assert "params.bottomMargin = inset" in insets
    assert "lyricStage.setBottomInset(inset)" in insets
    resting = presenter.split("private int tickerRestingHeight()", 1)[1].split("\n  }", 1)[0]
    assert "View.MeasureSpec.makeMeasureSpec" in resting
    assert "upNextTicker.getMeasuredHeight()" in resting
