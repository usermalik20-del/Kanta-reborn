package ph.kanta.reborn.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import ph.kanta.reborn.R;

/** Mic and voice controls backed by the app's existing capture, monitor and scoring owners. */
// Programmatic-only view: callers supply runtime dependencies; not inflated from XML.
@android.annotation.SuppressLint("ViewConstructor")
public final class KantaMicVoiceScreen extends LinearLayout {
  public interface Listener {
    void onBack();
    void onMicToggle();
    void onInputDevicePicker();
    void onInputGainChanged(int decibels);
    void onInputGateChanged(int decibels);
    void onMonitorToggle();
    void onMonitorGainChanged(float value);
    void onMonitorModeSelected(String mode);
    void onAutoTuneToggle();
    void onAutoTunePreset(String preset);
    void onAutoTuneStrength(float value);
    void onVocalSaveToggle();
    void onVocalExport();
    void onVocalDelete();
    void onScoringToggle(boolean enabled);
    void onScorePresetText(String tier, String text);
    void onScorePresetImage(String tier);
    void onScorePresetSound(String tier);
    void onScorePresetReset(String tier);
  }

  private final Context context;
  private final float density;
  private final Listener listener;
  private final boolean menuSurface;
  private TextView micStatus, monitorStatus, levelLabel, gainValue, scoreStatus;
  private final LinearLayout[] sections = new LinearLayout[5];
  private final Button[] sectionButtons = new Button[5];
  private LinearLayout content;
  private int selectedSection;
  private boolean capturingInput;
  private LinearLayout levelBars;
  private boolean scoringEnabled;
  private boolean monitorReady;
  private TextView effectStatus;
  private static final String[] SECTION_NAMES = {"Input", "Hear", "Effects", "Scoring", "Advanced"};
  /** Leading icons so the section tabs read at a glance, not as five plain words. */
  private static final int[] SECTION_ICONS = { R.drawable.kanta_submenu_mic,
      R.drawable.kanta_submenu_headphones, R.drawable.kanta_submenu_waveform,
      R.drawable.kanta_submenu_score, 0 };
  private Button micToggle, monitorToggle, scoringToggle;
  private VoiceDial gainSlider;
  private SeekBar inputGainSlider, inputGateSlider;
  /** Lit state for the voice toggles, so ON reads at a glance (green pill). */
  private int toggleOnBackground;
  private TextView inputRoute, inputGainLabel, inputGateLabel, clipIndicator;
  private boolean clipLit;
  /**
   * Monitor-effect presets, taken straight from the engine so a chip can never desynchronise from
   * the preset it selects. The label is the engine's own user-facing name.
   */
  private static final ph.kanta.reborn.core.VocalMonitorEffects.Mode[] MODES =
      ph.kanta.reborn.core.VocalMonitorEffects.Mode.values();

  private final Button[] modeButtons = new Button[MODES.length];
  /** AI Auto-Tune presets, straight from the engine so a chip cannot desync. */
  private static final ph.kanta.reborn.core.KtvAutoTunePreset[] AUTO_TUNE =
      java.util.Arrays.stream(ph.kanta.reborn.core.KtvAutoTunePreset.values())
          .filter(ph.kanta.reborn.core.KtvAutoTunePreset::enabled)
          .toArray(ph.kanta.reborn.core.KtvAutoTunePreset[]::new);
  private final Button[] autoTuneButtons = new Button[AUTO_TUNE.length];
  private Button autoTuneToggle;
  private SeekBar autoTuneStrength;
  private TextView autoTuneStatus, autoTuneStrengthLabel, autoTuneHint;
  private Button vocalSaveToggle, vocalExport, vocalDelete;
  private TextView vocalStatus;
  private float inputLevel;
  private int lastActiveBars = -1;
  private String selectedMode;

  public KantaMicVoiceScreen(Context context, Listener listener) {
    this(context, listener, false);
  }

  public KantaMicVoiceScreen(Context context, Listener listener, boolean menuSurface) {
    super(context);
    this.context = context;
    this.density = context.getResources().getDisplayMetrics().density;
    this.listener = listener;
    this.menuSurface = menuSurface;
    setOrientation(VERTICAL);
    if (!menuSurface) setBackgroundColor(KantaTheme.BG_MAIN);
    build(menuSurface);
  }

