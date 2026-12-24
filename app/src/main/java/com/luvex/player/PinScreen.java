package com.luvex.player;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.CycleInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Полноэкранный ввод PIN в стиле Telegram: точки и круглая клавиатура. */
final class PinScreen {
    interface Listener {
        /** true - код принят, экран закрывается; false - ошибка, точки встряхиваются. */
        boolean onPin(PinScreen screen, String pin);
    }

    private static final int MAX = 8;
    private final Activity activity;
    private final Dialog dialog;
    private final TextView title;
    private final LinearLayout dots;
    private final StringBuilder entered = new StringBuilder();
    private final int length; // 0 - длина неизвестна (старый PIN), подтверждается кнопкой ✓
    private Listener listener;

    PinScreen(Activity a, String text, int pinLength, Listener l) {
        activity = a;
        length = pinLength;
        listener = l;
        dialog = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);

        FrameLayout root = new FrameLayout(a);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF4E8A6C, 0xFF244A40, 0xFF152B26}));

        LinearLayout column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView lock = label("\uD83D\uDD12", 36, Color.WHITE);
        column.addView(lock);
        title = label(text, 17, Color.WHITE);
        title.setPadding(dp(24), dp(14), dp(24), dp(18));
        column.addView(title);

        dots = new LinearLayout(a);
        dots.setGravity(Gravity.CENTER);
        column.addView(dots, new LinearLayout.LayoutParams(-1, dp(20)));

        String[][] keys = {{"1", ""}, {"2", "ABC"}, {"3", "DEF"}, {"4", "GHI"}, {"5", "JKL"}, {"6", "MNO"},
                {"7", "PQRS"}, {"8", "TUV"}, {"9", "WXYZ"}, {length == 0 ? "✓" : "", ""}, {"0", "+"}, {"⌫", ""}};
        LinearLayout row = null;
        for (int i = 0; i < keys.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(a);
                row.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
                rp.topMargin = i == 0 ? dp(36) : dp(14);
                column.addView(row, rp);
            }
            LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(dp(74), dp(74));
            kp.leftMargin = kp.rightMargin = dp(12);
            row.addView(key(keys[i][0], keys[i][1]), kp);
        }

        TextView cancel = label("Отмена", 16, 0xCCFFFFFF);
        cancel.setPadding(dp(24), dp(20), dp(24), dp(12));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        column.addView(cancel, new LinearLayout.LayoutParams(-2, -2));

        root.addView(column, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        dialog.setContentView(root);
        renderDots();
    }

    void show() {
        dialog.show();
    }

    /** Переход к следующему шагу (повтор нового PIN) без закрытия экрана. */
    void next(String text, Listener l) {
        listener = l;
        title.setText(text);
        entered.setLength(0);
        renderDots();
    }

    private View key(final String digit, String letters) {
        LinearLayout key = new LinearLayout(activity);
        key.setOrientation(LinearLayout.VERTICAL);
        key.setGravity(Gravity.CENTER);
        if (digit.length() == 0) return key;
        final boolean number = Character.isDigit(digit.charAt(0));
        key.addView(label(digit, number ? 30 : 24, Color.WHITE));
        if (number) {
            key.addView(label(letters, 10, 0xB8FFFFFF));
            StateListDrawable bg = new StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_pressed}, circle(0x4DFFFFFF));
            bg.addState(new int[]{}, circle(0x24FFFFFF));
            key.setBackground(bg);
        }
        key.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (number) push(digit);
                else if ("✓".equals(digit)) submit();
                else if (entered.length() > 0) {
                    entered.setLength(entered.length() - 1);
                    renderDots();
                }
            }
        });
        return key;
    }

    private void push(String digit) {
        if (entered.length() >= (length > 0 ? length : MAX)) return;
        entered.append(digit);
        renderDots();
        if (entered.length() == length) submit();
    }

    private void submit() {
        if (entered.length() < 4) {
            shake();
            return;
        }
        String pin = entered.toString();
        Listener current = listener;
        if (current.onPin(this, pin)) {
            // если слушатель перешёл к следующему шагу, экран остаётся открытым
            if (current == listener) dialog.dismiss();
        } else {
            shake();
        }
    }

    private void shake() {
        entered.setLength(0);
        renderDots();
        dots.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        dots.setTranslationX(0f);
        dots.animate().translationX(dp(12)).setInterpolator(new CycleInterpolator(3f)).setDuration(360).start();
    }

    private void renderDots() {
        dots.removeAllViews();
        int count = length > 0 ? length : Math.max(4, entered.length());
        for (int i = 0; i < count; i++) {
            View dot = new View(activity);
            GradientDrawable d = circle(i < entered.length() ? Color.WHITE : Color.TRANSPARENT);
            d.setStroke(dp(1.5f), i < entered.length() ? Color.WHITE : 0x66FFFFFF);
            dot.setBackground(d);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(13), dp(13));
            p.leftMargin = p.rightMargin = dp(9);
            dots.addView(dot, p);
        }
    }

    private TextView label(String text, int sp, int color) {
        TextView t = new TextView(activity);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private static GradientDrawable circle(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    private int dp(float v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
