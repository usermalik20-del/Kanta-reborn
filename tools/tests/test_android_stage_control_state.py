"""Execute production Controls methods against small host UI doubles (not Android rendering)."""
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'apps/android/app/src/main/java/ph/kanta/reborn'


def method(source, name):
    match = re.search(r'  (?:private|public) [^\n{]+\b' + name + r'\([^\n]*\)\s*\{', source)
    if not match:
        raise AssertionError('Missing production method: ' + name)
    start = match.start()
    end = source.index('{', match.start()) + 1
    depth = 1
    while depth:
        depth += (source[end] == '{') - (source[end] == '}')
        end += 1
    return source[start:end]


def host_names(source):
    # Only Android type qualification changes; production statements are untouched.
    for old, new in {
        'android.graphics.drawable.GradientDrawable': 'GradientDrawable',
        'android.text.style.ImageSpan': 'ImageSpan',
        'android.text.style.DynamicDrawableSpan': 'DynamicDrawableSpan',
        'android.R.attr.': 'Attr.',
    }.items():
        source = source.replace(old, new)
    return source


def production_controls(activity, presenter):
    methods = '\n'.join(method(activity, name) for name in (
        'refreshStageControls', 'setStageControlState', 'stageStatusDot'))
    getters = '\n'.join(method(presenter, name) for name in (
        'isPitchPracticeActive', 'isVoiceCoachActive'))
    return methods, getters


def run_harness(methods, getters):
    harness = HARNESS.replace('// PRODUCTION_METHODS', host_names(methods)).replace(
        '// PRODUCTION_GETTERS', getters)
    with tempfile.TemporaryDirectory(prefix='kanta-controls-') as folder:
        source = Path(folder) / 'ControlHarness.java'
        source.write_text(harness)
        compiled = subprocess.run(['javac', str(source)], capture_output=True, text=True)
        if compiled.returncode:
            return compiled.returncode, compiled.stderr
        result = subprocess.run(['java', '-cp', folder, 'ControlHarness'],
                                capture_output=True, text=True)
        return result.returncode, result.stdout + result.stderr


class StageControlStateTests(unittest.TestCase):
    def test_production_control_transitions(self):
        self.assertIsNotNone(shutil.which('javac'), 'JDK required for control regression')
        methods, getters = production_controls((JAVA / 'MainActivity.java').read_text(),
                                              (JAVA / 'stage/StagePresenterImpl.java').read_text())
        code, output = run_harness(methods, getters)
        self.assertEqual(0, code, output)
        self.assertIn('control transitions passed', output)

    def test_regression_fails_on_previous_implementation(self):
        # Negation proof: the same harness must reject each defect it was written for.
        activity = (JAVA / 'MainActivity.java').read_text()
        presenter = (JAVA / 'stage/StagePresenterImpl.java').read_text()
        methods, getters = production_controls(activity, presenter)
        stale_cache = methods.replace('    String labelText = getString(label);',
            '    if (button.getContentDescription() != null) return;\n'
            '    String labelText = getString(label);')
        unsafe_null = methods.replace('stagePresenter != null && stagePresenter.isPitchPracticeActive()',
                                      'stagePresenter.pitchGameOverlay.isVisible()')
        visible_on_off = methods.replace('button.setText(caption);',
            'button.setText(new SpannableString(labelText + (on ? " On" : " Off")));')
        no_visible_getter = getters.replace('return pitchGameOverlay != null && '
            'pitchGameOverlay.isVisible();', 'return false;')
        for name, variant in (('stale accessibility cache', (stale_cache, getters)),
                              ('null-unsafe presenter read', (unsafe_null, getters)),
                              ('On/Off caption in the label', (visible_on_off, getters)),
                              ('visibility instead of activation', (methods, no_visible_getter))):
            code, output = run_harness(*variant)
            self.assertNotEqual(0, code, name + ' was not detected: ' + output)

    def test_imports_and_all_stateful_control_callsites(self):
        activity = (JAVA / 'MainActivity.java').read_text()
        for name in ('GradientDrawable', 'StateListDrawable'):
            self.assertIn('import android.graphics.drawable.' + name + ';', activity)
        refresh = method(activity, 'refreshStageControls')
        for control in ('microphone', 'monitor', 'scoring', 'pitchPractice', 'voiceCoach'):
            self.assertIn('setStageControlState(panel.' + control + ',', refresh)
        self.assertIn('session.microphone.capturing()', refresh)
        self.assertIn('session.monitor.audible()', refresh)
        self.assertIn('session.scoringEnabled', refresh)
        self.assertIn('refreshStageControls(embeddedControls)', activity)
        self.assertIn('refreshStageControls(fullscreenControls)', activity)
        self.assertIn('refreshStageControls(panel)', method(activity, 'setStageControlsExpanded'))
        self.assertNotIn('showText', method(activity, 'setStageControlState'))

    def test_overlay_flags_are_activation_not_view_visibility(self):
        # These oddly named APIs are lifecycle flags, not View.getVisibility().
        pitch = (JAVA / 'stage/PitchGameOverlay.java').read_text()
        coach = (JAVA / 'stage/LearningAssistantOverlay.java').read_text()
        for source, start, stop in ((pitch, 'enable', 'dismiss'),
                                    (coach, 'startSession', 'endSession')):
            self.assertIn('isVisible = true;', method(source, start))
            self.assertIn('startListening()', method(source, start))
            self.assertIn('isVisible = false;', method(source, stop))
            self.assertIn('stopListening()', method(source, stop))
            self.assertIn('return isVisible;', method(source, 'isVisible'))
            self.assertNotIn('isVisible = true', method(source, 'showPanel'))


