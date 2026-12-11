package rs.tisina.launcher;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Panel sa porukama iz svih aplikacija (Viber, WhatsApp, SMS…), sa filterom po aplikaciji. */
final class MessagesPanel implements MainActivity.Side {
    private final MainActivity a;
    private final ScrollView scroll;
    private final LinearLayout col, filters, list;
    private String filter = "";

    MessagesPanel(MainActivity act) {
        a = act;
        scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col, new ScrollView.LayoutParams(-1, -2));
        TextView title = Ui.text(a, "Poruke", 28, Ui.textColor(a));
        title.setTypeface(Ui.font(a));
        title.setPadding(a.dp(4), 0, a.dp(4), a.dp(6));
        col.addView(title);
        filters = new LinearLayout(a);
        filters.setOrientation(LinearLayout.VERTICAL);
        col.addView(filters);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = a.dp(14);
        col.addView(list, lp);
        render();
    }

    @Override
    public View view() {
        return scroll;
    }

    @Override
    public void insets(int top, int bottom) {
        scroll.setPadding(a.dp(18), top + a.dp(18), a.dp(18), bottom + a.dp(28));
    }

    @Override
    public void refresh() {
        render();
    }

    @Override
    public void onNotifs() {
        render();
    }

    @Override
    public void onShown() {
        render();
    }

    @Override
    public void onHidden() {
    }

    @Override
    public void tick() {
    }

    private void render() {
        filters.removeAllViews();
        list.removeAllViews();
        if (!NotifService.enabled(a)) {
            list.addView(Rows.hint(a, "Uključi pristup obaveštenjima da ovde vidiš poruke (Viber, WhatsApp, SMS…). "
                    + "Ako je opcija siva: Informacije o aplikaciji → ⋮ → Dozvoli ograničena podešavanja.",
                    v -> NotifService.openSettings(a)));
            return;
        }
        List<NotifService.Item> all = NotifService.messages();
        LinkedHashMap<String, String> apps = new LinkedHashMap<>();
        for (NotifService.Item it : all) apps.put(it.pkg, it.app);
        if (!filter.isEmpty() && !apps.containsKey(filter)) filter = "";
        if (apps.size() > 1) {
            ArrayList<View> chips = new ArrayList<>();
            chips.add(chip("Sve (" + all.size() + ")", ""));
            for (Map.Entry<String, String> e : apps.entrySet()) chips.add(chip(e.getValue(), e.getKey()));
            filters.addView(Rows.chipRow(a, chips.toArray(new View[0])));
        }
        int shown = 0;
        for (NotifService.Item it : all) {
            if (!filter.isEmpty() && !filter.equals(it.pkg)) continue;
            list.addView(Rows.notif(a, it, 4), Rows.gap(a, 8));
            shown++;
        }
        if (shown == 0) list.addView(Rows.empty(a, "Nema novih poruka. Povuci poruku levo ili desno da je ukloniš."));
    }

    private View chip(String label, final String pkg) {
        View.OnClickListener l = v -> {
            filter = pkg;
            render();
        };
        return pkg.equals(filter) ? Rows.accentChip(a, label, l) : Rows.chip(a, label, l);
    }
}
