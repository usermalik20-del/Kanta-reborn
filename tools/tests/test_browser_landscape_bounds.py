"""Browser is the only visible main-content child in either orientation."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]

def test_browser_mount_fills_both_axes_without_orientation_dependent_weight():
    source = (ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn/MainActivity.java').read_text()
    match = re.search(r'mainContent\.addView\(browser, new LinearLayout\.LayoutParams\(([^)]*)\)\)', source)
    assert match is not None
    assert [value.strip() for value in match[1].split(',')] == ['-1', '-1'], (
        'Browser must fill both axes; height=0 with weight leaves zero height in horizontal landscape')
