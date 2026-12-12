package rs.tisina.launcher;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Parcelable;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

/**
 * Čita obaveštenja da bi ih prikazao u panelima (poruke, obaveštenja).
 * Sve ostaje u memoriji telefona — ništa se ne čuva i ne šalje.
 */
public class NotifService extends NotificationListenerService {
    static final class Item {
        String key, pkg, app, title, text;
        long time;
        boolean msg;
        PendingIntent intent;
        /** Radnja „Odgovori“ iz obaveštenja (Viber, WhatsApp, Messenger…), ako postoji. */
        Notification.Action reply;
        android.app.RemoteInput replyInput;
        /** Radnja „Označi kao pročitano“ iz obaveštenja, ako postoji. */
        Notification.Action read;
    }

    /** Poslednja primljena poruka po razgovoru i ono što sam poslao odavde — da se moj odgovor ne prikazuje kao nova poruka. */
    private static final HashMap<String, String> lastIn = new HashMap<>();
    private static final HashMap<String, String> sent = new HashMap<>();

    static volatile List<Item> items = new ArrayList<>();
    static volatile Runnable listener;
    private static volatile NotifService inst;
    private static final HashMap<String, String> LABELS = new HashMap<>();

    @Override
    public void onListenerConnected() {
        inst = this;
        rebuild();
    }

    @Override
    public void onListenerDisconnected() {
        inst = null;
        items = new ArrayList<>();
        fire();
    }

