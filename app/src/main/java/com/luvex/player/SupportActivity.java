package com.luvex.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

public class SupportActivity extends Activity {

    private EditText editQuestion;
    private LinearLayout answerCard;
    private TextView txtAnswerTitle, txtAnswerBody;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_support);

        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
        }

        editQuestion = (EditText) findViewById(R.id.editSupportQuestion);
        answerCard = (LinearLayout) findViewById(R.id.supportAnswerCard);
        txtAnswerTitle = (TextView) findViewById(R.id.txtAnswerTitle);
        txtAnswerBody = (TextView) findViewById(R.id.txtAnswerBody);

        findViewById(R.id.btnSupportBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
                overridePendingTransition(R.anim.frost_pop_enter, R.anim.frost_exit);
            }
        });

        findViewById(R.id.btnSupportSend).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submitQuestion();
            }
        });

        editQuestion.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                    submitQuestion();
                    return true;
                }
                return false;
            }
        });

        findViewById(R.id.faqPlayback).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAnswer("Видео и звук",
                        "1. Для смены аудиодорожки нажмите иконку наушников/волны в верхней панели плеера.\n"
                        + "2. Встроенный движок LibVLC поддерживает MKV, MP4, AVI, WebM, FLV, TS, аудиодорожки AC3/DTS/EAC3 и 4K 10-bit.");
            }
        });

        findViewById(R.id.faqFilters).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAnswer("Фильтры и настройка цвета",
                        "Нажмите кнопку настроек (ползунки) в верхней панели плеера:\n"
                        + "• Во вкладке «Фильтры» доступно 20 цветовых пресетов.\n"
                        + "• Во вкладке «Настроить» — 18 параметров (яркость, контраст, температура, резкость, HSL, кривые).\n"
                        + "• Оранжевая точка на иконке показывает, что параметр изменён. Кнопка «Сброс» обнуляет всё.");
            }
        });

        findViewById(R.id.faqGestures).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAnswer("Жесты, перемотка и PiP",
                        "• Двойное нажатие слева или справа — перемотка назад/вперёд (шаг 5/10/15 сек меняется в Настройки → Шаг перемотки).\n"
                        + "• Свайп вверх/вниз слева — яркость, справа — громкость.\n"
                        + "• Сведение/разведение двумя пальцами — масштаб видео.\n"
                        + "• При сворачивании во время воспроизведения автоматически включается «Картинка в картинке».");
            }
        });

        findViewById(R.id.faqFiles).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showAnswer("Переименование и удаление",
                        "Нажмите на три точки «⋮» справа от любого видео в списке, чтобы переименовать файл, удалить его, добавить в Избранное, поделиться или сбросить сохранённую позицию.\n"
                        + "На Android 11–15 система покажет окно подтверждения для изменения или удаления файла.");
            }
        });

        findViewById(R.id.btnSupportTerms).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showTermsDialog(SupportActivity.this);
            }
        });

        findViewById(R.id.btnSupportPrivacy).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showPrivacyDialog(SupportActivity.this);
            }
        });
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        overridePendingTransition(R.anim.frost_pop_enter, R.anim.frost_exit);
    }

    private void submitQuestion() {
        String q = editQuestion.getText().toString().trim();
        if (q.isEmpty()) return;
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(editQuestion.getWindowToken(), 0);
        editQuestion.setText("");
        String[] res = matchAnswer(q.toLowerCase(Locale.getDefault()));
        showAnswer(res[0], res[1]);
    }

    private void showAnswer(String title, String body) {
        txtAnswerTitle.setText(title);
        txtAnswerBody.setText(body);
        answerCard.setAlpha(0f);
        answerCard.setScaleX(0.96f);
        answerCard.setScaleY(0.96f);
        answerCard.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }

    private String[] matchAnswer(String q) {
        if (q.contains("звук") || q.contains("аудио") || q.contains("дорож")) {
            return new String[]{"Звук и аудиодорожки",
                    "Чтобы переключить дорожку, нажмите значок аудио в верхней панели плеера. Громкость регулируется свайпом вверх/вниз по правой половине экрана."};
        }
        if (q.contains("фильтр") || q.contains("цвет") || q.contains("ярк") || q.contains("hsl") || q.contains("крив")) {
            return new String[]{"Фильтры и цветокоррекция",
                    "Откройте ползунки в верхней панели плеера: справа появится панель с 20 фильтрами и 18 настройками (включая HSL и Кривые)."};
        }
        if (q.contains("перемот") || q.contains("шаг") || q.contains("сек") || q.contains("жест")) {
            return new String[]{"Перемотка и жесты",
                    "Двойной тап по левому или правому краю перематывает видео. Шаг (5, 10 или 15 сек) настраивается в Настройки → Шаг перемотки."};
        }
        if (q.contains("переимен") || q.contains("удал") || q.contains("точк") || q.contains("подел")) {
            return new String[]{"Управление файлами",
                    "Нажмите «⋮» на карточке видео: доступны переименование, удаление, отправка, избранное, сброс позиции и свойства файла."};
        }
        if (q.contains("pip") || q.contains("картинк") || q.contains("окн") || q.contains("поворот")) {
            return new String[]{"Экран, поворот и PiP",
                    "Автоповорот при открытии и режим «Картинка в картинке» настраиваются в Настройки → ВИДЕО И ЭКРАН. В плеере также есть кнопка поворота и замок экрана."};
        }
        if (q.contains("истор") || q.contains("позиц") || q.contains("сброс")) {
            return new String[]{"История и позиция",
                    "Luvex запоминает место остановки для каждого видео. Очистить всю историю можно в Настройки → Очистить историю просмотров."};
        }
        if (q.contains("конфид") || q.contains("данн") || q.contains("приват") || q.contains("услов") || q.contains("интернет") || q.contains("реклам")) {
            return new String[]{"Приватность и условия",
                    "Luvex работает полностью офлайн, без рекламы и серверов. Полные тексты Условий использования и Политики конфиденциальности находятся в разделе «Документы» ниже."};
        }
        return new String[]{"Помощник Luvex",
                "По вашему запросу ничего точного не нашлось. Попробуйте спросить про звук, фильтры, перемотку, жесты, PiP, переименование или историю — либо выберите тему в «Частых вопросах» ниже."};
    }

    public static void showTermsDialog(Context ctx) {
        String terms = "1. Назначение приложения\n"
                + "Luvex — локальный видеоплеер для воспроизведения и базовой цветовой настройки видеофайлов, хранящихся на устройстве пользователя.\n\n"
                + "2. Ответственность пользователя\n"
                + "Вы самостоятельно несёте ответственность за наличие прав на воспроизведение, переименование и удаление файлов на своём устройстве.\n\n"
                + "3. Отказ от гарантий\n"
                + "Приложение предоставляется «как есть». Поддержка конкретных видео- и аудиокодеков зависит от аппаратных и системных декодеров вашего устройства.\n\n"
                + "4. Обновления\n"
                + "Функциональность и интерфейс могут обновляться в следующих версиях приложения.";
        new AlertDialog.Builder(ctx)
                .setTitle("Условия использования")
                .setMessage(terms)
                .setPositiveButton("Понятно", null)
                .show();
    }

    public static void showPrivacyDialog(Context ctx) {
        String privacy = "1. Отсутствие сбора данных\n"
                + "Luvex работает полностью автономно на вашем устройстве. Приложение не имеет доступа к интернету, не содержит рекламы, аналитики и трекеров.\n\n"
                + "2. Доступ к файлам\n"
                + "Разрешение на чтение видео используется исключительно для отображения списка ваших видеофайлов и их воспроизведения. Переименование и удаление выполняются только по вашему прямому действию.\n\n"
                + "3. Локальное хранение\n"
                + "Настройки плеера, список избранного и сохранённые позиции просмотра хранятся только в памяти приложения на вашем телефоне и удаляются при очистке данных или удалении Luvex.";
        new AlertDialog.Builder(ctx)
                .setTitle("Политика конфиденциальности")
                .setMessage(privacy)
                .setPositiveButton("Понятно", null)
                .show();
    }
    public static void showBugReportDialog(final Context ctx) {
        final String deviceInfo = "Luvex v1.0\nAndroid " + Build.VERSION.RELEASE
                + " (API " + Build.VERSION.SDK_INT + ")\nУстройство: "
                + Build.MANUFACTURER + " " + Build.MODEL;
        new AlertDialog.Builder(ctx)
                .setTitle("Сообщить об ошибке")
                .setMessage("Скопируйте данные устройства и опишите проблему на странице GitHub Issues:\n\n" + deviceInfo)
                .setPositiveButton("Открыть GitHub", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        copyText(ctx, "Luvex Device Info", deviceInfo);
                        try {
                            Intent i = new Intent(Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/erajmodz-design/Frost-/issues"));
                            ctx.startActivity(i);
                        } catch (Exception e) {
                            Toast.makeText(ctx, "Данные скопированы", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNeutralButton("Скопировать данные", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        copyText(ctx, "Luvex Device Info", deviceInfo);
                        Toast.makeText(ctx, "Данные устройства скопированы", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    public static void showDonateDialog(final Context ctx) {
        final String walletUsdtTon = "UQAXIoaRlQdfRzkrLuNG5FwWBZI4TRcvs5JHsdnifjNucs5R";
        new AlertDialog.Builder(ctx)
                .setTitle("Поддержать автора")
                .setMessage("Luvex создаётся без рекламы и подписок.\n\nUSDT (только сеть TON, Memo не требуется):\n"
                        + walletUsdtTon
                        + "\n\nМин. сумма: 0,01 USDT. Также можно поддержать проект звездой на GitHub.")
                .setPositiveButton("Скопировать адрес", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        copyText(ctx, "Luvex USDT (TON)", walletUsdtTon);
                        Toast.makeText(ctx, "Адрес USDT (TON) скопирован", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNeutralButton("★ GitHub", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            ctx.startActivity(new Intent(Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/erajmodz-design/Frost-")));
                        } catch (Exception ignored) {}
                    }
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    private static void copyText(Context ctx, String label, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
        } catch (Exception ignored) {}
    }

}
