package com.luvex.player;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Раскладывает строки настроек по отдельным разделам: меню и страница на каждый раздел. */
final class SettingsSections {
    interface OnChange { void onSection(String title); }

    private static final String[] TITLES = {
            "Видео и экран", "Воспроизведение", "Конфиденциальность", "Помощь и поддержка", "О приложении"};
    private static final String[] ICONS = {"\uD83D\uDCFA", "▶️", "\uD83D\uDD12", "\uD83D\uDCAC", "ℹ️"};
    private static final int[][] ROWS = {
            {R.id.rowAspect, R.id.rowAutoRotate, R.id.rowPip, R.id.rowProfileAuto, R.id.rowProfileReset},
            {R.id.rowSeekStep, R.id.rowDefaultSpeed, R.id.rowResume, R.id.rowGestures, R.id.rowNextBtn, R.id.rowBgAudio},
            {R.id.rowVault, R.id.rowClearHistory},
            {R.id.rowSupport, R.id.rowBugReport, R.id.rowDonate},
            {R.id.rowAbout, R.id.rowTerms, R.id.rowPrivacy}};

    private final Activity activity;
    private final ScrollView scroll;
    private final View menu;
    private final View[] pages = new View[TITLES.length];
    private final OnChange onChange;
    private boolean inSection = false;

    SettingsSections(Activity a, ScrollView scrollView, OnChange change) {
        activity = a;
        scroll = scrollView;
        onChange = change;

        // сначала достаём все строки из старой разметки, потом очищаем её
        View[][] rows = new View[ROWS.length][];
        for (int s = 0; s < ROWS.length; s++) {
            rows[s] = new View[ROWS[s].length];
            for (int i = 0; i < ROWS[s].length; i++) {
                View row = a.findViewById(ROWS[s][i]);
                ((ViewGroup) row.getParent()).removeView(row);
                rows[s][i] = row;
            }
        }
        LinearLayout root = (LinearLayout) scroll.getChildAt(0);
        root.removeAllViews();

        LinearLayout menuCard = card();
        for (int s = 0; s < TITLES.length; s++) {
            if (s > 0) menuCard.addView(divider(), dividerParams());
            menuCard.addView(menuRow(s), new LinearLayout.LayoutParams(-1, dp(56)));
        }
        menu = menuCard;
        root.addView(menuCard, new LinearLayout.LayoutParams(-1, -2));

        for (int s = 0; s < TITLES.length; s++) {
            LinearLayout page = card();
            for (int i = 0; i < rows[s].length; i++) {
                if (i > 0) page.addView(divider(), dividerParams());
                page.addView(rows[s][i], new LinearLayout.LayoutParams(-1, dp(48)));
            }
            page.setVisibility(View.GONE);
            pages[s] = page;
            root.addView(page, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    /** Возврат в меню разделов; false, если мы уже в нём. */
    boolean back() {
        if (!inSection) return false;
        showMenu();
        onChange.onSection(null);
        return true;
    }

    void showMenu() {
        inSection = false;
        for (View page : pages) page.setVisibility(View.GONE);
        menu.setVisibility(View.VISIBLE);
        scroll.scrollTo(0, 0);
    }

    private void open(int section) {
        inSection = true;
        menu.setVisibility(View.GONE);
        pages[section].setVisibility(View.VISIBLE);
        pages[section].setAlpha(0f);
        pages[section].setTranslationX(dp(40));
        pages[section].animate().alpha(1f).translationX(0f).setDuration(200).start();
        scroll.scrollTo(0, 0);
        onChange.onSection(TITLES[section]);
    }

    private View menuRow(final int section) {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView icon = text(ICONS[section], 18, 0xFFFFFFFF);
        icon.setGravity(Gravity.CENTER);
        icon.setBackgroundResource(R.drawable.bg_ios_icon_amber);
        row.addView(icon, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView title = text(TITLES[section], 16, 0xFFFFFFFF);
        title.setPadding(dp(14), 0, 0, 0);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(text("›", 18, 0xFF8E8E93));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { open(section); }
        });
        return row;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_ios_card);
        card.setPadding(dp(14), dp(6), dp(14), dp(6));
        return card;
    }

    private View divider() {
        View v = new View(activity);
        v.setBackgroundColor(0x1AFFFFFF);
        return v;
    }

    private LinearLayout.LayoutParams dividerParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(1));
        p.leftMargin = dp(42);
        return p;
    }

    private TextView text(String value, int sp, int color) {
        TextView t = new TextView(activity);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private int dp(int v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
