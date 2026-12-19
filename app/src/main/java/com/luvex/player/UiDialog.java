package com.luvex.player;

import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Окно в стиле Luvex: тёмная карточка, фирменная иконка сверху, плавное появление.
 * API повторяет AlertDialog.Builder, чтобы им можно было заменить системные окна.
 */
public class UiDialog extends Dialog {
    private static final int BG = 0xFF161618;
    private static final int STROKE = 0xFF2A2A2E;
    private static final int ROW = 0xFF1E1E22;
    private static final int ROW_PRESSED = 0xFF2C2C32;
    private static final int AMBER = 0xFFE59A38;

    private View card;
    private boolean dismissing = false;

    private UiDialog(Context c) {
        super(c);
    }

    private static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    private static GradientDrawable rounded(int color, int strokeColor, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        if (strokeColor != 0) g.setStroke(1, strokeColor);
        return g;
    }

    private static StateListDrawable pressable(int normal, int pressed, float radiusPx) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, rounded(pressed, 0, radiusPx));
        s.addState(new int[]{}, rounded(normal, 0, radiusPx));
        return s;
    }

    @Override
    public void dismiss() {
        if (dismissing || card == null || !isShowing()) {
            if (!dismissing) super.dismiss();
            return;
        }
        dismissing = true;
        card.animate().cancel();
        card.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).translationY(dp(getContext(), 10))
                .setDuration(150).setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            UiDialog.super.dismiss();
                        } catch (Exception ignored) {
                        }
                    }
                }).start();
    }

    public static class Builder {
        private final Context ctx;
        private CharSequence title, message;
        private CharSequence[] items;
        private int checked = -1;
        private boolean singleChoice = false;
        private DialogInterface.OnClickListener itemListener;
        private View customView;
        private CharSequence posText, negText, neuText;
        private DialogInterface.OnClickListener posL, negL, neuL;
        private boolean cancelable = true;

        public Builder(Context c) {
            this.ctx = c;
        }

        public Builder setTitle(CharSequence t) {
            title = t;
            return this;
        }

        public Builder setMessage(CharSequence m) {
            message = m;
            return this;
        }

        public Builder setItems(CharSequence[] it, DialogInterface.OnClickListener l) {
            items = it;
            itemListener = l;
            singleChoice = false;
            return this;
        }

        public Builder setSingleChoiceItems(CharSequence[] it, int checkedItem, DialogInterface.OnClickListener l) {
            items = it;
            itemListener = l;
            checked = checkedItem;
            singleChoice = true;
            return this;
        }

        public Builder setView(View v) {
            customView = v;
            return this;
        }

        public Builder setPositiveButton(CharSequence t, DialogInterface.OnClickListener l) {
            posText = t;
            posL = l;
            return this;
        }

        public Builder setNegativeButton(CharSequence t, DialogInterface.OnClickListener l) {
            negText = t;
            negL = l;
            return this;
        }

        public Builder setNeutralButton(CharSequence t, DialogInterface.OnClickListener l) {
            neuText = t;
            neuL = l;
            return this;
        }

        public Builder setCancelable(boolean c) {
            cancelable = c;
            return this;
        }

        public UiDialog show() {
            UiDialog d = create();
            d.show();
            return d;
        }

        public UiDialog create() {
            final Context c = ctx;
            final UiDialog dlg = new UiDialog(c);
            dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dlg.setCancelable(cancelable);

            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            int cardW = Math.min(dm.widthPixels - dp(c, 40), dp(c, 420));

            FrameLayout root = new FrameLayout(c);
            root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(rounded(BG, STROKE, dp(c, 26)));
            card.setPadding(dp(c, 20), dp(c, 22), dp(c, 20), dp(c, 16));
            if (Build.VERSION.SDK_INT >= 21) card.setElevation(dp(c, 16));
            FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.gravity = Gravity.CENTER;
            root.addView(card, clp);
            dlg.card = card;

            // --- фирменная иконка ---
            final ImageView icon = new ImageView(c);
            icon.setImageResource(R.drawable.ic_header_logo);
            icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
            int is = dp(c, 52);
            if (Build.VERSION.SDK_INT >= 21) {
                final float r = dp(c, 14);
                icon.setClipToOutline(true);
                icon.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View v, Outline o) {
                        o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r);
                    }
                });
            }
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(is, is);
            ilp.gravity = Gravity.CENTER_HORIZONTAL;
            card.addView(icon, ilp);

            // --- заголовок ---
            if (title != null) {
                TextView t = new TextView(c);
                t.setText(title);
                t.setTextColor(Color.WHITE);
                t.setTextSize(19);
                t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                t.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tl.topMargin = dp(c, 12);
                card.addView(t, tl);
            }

            int maxBody = (int) (dm.heightPixels * 0.52f);

            // --- сообщение ---
            if (message != null) {
                TextView m = new TextView(c);
                m.setText(message);
                m.setTextColor(0xFFC7C7CC);
                m.setTextSize(14.5f);
                m.setLineSpacing(0, 1.12f);
                m.setGravity(message.length() > 140 ? Gravity.START : Gravity.CENTER_HORIZONTAL);
                ScrollView sv = new ScrollView(c);
                sv.setVerticalScrollBarEnabled(false);
                sv.addView(m);
                LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ml.topMargin = dp(c, 10);
                card.addView(new MaxHeight(c, sv, maxBody), ml);
            }

            // --- свой View (например, поле ввода) ---
            if (customView != null) {
                if (customView.getParent() instanceof ViewGroup) {
                    ((ViewGroup) customView.getParent()).removeView(customView);
                }
                LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                vl.topMargin = dp(c, 12);
                card.addView(customView, vl);
            }

            // --- список пунктов ---
            if (items != null) {
                LinearLayout list = new LinearLayout(c);
                list.setOrientation(LinearLayout.VERTICAL);
                final List<TextView> rows = new ArrayList<TextView>();
                for (int i = 0; i < items.length; i++) {
                    final int idx = i;
                    final TextView row = new TextView(c);
                    boolean sel = singleChoice && i == checked;
                    row.setText(sel ? items[i] + "   ✓" : items[i]);
                    row.setTextColor(sel ? AMBER : Color.WHITE);
                    row.setTextSize(15.5f);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 14));
                    row.setBackground(pressable(ROW, ROW_PRESSED, dp(c, 14)));
                    row.setClickable(true);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (itemListener != null) itemListener.onClick(dlg, idx);
                            if (!singleChoice) dlg.dismiss();
                        }
                    });
                    LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rl.topMargin = dp(c, 6);
                    list.addView(row, rl);
                    rows.add(row);
                }
                ScrollView sv = new ScrollView(c);
                sv.setVerticalScrollBarEnabled(false);
                sv.addView(list);
                LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ll.topMargin = dp(c, 8);
                card.addView(new MaxHeight(c, sv, maxBody), ll);
            }

            // --- кнопки ---
            int count = (posText != null ? 1 : 0) + (negText != null ? 1 : 0) + (neuText != null ? 1 : 0);
            if (count > 0) {
                LinearLayout btns = new LinearLayout(c);
                btns.setOrientation(count > 2 ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                bl.topMargin = dp(c, 14);
                card.addView(btns, bl);

                if (neuText != null) addButton(c, dlg, btns, neuText, neuL, DialogInterface.BUTTON_NEUTRAL, false, count);
                if (negText != null) addButton(c, dlg, btns, negText, negL, DialogInterface.BUTTON_NEGATIVE, false, count);
                if (posText != null) addButton(c, dlg, btns, posText, posL, DialogInterface.BUTTON_POSITIVE, true, count);
            }

            dlg.setContentView(root);
            Window w = dlg.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                w.setDimAmount(0.68f);
            }

            final LinearLayout cardF = card;
            dlg.setOnShowListener(new DialogInterface.OnShowListener() {
                @Override
                public void onShow(DialogInterface d) {
                    cardF.setAlpha(0f);
                    cardF.setScaleX(0.9f);
                    cardF.setScaleY(0.9f);
                    cardF.setTranslationY(dp(c, 26));
                    cardF.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                            .setDuration(300).setInterpolator(new OvershootInterpolator(1.05f)).start();
                    icon.setScaleX(0.6f);
                    icon.setScaleY(0.6f);
                    icon.animate().scaleX(1f).scaleY(1f).setStartDelay(90).setDuration(360)
                            .setInterpolator(new OvershootInterpolator(2.2f)).start();
                }
            });
            return dlg;
        }

        private void addButton(final Context c, final UiDialog dlg, LinearLayout parent, CharSequence text,
                               final DialogInterface.OnClickListener l, final int which, boolean primary, int count) {
            TextView b = new TextView(c);
            b.setText(text);
            b.setGravity(Gravity.CENTER);
            b.setTextSize(15);
            b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            b.setClickable(true);
            if (primary) {
                b.setTextColor(0xFF1A1206);
                b.setBackground(pressable(AMBER, 0xFFC9822A, dp(c, 16)));
            } else {
                b.setTextColor(0xFFE5E5EA);
                b.setBackground(pressable(ROW, ROW_PRESSED, dp(c, 16)));
            }
            b.setPadding(dp(c, 12), dp(c, 13), dp(c, 12), dp(c, 13));
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (l != null) l.onClick(dlg, which);
                    dlg.dismiss();
                }
            });
            LinearLayout.LayoutParams lp;
            if (count > 2) {
                lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(c, 8);
            } else {
                lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.leftMargin = dp(c, 4);
                lp.rightMargin = dp(c, 4);
            }
            parent.addView(b, lp);
        }
    }

    /** Контейнер, ограничивающий высоту содержимого. */
    private static class MaxHeight extends FrameLayout {
        private final int maxH;

        MaxHeight(Context c, View child, int maxH) {
            super(c);
            this.maxH = maxH;
            addView(child, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        @Override
        protected void onMeasure(int w, int h) {
            int hs = MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST);
            super.onMeasure(w, hs);
        }
    }
}
