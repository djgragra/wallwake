package io.github.djgragra.wallwake;

import android.Manifest;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Schermata di configurazione e controllo (serve una volta sola per impostare e provare). */
public class MainActivity extends Activity {
    private Prefs prefs;
    private EditText etUrl;
    private EditText etHook;
    private EditText etKey;
    private EditText etPort;
    private EditText etWake;
    private EditText etCool;
    private SeekBar sbSens;
    private TextView tvSens;
    private TextView tvStatus;
    private CheckBox cbBoot;
    private CheckBox cbMotion;
    private CheckBox cbAlways;
    private CheckBox cbLaunch;
    private EditText etDash;
    private TextView tvKiosk;
    private CheckBox cbKiosk;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);

        final ScrollView sv = new ScrollView(this);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(16), dp(24), dp(24));
        sv.addView(root);

        String versione = "?";
        try {
            versione = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        final TextView title = text("WallWake " + versione, 26);
        root.addView(title);
        // lista di controllo: verde = a posto, rosso = da sistemare
        chk = new TextView[6];
        for (int i = 0; i < chk.length; i++) {
            chk[i] = text("", 17);
            root.addView(chk[i]);
        }
        tvStatus = text("", 14);
        root.addView(tvStatus);

        etUrl = field(root, getString(R.string.hint_url), prefs.haUrl(), false);
        etHook = field(root, getString(R.string.hint_hook), prefs.webhookId(), false);
        etKey = field(root, getString(R.string.hint_key), prefs.key(), false);
        etPort = field(root, getString(R.string.hint_port), String.valueOf(prefs.port()), true);
        etWake = field(root, getString(R.string.hint_wake), String.valueOf(prefs.wakeSec()), true);
        etCool = field(root, getString(R.string.hint_cool), String.valueOf(prefs.cooldownSec()), true);

        tvSens = text("", 15);
        root.addView(tvSens);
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
        root.addView(sbSens);
        updateSensText();

        cbMotion = new CheckBox(this);
        cbMotion.setText(getString(R.string.cb_motion));
        cbMotion.setChecked(prefs.motionEnabled());
        root.addView(cbMotion);
        cbAlways = new CheckBox(this);
        cbAlways.setText(getString(R.string.cb_always));
        cbAlways.setChecked(prefs.cameraAlways());
        root.addView(cbAlways);
        cbLaunch = new CheckBox(this);
        cbLaunch.setText(getString(R.string.cb_launch));
        cbLaunch.setChecked(prefs.launchOnWake());
        root.addView(cbLaunch);
        cbBoot = new CheckBox(this);
        cbBoot.setText(getString(R.string.cb_boot));
        cbBoot.setChecked(prefs.bootStart());
        root.addView(cbBoot);

        root.addView(text(getString(R.string.lbl_viewer), 15));
        final RadioGroup rg = new RadioGroup(this);
        rbDash = new RadioButton(this);
        rbDash.setText(getString(R.string.rb_dash));
        rbCompanion = new RadioButton(this);
        rbCompanion.setText(getString(R.string.rb_companion));
        rg.addView(rbDash);
        rg.addView(rbCompanion);
        (("companion".equals(prefs.viewer())) ? rbCompanion : rbDash).setChecked(true);
        root.addView(rg);
        etDash = field(root, getString(R.string.hint_dash), prefs.dashboardPath(), false);

        button(root, getString(R.string.btn_save), v -> saveAndStart());
        button(root, getString(R.string.btn_open), v -> {
            saveAndStart();
            startActivity(new Intent(this, DashboardActivity.class));
        });
        button(root, getString(R.string.btn_stop), v -> startService(new Intent(this, MotionService.class)
                .setAction(MotionService.ACTION_STOP)));
        button(root, getString(R.string.btn_test_wake), v -> {
            Toast.makeText(this, getString(R.string.toast_test_wake), Toast.LENGTH_LONG).show();
            h.postDelayed(() -> startForegroundService(new Intent(this, MotionService.class)
                    .setAction(MotionService.ACTION_WAKE)), 10000);
        });
        button(root, getString(R.string.btn_launch_ha), v -> {
            final Intent i = getPackageManager().getLaunchIntentForPackage(MotionService.HA_PACKAGE);
            if (i != null) {
                startActivity(i);
            } else {
                Toast.makeText(this, getString(R.string.toast_no_ha), Toast.LENGTH_SHORT).show();
            }
        });
        button(root, getString(R.string.btn_battery), v -> excludeBattery());
        button(root, getString(R.string.btn_admin), v -> {
            final DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
            if (dpm.isAdminActive(new ComponentName(this, AdminReceiver.class))) {
                Toast.makeText(this, getString(R.string.toast_admin_on), Toast.LENGTH_SHORT).show();
                return;
            }
            final Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, new ComponentName(this, AdminReceiver.class));
            i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, getString(R.string.admin_expl));
            startActivity(i);
        });
        button(root, getString(R.string.btn_test_off), v -> startForegroundService(
                new Intent(this, MotionService.class).setAction(MotionService.ACTION_SCREEN_OFF)));

        root.addView(text(getString(R.string.lbl_kiosk), 15));
        tvKiosk = text("", 13);
        root.addView(tvKiosk);
        cbKiosk = new CheckBox(this);
        cbKiosk.setText(getString(R.string.cb_kiosk));
        cbKiosk.setChecked(prefs.kioskMode());
        root.addView(cbKiosk);
        button(root, getString(R.string.btn_kiosk_apply), v -> applyKiosk());
        button(root, getString(R.string.btn_kiosk_release), v -> {
            if (KioskMode.release(this)) {
                prefs.setKioskMode(false);
                cbKiosk.setChecked(false);
                Toast.makeText(this, R.string.toast_kiosk_released, Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, R.string.toast_kiosk_no_owner, Toast.LENGTH_LONG).show();
            }
            refresh();
        });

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
                cbBoot.isChecked(),
                cbMotion.isChecked(),
                cbAlways.isChecked(),
                cbLaunch.isChecked(),
                rbCompanion.isChecked() ? "companion" : "dashboard",
                sinSpazi(etDash));
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        }
        startForegroundService(new Intent(this, MotionService.class).setAction(MotionService.ACTION_START));
        Toast.makeText(this, getString(R.string.toast_saved), Toast.LENGTH_SHORT).show();
    }

    private void applyKiosk() {
        final boolean want = cbKiosk.isChecked();
        if (want && !KioskMode.isOwner(this)) {
            cbKiosk.setChecked(false);
            prefs.setKioskMode(false);
            Toast.makeText(this, R.string.toast_kiosk_no_owner, Toast.LENGTH_LONG).show();
            return;
        }
        prefs.setKioskMode(want);
        KioskMode.apply(this, want);
        Toast.makeText(this, want ? R.string.toast_kiosk_on : R.string.toast_kiosk_off, Toast.LENGTH_LONG).show();
        refresh();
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
                + "\nLast webhook: " + Status.lastWebhook
                + "\nDevice admin: " + (admin ? "enabled" : "not enabled")
                + "\nBattery saving: " + (batt ? "excluded" : "active (exclude it)")
                + "\nCamera permission: " + (checkSelfPermission(Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED ? "ok" : "missing"));
    }

    private void setChk(int i, boolean ok, String okText, String badText) {
        chk[i].setText((ok ? "✔ " : "✖ ") + (ok ? okText : badText));
        chk[i].setTextColor(ok ? 0xFF2E7D32 : 0xFFC62828);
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

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int sp) {
        final TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setPadding(0, dp(8), 0, dp(4));
        return t;
    }

    private EditText field(LinearLayout root, String label, String value, boolean number) {
        root.addView(text(label, 15));
        final EditText e = new EditText(this);
        e.setText(value);
        e.setSingleLine(true);
        e.setInputType(number ? InputType.TYPE_CLASS_NUMBER : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        root.addView(e);
        return e;
    }

    /** URL, id, chiavi e percorsi non hanno mai spazi: la tastiera ne inserisce a volte uno per sbaglio */
    private static String sinSpazi(EditText e) {
        return e.getText().toString().replaceAll("\\s+", "");
    }

    private void button(LinearLayout root, String label, View.OnClickListener l) {
        final Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(l);
        root.addView(b);
    }

    private static int toInt(EditText e, int def) {
        try {
            return Integer.parseInt(e.getText().toString().trim());
        } catch (Exception ex) {
            return def;
        }
    }
}
