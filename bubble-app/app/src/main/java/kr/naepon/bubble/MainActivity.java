package kr.naepon.bubble;

// 내폰에세희 말풍선 — 처음 한 번 「다른 앱 위에 표시」 허용을 받고 말풍선 서비스를 켠다.
// v0.8: 세희 ON/OFF 버튼 두 개(보스 12-05 10:53). 빠른 설정 타일 「세희」에서 켜기를 누르면 이 화면이 열려 마저 켠다.
// v0.8.2: 화면 다시 짬(보스 11:10 「화면 가시성 편의성 개선」). 제목 줄에 가려지던 윗부분(시스템 여백 반영),
//         큰 상태 카드(ON 파랑/OFF 회색), 지금 상태에 맞는 큰 버튼 하나만 크게, 실제 상태 세 줄(폰 프로그램·개발자 모드·
//         무선 디버깅)을 2초마다 다시 확인, 설명은 접어 둠.

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.InetSocketAddress;
import java.net.Socket;

public class MainActivity extends Activity {
    static final String ACT_TURN_ON = "kr.naepon.bubble.TURN_ON";
    private static final int BLUE = Color.parseColor("#1E88E5");
    private static final int GRAY = Color.parseColor("#9E9E9E");
    private static final int RED = Color.parseColor("#E53935");
    private static final int GREEN = Color.parseColor("#43A047");

