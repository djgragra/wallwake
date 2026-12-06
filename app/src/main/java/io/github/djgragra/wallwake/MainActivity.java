package io.github.djgragra.wallwake;

import android.Manifest;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Schermata di impostazioni e controllo: schede per tema (stato, Home Assistant, movimento, kiosk, strumenti). */
public class MainActivity extends Activity {
    private static final int BG = 0xFFF1F3F6;
    private static final int CARD = 0xFFFFFFFF;
    private static final int INK = 0xFF1B2430;
    private static final int MUTED = 0xFF6B7683;
    private static final int ACCENT = 0xFFE8730C;
    private static final int OK = 0xFF2E7D32;
    private static final int BAD = 0xFFC62828;

    private Prefs prefs;
    private EditText etUrl;
    private EditText etHook;
    private EditText etKey;
    private EditText etPort;
    private EditText etWake;
    private EditText etCool;
    private EditText etDash;
    private SeekBar sbSens;
    private TextView tvSens;
    private TextView tvStatus;
    private TextView tvKiosk;
    private Switch swBoot;
    private Switch swMotion;
    private Switch swAlways;
    private Switch swLaunch;
    private Switch swKiosk;
    private RadioButton rbDash;
    private RadioButton rbCompanion;
    private TextView[] chk;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            h.postDelayed(this, 1000);
        }
    };

    /** facoltativo: la preferenza "lang" (es. "en") forza la lingua dell'app, utile per gli screenshot */
    @Override
    protected void attachBaseContext(android.content.Context base) {
        final String lang = base.getSharedPreferences("wallwake", MODE_PRIVATE).getString("lang", "");
        android.util.Log.i("WallWake", "lang override=" + lang);
        if (lang.isEmpty()) {
            super.attachBaseContext(base);
            return;
        }
        final android.content.res.Configuration conf = new android.content.res.Configuration(base.getResources().getConfiguration());
        conf.setLocale(new Locale(lang));
        super.attachBaseContext(base.createConfigurationContext(conf));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);

        final ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        final FrameLayout frame = new FrameLayout(this);
        sv.addView(frame);
        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(8), dp(16), dp(32));
        final int maxW = dp(720);
        final int screenW = getResources().getDisplayMetrics().widthPixels;
        frame.addView(col, new FrameLayout.LayoutParams(Math.min(maxW, screenW),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));

        // ---- intestazione
        String versione = "?";
        try {
            versione = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        final LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(4), dp(16), dp(4), dp(4));
        final ImageView icon = new ImageView(this);
        icon.setImageDrawable(getDrawable(R.mipmap.ic_launcher));
        head.addView(icon, new LinearLayout.LayoutParams(dp(56), dp(56)));
        final LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(14), 0, 0, 0);
        titles.addView(label("WallWake", 26, INK, true));
        titles.addView(label("v" + versione, 13, MUTED, false));
        head.addView(titles);
        col.addView(head);
        if (prefs.haUrl().isEmpty()) {
            final LinearLayout welcome = card(col, getString(R.string.title_welcome));
            welcome.addView(label(getString(R.string.welcome_text), 14, INK, false));
        }

        // ---- stato
        final LinearLayout status = card(col, getString(R.string.title_status));
        chk = new TextView[6];
        for (int i = 0; i < chk.length; i++) {
            chk[i] = label("", 15, INK, false);
            chk[i].setPadding(0, dp(3), 0, dp(3));
            status.addView(chk[i]);
        }
        final LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(12), 0, 0);
        actions.addView(weighted(primary(getString(R.string.btn_save), v -> saveAndStart())));
        actions.addView(weighted(secondary(getString(R.string.btn_open), v -> {
            if (sinSpazi(etUrl).isEmpty()) {
                Toast.makeText(this, R.string.toast_need_url, Toast.LENGTH_LONG).show();
                return;
            }
            saveAndStart();
            startActivity(new Intent(this, DashboardActivity.class));
        })));
        actions.addView(weighted(secondary(getString(R.string.btn_stop),
                v -> startService(new Intent(this, MotionService.class).setAction(MotionService.ACTION_STOP)))));
        status.addView(actions);
        final TextView toggle = label(getString(R.string.details_show), 13, ACCENT, true);
        toggle.setPadding(0, dp(12), 0, dp(4));
        status.addView(toggle);
        tvStatus = label("", 12, MUTED, false);
        tvStatus.setTypeface(Typeface.MONOSPACE);
        tvStatus.setVisibility(View.GONE);
        status.addView(tvStatus);
        toggle.setOnClickListener(v -> {
            final boolean show = tvStatus.getVisibility() != View.VISIBLE;
            tvStatus.setVisibility(show ? View.VISIBLE : View.GONE);
            toggle.setText(show ? R.string.details_hide : R.string.details_show);
        });

        // ---- Home Assistant
        final LinearLayout conn = card(col, getString(R.string.title_conn));
        etUrl = field(conn, getString(R.string.hint_url), prefs.haUrl(), false);
        etHook = field(conn, getString(R.string.hint_hook), prefs.webhookId(), false);
        etKey = field(conn, getString(R.string.hint_key), prefs.key(), false);
        etPort = field(conn, getString(R.string.hint_port), String.valueOf(prefs.port()), true);
        final int hidden = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        etHook.setInputType(hidden);
        etKey.setInputType(hidden);
        final Switch reveal = sw(conn, getString(R.string.sw_reveal), false);
        reveal.setOnCheckedChangeListener((b, on) -> {
            final int t = on ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : hidden;
            etHook.setInputType(t);
            etKey.setInputType(t);
        });

        // ---- configurazione di Home Assistant
        final LinearLayout setup = card(col, getString(R.string.title_setup));
        setup.addView(label(getString(R.string.setup_help), 13, MUTED, false));
        setup.addView(tool(getString(R.string.btn_copy_yaml), v -> copyYaml()));
        setup.addView(tool(getString(R.string.btn_share_yaml), v -> shareYaml()));
        setup.addView(tool(getString(R.string.btn_test_ha), v -> {
            final String url = sinSpazi(etUrl).replaceAll("/+$", "");
            if (url.isEmpty()) {
                Toast.makeText(this, R.string.toast_need_url, Toast.LENGTH_LONG).show();
                return;
            }
            HaSetup.testConnection(url, m -> runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()));
        }));
        setup.addView(tool(getString(R.string.btn_test_hook), v -> {
            final String url = sinSpazi(etUrl).replaceAll("/+$", "");
            if (url.isEmpty()) {
                Toast.makeText(this, R.string.toast_need_url, Toast.LENGTH_LONG).show();
                return;
            }
            HaSetup.testWebhook(url, sinSpazi(etHook),
                    m -> runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()));
        }));

        // ---- dashboard
        final LinearLayout dash = card(col, getString(R.string.title_dash));
        dash.addView(label(getString(R.string.lbl_viewer), 14, MUTED, false));
        final RadioGroup rg = new RadioGroup(this);
        rbDash = new RadioButton(this);
        rbDash.setText(R.string.rb_dash);
        rbCompanion = new RadioButton(this);
        rbCompanion.setText(R.string.rb_companion);
        rg.addView(rbDash);
        rg.addView(rbCompanion);
        ("companion".equals(prefs.viewer()) ? rbCompanion : rbDash).setChecked(true);
        dash.addView(rg);
        etDash = field(dash, getString(R.string.hint_dash), prefs.dashboardPath(), false);

        // ---- movimento
        final LinearLayout mot = card(col, getString(R.string.title_motion));
        swMotion = sw(mot, getString(R.string.cb_motion), prefs.motionEnabled());
        tvSens = label("", 14, INK, false);
        tvSens.setPadding(0, dp(10), 0, 0);
        mot.addView(tvSens);
        sbSens = new SeekBar(this);
        sbSens.setMax(100);
        sbSens.setProgress(prefs.sensitivity());
        sbSens.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateSensText();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        mot.addView(sbSens);
        updateSensText();
        etWake = field(mot, getString(R.string.hint_wake), String.valueOf(prefs.wakeSec()), true);
        etCool = field(mot, getString(R.string.hint_cool), String.valueOf(prefs.cooldownSec()), true);
        swAlways = sw(mot, getString(R.string.cb_always), prefs.cameraAlways());

        // ---- comportamento
        final LinearLayout beh = card(col, getString(R.string.title_behavior));
        swLaunch = sw(beh, getString(R.string.cb_launch), prefs.launchOnWake());
        swBoot = sw(beh, getString(R.string.cb_boot), prefs.bootStart());

        // ---- kiosk
        final LinearLayout kio = card(col, getString(R.string.title_kiosk));
        tvKiosk = label("", 13, MUTED, false);
        kio.addView(tvKiosk);
        swKiosk = sw(kio, getString(R.string.cb_kiosk), prefs.kioskMode());
        final LinearLayout krow = new LinearLayout(this);
        krow.setOrientation(LinearLayout.HORIZONTAL);
        krow.setPadding(0, dp(10), 0, 0);
        krow.addView(weighted(primary(getString(R.string.btn_kiosk_apply), v -> applyKiosk())));
        krow.addView(weighted(secondary(getString(R.string.btn_reboot), v -> {
            if (!KioskMode.reboot(this)) {
                Toast.makeText(this, R.string.toast_reboot_no_owner, Toast.LENGTH_LONG).show();
            }
        })));
        kio.addView(krow);
        final Button rel = danger(getString(R.string.btn_kiosk_release), v -> {
            if (KioskMode.release(this)) {
                prefs.setKioskMode(false);
                swKiosk.setChecked(false);
                Toast.makeText(this, R.string.toast_kiosk_released, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, R.string.toast_kiosk_no_owner, Toast.LENGTH_LONG).show();
            }
            refresh();
        });
        final LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = dp(8);
        kio.addView(rel, rlp);

        // ---- strumenti
        final LinearLayout tools = card(col, getString(R.string.title_tools));
        tools.addView(tool(getString(R.string.btn_battery), v -> excludeBattery()));
        tools.addView(tool(getString(R.string.btn_admin), v -> {
            final DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
            if (dpm.isAdminActive(new ComponentName(this, AdminReceiver.class))) {
                Toast.makeText(this, getString(R.string.toast_admin_on), Toast.LENGTH_SHORT).show();
                return;
            }
            final Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, new ComponentName(this, AdminReceiver.class));
            i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_expl));
            startActivity(i);
        }));
        tools.addView(tool(getString(R.string.btn_test_wake), v -> {
            Toast.makeText(this, getString(R.string.toast_test_wake), Toast.LENGTH_LONG).show();
            h.postDelayed(() -> startForegroundService(new Intent(this, MotionService.class)
                    .setAction(MotionService.ACTION_WAKE)), 10000);
        }));
        tools.addView(tool(getString(R.string.btn_test_off), v -> startForegroundService(
                new Intent(this, MotionService.class).setAction(MotionService.ACTION_SCREEN_OFF))));
        tools.addView(tool(getString(R.string.btn_launch_ha), v -> {
            final Intent i = getPackageManager().getLaunchIntentForPackage(MotionService.HA_PACKAGE);
            if (i != null) {
                startActivity(i);
            } else {
                Toast.makeText(this, getString(R.string.toast_no_ha), Toast.LENGTH_SHORT).show();
            }
        }));

        setContentView(sv);
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        h.post(tick);
    }

    @Override
    protected void onPause() {
        h.removeCallbacks(tick);
        super.onPause();
    }

    private void saveAndStart() {
        prefs.save(sinSpazi(etUrl).replaceAll("/+$", ""),
                sinSpazi(etHook),
                sinSpazi(etKey),
                toInt(etPort, 8765),
                sbSens.getProgress(),
                toInt(etWake, 60),
                toInt(etCool, 5),
                swBoot.isChecked(),
                swMotion.isChecked(),
                swAlways.isChecked(),
                swLaunch.isChecked(),
                rbCompanion.isChecked() ? "companion" : "dashboard",
                sinSpazi(etDash));
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        }
        startForegroundService(new Intent(this, MotionService.class).setAction(MotionService.ACTION_START));
        Toast.makeText(this, getString(R.string.toast_saved), Toast.LENGTH_SHORT).show();
    }

    private String currentYaml() {
        return HaSetup.yaml(prefs, MotionService.localIp());
    }

    private void copyYaml() {
        saveAndStart();
        final android.content.ClipboardManager cm =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("wallwake.yaml", currentYaml()));
        Toast.makeText(this, R.string.toast_yaml_copied, Toast.LENGTH_LONG).show();
    }

    private void shareYaml() {
        saveAndStart();
        final Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, "wallwake.yaml").putExtra(Intent.EXTRA_TEXT, currentYaml());
        startActivity(Intent.createChooser(send, getString(R.string.btn_share_yaml)));
    }

    private void applyKiosk() {
        final boolean want = swKiosk.isChecked();
        if (want && !KioskMode.isOwner(this)) {
            swKiosk.setChecked(false);
            prefs.setKioskMode(false);
            Toast.makeText(this, R.string.toast_kiosk_no_owner, Toast.LENGTH_LONG).show();
            return;
        }
        prefs.setKioskMode(want);
        KioskMode.apply(this, want);
        if (want) {
            saveAndStart();
        }
        Toast.makeText(this, want ? R.string.toast_kiosk_on : R.string.toast_kiosk_off, Toast.LENGTH_LONG).show();
        refresh();
    }

    private int toInt(EditText e, int def) {
        try {
            return Integer.parseInt(e.getText().toString().trim());
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    private void refresh() {
        final PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        final DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        final boolean admin = dpm.isAdminActive(new ComponentName(this, AdminReceiver.class));
        final boolean batt = pm.isIgnoringBatteryOptimizations(getPackageName());
        final boolean cam = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        tvKiosk.setText(KioskMode.isOwner(this) ? getString(R.string.kiosk_owner_yes) : getString(R.string.kiosk_owner_no));
        setChk(0, cam, getString(R.string.chk_cam_ok), getString(R.string.chk_cam_bad));
        setChk(1, batt, getString(R.string.chk_batt_ok), getString(R.string.chk_batt_bad));
        setChk(2, admin, getString(R.string.chk_admin_ok), getString(R.string.chk_admin_bad));
        setChk(3, Status.running, getString(R.string.chk_svc_ok), getString(R.string.chk_svc_bad));
        setChk(4, Status.camera.startsWith("active") || Status.camera.startsWith("paused"),
                "Camera: " + Status.camera, "Camera: " + Status.camera);
        setChk(5, prefs.serviceWanted() && prefs.bootStart(), getString(R.string.chk_boot_ok),
                getString(R.string.chk_boot_bad));
        final String ultimo = Status.lastMotion == 0 ? "never"
                : new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(Status.lastMotion));
        tvStatus.setText("Service: " + (Status.running ? "running" : "stopped")
                + "\nCamera: " + Status.camera
                + "\nMotion score: " + String.format(Locale.US, "%.3f", Status.lastScore)
                + " (triggers above " + String.format(Locale.US, "%.3f",
                MotionDetector.minScoreForSensitivity(sbSens.getProgress())) + ")"
                + "\nFrames analysed: " + Status.frames
                + "\nCamera light: " + Math.round(Status.luce) + " of 255 (cell threshold "
                + String.format(Locale.US, "%.1f", Status.sogliaCella) + ")"
                + "\nLast motion: " + ultimo
                + "\nCommand server: " + Status.serverInfo
                + "\nDashboard (" + prefs.viewer() + "): " + Status.page + ", page loads " + Status.pageLoads
                + "\nLast webhook: " + Status.lastWebhook);
    }

    private void setChk(int i, boolean ok, String okText, String badText) {
        chk[i].setText("●  " + (ok ? okText : badText));
        chk[i].setTextColor(ok ? OK : BAD);
    }

    /** richiesta di esclusione dal risparmio batteria, con ripiego per le ROM che non mostrano la finestra */
    private void excludeBattery() {
        final PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        final String pkg = getPackageName();
        if (pm.isIgnoringBatteryOptimizations(pkg)) {
            Toast.makeText(this, getString(R.string.toast_batt_done), Toast.LENGTH_SHORT).show();
            return;
        }
        final Intent ask = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + pkg));
        if (ask.resolveActivity(getPackageManager()) != null) {
            try {
                startActivity(ask);
                return;
            } catch (Exception ignored) {
            }
        }
        final Intent list = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
        if (list.resolveActivity(getPackageManager()) != null) {
            Toast.makeText(this, getString(R.string.toast_batt_pick), Toast.LENGTH_LONG).show();
            startActivity(list);
            return;
        }
        Toast.makeText(this, getString(R.string.toast_batt_manual), Toast.LENGTH_LONG).show();
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
    }

    private void updateSensText() {
        tvSens.setText("Sensitivity: " + sbSens.getProgress() + " (higher = triggers on smaller movements)");
    }

    // ------------------------------------------------------------------ piccoli attrezzi di interfaccia

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    /** URL, id, chiavi e percorsi non hanno mai spazi: la tastiera ne inserisce a volte uno per sbaglio */
    private static String sinSpazi(EditText e) {
        return e.getText().toString().replaceAll("\\s+", "");
    }

    private TextView label(String s, int sp, int color, boolean bold) {
        final TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(Typeface.DEFAULT_BOLD);
        }
        return t;
    }

    private GradientDrawable round(int fill, int radiusDp) {
        final GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** scheda bianca con titolo colore accento */
    private LinearLayout card(LinearLayout parent, String title) {
        final LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(round(CARD, 14));
        c.setElevation(dp(2));
        c.setPadding(dp(18), dp(14), dp(18), dp(16));
        final TextView t = label(title.toUpperCase(Locale.getDefault()), 12, ACCENT, true);
        t.setLetterSpacing(0.08f);
        t.setPadding(0, 0, 0, dp(8));
        c.addView(t);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        parent.addView(c, lp);
        return c;
    }

    private EditText field(LinearLayout parent, String hint, String value, boolean number) {
        final TextView l = label(hint, 12, MUTED, false);
        l.setPadding(0, dp(10), 0, 0);
        parent.addView(l);
        final EditText e = new EditText(this);
        e.setText(value);
        e.setTextSize(16);
        e.setTextColor(INK);
        e.setSingleLine(true);
        e.setInputType(number ? InputType.TYPE_CLASS_NUMBER
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        parent.addView(e);
        return e;
    }

    private Switch sw(LinearLayout parent, String text, boolean on) {
        final Switch s = new Switch(this);
        s.setText(text);
        s.setTextSize(15);
        s.setTextColor(INK);
        s.setChecked(on);
        s.setPadding(0, dp(10), 0, dp(10));
        parent.addView(s, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return s;
    }

    private Button styled(String text, int fill, int ink, View.OnClickListener l) {
        final Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(ink);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(round(fill, 10));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(44));
        b.setOnClickListener(l);
        return b;
    }

    private Button primary(String text, View.OnClickListener l) {
        return styled(text, ACCENT, Color.WHITE, l);
    }

    private Button secondary(String text, View.OnClickListener l) {
        return styled(text, 0xFFE9EDF2, INK, l);
    }

    private Button danger(String text, View.OnClickListener l) {
        return styled(text, 0xFFFBE9E9, BAD, l);
    }

    private View tool(String text, View.OnClickListener l) {
        final Button b = secondary(text, l);
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private View weighted(View b) {
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.rightMargin = dp(6);
        lp.leftMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }
}
