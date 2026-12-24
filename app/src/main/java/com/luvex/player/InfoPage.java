package com.luvex.player;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Отдельный экран раздела в стиле «Центра поддержки»: шапка, карточки и кнопки. */
final class InfoPage {
    private final Context ctx;
    private final Dialog dialog;
    private final LinearLayout content;

    InfoPage(Context c, String title) {
        ctx = c;
        dialog = new Dialog(c, android.R.style.Theme_Black_NoTitleBar);

        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        LinearLayout header = new LinearLayout(c);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14), 0, dp(16), 0);
        ImageButton back = new ImageButton(c);
        back.setImageResource(R.drawable.ic_back);
        back.setBackgroundResource(R.drawable.bg_ios_pill);
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        header.addView(back, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, 0, 0);
        TextView name = text(title, 20, Color.WHITE);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titles.addView(name);
        titles.addView(text("Luvex", 12, 0xFFE59A38));
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(64)));

        ScrollView scroll = new ScrollView(c);
        scroll.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(28));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        dialog.setContentView(root);
    }

    /** Карточка с необязательным оранжевым заголовком. */
    InfoPage card(String heading, String body) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_ios_card);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        if (heading != null) {
            TextView h = text(heading, 15, 0xFFE59A38);
            h.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            h.setPadding(0, 0, 0, dp(8));
            card.addView(h);
        }
        TextView b = text(body, 15, 0xFFE5E5EA);
        b.setLineSpacing(dp(3), 1f);
        b.setTextIsSelectable(true);
        card.addView(b);
        add(card);
        return this;
    }

    /** Текст вида «Заголовок\nтекст», разделённый пустыми строками: по карточке на абзац. */
    InfoPage sections(String full) {
        for (String part : full.split("\n\n")) {
            int cut = part.indexOf('\n');
            if (cut > 0) card(part.substring(0, cut), part.substring(cut + 1));
            else card(null, part);
        }
        return this;
    }

    InfoPage button(String label, boolean primary, final Runnable action) {
        TextView b = text(label, 15, primary ? Color.BLACK : Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setBackgroundResource(R.drawable.bg_ios_pill);
        if (primary) b.getBackground().mutate().setColorFilter(0xFFE59A38, android.graphics.PorterDuff.Mode.SRC);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        add(b, dp(50));
        return this;
    }

    void show() {
        dialog.show();
    }

    private void add(View v) {
        add(v, -2);
    }

    private void add(View v, int height) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, height);
        p.bottomMargin = dp(12);
        content.addView(v, p);
    }

    private TextView text(String value, int sp, int color) {
        TextView t = new TextView(ctx);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }
}