HARNESS = r'''
import java.util.*;
public class ControlHarness {
  static class Attr { static final int state_pressed=1, state_selected=2; }
  static class R { static class string {
    static final int stage_mic=1, stage_monitor=2, stage_scoring=3,
      stage_pitch_practice=4, stage_voice_coach=5, stage_control_state=6,
      stage_state_on=7, stage_state_off=8,
      controls_intermission_volume=9, controls_monitor_gain=10;
  }}
  static class GradientDrawable {
    static final int OVAL=1;
    int color, stroke, width;
    void setShape(int shape) {} void setColor(int c) { color=c; }
    void setStroke(int w,int c) { width=w; stroke=c; }
    void setBounds(int a,int b,int c,int d) {}
    void setSize(int w,int h) {}
  }
  static class StateListDrawable {
    List<int[]> specs=new ArrayList<>(); List<GradientDrawable> values=new ArrayList<>();
    void addState(int[] spec,GradientDrawable value) { specs.add(spec); values.add(value); }
    GradientDrawable resolve(boolean selected, boolean pressed) {
      for(int i=0;i<specs.size();i++) {
        boolean match=true;
        for(int s:specs.get(i)) match &= s==Attr.state_selected ? selected : pressed;
        if(match) return values.get(i);
      }
      throw new AssertionError("no matching drawable");
    }
  }
  static class SeekBar {
    int progress; int getProgress(){return progress;} void setProgress(int v){progress=v;}
  }
  static class TextView {
    String text; String getText(){return text;} void setText(String v){text=v;}
  }
  static class KantaTheme {
    static final int SURFACE_ELEVATED=10,SURFACE=11,PRIMARY_CYAN=12;
    static GradientDrawable backgroundDrawable(int fill,int radius,int stroke,int width,float density) {
      GradientDrawable d=new GradientDrawable(); d.color=fill; d.stroke=stroke; d.width=width; return d;
    }
  }
  static class Spanned { static final int SPAN_EXCLUSIVE_EXCLUSIVE=33; }
  static class DynamicDrawableSpan { static final int ALIGN_BASELINE=1; }
  static class ImageSpan {
    GradientDrawable dot; ImageSpan(GradientDrawable d,int alignment) { dot=d; }
  }
  static class SpannableString implements CharSequence {
    String value; ImageSpan span;
    SpannableString(String v) { value=v; }
    public int length() { return value.length(); }
    public char charAt(int i) { return value.charAt(i); }
    public CharSequence subSequence(int a,int b) { return value.subSequence(a,b); }
    public String toString() { return value; }
    void setSpan(ImageSpan s,int a,int b,int flags) {
      check(a==length()-1 && b==length(),"dot span position"); span=s;
    }
  }
  static class Button {
    CharSequence description; SpannableString text; boolean selected; StateListDrawable background;
    CharSequence getContentDescription() { return description; }
    void setContentDescription(CharSequence v) { description=v; }
    void setSelected(boolean v) { selected=v; }
    void setBackground(StateListDrawable v) { background=v; }
    void setText(SpannableString v) { text=v; }
  }
  static class StageControlsPanel {
    boolean open=true;
    Button microphone=new Button(),monitor=new Button(),scoring=new Button(),
      pitchPractice=new Button(),voiceCoach=new Button();
    SeekBar intermissionVolume=new SeekBar(), monitorGain=new SeekBar();
    TextView intermissionVolumeLabel=new TextView(), monitorGainLabel=new TextView();
    List<Button> pads=new ArrayList<>();
  }
  static class Input { boolean on; float gain = .16f; boolean capturing(){return on;} boolean audible(){return on;} float gain(){return gain;} void gain(float v){gain=v;} }
  static class Session { Input microphone=new Input(),monitor=new Input(); boolean scoringEnabled; float volume = 1f; Party party = new Party(); }
  static class Party { float loopVolume = .35f; float sfxVolume = .6f; }
  static class Overlay { boolean active; boolean isVisible() {return active;} }
  static class Presenter {
    Overlay pitchGameOverlay, learningAssistantOverlay;
    // PRODUCTION_GETTERS
  }
  Session session=new Session(); Presenter stagePresenter;
  static class Metrics { float density=1; }
  static class Resources { Metrics getDisplayMetrics(){ return new Metrics(); } }
  Resources getResources(){return new Resources();}
  int dp(int v){return v;}
  String getString(int id){return new String[]{"","Mic","Monitor","Scoring","Pitch Guide",
      "Voice Coach","","On","Off","Music Volume","Hear my voice level"}[id];}
  String getString(int id,Object... values){
    if(id==R.string.stage_control_state) return values[0]+" \u00b7 "+values[1];
    return getString(id);
  }
  boolean controlsOpen(StageControlsPanel p){return p!=null && p.open;}
  void refreshPartyPadTrigger(Button b,int slot,boolean flag){}
  // PRODUCTION_METHODS
  static void check(boolean value,String message) { if(!value) throw new AssertionError(message); }
  void verify(Button b,int id,boolean on) {
    String label=getString(id);
    check(b.selected==on,label+" selected state");
    check((label+" \u00b7 "+(on?"On":"Off")).contentEquals(b.description),label+" accessibility");
    check(b.text.toString().equals(label+" \uFFFC"),label+" visible label without On/Off");
    check(b.text.span.dot.color==(on?0xFF41DF91:0xFFF16D79),label+" red/green dot");
    GradientDrawable idle=b.background.resolve(b.selected,false);
    check(idle.stroke==(on?KantaTheme.PRIMARY_CYAN:0xFF2B4776),label+" idle outline");
    check(idle.width==(on?2:1),label+" outline width");
    check(b.background.resolve(b.selected,true).stroke==KantaTheme.PRIMARY_CYAN,label+" pressed outline");
  }
  public static void main(String[] args) {
    ControlHarness h=new ControlHarness(); Button b=new Button();
    for(boolean on:new boolean[]{true,false,true,true,false}) {
      h.setStageControlState(b,4,on); h.verify(b,4,on);
    }
    h.setStageControlState(null,4,true);
    // Matching accessibility text alone is not proof the drawable/text/selection was initialized.
    b=new Button(); b.description="Pitch Guide On";
    h.setStageControlState(b,4,true); h.verify(b,4,true);
    StageControlsPanel p=new StageControlsPanel(); h.stagePresenter=new Presenter();
    h.refreshStageControls(p); h.verify(p.pitchPractice,4,false); h.verify(p.voiceCoach,5,false);
    h.stagePresenter.pitchGameOverlay=new Overlay(); h.stagePresenter.learningAssistantOverlay=new Overlay();
    for(boolean on:new boolean[]{true,false,true}) {
      h.session.microphone.on=on; h.session.monitor.on=on; h.session.scoringEnabled=on;
      h.stagePresenter.pitchGameOverlay.active=on; h.stagePresenter.learningAssistantOverlay.active=!on;
      h.refreshStageControls(p);
      h.verify(p.microphone,1,on); h.verify(p.monitor,2,on); h.verify(p.scoring,3,on);
      h.verify(p.pitchPractice,4,on); h.verify(p.voiceCoach,5,!on);
    }
    h.stagePresenter=null; h.refreshStageControls(p);
    h.verify(p.pitchPractice,4,false); h.verify(p.voiceCoach,5,false);
    h.refreshStageControls(null);
    p.pitchPractice=null; p.voiceCoach=null; h.refreshStageControls(p);
    p.open=false; h.session.scoringEnabled=false; h.refreshStageControls(p);
    h.verify(p.scoring,3,true);
    System.out.println("control transitions passed");
  }
}
'''
