package rs.tisina.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String act = i.getAction();
        if (act == null) return;
        switch (act) {
            case Intent.ACTION_BOOT_COMPLETED:
            case Intent.ACTION_MY_PACKAGE_REPLACED:
                Reminders.rescheduleAll(c);
                break;
            case Reminders.ACT_REMIND: {
                int id = i.getIntExtra("id", 0);
                String text = Reminders.text(c, id);
                if (text == null) return;
                Reminders.remove(c, id);
                Reminders.notify(c, id, "Podsetnik", text);
                break;
            }
            case Reminders.ACT_FOCUS:
                if (Prefs.l(c, "focus_end") > 0) Reminders.focusStop(c, true);
                break;
            case Reminders.ACT_TIMER:
                if (Prefs.l(c, "timer_end") > 0) Reminders.timerStop(c, true);
                break;
            default:
                break;
        }
    }
}
