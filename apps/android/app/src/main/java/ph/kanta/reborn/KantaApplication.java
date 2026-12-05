package ph.kanta.reborn;

import android.app.Application;

public final class KantaApplication extends Application {
  SessionController session;
  AutomaticDiagnostics automaticDiagnostics;

  @Override
  public void onCreate() {
    super.onCreate();
    if (!getPackageName().equals(getProcessNameCompat())) return;
    automaticDiagnostics = new AutomaticDiagnostics(this);
    DiagnosticEvents diagnostics = new DiagnosticEvents(this);
    diagnostics.installCrashCapture(automaticDiagnostics::markCrash);
    session = new SessionController(this, diagnostics);
  }

  private String getProcessNameCompat() {
    if (android.os.Build.VERSION.SDK_INT >= 28) return Application.getProcessName();
    return getPackageName();
  }
}