    private final android.os.Handler h = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable rebuildLater = this::rebuild;

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        // trajna obaveštenja (preuzimanja, muzika, navigacija) se ionako ne prikazuju,
        // a menjaju se i više puta u sekundi — ne bude launcher zbog njih
        if (sbn != null && sbn.isOngoing()) return;
        later();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn != null && sbn.isOngoing()) return;
        later();
    }

    /** Više obaveštenja u kratkom roku → jedno osvežavanje. */
    private void later() {
        h.removeCallbacks(rebuildLater);
        h.postDelayed(rebuildLater, 400);
    }

    private void rebuild() {
        StatusBarNotification[] arr;
        try {
            arr = getActiveNotifications();
        } catch (Exception e) {
            return;
        }
        if (arr == null) arr = new StatusBarNotification[0];
        Set<String> msgApps = Prefs.set(this, "msg_apps");
        ArrayList<Item> out = new ArrayList<>();
        for (StatusBarNotification sbn : arr) {
            try {
                Notification n = sbn.getNotification();
                if (n == null || getPackageName().equals(sbn.getPackageName())) continue;
                if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
                if (sbn.isOngoing() || (n.flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) continue;
                Bundle ex = n.extras;
                if (ex == null) continue;
                CharSequence title = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE);
                CharSequence person = ex.getCharSequence(Notification.EXTRA_TITLE);
                if (title == null) title = person;
                CharSequence text = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
                if (text == null) text = ex.getCharSequence(Notification.EXTRA_TEXT);
                Parcelable[] msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
                if (msgs != null && msgs.length > 0) {
                    // poslednja poruka koju je poslao neko drugi (moje poruke nemaju pošiljaoca ili nose moje ime)
                    CharSequence self = ex.getCharSequence(Notification.EXTRA_SELF_DISPLAY_NAME);
                    if (self == null && android.os.Build.VERSION.SDK_INT >= 28) {
                        android.app.Person me = ex.getParcelable(Notification.EXTRA_MESSAGING_PERSON);
                        if (me != null) self = me.getName();
                    }
                    Bundle pick = null;
                    for (int m = msgs.length - 1; m >= 0 && pick == null; m--) {
                        if (!(msgs[m] instanceof Bundle)) continue;
                        Bundle b = (Bundle) msgs[m];
                        CharSequence s = b.getCharSequence("sender");
                        if (s == null && android.os.Build.VERSION.SDK_INT >= 28) {
                            android.app.Person p = b.getParcelable("sender_person");
                            if (p != null) s = p.getName();
                        }
                        if (s == null || (self != null && self.toString().contentEquals(s))) continue;
                        pick = b;
                    }
                    if (pick == null && msgs[msgs.length - 1] instanceof Bundle) pick = (Bundle) msgs[msgs.length - 1];
                    if (pick != null) {
                        CharSequence t = pick.getCharSequence("text");
                        CharSequence s = pick.getCharSequence("sender");
                        if (t != null) text = (s != null && title != null && !s.toString().contentEquals(title)) ? s + ": " + t : t;
                    }
                }
                if (text == null) {
                    CharSequence[] lines = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
                    if (lines != null && lines.length > 0) text = lines[lines.length - 1];
                }
                if (title == null && text == null) continue;
                Item it = new Item();
                it.key = sbn.getKey();
                it.pkg = sbn.getPackageName();
                it.app = label(it.pkg);
                it.title = title == null ? it.app : title.toString();
                it.text = text == null ? "" : text.toString();
                String mine = sent.get(it.key);
                if (mine != null && !it.text.isEmpty() && it.text.contains(mine) && lastIn.containsKey(it.key))
                    it.text = lastIn.get(it.key); // obaveštenje sad prikazuje moj odgovor — zadrži njihovu poruku
                else if (!it.text.isEmpty()) lastIn.put(it.key, it.text);
                it.time = sbn.getPostTime();
                it.intent = n.contentIntent;
                it.msg = Notification.CATEGORY_MESSAGE.equals(n.category) || msgApps.contains(it.pkg) || msgs != null;
                findReply(n, it);
                if (it.msg) Convos.log(this, it.pkg, n, it.title, it.time);
                out.add(it);
            } catch (Exception ignored) {
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.time, a.time));
        items = out;
        fire();
    }

    /** Traži radnju sa poljem za slobodan tekst — prvo u samom obaveštenju, pa u verziji za sat. */
    private static void findReply(Notification n, Item it) {
        Notification.Action best = null;
        android.app.RemoteInput bestIn = null;
        ArrayList<Notification.Action> all = new ArrayList<>();
        if (n.actions != null) Collections.addAll(all, n.actions);
        try {
            all.addAll(new Notification.WearableExtender(n).getActions());
        } catch (Exception ignored) {
        }
        for (Notification.Action ac : all) {
            if (ac == null || ac.actionIntent == null) continue;
            android.app.RemoteInput[] ins = ac.getRemoteInputs();
            if (ins == null) continue;
            for (android.app.RemoteInput ri : ins) {
                if (ri == null || !ri.getAllowFreeFormInput()) continue;
                boolean isReply = android.os.Build.VERSION.SDK_INT >= 28
                        && ac.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_REPLY;
                if (best == null || isReply) {
                    best = ac;
                    bestIn = ri;
                }
                break;
            }
            if (best != null && android.os.Build.VERSION.SDK_INT >= 28
                    && best.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_REPLY) break;
        }
        it.reply = best;
        it.replyInput = bestIn;
        for (Notification.Action ac : all) {
            if (ac == null || ac.actionIntent == null) continue;
            android.app.RemoteInput[] ins = ac.getRemoteInputs();
            if (ins != null && ins.length > 0) continue;
            boolean sem = android.os.Build.VERSION.SDK_INT >= 28
                    && ac.getSemanticAction() == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ;
            String t = ac.title == null ? "" : ac.title.toString().toLowerCase(java.util.Locale.ROOT);
            if (sem || t.contains("pročitan") || t.contains("procitan") || t.contains("прочитан") || t.contains("read")) {
                it.read = ac;
                break;
            }
        }
    }

    /** Označi kao pročitano (ako aplikacija to podržava) i ukloni obaveštenje. */
    static void markRead(Context c, Item it) {
        if (it.read != null) {
            try {
                it.read.actionIntent.send();
            } catch (Exception ignored) {
            }
        }
        dismiss(it.key);
    }

    /** Pošalji odgovor kroz obaveštenje, bez otvaranja aplikacije. */
    static boolean reply(Context c, Item it, String text) {
        if (it.reply == null || it.replyInput == null || text.trim().isEmpty()) return false;
        try {
            Intent fill = new Intent();
            Bundle b = new Bundle();
            b.putCharSequence(it.replyInput.getResultKey(), text);
            android.app.RemoteInput.addResultsToIntent(new android.app.RemoteInput[]{it.replyInput}, fill, b);
            it.reply.actionIntent.send(c, 0, fill);
            sent.put(it.key, text.trim());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String label(String pkg) {
        String l = LABELS.get(pkg);
        if (l == null) {
            try {
                PackageManager pm = getPackageManager();
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                l = pm.getApplicationLabel(ai).toString();
            } catch (Exception e) {
                l = pkg;
            }
            LABELS.put(pkg, l);
        }
        return l;
    }

    private static void fire() {
        Runnable r = listener;
        if (r != null) r.run();
    }

    static List<Item> messages() {
        ArrayList<Item> o = new ArrayList<>();
        for (Item i : items) if (i.msg) o.add(i);
        return o;
    }

    static List<Item> others() {
        ArrayList<Item> o = new ArrayList<>();
        for (Item i : items) if (!i.msg) o.add(i);
        return o;
    }

    static void open(Context c, Item it) {
        try {
            if (it.intent != null) {
                it.intent.send();
                return;
            }
        } catch (Exception ignored) {
        }
        Intent li = c.getPackageManager().getLaunchIntentForPackage(it.pkg);
        if (li != null) Apps.start(c, li);
    }

    static void dismiss(String key) {
        NotifService s = inst;
        if (s != null) {
            try {
                s.cancelNotification(key);
            } catch (Exception ignored) {
            }
        }
    }

    static void dismissAll(boolean messagesToo) {
        NotifService s = inst;
        if (s == null) return;
        for (Item i : items) {
            if (!messagesToo && i.msg) continue;
            try {
                s.cancelNotification(i.key);
            } catch (Exception ignored) {
            }
        }
    }

    static boolean connected() {
        return inst != null;
    }

    static boolean enabled(Context c) {
        String flat = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(c.getPackageName());
    }

    static void rebind(Context c) {
        try {
            requestRebind(new ComponentName(c, NotifService.class));
        } catch (Exception ignored) {
        }
    }

    static void openSettings(Context c) {
        if (!Apps.start(c, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)))
            Apps.start(c, new Intent(Settings.ACTION_SETTINGS));
    }
}
