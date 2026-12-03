package kr.naepon.bubble;

import android.app.Notification;
import android.content.pm.ShortcutInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Locale;

/**
 * 내폰에세희 말풍선 v0.7 — 카톡 알림 속 읽기(알림 접근). v0.7: 단톡방 이름을 대화 바로가기 이름에서.
 * 카톡은 방마다 알림 하나를 계속 덮어쓴다. 그 안(MessagingStyle)에는 방 이름과 최근 메시지 목록(보낸 사람·글·시각)이 다 들어 있다.
 * 알림이 뜨거나 바뀔 때마다 그 목록을 메시지 하나씩 files/notif/kakao-날짜.jsonl 에 적는다 — 15초 안에 여러 개 와도 안 빠진다.
 * 폰 프로그램(1.7.1+)이 가져가 알림 보관함에 넣는다. 카톡 말고는 보지 않는다.
 */
public class KakaoNotifListener extends NotificationListenerService {
    private static final String KAKAO = "com.kakao.talk";
    private final LinkedHashSet<String> seen = new LinkedHashSet<>();

    @Override
    public void onListenerConnected() {
        try {
            StatusBarNotification[] all = getActiveNotifications();
            if (all != null) for (StatusBarNotification s : all) take(s);
        } catch (Exception ignored) { }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        take(sbn);
    }

    private void take(StatusBarNotification sbn) {
        if (sbn == null || !KAKAO.equals(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        if (n == null) return;
        Bundle x = n.extras;
        if (x == null) return;
        String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
        String conv = str(x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        String sub = str(x.getCharSequence(Notification.EXTRA_SUB_TEXT));
        boolean group = x.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false);
        Parcelable[] arr = x.getParcelableArray(Notification.EXTRA_MESSAGES);
        // v0.7: 카톡은 단톡방 이름을 알림 본문이 아니라 대화 바로가기(shortcut) 이름에 둔다 → 순위 정보에서 읽는다(안드로이드 11+).
        String label = "";
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Ranking r = new Ranking();
                if (getCurrentRanking().getRanking(sbn.getKey(), r)) {
                    ShortcutInfo si = r.getConversationShortcutInfo();
                    if (si != null && si.getShortLabel() != null) label = si.getShortLabel().toString().trim();
                    if (label.isEmpty() && si != null && si.getLongLabel() != null) label = si.getLongLabel().toString().trim();
                }
            } catch (Exception ignored) { }
        }
        String room = !conv.isEmpty() ? conv : (!label.isEmpty() ? label : (!sub.isEmpty() ? sub : title));
        String tag = sbn.getTag() == null ? "" : sbn.getTag();
        if (arr != null && arr.length > 0) {
            for (Notification.MessagingStyle.Message m : Notification.MessagingStyle.Message.getMessagesFromBundleArray(arr)) {
                String sender = "";
                if (m.getSenderPerson() != null && m.getSenderPerson().getName() != null) sender = m.getSenderPerson().getName().toString();
                else if (m.getSender() != null) sender = m.getSender().toString();
                write(room, sender.isEmpty() ? title : sender, str(m.getText()), m.getTimestamp(), group, tag);
            }
        } else {
            String text = str(x.getCharSequence(Notification.EXTRA_TEXT));
            if (!title.isEmpty() || !text.isEmpty()) write(room, title, text, sbn.getPostTime(), group, tag);
        }
    }

    private void write(String room, String sender, String text, long ts, boolean group, String tag) {
        if (text.isEmpty() && sender.isEmpty()) return;
        String k = tag + "|" + ts + "|" + sender + "|" + text;
        if (!seen.add(k)) return;
        while (seen.size() > 2000) { String first = seen.iterator().next(); seen.remove(first); }
        try {
            JSONObject o = new JSONObject();
            o.put("room", room);
            o.put("sender", sender);
            o.put("text", text);
            o.put("ts", ts);
            o.put("at", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.KOREA).format(new Date(ts > 0 ? ts : System.currentTimeMillis())));
            o.put("group", group);
            o.put("tag", tag);
            File dir = new File(getExternalFilesDir(null), "notif");
            if (!dir.exists() && !dir.mkdirs()) return;
            File f = new File(dir, "kakao-" + new SimpleDateFormat("yyyyMMdd", Locale.KOREA).format(new Date()) + ".jsonl");
            if (f.length() > 8L * 1024 * 1024) return;
            try (FileOutputStream fo = new FileOutputStream(f, true)) {
                fo.write((o.toString() + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) { }
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }
}
