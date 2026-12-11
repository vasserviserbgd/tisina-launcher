package rs.tisina.launcher;

import android.app.AlertDialog;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Dijalozi: izbor aplikacije, unos teksta. */
final class Pickers {
    interface AppCb {
        void pick(Apps.App app);
    }

    interface TextCb {
        void done(String text);
    }

    private Pickers() {}

    static AlertDialog.Builder dialog(Context c) {
        return new AlertDialog.Builder(c, android.R.style.Theme_Material_Dialog_Alert);
    }

    static void pickApp(Context c, String title, AppCb cb) {
        final List<Apps.App> all = Apps.all(c);
        final ArrayList<Apps.App> shown = new ArrayList<>(all);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(c, 16), Ui.dp(c, 8), Ui.dp(c, 16), 0);
        EditText q = new EditText(c);
        q.setHint("Pretraži");
        q.setSingleLine();
        box.addView(q, new LinearLayout.LayoutParams(-1, -2));
        ListView lv = new ListView(c);
        lv.setDivider(null);
        final BaseAdapter ad = new BaseAdapter() {
            @Override
            public int getCount() {
                return shown.size();
            }

            @Override
            public Object getItem(int p) {
                return shown.get(p);
            }

            @Override
            public long getItemId(int p) {
                return p;
            }

            @Override
            public View getView(int p, View cv, ViewGroup parent) {
                LinearLayout row = cv instanceof LinearLayout ? (LinearLayout) cv : null;
                if (row == null) {
                    row = new LinearLayout(c);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(Ui.dp(c, 4), Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 8));
                    ImageView ic = new ImageView(c);
                    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(c, 34), Ui.dp(c, 34));
                    ip.rightMargin = Ui.dp(c, 14);
                    row.addView(ic, ip);
                    TextView tv = new TextView(c);
                    tv.setTextSize(16);
                    tv.setTextColor(0xFFFFFFFF);
                    tv.setSingleLine();
                    tv.setEllipsize(TextUtils.TruncateAt.END);
                    row.addView(tv, new LinearLayout.LayoutParams(0, -2, 1f));
                }
                Apps.App a = shown.get(p);
                ((ImageView) row.getChildAt(0)).setImageDrawable(Apps.icon(c, a));
                ((TextView) row.getChildAt(1)).setText(a.label);
                return row;
            }
        };
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(-1, Ui.dp(c, 420)));
        final AlertDialog d = dialog(c).setTitle(title).setView(box).setNegativeButton("Otkaži", null).create();
        q.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int e) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int e) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                shown.clear();
                shown.addAll(Apps.search(all, s.toString()));
                ad.notifyDataSetChanged();
            }
        });
        lv.setOnItemClickListener((p, v, pos, id) -> {
            d.dismiss();
            cb.pick(shown.get(pos));
        });
        d.show();
    }

    static void input(Context c, String title, String value, String hint, TextCb cb) {
        input(c, title, value, hint, false, cb);
    }

    static void input(Context c, String title, String value, String hint, boolean multiline, TextCb cb) {
        FrameLayout f = new FrameLayout(c);
        f.setPadding(Ui.dp(c, 22), Ui.dp(c, 8), Ui.dp(c, 22), 0);
        final EditText e = new EditText(c);
        e.setText(value == null ? "" : value);
        e.setHint(hint);
        if (multiline) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(2);
        } else {
            e.setSingleLine();
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        e.setSelection(e.getText().length());
        f.addView(e);
        AlertDialog d = dialog(c).setTitle(title).setView(f)
                .setPositiveButton("Sačuvaj", (dd, w) -> cb.done(e.getText().toString().trim()))
                .setNegativeButton("Otkaži", null).create();
        d.show();
        Ui.showKb(e);
    }
}
