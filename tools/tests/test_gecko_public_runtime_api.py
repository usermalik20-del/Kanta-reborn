"""Guard the exact private-API compile regression from CI 47466319649."""
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def test_runtime_uses_public_creation_api_without_internal_preferences():
    source = (ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/ui/StageBrowser.java').read_text()
    assert 'GeckoRuntime.create(context.getApplicationContext())' in source
    assert 'RuntimeSettings.Pref' not in source
    assert '.addPref(' not in source
    assert 'errorView.setText(R.string.stage_browser_crashed)' in source
