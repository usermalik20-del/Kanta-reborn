from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

def test_songbook_pdf_is_branded():
    writer = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/core/SongbookPdf.java").read_text()
    # The KANTA wordmark is embedded as a JPEG XObject, base64 in a platform-free holder.
    assert "SongbookLogo" in writer
    assert "DCTDecode" in writer
    logo = (ROOT / "apps/android/app/src/main/java/ph/kanta/reborn/core/SongbookLogo.java").read_text()
    assert "BASE64" in logo
    # The design master lives outside the packaged res tree (lint zero-debt).
    master = ROOT / "apps/android/design/kanta_songbook_logo.jpg"
    assert master.is_file() and master.stat().st_size > 0

if __name__ == "__main__":
    import pytest
    raise SystemExit(pytest.main([__file__, "-q"]))
