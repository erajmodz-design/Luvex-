package com.luvex.player;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;

/** Выпадающее меню у кнопки в стиле Luvex: стекло, закруглённые углы, плавное раскрытие и прокрутка. */
public final class UiPopup {
    public interface OnPick {
        void onPick(int index);
    }

    private static final int AMBER = 0xFFE59A38;

    private UiPopup() {
    }

    private static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private static GradientDrawable shape(int color, int stroke, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        if (stroke != 0) g.setStroke(1, stroke);
        return g;
    }

    /**
     * @param glass true - полупрозрачный фон (чтобы меньше закрывать видео)
     * @param title необязательный заголовок меню
     */
    public static PopupWindow show(final View anchor, CharSequence title, CharSequence[] items, int checked,
                                   boolean glass, final OnPick cb) {
        final Context c = anchor.getContext();
        DisplayMetrics dm = c.getResources().getDisplayMetrics();

        final LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(shape(glass ? 0xD9141416 : 0xFA161618, 0xFF2E2E33, dp(c, 18)));
        card.setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6));

        if (title != null) {
            TextView t = new TextView(c);
            t.setText(title);
            t.setTextColor(0xFF8E8E93);
            t.setTextSize(12);
            t.setAllCaps(true);
            t.setLetterSpacing(0.06f);
            t.setPadding(dp(c, 12), dp(c, 8), dp(c, 12), dp(c, 6));
            card.addView(t);
        }

        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        final PopupWindow[] holder = new PopupWindow[1];

        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            boolean sel = i == checked;
            TextView row = new TextView(c);
            row.setText(sel ? items[i] + "   ✓" : items[i]);
            row.setTextColor(sel ? AMBER : Color.WHITE);
            row.setTextSize(15);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinWidth(dp(c, 170));
            row.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
            StateListDrawable bg = new StateListDrawable();
            bg.addState(new int[]{android.R.attr.state_pressed}, shape(0x33FFFFFF, 0, dp(c, 12)));
            bg.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
            row.setBackground(bg);
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    if (cb != null) cb.onPick(idx);
                    final PopupWindow pw = holder[0];
                    if (pw == null) return;
                    card.animate().alpha(0f).scaleX(0.92f).scaleY(0.92f).setDuration(120)
                            .withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    try {
                                        pw.dismiss();
                                    } catch (Exception ignored) {
                                    }
                                }
                            }).start();
                }
            });
            list.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        final int maxH = (int) (dm.heightPixels * 0.6f);
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.addView(list);
        card.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        // обёртка с отступом под тень
        FrameLayout wrap = new FrameLayout(c);
        int m = dp(c, 8);
        wrap.setPadding(m, m, m, m);
        wrap.addView(card);
        if (Build.VERSION.SDK_INT >= 21) card.setElevation(dp(c, 10));

        wrap.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels - dp(c, 24), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST));
        int pw = wrap.getMeasuredWidth();
        int ph = Math.min(wrap.getMeasuredHeight(), maxH);

        final PopupWindow popup = new PopupWindow(wrap, pw, ph, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        holder[0] = popup;

        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        boolean alignRight = (loc[0] + anchor.getWidth() / 2) > dm.widthPixels / 2;
        int spaceBelow = dm.heightPixels - (loc[1] + anchor.getHeight());
        boolean below = spaceBelow >= ph + dp(c, 12) || spaceBelow >= loc[1];

        int xoff = alignRight ? (anchor.getWidth() - pw + m) : -m;
        // не выходим за экран по горизонтали
        int absX = loc[0] + xoff;
        if (absX < dp(c, 6)) xoff += dp(c, 6) - absX;
        if (absX + pw > dm.widthPixels - dp(c, 6)) xoff -= (absX + pw) - (dm.widthPixels - dp(c, 6));
        int yoff = below ? -m + dp(c, 2) : -(anchor.getHeight() + ph) + m - dp(c, 2);

        card.setPivotX(alignRight ? card.getWidth() : 0);
        wrap.setAlpha(1f);
        popup.showAsDropDown(anchor, xoff, yoff);

        final boolean fAlignRight = alignRight, fBelow = below;
        card.setAlpha(0f);
        card.setScaleX(0.85f);
        card.setScaleY(0.85f);
        card.post(new Runnable() {
            @Override
            public void run() {
                card.setPivotX(fAlignRight ? card.getWidth() : 0);
                card.setPivotY(fBelow ? 0 : card.getHeight());
                card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(new OvershootInterpolator(0.9f)).start();
            }
        });
        return popup;
    }
}
