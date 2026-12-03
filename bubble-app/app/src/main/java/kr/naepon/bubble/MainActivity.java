package kr.naepon.bubble;

// 내폰에세희 말풍선 v0.1 — 처음 한 번 열어서 「다른 앱 위에 표시」 허용만 받고, 말풍선 서비스를 켠다.

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        TextView t = new TextView(this);
        t.setPadding(48, 96, 48, 48);
        t.setTextSize(16);
        setContentView(t);
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        if (!Settings.canDrawOverlays(this)) {
            t.setText("「다른 앱 위에 표시」를 허용해 주세요.\n허용하고 이 화면으로 돌아오면 말풍선이 켜져요.");
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        startForegroundService(new Intent(this, BubbleService.class).setAction(BubbleService.ACT_START));
        t.setText("말풍선 켜짐.\n\n세라·미구엘·세희가 폰을 쓰면 화면 위에 동그란 얼굴이 떠요.\n· 빨간 테두리: 화면을 쓰는 중(누르기·입력)\n· 파란 테두리: 뒤에서 일하는 중(문자·카톡·파일)\n· 얼굴을 누르면 [멈춰] [계속]\n· 끌어서 옮길 수 있어요\n\n이 화면은 닫아도 돼요.");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Settings.canDrawOverlays(this)) {
            startForegroundService(new Intent(this, BubbleService.class).setAction(BubbleService.ACT_START));
        }
    }
}
