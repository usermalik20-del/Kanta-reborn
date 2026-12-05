from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def test_idle_hierarchy_and_gold_code():
    source = (JAVA / 'stage/StagePresenceOverlay.java').read_text()
    assert 'CODE_PROMPT = "000000"' in source
    assert 'bindQueueSnapshot' in source
    assert 'barCount' not in source and 'Math.sin' not in source
    assert '0xFF966522' in source and '0xFFFFE9AF' in source
    assert 'getBaseline()' in source and 'getTextSize()' in source
    strings = (JAVA.parents[3] / 'res/values/strings.xml').read_text()
    for text in ['K A N T A', 'THE STAGE IS YOURS', 'NEXT ON STAGE',
                 'Press Play when ready', 'Enter a song code to begin',
                 'or explore K-Book', 'SONG CODE']:
        assert text in strings


def test_both_hosts_project_unfiltered_controller_queue():
    for path, binding in [('stage/StagePresenterImpl.java', 'presenceOverlay'),
                          ('StageSurface.java', 'presence')]:
        source = (JAVA / path).read_text()
        assert f'{binding}.bindQueueSnapshot(next);' in source
        assert source.index(f'{binding}.bindQueueSnapshot(next);') < source.index(
            'next = java.util.Collections.emptyList();')


def test_runtime_checks_cover_idle_states_and_geometry():
    source = (ROOT / 'apps/android/app/src/androidTest/java/ph/kanta/reborn/IdleStageChecks.java').read_text()
    for pin in ['000000', '00123', '123456', 'bindQueueSnapshot', 'getVisibility()',
                'getBottom()', 'getRight()', 'getText()', 'setEnteredCode']:
        assert pin in source


def test_production_idle_binding_on_host_jvm(tmp_path):
    """Execute actual production binding bodies with tiny TextView doubles."""
    import re
    import subprocess
    source = (JAVA / 'stage/StagePresenceOverlay.java').read_text()
    def method(name):
        start = source.index('  public void ' + name + '(')
        opening = source.index('{', start)
        depth = 1
        end = opening + 1
        while depth:
            depth += (source[end] == '{') - (source[end] == '}')
            end += 1
        return source[start:end]
    prompt = re.search(r'public static final String CODE_PROMPT = "[0-9]+";', source).group()
    harness = '''
import java.util.*;
import ph.kanta.reborn.core.*;
public class IdleBindingTest {
  static final int VISIBLE=0, GONE=8;
  static class Text {
    String value=""; int visibility;
    void setText(String s) { value=s; }
    String getText() { return value; }
    void setVisibility(int v) { visibility=v; }
  }
  Text codeView=new Text(), nextView=new Text(), titleView=new Text(),
       artistView=new Text(), playView=new Text();
  static void check(boolean ok) { if (!ok) throw new AssertionError("Idle binding regression"); }
''' + prompt + method('setEnteredCode') + method('bindQueueSnapshot') + '''
  public static void main(String[] args) {
    IdleBindingTest v=new IdleBindingTest();
    for(String entry : new String[]{null,"","text"}) {
      v.setEnteredCode(entry); check(v.codeView.value.equals("000000"));
    }
    ReservationQueue queue=new ReservationQueue();
    Song first=new Song("first","Not the example title","Artist","00123","first.mid",false);
    Song second=new Song("second","Other title","", "7","second.mid",false);
    queue.reserve(UUID.randomUUID(),first,"Not the artist");
    queue.reserve(UUID.randomUUID(),second,"");
    for(String entry : new String[]{"0","00123","123456","1234567"}) {
      v.setEnteredCode(entry); v.bindQueueSnapshot(queue.snapshot());
      check(v.codeView.value.equals(entry));
      check(v.titleView.value.equals(first.title) && v.artistView.value.equals(first.artist));
      check(v.nextView.visibility==VISIBLE && v.playView.visibility==VISIBLE);
      check(queue.snapshot().size()==2);
    }
    queue.move(queue.snapshot().get(1).id,0);
    v.bindQueueSnapshot(queue.snapshot());
    check(v.titleView.value.equals(second.title) && v.artistView.visibility==GONE);
    queue.clear(); v.bindQueueSnapshot(queue.snapshot());
    check(v.nextView.visibility==GONE && v.titleView.visibility==GONE
        && v.artistView.visibility==GONE && v.playView.visibility==GONE);
    check(v.titleView.value.isEmpty() && v.artistView.value.isEmpty());
    check(v.codeView.value.equals("1234567"));
  }
}
'''
    test = tmp_path / 'IdleBindingTest.java'
    test.write_text(harness)
    core = JAVA / 'core'
    subprocess.run(['javac', '-d', str(tmp_path), str(test),
                    *[str(core / name) for name in ['Song.java', 'SongCodes.java', 'ReservationQueue.java']]], check=True)
    subprocess.run(['java', '-cp', str(tmp_path), 'IdleBindingTest'], check=True)
