package com.albaqarah.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.view.ContextThemeWrapper;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/** The "go to page" grid and the recitation-mode dialog. */
final class Dialogs {

    interface PageChosen {
        void onPage(int page);
    }

    interface ModeChosen {
        void onPageMode();

        void onRange(int start, int end, int repeats);
    }

    private static final int GREEN = 0xFF1B5E20;
    private static final int GOLD = 0xFFE3C46A;

    private Dialogs() {}

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }

    private static int theme(boolean night) {
        return night ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
    }

    private static GradientDrawable rounded(int fill, int stroke, int radius, int strokeWidth) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radius);
        if (strokeWidth > 0) d.setStroke(strokeWidth, stroke);
        return d;
    }

    private static View withRipple(View v, GradientDrawable bg) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), bg, null));
        v.setClickable(true);
        v.setFocusable(true);
        return v;
    }

    // ------------------------------------------------------------------
    // Go to page: a grid of big tiles, one per page
    // ------------------------------------------------------------------

    static void showPagePicker(Activity a, boolean night, int currentPage, PageChosen callback) {
        RecyclerView grid = new RecyclerView(a);
        grid.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        grid.setLayoutManager(new GridLayoutManager(a, 4));
        int pad = dp(a, 8);
        grid.setPadding(pad, pad, pad, pad);
        grid.setClipToPadding(false);

        AlertDialog dialog = new AlertDialog.Builder(a, theme(night))
                .setTitle("انتقل إلى صفحة")
                .setView(grid)
                .setNegativeButton("إغلاق", null)
                .create();

        int textMain = night ? 0xFFEDEDED : 0xFF1F1F1F;
        int textSub = night ? 0xFFAAAAAA : 0xFF6B6B6B;
        int tileBg = night ? 0xFF2A2A2A : 0xFFF6F1E1;
        int tileStroke = night ? 0xFF3A3A3A : 0xFFE4DCC2;

        grid.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override
            public int getItemCount() {
                return PageData.PAGE_COUNT;
            }

            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                LinearLayout tile = new LinearLayout(a);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 72));
                int m = dp(a, 4);
                lp.setMargins(m, m, m, m);
                tile.setLayoutParams(lp);

                TextView number = new TextView(a);
                number.setTextSize(22);
                number.setTypeface(Typeface.DEFAULT_BOLD);
                number.setGravity(Gravity.CENTER);
                TextView verses = new TextView(a);
                verses.setTextSize(11);
                verses.setGravity(Gravity.CENTER);
                tile.addView(number);
                tile.addView(verses);
                return new RecyclerView.ViewHolder(tile) {};
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                int page = position + PageData.FIRST_PAGE;
                LinearLayout tile = (LinearLayout) holder.itemView;
                TextView number = (TextView) tile.getChildAt(0);
                TextView verses = (TextView) tile.getChildAt(1);
                boolean current = page == currentPage;
                number.setText(PageData.arabicNumber(page));
                verses.setText("آية " + PageData.versesShort(page));
                number.setTextColor(current ? Color.WHITE : textMain);
                verses.setTextColor(current ? GOLD : textSub);
                withRipple(tile, current
                        ? rounded(GREEN, GREEN, dp(a, 14), 0)
                        : rounded(tileBg, tileStroke, dp(a, 14), dp(a, 1)));
                tile.setContentDescription(PageData.pageLabel(page) + "، الآيات " + PageData.versesShort(page));
                tile.setOnClickListener(v -> {
                    dialog.dismiss();
                    callback.onPage(page);
                });
            }
        });

        dialog.show();
        grid.scrollToPosition(Math.max(0, currentPage - PageData.FIRST_PAGE - 4));
    }

    // ------------------------------------------------------------------
    // Recitation mode: repeat this page, or pages A to B
    // ------------------------------------------------------------------

    static void showModeDialog(Activity a, boolean night, int mode, int start, int end,
                               int repeats, int currentPage, ModeChosen callback) {
        int textMain = night ? 0xFFEDEDED : 0xFF1F1F1F;
        int textSub = night ? 0xFFAAAAAA : 0xFF6B6B6B;
        int cardBg = night ? 0xFF2A2A2A : 0xFFF6F1E1;
        int cardStroke = night ? 0xFF3A3A3A : 0xFFE4DCC2;

        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(a, 16);
        root.setPadding(pad, dp(a, 8), pad, 0);

        // Two big option cards
        LinearLayout pageCard = optionCard(a, "تكرار الصفحة الحالية",
                "تتكرر تلاوة الصفحة التي أمامك حتى تنتقل لصفحة أخرى", textMain, textSub);
        LinearLayout rangeCard = optionCard(a, "من صفحة إلى صفحة",
                "تنتقل الصفحات والتلاوة تلقائياً من البداية للنهاية ثم تعيد من البداية",
                textMain, textSub);
        root.addView(pageCard);
        root.addView(rangeCard);

        // Range pickers (only visible when "from page to page" is chosen)
        LinearLayout rangeBox = new LinearLayout(a);
        rangeBox.setOrientation(LinearLayout.VERTICAL);
        rangeBox.setPadding(0, dp(a, 8), 0, 0);

        LinearLayout pickers = new LinearLayout(a);
        pickers.setOrientation(LinearLayout.HORIZONTAL);
        pickers.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        String[] pageNames = new String[PageData.PAGE_COUNT];
        for (int i = 0; i < pageNames.length; i++) {
            pageNames[i] = PageData.pageLabel(i + PageData.FIRST_PAGE);
        }
        String[] repeatNames = new String[5];
        for (int i = 0; i < 5; i++) repeatNames[i] = PageData.repeatsLabel(i + 1);

        int initialStart = mode == PageData.MODE_RANGE ? start : currentPage;
        int initialEnd = mode == PageData.MODE_RANGE ? end : PageData.LAST_PAGE;

        // Themed context so the wheel text is readable in night mode too.
        Context themed = new ContextThemeWrapper(a, night
                ? android.R.style.Theme_Material : android.R.style.Theme_Material_Light);
        NumberPicker fromPicker = picker(themed, pageNames, initialStart - PageData.FIRST_PAGE);
        NumberPicker toPicker = picker(themed, pageNames, initialEnd - PageData.FIRST_PAGE);
        NumberPicker repeatPicker = picker(themed, repeatNames, repeats - 1);

        pickers.addView(labeled(a, "من", fromPicker, textSub));
        pickers.addView(labeled(a, "إلى", toPicker, textSub));
        pickers.addView(labeled(a, "تكرار كل صفحة", repeatPicker, textSub));
        rangeBox.addView(pickers);

        TextView summary = new TextView(a);
        summary.setTextSize(14);
        summary.setTextColor(night ? GOLD : GREEN);
        summary.setGravity(Gravity.CENTER);
        summary.setPadding(0, dp(a, 6), 0, dp(a, 4));
        rangeBox.addView(summary);
        root.addView(rangeBox);

        final int[] chosen = {mode};

        Runnable refresh = () -> {
            int from = fromPicker.getValue() + PageData.FIRST_PAGE;
            int to = toPicker.getValue() + PageData.FIRST_PAGE;
            if (to < from) {
                toPicker.setValue(fromPicker.getValue());
                to = from;
            }
            summary.setText("الآيات " + PageData.arabicNumber(PageData.firstVerse(from))
                    + " – " + PageData.arabicNumber(PageData.lastVerse(to))
                    + "  ·  " + PageData.arabicNumber(to - from + 1) + " صفحة");
            boolean range = chosen[0] == PageData.MODE_RANGE;
            styleCard(a, pageCard, !range, cardBg, cardStroke);
            styleCard(a, rangeCard, range, cardBg, cardStroke);
            rangeBox.setVisibility(range ? View.VISIBLE : View.GONE);
        };
        fromPicker.setOnValueChangedListener((p, o, n) -> refresh.run());
        toPicker.setOnValueChangedListener((p, o, n) -> {
            if (n < fromPicker.getValue()) fromPicker.setValue(n);
            refresh.run();
        });
        pageCard.setOnClickListener(v -> { chosen[0] = PageData.MODE_PAGE; refresh.run(); });
        rangeCard.setOnClickListener(v -> { chosen[0] = PageData.MODE_RANGE; refresh.run(); });
        refresh.run();

        new AlertDialog.Builder(a, theme(night))
                .setTitle("طريقة التلاوة")
                .setView(root)
                .setPositiveButton("تأكيد", (d, w) -> {
                    if (chosen[0] == PageData.MODE_RANGE) {
                        callback.onRange(fromPicker.getValue() + PageData.FIRST_PAGE,
                                toPicker.getValue() + PageData.FIRST_PAGE,
                                repeatPicker.getValue() + 1);
                    } else {
                        callback.onPageMode();
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private static LinearLayout optionCard(Activity a, String title, String desc, int textMain, int textSub) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 14);
        card.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(a, 6), 0, dp(a, 6));
        card.setLayoutParams(lp);

        TextView t = new TextView(a);
        t.setText(title);
        t.setTextSize(17);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(textMain);
        TextView d = new TextView(a);
        d.setText(desc);
        d.setTextSize(13);
        d.setTextColor(textSub);
        d.setPadding(0, dp(a, 3), 0, 0);
        card.addView(t);
        card.addView(d);
        return card;
    }

    private static void styleCard(Activity a, LinearLayout card, boolean selected, int bg, int stroke) {
        withRipple(card, selected
                ? rounded(bg, GREEN, dp(a, 16), dp(a, 3))
                : rounded(bg, stroke, dp(a, 16), dp(a, 1)));
        ((TextView) card.getChildAt(0)).setText(
                (selected ? "◉  " : "○  ") + stripMark(((TextView) card.getChildAt(0)).getText().toString()));
    }

    private static String stripMark(String s) {
        if (s.startsWith("◉  ") || s.startsWith("○  ")) return s.substring(3);
        return s;
    }

    private static NumberPicker picker(Context c, String[] values, int initial) {
        NumberPicker p = new NumberPicker(c);
        p.setMinValue(0);
        p.setMaxValue(values.length - 1);
        p.setDisplayedValues(values);
        p.setValue(Math.max(0, Math.min(values.length - 1, initial)));
        p.setWrapSelectorWheel(false);
        p.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        return p;
    }

    private static View labeled(Activity a, String label, View v, int textSub) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextSize(13);
        t.setTextColor(textSub);
        t.setGravity(Gravity.CENTER);
        col.addView(t);
        col.addView(v);
        return col;
    }
}
