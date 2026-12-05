package kr.naepon.bubble;

import android.content.Context;
import android.content.Intent;

import java.io.File;
import java.io.FileWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 내폰에세희 말풍선 v0.6 — 폰 프로그램 감시(안전망).
 * 폰 프로그램(Termux 의 agent.py, 1.7.1+)은 127.0.0.1:47711 에 귀를 대고 있다.
 * 60초마다 두드려 보고, 두 번 연달아 대답이 없으면 Termux 에 「다시 켜」를 시킨다(RUN_COMMAND).
 * 다시 켠 뒤 3분은 기다린다(켜지는 중일 수 있으니). 무엇을 했는지는 files/watchdog.log 에 한 줄씩.
 * 필요한 것: 이 앱에 com.termux.permission.RUN_COMMAND 허용 + Termux 설정 allow-external-apps=true.
 */
class Watchdog implements Runnable {
    static final int PORT = 47711;
    private final Context ctx;
    private volatile boolean stop = false;
    private int misses = 0;
    private long lastKick = 0;

    Watchdog(Context ctx) { this.ctx = ctx.getApplicationContext(); }

    void start() { Thread t = new Thread(this, "naepon-watchdog"); t.setDaemon(true); t.start(); }
    void quit() { stop = true; }

    @Override
    public void run() {
        try { Thread.sleep(90_000); } catch (InterruptedException ignored) { }   // 막 켜졌을 땐 폰 프로그램도 켜지는 중
        while (!stop) {
            if (!SeheeMode.isOn(ctx)) {   // v0.8: 세희 OFF 면 감시도 쉰다(다시 켜지 않게)
                misses = 0;
                try { Thread.sleep(60_000); } catch (InterruptedException ignored) { }
                continue;
            }
            if (alive()) {
                if (misses >= 2) log("다시 살아 있음");
                misses = 0;
            } else {
                misses++;
                long now = System.currentTimeMillis();
                if (misses >= 2 && now - lastKick > 180_000) {
                    lastKick = now;
                    log("대답 없음 " + misses + "번 → Termux 에 다시 켜기 부탁");
                    kick();
                }
            }
            try { Thread.sleep(60_000); } catch (InterruptedException ignored) { }
        }
    }

    private boolean alive() {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", PORT), 2000);
            s.setSoTimeout(2000);
            int b = s.getInputStream().read();
            return b != -1;
        } catch (Exception e) {
            return false;
        }
    }

    private void kick() {
        try {
            Intent i = new Intent();
            i.setClassName("com.termux", "com.termux.app.RunCommandService");
            i.setAction("com.termux.RUN_COMMAND");
            i.putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash");
            i.putExtra("com.termux.RUN_COMMAND_ARGUMENTS", new String[]{"-c",
                    "pkill -f '[n]aepon-sehee/agent.py'; termux-wake-lock; A=$HOME/.naepon-sehee/agent; nohup python ${A}.py >/dev/null 2>&1 &"});
            i.putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home");
            i.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);
            try {
                ctx.startService(i);
            } catch (IllegalStateException bg) {
                ctx.startForegroundService(i);
            }
        } catch (Exception e) {
            log("다시 켜기 실패: " + e.getClass().getSimpleName() + " " + e.getMessage());
        }
    }

    private void log(String msg) {
        try {
            File dir = ctx.getExternalFilesDir(null);
            if (dir == null) return;
            File f = new File(dir, "watchdog.log");
            if (f.length() > 64 * 1024) f.delete();
            try (FileWriter w = new FileWriter(f, true)) {
                w.write(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.KOREA).format(new Date()) + " " + msg + "\n");
            }
        } catch (Exception ignored) { }
    }
}
