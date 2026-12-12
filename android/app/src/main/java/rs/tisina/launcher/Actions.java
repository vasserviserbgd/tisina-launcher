package rs.tisina.launcher;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

/** Radnje koje se mogu dodeliti pokretima. */
final class Actions {
    static final String[] SIDE_IDS = {"none", "day", "searchmsg", "search", "messages", "drawer", "notifications",
            "quick", "dialer", "camera", "assistant", "flashlight", "lock", "settings", "app"};
    static final String[] VERT_IDS = {"none", "drawer", "search", "convos", "notifications", "quick", "dialer", "camera",
            "assistant", "flashlight", "lock", "settings", "app"};

    private Actions() {}

    static String name(String id) {
        switch (id) {
            case "none": return "Ništa";
            case "day": return "Pregled dana";
            case "searchmsg": return "Pretraga i omiljeni kontakti";
            case "search": return "Pretraga";
            case "messages": return "Razgovori";
            case "convos": return "Razgovori";
            case "drawer": return "Sve aplikacije";
            case "notifications": return "Obaveštenja";
            case "quick": return "Brza podešavanja";
            case "dialer": return "Telefon (pozivi)";
            case "camera": return "Kamera";
            case "assistant": return "Glasovni asistent";
            case "flashlight": return "Lampa";
            case "lock": return "Zaključaj ekran";
            case "settings": return "Podešavanja launchera";
            case "app": return "Otvori aplikaciju…";
            default: return id;
        }
    }

    static String[] names(String[] ids) {
        String[] out = new String[ids.length];
        for (int n = 0; n < ids.length; n++) out[n] = name(ids[n]);
        return out;
    }

    /** Ekrani koji se otvaraju prevlačenjem levo/desno. */
    static boolean isPanel(String id) {
        return "day".equals(id) || "searchmsg".equals(id) || "search".equals(id) || "messages".equals(id);
    }

    static void run(MainActivity a, String id, String appKey, View from) {
        switch (id) {
            case "drawer": a.openDrawer(false); break;
            case "search": a.openDrawer(true); break;
            case "convos": a.openConversations(); break;
            case "notifications": expand(a, "expandNotificationsPanel"); break;
            case "quick": expand(a, "expandSettingsPanel"); break;
            case "dialer":
                if (!Apps.start(a, new Intent(Intent.ACTION_DIAL))) toast(a, "Aplikacija za pozive nije pronađena");
                break;
            case "camera":
                if (!Apps.start(a, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)))
                    toast(a, "Kamera nije pronađena");
                break;
            case "assistant":
                if (!Apps.start(a, new Intent(Intent.ACTION_VOICE_COMMAND))
                        && !Apps.start(a, new Intent(Intent.ACTION_ASSIST)))
                    toast(a, "Asistent nije pronađen");
                break;
            case "flashlight": Torch.toggle(a); break;
            case "lock":
                if (!LockService.lock()) {
                    toast(a, "Uključi „Tišina Launcher“ u Pristupačnosti — koristi se samo za zaključavanje");
                    Apps.start(a, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                }
                break;
            case "settings": a.openSettings(); break;
            case "app":
                if (appKey == null || appKey.isEmpty()) a.openSettings();
                else Apps.launch(a, appKey, from);
                break;
            default:
                break;
        }
    }

    @SuppressLint("WrongConstant")
    static void expand(Context c, String method) {
        try {
            Object sb = c.getSystemService("statusbar");
            Class.forName("android.app.StatusBarManager").getMethod(method).invoke(sb);
        } catch (Exception e) {
            toast(c, "Telefon ne dozvoljava otvaranje obaveštenja iz aplikacije");
        }
    }

    static void toast(Context c, String s) {
        Toast.makeText(c, s, Toast.LENGTH_SHORT).show();
    }

    /** Lampa (blic kamere). */
    static final class Torch {
        private static boolean on, registered;

        private Torch() {}

        static boolean isOn() {
            return on;
        }

        static void toggle(Context c) {
            CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
            if (cm == null) return;
            try {
                String found = null;
                for (String cid : cm.getCameraIdList()) {
                    CameraCharacteristics ch = cm.getCameraCharacteristics(cid);
                    Boolean flash = ch.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    Integer facing = ch.get(CameraCharacteristics.LENS_FACING);
                    if (flash != null && flash && facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                        found = cid;
                        break;
                    }
                }
                if (found == null) {
                    toast(c, "Telefon nema lampu");
                    return;
                }
                final String id = found;
                if (!registered) {
                    registered = true;
                    cm.registerTorchCallback(new CameraManager.TorchCallback() {
                        @Override
                        public void onTorchModeChanged(String cameraId, boolean enabled) {
                            if (cameraId.equals(id)) on = enabled;
                        }
                    }, new Handler(Looper.getMainLooper()));
                }
                on = !on;
                cm.setTorchMode(id, on);
            } catch (Exception e) {
                toast(c, "Lampa trenutno nije dostupna");
            }
        }
    }
}