    private TextView bigState, subState, msg, help;
    private TextView rowAgent, rowDev, rowWifi;
    private Button main, other;
    private LinearLayout card;
    private final Handler h = new Handler(Looper.getMainLooper());
    private volatile boolean agentAlive = false;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getActionBar() != null) getActionBar().hide();

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(20), dp(20), dp(20));
        sv.addView(root);
        // 시스템 막대(상태 표시줄·제스처 막대) 만큼 안쪽으로 — 윗부분이 가려지지 않게
        sv.setOnApplyWindowInsetsListener((v, in) -> {
            int top = in.getSystemWindowInsetTop(), bot = in.getSystemWindowInsetBottom();
            root.setPadding(dp(20), top + dp(20), dp(20), bot + dp(20));
            return in;
        });

        TextView title = new TextView(this);
        title.setText("내폰에세희");
        title.setTextSize(18);
        title.setTextColor(Color.parseColor("#616161"));
        root.addView(title);

        // 큰 상태 카드
        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.topMargin = dp(12);
        root.addView(card, cp);
        bigState = new TextView(this);
        bigState.setTextSize(34);
        bigState.setTypeface(Typeface.DEFAULT_BOLD);
        bigState.setTextColor(Color.WHITE);
        card.addView(bigState);
        subState = new TextView(this);
        subState.setTextSize(16);
        subState.setTextColor(Color.WHITE);
        card.addView(subState);

        // 실제 상태 세 줄
        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, dp(16), 0, dp(8));
        root.addView(rows);
        rowAgent = row(rows);
        rowDev = row(rows);
        rowWifi = row(rows);

        // 큰 버튼 하나(지금 상태의 반대로) + 작은 보조 버튼
        main = new Button(this);
        main.setTextSize(22);
        main.setAllCaps(false);
        main.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, dp(84));
        mp.topMargin = dp(8);
        root.addView(main, mp);
        main.setOnClickListener(v -> toggle());

        other = new Button(this);
        other.setTextSize(14);
        other.setAllCaps(false);
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(-1, -2);
        op.topMargin = dp(8);
        root.addView(other, op);
        other.setOnClickListener(v -> {
            // 같은 쪽을 한 번 더(예: ON 인데 폰 프로그램이 안 붙었을 때 다시 켜기)
            show(SeheeMode.isOn(this) ? SeheeMode.setOn(this, true) : SeheeMode.setOff(this));
        });

        msg = new TextView(this);
        msg.setTextSize(15);
        msg.setPadding(0, dp(12), 0, 0);
        root.addView(msg);

        TextView more = new TextView(this);
        more.setText("▸ 설명 보기");
        more.setTextSize(14);
        more.setTextColor(BLUE);
        more.setPadding(0, dp(16), 0, dp(4));
        root.addView(more);
        help = new TextView(this);
        help.setTextSize(14);
        help.setTextColor(Color.parseColor("#616161"));
        help.setVisibility(View.GONE);
        help.setText(helpText());
        root.addView(help);
        more.setOnClickListener(v -> {
            boolean open = help.getVisibility() == View.VISIBLE;
            help.setVisibility(open ? View.GONE : View.VISIBLE);
            more.setText(open ? "▸ 설명 보기" : "▾ 설명 접기");
        });

        setContentView(sv);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        if (!Settings.canDrawOverlays(this)) {
            msg.setText("「다른 앱 위에 표시」를 허용해 주세요. 허용하고 돌아오면 말풍선이 켜져요.");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        }
        if (ACT_TURN_ON.equals(getIntent().getAction()) && !SeheeMode.isOn(this)) {
            show(SeheeMode.setOn(this, true));
        }
        refresh();
    }

    private TextView row(LinearLayout parent) {
        TextView t = new TextView(this);
        t.setTextSize(17);
        t.setPadding(0, dp(4), 0, dp(4));
        parent.addView(t);
        return t;
    }

    private void toggle() {
        show(SeheeMode.isOn(this) ? SeheeMode.setOff(this) : SeheeMode.setOn(this, true));
    }

    private void show(String m) {
        msg.setText(m);
        refresh();
    }

    private void refresh() {
        boolean on = SeheeMode.isOn(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(on ? BLUE : GRAY);
        card.setBackground(bg);
        bigState.setText(on ? "세희 ON" : "세희 OFF");
        subState.setText(on ? "비서들이 폰을 쓸 수 있어요" : "비서 쉬는 중 · 은행 앱 써도 돼요");

        GradientDrawable mb = new GradientDrawable();
        mb.setCornerRadius(dp(16));
        mb.setColor(on ? RED : BLUE);
        main.setBackground(mb);
        main.setText(on ? "세희 끄기" : "세희 켜기");
        other.setText(on ? "폰 프로그램이 안 붙으면: 다시 켜기" : "한 번 더 끄기");

        int dev = Settings.Global.getInt(getContentResolver(), "development_settings_enabled", 0);
        int wifi = Settings.Global.getInt(getContentResolver(), "adb_wifi_enabled", 0);
        line(rowAgent, "폰 프로그램", agentAlive);
        line(rowDev, "개발자 모드", dev == 1);
        line(rowWifi, "무선 디버깅(Shizuku 길)", wifi == 1);
        if (!SeheeMode.canWrite(this)) {
            rowWifi.append("\n(설정 바꿀 권한이 아직 없어요 — 폰 프로그램이 업데이트할 때 줘요)");
        }
    }

    private void line(TextView t, String name, boolean on) {
        t.setText((on ? "●  " : "○  ") + name + " — " + (on ? "켜짐" : "꺼짐"));
        t.setTextColor(on ? GREEN : GRAY);
    }

    private String helpText() {
        return "· 세희 끄기: 폰 프로그램을 끄고 무선 디버깅·USB 디버깅·개발자 모드를 끕니다. 은행 앱처럼 개발자 모드를 싫어하는 앱을 쓸 때.\n\n"
                + "· 세희 켜기: 개발자 모드·무선 디버깅을 다시 켜고 폰 프로그램을 켭니다. Shizuku 화면이 열리면 「시작」을 한 번 눌러 주세요.\n\n"
                + "· 빠른 설정(위에서 두 번 내리기 → 연필)에 「세희」 타일을 붙여 두면 한 번에 끌 수 있어요.\n\n"
                + "· 말풍선: 세라·미구엘·세희가 폰을 쓰면 화면 위에 얼굴이 떠요(빨강 = 화면 쓰는 중, 파랑 = 뒤에서 일하는 중).";
    }

    // 2초마다 실제 상태 다시 보기(폰 프로그램은 127.0.0.1:47711 두드려 봄)
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            new Thread(() -> {
                boolean a;
                try (Socket s = new Socket()) {
                    s.connect(new InetSocketAddress("127.0.0.1", Watchdog.PORT), 800);
                    s.setSoTimeout(800);
                    a = s.getInputStream().read() != -1;
                } catch (Exception e) {
                    a = false;
                }
                agentAlive = a;
                h.post(MainActivity.this::refresh);
            }).start();
            h.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        if (Settings.canDrawOverlays(this)) {
            startForegroundService(new Intent(this, BubbleService.class).setAction(BubbleService.ACT_START));
        }
        h.post(poll);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(poll);
    }
}
