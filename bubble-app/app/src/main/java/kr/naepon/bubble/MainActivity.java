package kr.naepon.bubble;

// 내폰에세희 말풍선 v0.8 — 처음 한 번 「다른 앱 위에 표시」 허용을 받고 말풍선 서비스를 켠다.
// v0.8: 세희 ON/OFF 버튼 두 개(보스 12-05 10:53). 빠른 설정 타일 「세희」에서 켜기를 누르면 이 화면이 열려 마저 켠다.

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    static final String ACT_TURN_ON = "kr.naepon.bubble.TURN_ON";
    private TextView t;
    private TextView state;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 96, 48, 48);

        state = new TextView(this);
        state.setTextSize(22);
        root.addView(state);

        Button off = new Button(this);
        off.setText("세희 끄기 (개발자 모드까지 끔)");
        off.setOnClickListener(v -> { show(SeheeMode.setOff(this)); });
        root.addView(off);

        Button on = new Button(this);
        on.setText("세희 켜기");
        on.setOnClickListener(v -> { show(SeheeMode.setOn(this, true)); });
        root.addView(on);

        t = new TextView(this);
        t.setPadding(0, 48, 0, 0);
        t.setTextSize(15);
        root.addView(t);
        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        if (!Settings.canDrawOverlays(this)) {
            t.setText("「다른 앱 위에 표시」를 허용해 주세요.\n허용하고 이 화면으로 돌아오면 말풍선이 켜져요.");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        }
        if (ACT_TURN_ON.equals(getIntent().getAction()) && !SeheeMode.isOn(this)) {
            show(SeheeMode.setOn(this, true));
        }
        refresh();
    }

    private void show(String msg) {
        t.setText(msg + "\n\n" + help());
        refresh();
    }

    private void refresh() {
        boolean on = SeheeMode.isOn(this);
        state.setText(on ? "지금: 세희 ON" : "지금: 세희 OFF");
        state.setTextColor(on ? Color.parseColor("#1E88E5") : Color.parseColor("#757575"));
        if (t.getText().length() == 0) t.setText(help());
    }

    private String help() {
        return "· 끄기: 폰 프로그램을 끄고 무선 디버깅·USB 디버깅·개발자 모드를 끕니다. 은행 앱처럼 개발자 모드를 싫어하는 앱용.\n"
                + "· 켜기: 개발자 모드·무선 디버깅을 다시 켜고 폰 프로그램을 켭니다. Shizuku 화면이 열리면 「시작」을 한 번 눌러 주세요.\n"
                + "· 위에서 내리는 빠른 설정에 「세희」 타일을 붙여 두면 한 번에 바꿀 수 있어요.\n"
                + (SeheeMode.canWrite(this) ? "" : "\n(아직 설정 바꿀 권한이 없어요 — 폰 프로그램이 업데이트할 때 줍니다)\n")
                + "\n말풍선: 세라·미구엘·세희가 폰을 쓰면 화면 위에 얼굴이 떠요(빨강 = 화면 쓰는 중, 파랑 = 뒤에서 일하는 중).";
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Settings.canDrawOverlays(this)) {
            startForegroundService(new Intent(this, BubbleService.class).setAction(BubbleService.ACT_START));
        }
        refresh();
    }
}