  private void build(boolean menuSurface) {
    toggleOnBackground = R.drawable.kanta_toggle_on;
    Runnable onBack = () -> { if (listener != null) listener.onBack(); };
    String title = context.getString(R.string.menu_voice_scoring);
    if (menuSurface) {
      addView(MenuSurface.header(context, title, context.getString(R.string.menu_back),
          "kanta.screen.mic-voice.back", onBack));
    } else {
      addView(new ph.kanta.reborn.ui.components.KantaScreenHeader(
          context, title, context.getString(R.string.menu_back), "kanta.screen.mic-voice.back", v -> onBack.run()));
    }

    android.widget.ScrollView scroll = new android.widget.ScrollView(context);
    scroll.setFillViewport(false);
    content = new LinearLayout(context);
    content.setOrientation(VERTICAL);
    content.setPadding(dp(16), dp(4), dp(16), dp(24));
    scroll.addView(content);
    addView(scroll, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1));

    // Keep the fixed header and scroll child: the host app attaches Advanced controls here.
    LinearLayout navigation = new LinearLayout(context);
    navigation.setOrientation(VERTICAL);
    for (int row = 0; row < 3; row++) {
      LinearLayout line = new LinearLayout(context);
      for (int column = 0; column < 2; column++) {
        int index = row * 2 + column;
        if (index >= SECTION_NAMES.length) continue;
        Button button = actionButton(SECTION_NAMES[index]);
        button.setTag("kanta.voice.section." + SECTION_NAMES[index].toLowerCase(java.util.Locale.ROOT));
        if (SECTION_ICONS[index] != 0) MenuSurface.setLeadingIcon(button, SECTION_ICONS[index]);
        button.setOnClickListener(v -> showSection(index));
        sectionButtons[index] = button;
        LinearLayout.LayoutParams params = new LayoutParams(0, dp(48), 1);
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        line.addView(button, params);
      }
      navigation.addView(line);
    }
    content.addView(navigation);

