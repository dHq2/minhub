package kr.naepon.bubble;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 내폰에세희 말풍선 v0.5 — 카톡 화면 읽기(접근성).
 * 카톡 대화방이 화면에 떠 있을 때, 보이는 글자 칸(글·설명·이름표·자리)을 그대로 적어 둔다.
 * 해석(누가 보냈나·몇 시인가)은 폰 프로그램(1.7.0+)이 한다 — 앱을 다시 만들지 않고 고칠 수 있게.
 * 입력칸(아직 안 보낸 글)은 적지 않는다. 카톡 말고 다른 앱은 보지 않는다(설정 파일에서도 카톡만).
 * 적는 곳: 앱 바깥 저장소 files/kakao/snap-날짜.jsonl (폰 프로그램이 Shizuku 셸로 가져가고 지운다).
 */
public class KakaoReader extends AccessibilityService {
    private static final String KAKAO = "com.kakao.talk";
    private final Handler h = new Handler(Looper.getMainLooper());
    private int lastHash = 0;
    private boolean queued = false;
    private final Runnable snapRun = () -> { queued = false; snap(); };

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null || !KAKAO.contentEquals(e.getPackageName())) return;
        if (queued) return;          // 화면이 가라앉은 뒤 한 번만 (0.9초)
        queued = true;
        h.postDelayed(snapRun, 900);
    }

    @Override
    public void onInterrupt() { }

    private void snap() {
        AccessibilityNodeInfo root;
        try { root = getRootInActiveWindow(); } catch (Exception ex) { return; }
        if (root == null) return;
        try {
            if (root.getPackageName() == null || !KAKAO.contentEquals(root.getPackageName())) return;
            JSONArray nodes = new JSONArray();
            boolean[] hasInput = {false};
            walk(root, nodes, hasInput, 0);
            if (!hasInput[0] || nodes.length() == 0) return;   // 대화방(입력칸 있는 화면)만
            int hash = nodes.toString().hashCode();
            if (hash == lastHash) return;
            lastHash = hash;
            Rect scr = new Rect();
            root.getBoundsInScreen(scr);
            JSONObject o = new JSONObject();
            o.put("at", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.KOREA).format(new Date()));
            o.put("w", scr.width());
            o.put("h", scr.height());
            o.put("n", nodes);
            write(o.toString());
        } catch (Exception ignored) {
        } finally {
            try { root.recycle(); } catch (Exception ignored) { }
        }
    }

    private void walk(AccessibilityNodeInfo n, JSONArray out, boolean[] hasInput, int depth) throws Exception {
        if (n == null || depth > 40 || out.length() > 400) return;
        CharSequence cls = n.getClassName();
        boolean edit = n.isEditable() || (cls != null && cls.toString().endsWith("EditText"));
        if (edit) hasInput[0] = true;
        CharSequence t = n.getText(), d = n.getContentDescription();
        if (!edit && n.isVisibleToUser() && ((t != null && t.length() > 0) || (d != null && d.length() > 0))) {
            Rect b = new Rect();
            n.getBoundsInScreen(b);
            JSONObject o = new JSONObject();
            if (t != null && t.length() > 0) o.put("t", t.toString());
            if (d != null && d.length() > 0) o.put("d", d.toString());
            String id = n.getViewIdResourceName();
            if (id != null) o.put("id", id.replace("com.kakao.talk:id/", ""));
            if (cls != null) o.put("c", cls.toString().replace("android.widget.", ""));
            o.put("b", new JSONArray(new int[]{b.left, b.top, b.right, b.bottom}));
            out.put(o);
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c == null) continue;
            walk(c, out, hasInput, depth + 1);
            try { c.recycle(); } catch (Exception ignored) { }
        }
    }

    private void write(String line) {
        try {
            File dir = new File(getExternalFilesDir(null), "kakao");
            if (!dir.exists() && !dir.mkdirs()) return;
            File f = new File(dir, "snap-" + new SimpleDateFormat("yyyyMMdd", Locale.KOREA).format(new Date()) + ".jsonl");
            if (f.length() > 8L * 1024 * 1024) return;       // 폰 프로그램이 못 가져가는 동안 무한정 쌓이지 않게
            try (FileOutputStream fo = new FileOutputStream(f, true)) {
                fo.write((line + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) { }
    }
}
