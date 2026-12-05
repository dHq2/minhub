package kr.naepon.bubble;

// 내폰에세희 말풍선 v0.3 (2026-12-03, 미구엘)
// v0.3: 고정 서명 열쇠(기능 변화 없음) — 이후 업데이트가 지우지 않고 덮어써진다.
// v0.2: 빠른 글자 넣기 — -a kr.naepon.bubble.CLIP --es b64 <UTF-8 base64> --es nonce N
//       클립보드에 넣고 바깥 앱 폴더 files/clip.ok 에 nonce 를 쓴다. 폰 프로그램이 그걸 보고 붙여넣는다(termux-clipboard-set 23초 → 1초대).
// 폰 프로그램이 Shizuku 셸로 이렇게 부른다:
//   am start-foreground-service -n kr.naepon.bubble/.BubbleService -a kr.naepon.bubble.SHOW --es who 세라 --es what "화면 누르는 중" --es mode screen --ei ttl 60
//   -a kr.naepon.bubble.HIDE --es who 세라   /   -a kr.naepon.bubble.CLEAR
// mode: screen(빨간 테두리, 화면을 쓰는 중) · bg(파란 테두리, 뒤에서 일하는 중)
// 얼굴을 누르면 [멈춰] [계속]. 고른 것은 바깥 앱 폴더 files/answers.txt 에 「who\t선택\t시각(ms)」 한 줄로 쌓인다
// (폰 프로그램이 셸로 읽어 교환대에 알린다). 끌어서 옮길 수 있다. ttl 초 동안 소식이 없으면 저절로 사라진다.

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileWriter;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public class BubbleService extends Service {
    static final String ACT_START = "kr.naepon.bubble.START";
    static final String ACT_SHOW = "kr.naepon.bubble.SHOW";
    static final String ACT_HIDE = "kr.naepon.bubble.HIDE";
    static final String ACT_CLEAR = "kr.naepon.bubble.CLEAR";
    static final String ACT_CLIP = "kr.naepon.bubble.CLIP";
    static final String CH = "bubble";

    static class Item {
        String who, what, mode;
        long until;
        LinearLayout root;
        ImageView face;
        TextView label;
        LinearLayout buttons;
    }

    private WindowManager wm;
    private LinearLayout box;
    private WindowManager.LayoutParams lp;
    private boolean added = false;
    private final Map<String, Item> items = new LinkedHashMap<>();
    private final Handler h = new Handler(Looper.getMainLooper());

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH, "말풍선", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("내폰에세희 말풍선 대기 중")
                .setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, n);

        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = dp(8);
        lp.y = dp(160);
        h.postDelayed(tick, 1000);
        watchdog = new Watchdog(this);   // v0.6: 폰 프로그램 감시(안전망)
        watchdog.start();
    }

    private Watchdog watchdog;

    // 1초마다: 시간이 다 된 얼굴은 내린다
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            boolean changed = false;
            for (Iterator<Map.Entry<String, Item>> it = items.entrySet().iterator(); it.hasNext(); ) {
                Item i = it.next().getValue();
                if (i.until < now) {
                    box.removeView(i.root);
                    it.remove();
                    changed = true;
                }
            }
            if (changed) refreshWindow();
            h.postDelayed(this, 1000);
        }
    };

    @Override
    public int onStartCommand(Intent in, int flags, int startId) {
        if (in == null || in.getAction() == null) return START_STICKY;
        String who = nz(in.getStringExtra("who"), "누군가");
        switch (in.getAction()) {
            case ACT_SHOW:
                show(who, nz(in.getStringExtra("what"), ""), nz(in.getStringExtra("mode"), "bg"),
                        in.getIntExtra("ttl", 60));
                break;
            case ACT_HIDE:
                Item i = items.remove(who);
                if (i != null) box.removeView(i.root);
                refreshWindow();
                break;
            case ACT_CLIP:
                clip(nz(in.getStringExtra("b64"), ""), nz(in.getStringExtra("nonce"), ""));
                break;
            case ACT_CLEAR:
                items.clear();
                box.removeAllViews();
                refreshWindow();
                break;
            default:
                break;
        }
        return START_STICKY;
    }

    private void clip(String b64, String nonce) {
        try {
            String text = new String(Base64.decode(b64, Base64.DEFAULT), "UTF-8");
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("naepon", text));
            File dir = getExternalFilesDir(null);
            if (dir != null) {
                FileWriter w = new FileWriter(new File(dir, "clip.ok"), false);
                w.write(nonce);
                w.close();
            }
        } catch (Exception e) {
            // 실패하면 clip.ok 를 안 쓴다 → 폰 프로그램이 예전 방식으로 넣는다
        }
    }

    private static String nz(String s, String d) {
        return TextUtils.isEmpty(s) ? d : s;
    }

    private int faceFor(String who) {
        if (who.contains("세라")) return R.drawable.face_sera;
        if (who.contains("미구엘") || who.contains("클로드")) return R.drawable.face_miguel;
        if (who.contains("세희")) return R.drawable.face_sehee;
        if (who.contains("정과장")) return R.drawable.face_jung;
        if (who.contains("일끼")) return R.drawable.face_ilkki; // 0.8.3 보스 12-05 13:23
        return R.drawable.face_sera;
    }

    private void show(String who, String what, String mode, int ttl) {
        if (!Settings.canDrawOverlays(this)) return;
        Item i = items.get(who);
        if (i == null) {
            i = build(who);
            items.put(who, i);
            box.addView(i.root);
        }
        i.what = what;
        i.mode = mode;
        i.until = System.currentTimeMillis() + Math.max(5, ttl) * 1000L;
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.WHITE);
        ring.setStroke(dp(4), "screen".equals(mode) ? Color.parseColor("#E53935") : Color.parseColor("#1E88E5"));
        i.face.setBackground(ring);
        i.label.setText(who.replace("클로드(세희·미구엘)", "클로드") + ("".equals(what) ? "" : "\n" + what));
        refreshWindow();
    }

    private Item build(String who) {
        Item i = new Item();
        i.who = who;
        i.root = new LinearLayout(this);
        i.root.setOrientation(LinearLayout.VERTICAL);
        i.root.setGravity(Gravity.CENTER_HORIZONTAL);
        i.root.setPadding(0, dp(4), 0, dp(4));

        i.face = new ImageView(this);
        i.face.setImageResource(faceFor(who));
        i.face.setPadding(dp(4), dp(4), dp(4), dp(4));
        i.face.setScaleType(ImageView.ScaleType.CENTER_CROP);
        i.face.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setOval(0, 0, v.getWidth(), v.getHeight());
            }
        });
        i.face.setClipToOutline(true);
        i.face.setElevation(dp(4));
        i.root.addView(i.face, new LinearLayout.LayoutParams(dp(56), dp(56)));

        i.label = new TextView(this);
        i.label.setTextSize(10);
        i.label.setTextColor(Color.WHITE);
        i.label.setGravity(Gravity.CENTER);
        i.label.setMaxWidth(dp(96));
        i.label.setPadding(dp(6), dp(2), dp(6), dp(2));
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(Color.parseColor("#CC222222"));
        pill.setCornerRadius(dp(8));
        i.label.setBackground(pill);
        i.root.addView(i.label);

        i.buttons = new LinearLayout(this);
        i.buttons.setOrientation(LinearLayout.HORIZONTAL);
        i.buttons.setVisibility(View.GONE);
        i.buttons.addView(choice(i, "멈춰"));
        i.buttons.addView(choice(i, "계속"));
        i.root.addView(i.buttons);

        final Item it = i;
        i.face.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy;
            int ox, oy;
            boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        ox = lp.x;
                        oy = lp.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                        if (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8)) moved = true;
                        if (moved) {
                            lp.x = ox - Math.round(dx); // 오른쪽 기준이라 x 는 반대로
                            lp.y = oy + Math.round(dy);
                            if (added) wm.updateViewLayout(box, lp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            it.buttons.setVisibility(it.buttons.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                            refreshWindow();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        return i;
    }

    private Button choice(final Item i, final String word) {
        Button b = new Button(this);
        b.setText(word);
        b.setTextSize(11);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setPadding(dp(8), dp(4), dp(8), dp(4));
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                answer(i.who, word);
                i.buttons.setVisibility(View.GONE);
                refreshWindow();
                Toast.makeText(BubbleService.this, i.who + "에게 「" + word + "」 전달", Toast.LENGTH_SHORT).show();
            }
        });
        return b;
    }

    // 고른 것을 바깥 앱 폴더에 한 줄로 남긴다(폰 프로그램이 셸로 읽는다)
    private void answer(String who, String word) {
        try {
            File dir = getExternalFilesDir(null);
            if (dir == null) return;
            FileWriter w = new FileWriter(new File(dir, "answers.txt"), true);
            w.write(who + "\t" + word + "\t" + System.currentTimeMillis() + "\n");
            w.close();
        } catch (Exception ignored) {
        }
    }

    private void refreshWindow() {
        try {
            if (items.isEmpty()) {
                if (added) {
                    wm.removeView(box);
                    added = false;
                }
            } else if (!added) {
                wm.addView(box, lp);
                added = true;
            } else {
                wm.updateViewLayout(box, lp);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        if (watchdog != null) watchdog.quit();
        h.removeCallbacksAndMessages(null);
        if (added) {
            try {
                wm.removeView(box);
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