    LinearLayout micCard = card();
    LinearLayout micHeader = new LinearLayout(context);
    micHeader.setGravity(Gravity.CENTER_VERTICAL);
    TextView micTitle = sectionTitle("Mic Input", R.drawable.kanta_submenu_mic);
    micHeader.addView(micTitle, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    micToggle = actionButton("Turn on");
    micToggle.setTag("kanta.mic.toggle");
    micToggle.setOnClickListener(v -> { if (listener != null) listener.onMicToggle(); });
    micHeader.addView(micToggle);
    micCard.addView(micHeader);
    micStatus = bodyText("Microphone off");
    micStatus.setTag("kanta.mic.status");
    micCard.addView(micStatus);
    levelLabel = bodyText("Input level · waiting");
    levelLabel.setPadding(0, dp(12), 0, dp(4));
    micCard.addView(levelLabel);
    LinearLayout meter = new LinearLayout(context);
    meter.setGravity(Gravity.CENTER_VERTICAL);
    for (int i = 0; i < 12; i++) {
      TextView bar = new TextView(context);
      bar.setBackground(KantaTheme.backgroundDrawable(KantaTheme.SURFACE_ELEVATED, 3, KantaTheme.BORDER, 1, density));
      LinearLayout.LayoutParams p = new LayoutParams(0, dp(12), 1);
      p.leftMargin = dp(2);
      p.rightMargin = dp(2);
      meter.addView(bar, p);
    }
    meter.setTag("kanta.mic.level-meter");
    levelBars = meter;
    LinearLayout meterRow = new LinearLayout(context);
    meterRow.setGravity(Gravity.CENTER_VERTICAL);
    meterRow.addView(meter, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
    clipIndicator = bodyText("● CLIP");
    clipIndicator.setPadding(dp(8), 0, 0, 0);
    clipIndicator.setTag("kanta.mic.clip");
    clipIndicator.setContentDescription("Microphone not clipping");
    clipIndicator.setVisibility(GONE);
    meterRow.addView(clipIndicator);
    micCard.addView(meterRow);
    inputRoute = bodyText("Selected: Automatic");
    inputRoute.setTag("kanta.mic.input-route");
    micCard.addView(inputRoute);
    Button chooseInput = actionButton("Choose microphone");
    chooseInput.setTag("kanta.mic.input-device");
    chooseInput.setOnClickListener(v -> { if (listener != null) listener.onInputDevicePicker(); });
    micCard.addView(chooseInput);
    inputGainLabel = bodyText("Input gain · 0 dB");
    micCard.addView(inputGainLabel);
    inputGainSlider = inputSlider("kanta.mic.input-gain", "Microphone input gain, minus 12 to plus 18 decibels", 30);
    inputGainSlider.setProgress(12);
    inputGainSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onStartTrackingTouch(SeekBar bar) {}
      @Override public void onStopTrackingTouch(SeekBar bar) {}
      @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
        if (user && listener != null) listener.onInputGainChanged(value - 12);
      }
    });
    micCard.addView(inputGainSlider);
    inputGateLabel = bodyText("Noise gate · Off");
    micCard.addView(inputGateLabel);
    inputGateSlider = inputSlider("kanta.mic.input-gate", "Monitor noise gate, off or minus 60 to minus 20 decibels", 41);
    inputGateSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onStartTrackingTouch(SeekBar bar) {}
      @Override public void onStopTrackingTouch(SeekBar bar) {}
      @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
        if (user && listener != null) listener.onInputGateChanged(value == 0 ? -80 : value - 61);
      }
    });
    micCard.addView(inputGateSlider);
    TextView inputNote = bodyText("Choose Automatic or a connected microphone. Changing input stops "
        + "voice playback; turn the microphone on again to check the route. Android may not honor "
        + "every input, including Bluetooth. Gain affects input and scoring; the noise gate only "
        + "quiets monitored voice between phrases. If CLIP lights up, lower gain or move away "
        + "from the mic. Nothing is saved or uploaded.");
    inputNote.setTextSize(12);
    micCard.addView(inputNote);
    addSection(0, micCard);

    LinearLayout monitorCard = card();
    TextView monitorTitle = sectionTitle("Hear My Voice", R.drawable.kanta_submenu_waveform);
    monitorCard.addView(monitorTitle);
    monitorStatus = bodyText("Voice playback is off");
    monitorStatus.setTag("kanta.monitor.status");
    monitorStatus.setPadding(0, dp(6), 0, dp(8));
    monitorCard.addView(monitorStatus);
    monitorToggle = actionButton("Choose output");
    if (menuSurface) MenuSurface.setLeadingIcon(monitorToggle, R.drawable.kanta_submenu_headphones);
    monitorToggle.setTag("kanta.monitor.toggle");
    monitorToggle.setOnClickListener(v -> { if (listener != null) listener.onMonitorToggle(); });
    monitorCard.addView(monitorToggle);
    // The gain is a rotary knob, not a bare slider line: the value sits at the
    // knob's centre and the lit arc shows the level at a glance. It is still a
    // SeekBar underneath, so TalkBack scrubbing and the control contract hold.
    gainSlider = new VoiceDial(context);
    gainSlider.setTag("kanta.monitor.gain");
    gainSlider.setCaption("Voice output level");
    gainSlider.setContentDescription("Voice output level, percent");
    gainSlider.setMax(35);
    gainSlider.setProgress(10);
    gainSlider.setReadout("10%");
    gainSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onStartTrackingTouch(SeekBar seekBar) {}
      @Override public void onStopTrackingTouch(SeekBar seekBar) {}
      @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        if (fromUser && listener != null) {
          gainSlider.setReadout(gainSlider.getContext().getString(ph.kanta.reborn.R.string.gain_percent, progress));
          listener.onMonitorGainChanged(progress / 100f);
        }
      }
    });
    LinearLayout.LayoutParams dialParams = new LinearLayout.LayoutParams(dp(220), dp(220));
    dialParams.gravity = Gravity.CENTER;
    monitorCard.addView(gainSlider, dialParams);
    TextView monitorNote = bodyText(
        "Connect wired headphones, USB headphones, or headphones plugged into an audio "
            + "interface. Wear them and start at a low volume. Do not connect speakers to the "
            + "interface or line output. If you do not hear yourself, speak while checking the "
            + "input meter, then check both volume controls and choose the output again. "
            + "Bluetooth headsets may work between songs on Android 12 or later, with "
            + "call-like sound and a delay. Use wired or USB headphones to hear yourself "
            + "during songs. Phone and Bluetooth speakers are not supported.");
    monitorNote.setTextSize(12);
    monitorCard.addView(monitorNote);
    addSection(1, monitorCard);

    LinearLayout effectsCard = card();
    effectsCard.addView(sectionTitle("Voice Effects", R.drawable.kanta_submenu_waveform));
    effectsCard.addView(bodyText("Choose a sound for headphone voice playback. This does not change song scoring."));
    effectStatus = bodyText("Choose an effect. Voice playback is off.");
    effectStatus.setTag("kanta.monitor.effect-status");
    effectsCard.addView(effectStatus);
    // Ten engine presets; keep their unique names and selection identity.
    LinearLayout modes = null;
    for (int i = 0; i < MODES.length; i++) {
      if (i % 2 == 0) {
        modes = new LinearLayout(context);
        modes.setGravity(Gravity.CENTER_VERTICAL);
        effectsCard.addView(modes);
      }
      final String name = MODES[i].label();
      Button chip = actionButton(name);
      chip.setTextSize(12);
      chip.setContentDescription(name + " voice effect. " + effectDescription(MODES[i]));
      chip.setTag(
          "kanta.monitor.mode."
              + name.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
      chip.setOnClickListener(v -> {
        if (listener != null) listener.onMonitorModeSelected(name);
      });
      modeButtons[i] = chip;
      LinearLayout.LayoutParams p = new LayoutParams(0, dp(56), 1);
      p.leftMargin = dp(3);
      p.rightMargin = dp(3);
      modes.addView(chip, p);
    }
    autoTuneToggle = actionButton("Turn on AI Auto-Tune");
    autoTuneToggle.setTag("kanta.autotune.toggle");
    autoTuneToggle.setOnClickListener(v -> {
      if (listener != null) listener.onAutoTuneToggle();
    });
    effectsCard.addView(sectionTitle("AI Auto-Tune", R.drawable.kanta_submenu_waveform));
    effectsCard.addView(bodyText(
        "Locks your voice to the song's melody when a MIDI song plays, or to the nearest"
            + " note otherwise. It still leaves subtle vibrato and note attacks natural. This"
            + " changes headphone voice playback only; scoring and saved data are untouched."));
    effectsCard.addView(autoTuneToggle);
    autoTuneHint = bodyText("Use wired headphones for zero-echo live monitoring.");
    autoTuneHint.setTextSize(12);
    autoTuneHint.setVisibility(GONE);
    effectsCard.addView(autoTuneHint);
    autoTuneStatus = bodyText("AI Auto-Tune is off.");
    autoTuneStatus.setTag("kanta.autotune.status");
    autoTuneStatus.setPadding(0, dp(6), 0, dp(6));
    effectsCard.addView(autoTuneStatus);
    LinearLayout presets = null;
    for (int i = 0; i < AUTO_TUNE.length; i++) {
      if (i % 2 == 0) {
        presets = new LinearLayout(context);
        presets.setGravity(Gravity.CENTER_VERTICAL);
        effectsCard.addView(presets);
      }
      final String label = AUTO_TUNE[i].label();
      Button chip = actionButton(label);
      chip.setTextSize(12);
      chip.setContentDescription(label + " AI Auto-Tune preset");
      chip.setTag("kanta.autotune.preset."
          + label.toLowerCase(java.util.Locale.ROOT).replace(' ', '-'));
      chip.setOnClickListener(v -> {
        if (listener != null) listener.onAutoTunePreset(label);
      });
      autoTuneButtons[i] = chip;
      LinearLayout.LayoutParams chipParams = new LayoutParams(0, dp(52), 1);
      chipParams.setMargins(dp(3), dp(3), dp(3), dp(3));
      presets.addView(chip, chipParams);
    }
    autoTuneStrengthLabel = bodyText("Correction strength · 100%");
    autoTuneStrengthLabel.setPadding(0, dp(8), 0, 0);
    effectsCard.addView(autoTuneStrengthLabel);
    autoTuneStrength = inputSlider(
        "kanta.autotune.strength", "AI Auto-Tune correction strength, percent", 100);
    autoTuneStrength.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      @Override public void onStartTrackingTouch(SeekBar seekBar) {}
      @Override public void onStopTrackingTouch(SeekBar seekBar) {}
      @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        if (!fromUser || listener == null) return;
        autoTuneStrengthLabel.setText(
            context.getString(R.string.autotune_strength, progress));
        listener.onAutoTuneStrength(progress / 100f);
      }
    });
    effectsCard.addView(autoTuneStrength);
    vocalSaveToggle = actionButton("Turn on vocal saving");
    vocalSaveToggle.setTag("kanta.vocal.save.toggle");
    vocalSaveToggle.setOnClickListener(v -> {
      if (listener != null) listener.onVocalSaveToggle();
    });
    effectsCard.addView(sectionTitle("Save my vocal", R.drawable.kanta_submenu_mic));
    effectsCard.addView(bodyText(
        "Records the voice you sing into your headphones — the raw voice and the voice with"
            + " the selected preset — while monitoring is on. Nothing is saved until you choose"
            + " “Save to Files”, and nothing is ever uploaded. Delete clips any time."));
    effectsCard.addView(vocalSaveToggle);
    vocalStatus = bodyText("Vocal saving is off.");
    vocalStatus.setTag("kanta.vocal.status");
    vocalStatus.setPadding(0, dp(6), 0, 0);
    effectsCard.addView(vocalStatus);
    LinearLayout vocalRow = new LinearLayout(context);
    vocalExport = actionButton("Save to Files…");
    vocalExport.setTag("kanta.vocal.export");
    vocalExport.setOnClickListener(v -> {
      if (listener != null) listener.onVocalExport();
    });
    vocalDelete = actionButton("Delete saved");
    vocalDelete.setTag("kanta.vocal.delete");
    vocalDelete.setOnClickListener(v -> {
      if (listener != null) listener.onVocalDelete();
    });
    vocalRow.addView(vocalExport, new LayoutParams(0, dp(52), 1));
    vocalRow.addView(vocalDelete, new LayoutParams(0, dp(52), 1));
    effectsCard.addView(vocalRow);
    addSection(2, effectsCard);

    LinearLayout scoringCard = card();
    TextView scoringTitle = sectionTitle("Song Scoring", R.drawable.kanta_submenu_score);
    scoringCard.addView(scoringTitle);
    scoreStatus = bodyText("Song scoring is off");
    scoreStatus.setTag("kanta.score.status");
    scoreStatus.setPadding(0, dp(8), 0, dp(8));
    scoringCard.addView(scoreStatus);
    scoringToggle = actionButton("Enable song scoring");
    if (menuSurface) MenuSurface.setLeadingIcon(scoringToggle, R.drawable.kanta_submenu_score);
    scoringToggle.setTag("kanta.score.toggle");
    scoringToggle.setOnClickListener(v -> {
      if (listener != null) listener.onScoringToggle(!scoringEnabled);
    });
    scoringCard.addView(scoringToggle);
    TextView note = bodyText("Built-in result sets are shown below. Customize each band with your own text, image and sound; empty fields keep the built-in preset.");
    note.setTextSize(12);
    scoringCard.addView(note);
    ph.kanta.reborn.core.score.ScoreResultTier[] tiers = ph.kanta.reborn.core.score.ScoreResultTier.values();
    for (ph.kanta.reborn.core.score.ScoreResultTier tier : tiers) {
      String key = tier.name();
      LinearLayout row = new LinearLayout(context);
      row.setOrientation(VERTICAL);
      TextView builtIn = bodyText(tier.minimum() + "+  " + tier.label());
      builtIn.setTag("kanta.score.preset." + key);
      row.addView(builtIn);
      Button text = actionButton("Custom text… (built-in: " + tier.label() + ")");
      text.setTag("kanta.score.preset." + key + ".text");
      text.setOnClickListener(v -> { if (listener != null) listener.onScorePresetText(key, ""); });
      row.addView(text);
      Button image = actionButton("Choose image");
      image.setTag("kanta.score.preset." + key + ".image");
      image.setOnClickListener(v -> { if (listener != null) listener.onScorePresetImage(key); });
      row.addView(image);
      Button sound = actionButton("Choose sound");
      sound.setTag("kanta.score.preset." + key + ".sound");
      sound.setOnClickListener(v -> { if (listener != null) listener.onScorePresetSound(key); });
      row.addView(sound);
      Button reset = actionButton("Use built-in preset");
      reset.setOnClickListener(v -> { if (listener != null) listener.onScorePresetReset(key); });
      row.addView(reset);
      scoringCard.addView(row);
    }
    addSection(3, scoringCard);
    showSection(0);
  }

  private String effectDescription(ph.kanta.reborn.core.VocalMonitorEffects.Mode mode) {
    switch (mode) {
      case DRY: return "No added effect";
      case SMALL_ROOM: return "Subtle small-room reverb";
      case ROOM: return "Room reverb";
      case STUDIO: return "Studio ambience";
      case CONCERT_HALL: return "Large hall reverb";
      case HALL: return "Hall reverb";
      case CATHEDRAL: return "Long room reverb";
      case PLATE_REVERB: return "Plate reverb";
      case SLAP_ECHO: return "Short repeating echo";
      case WARM_TAPE: return "Warm tape sound";
      default: return "Voice effect";
    }
  }

  private void addSection(int index, LinearLayout section) {
    sections[index] = section;
    addViewCard(content, section);
  }

  private void showSection(int index) {
    selectedSection = index;
    for (int i = 0; i < sections.length; i++) {
      if (sections[i] != null) sections[i].setVisibility(i == index ? VISIBLE : GONE);
      sectionButtons[i].setSelected(i == index);
      sectionButtons[i].setContentDescription(SECTION_NAMES[i] + (i == index ? ", selected" : ", open section"));
    }
    ((android.widget.ScrollView) getChildAt(1)).smoothScrollTo(0, 0);
  }

  /** Adds host-owned controls to the real Advanced tab, preserving one-section visibility. */
  public LinearLayout advancedSection() {
    if (sections[4] == null) {
      LinearLayout advanced = card();
      advanced.addView(sectionTitle("Advanced voice settings", R.drawable.kanta_submenu_mic));
      addSection(4, advanced);
    }
    return sections[4];
  }

  private TextView sectionTitle(String title, int icon) {
    return menuSurface ? MenuSurface.heading(context, title, 16, icon)
        : KantaTheme.titleText(context, title, 16);
  }

  private LinearLayout card() {
    LinearLayout card = new LinearLayout(context);
    card.setOrientation(VERTICAL);
    card.setPadding(dp(16), dp(14), dp(16), dp(14));
    card.setBackground(KantaTheme.backgroundDrawable(KantaTheme.SURFACE_ELEVATED, 16, KantaTheme.BORDER, 1, density));
    return card;
  }

  private void addViewCard(LinearLayout parent, LinearLayout card) {
    LayoutParams p = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    p.bottomMargin = dp(12);
    parent.addView(card, p);
  }

  private Button actionButton(String label) {
    Button button = new Button(context);
    button.setText(label);
    button.setAllCaps(false);
    button.setTextSize(13);
    button.setTypeface(null, Typeface.BOLD);
    button.setTextColor(KantaTheme.TEXT_PRIMARY);
    button.setBackgroundResource(R.drawable.kanta_button_secondary);
    button.setMinHeight(dp(48));
    if (menuSurface) MenuSurface.actionStyle(button, false);
    return button;
  }

  private TextView bodyText(String value) {
    TextView view = new TextView(context);
    view.setText(value);
    view.setTextSize(13);
    view.setTextColor(KantaTheme.TEXT_SECONDARY);
    view.setLineSpacing(dp(2), 1f);
    return view;
  }

  private SeekBar inputSlider(String tag, String description, int maximum) {
    SeekBar slider = KantaTheme.adjustmentSlider(context);
    slider.setTag(tag);
    slider.setContentDescription(description);
    slider.setProgressDrawable(context.getDrawable(R.drawable.kanta_chunky_slider_track));
    slider.setThumb(context.getDrawable(R.drawable.kanta_chunky_slider_thumb));
    slider.setMinimumHeight(dp(56));
    slider.setMax(maximum);
    slider.setKeyProgressIncrement(1);
    return slider;
  }

  public void setInputControls(int gainDb, int gateDb, String route, boolean clipping) {
    if (!String.valueOf(inputRoute.getText()).equals(route)) inputRoute.setText(route);
    String gainText = "Input gain · " + (gainDb > 0 ? "+" : "") + gainDb + " dB";
    String gateText = "Noise gate · " + (gateDb == -80 ? "Off" : gateDb + " dB");
    if (!String.valueOf(inputGainLabel.getText()).equals(gainText)) inputGainLabel.setText(gainText);
    if (!String.valueOf(inputGateLabel.getText()).equals(gateText)) inputGateLabel.setText(gateText);
    if (!inputGainSlider.isPressed()) inputGainSlider.setProgress(gainDb + 12);
    if (!inputGateSlider.isPressed()) inputGateSlider.setProgress(gateDb == -80 ? 0 : gateDb + 61);
    clipIndicator.setVisibility(clipping && capturingInput ? VISIBLE : GONE);
    if (clipLit != clipping) {
      clipLit = clipping;
      clipIndicator.setTextColor(clipping ? 0xFFFF5252 : KantaTheme.TEXT_SECONDARY);
      clipIndicator.setContentDescription(clipping
          ? "Microphone clipping. Lower input gain or move away from the microphone."
          : "Microphone not clipping");
    }
  }

  private int dp(int value) { return (int) (value * density); }

  public void setMicrophoneState(boolean enabled, boolean capturing, boolean permissionPending,
      String notice) {
    String status = permissionPending ? "Waiting for microphone permission…"
        : capturing ? "Microphone input active" : enabled ? "Starting microphone…"
        : notice != null ? notice : "Microphone off";
    if (!String.valueOf(micStatus.getText()).equals(status)) micStatus.setText(status);
    String toggle = enabled ? "Turn off" : "Turn on";
    if (!String.valueOf(micToggle.getText()).equals(toggle)) micToggle.setText(toggle);
    setToggleVisual(micToggle, enabled);
    micToggle.setEnabled(!permissionPending);
    capturingInput = capturing;
    if (!capturing) {
      clipIndicator.setVisibility(GONE);
      updateLevelBars(0);
    }
  }

  public void setInputLevel(float rms, String message) {
    inputLevel = capturingInput && Float.isFinite(rms) ? Math.max(0f, Math.min(1f, rms * 8f)) : 0f;
    if (levelLabel != null && !String.valueOf(levelLabel.getText()).equals(message)) {
      levelLabel.setText(message);
    }
    updateLevelBars(Math.round(inputLevel * levelBars.getChildCount()));
  }

  private void updateLevelBars(int active) {
    LinearLayout bars = levelBars;
    if (active == lastActiveBars) return;
    lastActiveBars = active;
    for (int i = 0; i < bars.getChildCount(); i++) {
      TextView bar = (TextView) bars.getChildAt(i);
      int color = i < active ? (i >= 9 ? KantaTheme.WARNING : KantaTheme.SUCCESS) : KantaTheme.SURFACE_ELEVATED;
      bar.setBackground(KantaTheme.backgroundDrawable(color, 3, KantaTheme.BORDER, 1, density));
    }
  }

  public void setMonitorState(boolean starting, boolean enabled, boolean ready, boolean audible,
      float gain, float maxGain, String mode, String notice) {
    String status = starting ? "Starting the microphone for voice playback…"
        : audible ? "Voice playback is on"
        : enabled && !ready ? "Checking your headphones. Voice playback is muted."
        : enabled && gain == 0 ? "Voice volume is at 0%. Turn it up slowly."
        : enabled ? "Headphones connected. Waiting for microphone sound…"
        : notice != null ? notice : "Voice playback is off";
    if (!String.valueOf(monitorStatus.getText()).equals(status)) monitorStatus.setText(status);
    String toggle = starting ? "Cancel setup" : enabled ? "Turn off voice playback" : "Choose output";
    if (!String.valueOf(monitorToggle.getText()).equals(toggle)) monitorToggle.setText(toggle);
    setToggleVisual(monitorToggle, enabled && ready && audible);
    int progress = Math.round(Math.max(0f, Math.min(maxGain, gain)) * 100);
    if (gainSlider != null) {
      int ceiling = Math.round(maxGain * 100);
      if (gainSlider.getMax() != ceiling) gainSlider.setMax(ceiling);
      if (!gainSlider.isPressed() && gainSlider.getProgress() != progress) gainSlider.setProgress(progress);
      gainSlider.setReadout(progress + "%");
      gainSlider.setContentDescription("Voice output level, " + progress + " percent");
    }
    monitorReady = enabled && ready && audible;
    selectMode(mode);
    String effectMessage;
    if (mode == null) {
      effectMessage = enabled ? "No voice effect is selected." : "Choose an effect. Voice playback is off.";
    } else if (monitorReady) {
      effectMessage = "Voice playback is on · " + mode.replace('_', ' ');
    } else {
      effectMessage = "Effect selected; voice playback is not audible. Check Hear My Voice.";
    }
    effectStatus.setText(effectMessage);
  }

  private void selectMode(String mode) {
    String selected = mode == null ? "DRY" : mode.toUpperCase(java.util.Locale.ROOT);
    if (selected.equals(selectedMode)) return;
    selectedMode = selected;
    for (int i = 0; i < modeButtons.length; i++) {
      if (modeButtons[i] == null) continue;
      boolean active = MODES[i].name().equals(selected);
      modeButtons[i].setSelected(active);
      modeButtons[i].setContentDescription(MODES[i].label() + " voice effect, "
          + (active ? "selected" : "not selected") + ". " + effectDescription(MODES[i]));
      if (menuSurface) continue;
      modeButtons[i].setTextColor(active ? KantaTheme.PRIMARY_CYAN : KantaTheme.TEXT_SECONDARY);
      modeButtons[i].setBackground(KantaTheme.backgroundDrawable(
          active ? KantaTheme.SURFACE_ELEVATED : KantaTheme.SURFACE, 10,
          active ? KantaTheme.PRIMARY_CYAN : KantaTheme.BORDER, active ? 2 : 1, density));
    }
  }

  /** Keeps the AI Auto-Tune toggle, preset chips, strength and status on the live state. */
  public void setAutoTuneState(boolean enabled, boolean available, String presetLabel,
      float strength) {
    if (autoTuneToggle == null) return;
    autoTuneToggle.setText(enabled ? "Turn off AI Auto-Tune" : "Turn on AI Auto-Tune");
    autoTuneToggle.setEnabled(available);
    setToggleVisual(autoTuneToggle, enabled);
    autoTuneHint.setVisibility(enabled ? VISIBLE : GONE);
    for (int i = 0; i < autoTuneButtons.length; i++) {
      boolean active = enabled && AUTO_TUNE[i].label().equals(presetLabel);
      autoTuneButtons[i].setSelected(active);
      autoTuneButtons[i].setContentDescription(AUTO_TUNE[i].label() + " AI Auto-Tune preset, "
          + (active ? "selected" : "not selected"));
      autoTuneButtons[i].setTextColor(active ? KantaTheme.PRIMARY_CYAN : KantaTheme.TEXT_PRIMARY);
    }
    int percent = Math.round(Math.max(0f, Math.min(1f, strength)) * 100);
    if (!autoTuneStrength.isPressed() && autoTuneStrength.getProgress() != percent)
      autoTuneStrength.setProgress(percent);
    autoTuneStrengthLabel.setText(context.getString(R.string.autotune_strength, percent));
    String status = enabled && presetLabel != null && !presetLabel.isEmpty()
        ? presetLabel + " is on"
        : "AI Auto-Tune is off. Turn it on after voice playback is audible.";
    if (!String.valueOf(autoTuneStatus.getText()).equals(status)) autoTuneStatus.setText(status);
  }

  /** Keeps the vocal-saving toggle, status and save/delete actions on the live capture state. */
  public void setVocalState(int captureState) {
    if (vocalSaveToggle == null) return;
    boolean armed = captureState == ph.kanta.reborn.core.VocalCapture.ARMED
        || captureState == ph.kanta.reborn.core.VocalCapture.RECORDING;
    vocalSaveToggle.setText(armed ? "Turn off vocal saving" : "Turn on vocal saving");
    setToggleVisual(vocalSaveToggle, armed);
    String status = captureState == ph.kanta.reborn.core.VocalCapture.ARMED
        ? "Vocal saving is armed — it records when you sing."
        : captureState == ph.kanta.reborn.core.VocalCapture.RECORDING
            ? "Recording your voice…"
            : captureState == ph.kanta.reborn.core.VocalCapture.ENDING
                ? "Voice captured — save it to Files or delete it."
                : captureState == ph.kanta.reborn.core.VocalCapture.SAVED
                    ? "Your last clip was saved to Files."
                    : "Vocal saving is off.";
    if (!String.valueOf(vocalStatus.getText()).equals(status)) vocalStatus.setText(status);
  }

  public void setScoreState(boolean enabled, String message) {
    if (scoreStatus == null) return;
    scoringEnabled = enabled;
    String status = message == null ? "Scoring status unavailable" : message;
    if (!String.valueOf(scoreStatus.getText()).equals(status)) scoreStatus.setText(status);
    String toggle = enabled ? "Turn off song scoring" : "Enable song scoring";
    if (!String.valueOf(scoringToggle.getText()).equals(toggle)) scoringToggle.setText(toggle);
    setToggleVisual(scoringToggle, enabled);
  }

  /** Active capture/monitor/scoring is a clearly lit state, not just a changed verb. */
  private void setToggleVisual(Button button, boolean enabled) {
    if (button == null) return;
    if (enabled) {
      button.setBackgroundResource(toggleOnBackground);
      button.setTextColor(0xFF052717);
    } else {
      button.setBackgroundResource(R.drawable.kanta_button_secondary);
      if (menuSurface) MenuSurface.actionStyle(button, false);
      else button.setTextColor(KantaTheme.TEXT_PRIMARY);
    }
  }
}
