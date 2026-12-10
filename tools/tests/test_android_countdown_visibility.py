from pathlib import Path

JAVA = (Path(__file__).resolve().parents[2]
        / 'apps/android/app/src/main/java/ph/kanta/reborn')


def test_explicit_countdown_cannot_be_hidden_by_refresh():
    source = (JAVA / 'stage/CountdownStage.java').read_text(encoding='utf-8')
    assert 'if (!enabled && running) return;' in source
    assert 'visualsEnabled = true;' in source
    assert 'public void cancel()' in source
    assert 'setVisibility(GONE);' in source


def test_countdown_refresh_still_has_style_toggle_path():
    presenter = (JAVA / 'stage/StagePresenterImpl.java').read_text(encoding='utf-8')
    assert 'countdownStage.setVisualsEnabled(session.lyricShowCountdown());' in presenter
    assert 'countdownStage.start(countdownSeconds' in presenter
    assert 'countdownStage.cancel();' in presenter


if __name__ == '__main__':
    test_explicit_countdown_cannot_be_hidden_by_refresh()
    test_countdown_refresh_still_has_style_toggle_path()
    print('countdown visibility contracts passed')
