package kr.naepon.bubble;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.provider.Settings;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 내폰에세희 말풍선 v0.8 — 세희 끄기·켜기(보스 12-05 10:53 「원버튼으로 세희를 아예 끈 버전 폰과 킨 버전 폰」).
 *
 * OFF: ① Termux 에 「mode=off, 되살리기 예약 내림, 폰 프로그램 끔」을 시킨다(RUN_COMMAND)
 *      ② 2.5초 뒤 무선 디버깅 → USB 디버깅 → 개발자 모드를 끈다(지금 값은 적어 둔다). Shizuku 도 같이 내려간다.
 * ON : ① 개발자 모드·무선 디버깅을 켜고, USB 디버깅은 끄기 전 값으로 되돌린다
 *      ② Termux 에 「mode=on, 폰 프로그램 켬」을 시킨다(폰 프로그램이 켜지면 되살리기 예약도 다시 건다)
 *      ③ Shizuku 는 스스로 안 뜰 수 있어서, 화면에서 누른 경우엔 Shizuku 앱을 열어 「시작」 한 번을 받는다.
 * v0.8.1: pkill -f 무늬가 bash -c 명령 자기 자신까지 잡아 죽여 켜기가 안 되던 것 — 무늬를 [n]aepon… 으로, 켜는 경로도 ${A}.py 로 써서 명령 줄에 그 글자가 안 나오게. Watchdog 도 같은 버그.
 * 설정을 바꾸려면 이 앱에 WRITE_SECURE_SETTINGS 가 있어야 한다(폰 프로그램 1.7.6 이 설치할 때 pm grant 로 준다).
 * 없으면 설정은 건드리지 않고 폰 프로그램만 끄고 켠다.
 */
final class SeheeMode {
    static final String PREF = "sehee_mode";
    static final String SHIZUKU = "moe.shizuku.privileged.api";

    private SeheeMode() { }

    static boolean isOn(Context c) {
        return c.getSharedPreferences(PREF, 0).getBoolean("on", true);
    }

    static boolean canWrite(Context c) {
        return c.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED;
    }

    /** 끈다. 한 줄 결과를 돌려준다(화면·타일에 보여 줄 말). */
    static String setOff(Context ctx) {
        final Context c = ctx.getApplicationContext();
        final ContentResolver cr = c.getContentResolver();
        SharedPreferences.Editor e = c.getSharedPreferences(PREF, 0).edit().putBoolean("on", false);
        e.putInt("dev", Settings.Global.getInt(cr, "development_settings_enabled", 0));
        e.putInt("adb", Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0));
        e.putInt("wifi", Settings.Global.getInt(cr, "adb_wifi_enabled", 0));
        e.apply();
        termux(c, "mkdir -p ~/.naepon-sehee; echo off > ~/.naepon-sehee/mode; "
                + "termux-job-scheduler --cancel --job-id 47711 >/dev/null 2>&1; "
                + "pkill -f '[n]aepon-sehee/agent.py'; termux-wake-unlock");
        log(c, "OFF: 폰 프로그램 끄기 부탁");
        if (!canWrite(c)) {
            log(c, "OFF: 설정 바꿀 권한 없음 — 개발자 모드는 그대로");
            return "세희 OFF(폰 프로그램만 꺼짐 — 개발자 모드는 권한이 없어 그대로)";
        }
        new Thread(() -> {
            try { Thread.sleep(2500); } catch (InterruptedException ignored) { }
            boolean ok = put(cr, "adb_wifi_enabled", 0);
            ok &= put(cr, Settings.Global.ADB_ENABLED, 0);
            ok &= put(cr, "development_settings_enabled", 0);
            log(c, "OFF: 무선 디버깅·USB 디버깅·개발자 모드 끔 " + (ok ? "ok" : "일부 실패"));
        }, "sehee-off").start();
        return "세희 OFF — 개발자 모드 끄는 중";
    }

    /** 켠다. fromScreen 이면 Shizuku 앱을 열어 「시작」을 누를 수 있게 한다. */
    static String setOn(Context ctx, boolean fromScreen) {
        final Context c = ctx.getApplicationContext();
        final ContentResolver cr = c.getContentResolver();
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        p.edit().putBoolean("on", true).apply();
        String msg = "세희 ON";
        if (canWrite(c)) {
            boolean ok = put(cr, "development_settings_enabled", 1);
            ok &= put(cr, Settings.Global.ADB_ENABLED, p.getInt("adb", 0));
            ok &= put(cr, "adb_wifi_enabled", 1);
            log(c, "ON: 개발자 모드·무선 디버깅 켬 " + (ok ? "ok" : "일부 실패"));
        } else {
            msg += "(개발자 모드는 권한이 없어 손으로 켜야 함)";
            log(c, "ON: 설정 바꿀 권한 없음");
        }
        termux(c, "mkdir -p ~/.naepon-sehee; echo on > ~/.naepon-sehee/mode; termux-wake-lock; "
                + "pkill -f '[n]aepon-sehee/agent.py'; A=$HOME/.naepon-sehee/agent; nohup python ${A}.py >/dev/null 2>&1 &");
        log(c, "ON: 폰 프로그램 켜기 부탁");
        if (fromScreen) {
            Intent si = c.getPackageManager().getLaunchIntentForPackage(SHIZUKU);
            if (si != null) {
                si.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { c.startActivity(si); msg += " — Shizuku 화면에서 「시작」이 보이면 한 번 눌러 줘"; }
                catch (Exception ignored) { }
            }
        }
        return msg;
    }

    private static boolean put(ContentResolver cr, String key, int v) {
        try {
            return Settings.Global.putInt(cr, key, v);
        } catch (Exception e) {
            return false;
        }
    }

    /** Termux 에 셸 한 줄을 시킨다(Watchdog 과 같은 RUN_COMMAND 길). */
    static void termux(Context c, String cmd) {
        try {
            Intent i = new Intent();
            i.setClassName("com.termux", "com.termux.app.RunCommandService");
            i.setAction("com.termux.RUN_COMMAND");
            i.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash");
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[]{"-c", cmd});
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home");
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
            try {
                c.startService(i);
            } catch (IllegalStateException bg) {
                c.startForegroundService(i);
            }
        } catch (Exception e) {
            log(c, "Termux 부탁 실패: " + e.getClass().getSimpleName() + " " + e.getMessage());
        }
    }

    static void log(Context c, String msg) {
        try {
            File dir = c.getExternalFilesDir(null);
            if (dir == null) return;
            File f = new File(dir, "mode.log");
            if (f.length() > 64 * 1024) f.delete();
            try (FileWriter w = new FileWriter(f, true)) {
                w.write(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.KOREA).format(new Date()) + " " + msg + "\n");
            }
        } catch (Exception ignored) { }
    }
}
