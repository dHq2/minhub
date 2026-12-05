package kr.naepon.bubble;

import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/**
 * 내폰에세희 말풍선 v0.8 — 빠른 설정 타일 「세희」. 위에서 내리는 버튼 칸에 붙여 두고 한 번 톡: ON ↔ OFF.
 * 켤 때는 Shizuku 가 다시 안 뜰 수 있어서, 타일에서 켜면 앱 화면(MainActivity)을 열어 거기서 마저 켠다.
 */
public class SeheeTile extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        update();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (SeheeMode.isOn(this)) {
            String m = SeheeMode.setOff(this);
            Toast.makeText(this, m, Toast.LENGTH_LONG).show();
            update();
        } else {
            // 켜기는 앱 화면에서(Shizuku 「시작」 한 번이 필요할 수 있음)
            android.content.Intent i = new android.content.Intent(this, MainActivity.class)
                    .setAction(MainActivity.ACT_TURN_ON)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            if (Build.VERSION.SDK_INT >= 34) {
                startActivityAndCollapse(android.app.PendingIntent.getActivity(this, 8, i,
                        android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT));
            } else {
                startActivityAndCollapse(i);
            }
        }
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = SeheeMode.isOn(this);
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel(on ? "세희 ON" : "세희 OFF");
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(on ? "비서들이 폰을 씀" : "개발자 모드 꺼짐");
        t.updateTile();
    }
}
