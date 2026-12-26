package com.my3dstudio.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Locale;

/**
 * UIManager centralizes the MY 3D STUDIO dark charcoal design system tokens and
 * builds reusable, touch-friendly (44dp-48dp hit target) studio controls and dialogs.
 */
public final class UIManager {
    // Independent MY 3D STUDIO Design System Tokens
    public static final int COLOR_BG_CHARCOAL = Color.parseColor("#14161B");
    public static final int COLOR_PANEL_SURFACE = Color.parseColor("#EB1B1F27");
    public static final int COLOR_PANEL_ELEVATED = Color.parseColor("#FF232833");
    public static final int COLOR_PANEL_BORDER = Color.parseColor("#2EFFFFFF");
    public static final int COLOR_DIVIDER = Color.parseColor("#1FFFFFFF");
    public static final int COLOR_TEXT_PRIMARY = Color.parseColor("#F1F4F8");
    public static final int COLOR_TEXT_SECONDARY = Color.parseColor("#9BA4B5");
    public static final int COLOR_ACCENT_AMBER = Color.parseColor("#F08C3A");
    public static final int COLOR_ACCENT_BG = Color.parseColor("#30F08C3A");
    public static final int COLOR_BTN_IDLE = Color.parseColor("#2A2F3A");
    public static final int COLOR_DANGER = Color.parseColor("#E05A5A");
    public static final int COLOR_DANGER_BG = Color.parseColor("#2CE05A5A");
    public static final int COLOR_SUCCESS = Color.parseColor("#52C472");

    public static final int COLOR_AXIS_X = Color.parseColor("#E05252");
    public static final int COLOR_AXIS_Y = Color.parseColor("#52C472");
    public static final int COLOR_AXIS_Z = Color.parseColor("#4A90E2");

    public interface FloatConsumer {
        void accept(float value);
    }

    public interface StringConsumer {
        void accept(String value);
    }

    private UIManager() {}

    public static int dp(Context ctx, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable panelBackground(Context ctx, int fillColor, int borderColor, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fillColor);
        d.setCornerRadius(dp(ctx, radiusDp));
        d.setStroke(dp(ctx, 1f), borderColor);
        return d;
    }

    public static TextView createChipButton(Context ctx, String label, boolean active) {
        TextView btn = new TextView(ctx);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setGravity(Gravity.CENTER);
        btn.setMinHeight(dp(ctx, 40f));
        btn.setMinWidth(dp(ctx, 56f));
        int hPad = dp(ctx, 12f);
        btn.setPadding(hPad, 0, hPad, 0);
        btn.setClickable(true);
        btn.setFocusable(true);
        styleChip(ctx, btn, active);
        return btn;
    }

    public static void styleChip(Context ctx, TextView btn, boolean active) {
        if (active) {
            btn.setTextColor(COLOR_ACCENT_AMBER);
            btn.setBackground(panelBackground(ctx, COLOR_ACCENT_BG, COLOR_ACCENT_AMBER, 9f));
        } else {
            btn.setTextColor(COLOR_TEXT_PRIMARY);
            btn.setBackground(panelBackground(ctx, COLOR_BTN_IDLE, COLOR_PANEL_BORDER, 9f));
        }
    }

    public static TextView createDangerButton(Context ctx, String label) {
        TextView btn = createChipButton(ctx, label, false);
        btn.setTextColor(COLOR_DANGER);
        btn.setBackground(panelBackground(ctx, COLOR_DANGER_BG, COLOR_DANGER, 9f));
        return btn;
    }

    public static TextView createSectionLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text.toUpperCase(Locale.US));
        tv.setTextColor(COLOR_TEXT_SECONDARY);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setLetterSpacing(0.09f);
        tv.setPadding(0, dp(ctx, 8f), 0, dp(ctx, 4f));
        return tv;
    }

    public static View createDivider(Context ctx) {
        View v = new View(ctx);
        v.setBackgroundColor(COLOR_DIVIDER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 1f));
        lp.topMargin = dp(ctx, 6f);
        lp.bottomMargin = dp(ctx, 6f);
        v.setLayoutParams(lp);
        return v;
    }

    public static View createBrandHeader(Context ctx, String appName, String tagline, String badge) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(ctx, 12f), dp(ctx, 7f), dp(ctx, 12f), dp(ctx, 7f));
        box.setBackground(panelBackground(ctx, COLOR_PANEL_SURFACE, COLOR_PANEL_BORDER, 11f));

        LinearLayout titleRow = new LinearLayout(ctx);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(ctx);
        title.setText(appName);
        title.setTextColor(COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.06f);
        titleRow.addView(title);

        TextView tag = new TextView(ctx);
        tag.setText(badge);
        tag.setTextColor(COLOR_ACCENT_AMBER);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tag.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tag.setPadding(dp(ctx, 5f), dp(ctx, 1.5f), dp(ctx, 5f), dp(ctx, 1.5f));
        tag.setBackground(panelBackground(ctx, COLOR_ACCENT_BG, COLOR_ACCENT_AMBER, 5f));
        LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tagLp.leftMargin = dp(ctx, 7f);
        titleRow.addView(tag, tagLp);

        TextView sub = new TextView(ctx);
        sub.setText(tagline);
        sub.setTextColor(COLOR_TEXT_SECONDARY);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        sub.setLetterSpacing(0.08f);
        sub.setPadding(0, dp(ctx, 1.5f), 0, 0);

        box.addView(titleRow);
        box.addView(sub);
        return box;
    }

    /**
     * Builds a touch-friendly axis numeric stepper row: [X] [-] [ 1.00 ] [+]
     */
    public static View createAxisStepperRow(
            Context ctx,
            String axisLabel,
            int axisColor,
            float currentValue,
            float step,
            String unitSuffix,
            FloatConsumer onValueChanged
    ) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(ctx, 5f);
        row.setLayoutParams(rowLp);

        TextView badge = new TextView(ctx);
        badge.setText(axisLabel);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(panelBackground(ctx, axisColor, axisColor, 6f));
        row.addView(badge, new LinearLayout.LayoutParams(dp(ctx, 26f), dp(ctx, 32f)));

        TextView minusBtn = new TextView(ctx);
        minusBtn.setText("−");
        minusBtn.setTextColor(COLOR_TEXT_PRIMARY);
        minusBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        minusBtn.setGravity(Gravity.CENTER);
        minusBtn.setBackground(panelBackground(ctx, COLOR_BTN_IDLE, COLOR_PANEL_BORDER, 7f));
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(dp(ctx, 40f), dp(ctx, 36f));
        mLp.leftMargin = dp(ctx, 6f);
        row.addView(minusBtn, mLp);

        TextView valueView = new TextView(ctx);
        valueView.setText(String.format(Locale.US, "%.2f%s", currentValue, unitSuffix));
        valueView.setTextColor(COLOR_TEXT_PRIMARY);
        valueView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        valueView.setTypeface(Typeface.MONOSPACE);
        valueView.setGravity(Gravity.CENTER);
        valueView.setBackground(panelBackground(ctx, COLOR_PANEL_ELEVATED, COLOR_PANEL_BORDER, 7f));
        LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(0, dp(ctx, 36f), 1f);
        vLp.leftMargin = dp(ctx, 5f);
        vLp.rightMargin = dp(ctx, 5f);
        row.addView(valueView, vLp);

        TextView plusBtn = new TextView(ctx);
        plusBtn.setText("+");
        plusBtn.setTextColor(COLOR_TEXT_PRIMARY);
        plusBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        plusBtn.setGravity(Gravity.CENTER);
        plusBtn.setBackground(panelBackground(ctx, COLOR_BTN_IDLE, COLOR_PANEL_BORDER, 7f));
        row.addView(plusBtn, new LinearLayout.LayoutParams(dp(ctx, 40f), dp(ctx, 36f)));

        final float[] val = {currentValue};
        Runnable updateText = () -> valueView.setText(String.format(Locale.US, "%.2f%s", val[0], unitSuffix));

        minusBtn.setOnClickListener(v -> {
            val[0] -= step;
            updateText.run();
            onValueChanged.accept(val[0]);
        });
        plusBtn.setOnClickListener(v -> {
            val[0] += step;
            updateText.run();
            onValueChanged.accept(val[0]);
        });
        valueView.setOnClickListener(v -> showNumberDialog(ctx, axisLabel + " Value", val[0], newVal -> {
            val[0] = newVal;
            updateText.run();
            onValueChanged.accept(val[0]);
        }));

        return row;
    }

    /**
     * Builds a labeled horizontal slider bound to a float range [min, max].
     */
    public static View createSliderRow(
            Context ctx,
            String label,
            float min,
            float max,
            float currentValue,
            String format,
            FloatConsumer onValueChanged
    ) {
        LinearLayout col = new LinearLayout(ctx);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        colLp.bottomMargin = dp(ctx, 8f);
        col.setLayoutParams(colLp);

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView labelTv = new TextView(ctx);
        labelTv.setText(label);
        labelTv.setTextColor(COLOR_TEXT_PRIMARY);
        labelTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        header.addView(labelTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView valTv = new TextView(ctx);
        valTv.setText(String.format(Locale.US, format, currentValue));
        valTv.setTextColor(COLOR_ACCENT_AMBER);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        valTv.setTypeface(Typeface.MONOSPACE);
        header.addView(valTv);
        col.addView(header);

        SeekBar seek = new SeekBar(ctx);
        seek.setMax(200);
        float norm = (currentValue - min) / Math.max(1e-5f, (max - min));
        seek.setProgress(Math.round(Math.max(0f, Math.min(1f, norm)) * 200f));
        seek.setPadding(dp(ctx, 6f), dp(ctx, 6f), dp(ctx, 6f), dp(ctx, 4f));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float v = min + (max - min) * (progress / 200f);
                valTv.setText(String.format(Locale.US, format, v));
                onValueChanged.accept(v);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {}

            @Override
            public void onStopTrackingTouch(SeekBar bar) {}
        });
        col.addView(seek, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return col;
    }

    public static void showTextInputDialog(Context ctx, String title, String initial, StringConsumer onConfirm) {
        EditText input = new EditText(ctx);
        input.setText(initial);
        input.setSingleLine(true);
        input.setTextColor(COLOR_TEXT_PRIMARY);
        input.setSelectAllOnFocus(true);
        int pad = dp(ctx, 16f);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Apply", (d, w) -> {
                    String txt = input.getText() != null ? input.getText().toString().trim() : "";
                    if (!txt.isEmpty()) {
                        onConfirm.accept(txt);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static void showNumberDialog(Context ctx, String title, float initial, FloatConsumer onConfirm) {
        EditText input = new EditText(ctx);
        input.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        input.setText(String.format(Locale.US, "%.2f", initial));
        input.setSelectAllOnFocus(true);
        input.setTextColor(COLOR_TEXT_PRIMARY);
        int pad = dp(ctx, 16f);
        input.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setView(input)
                .setPositiveButton("Set", (d, w) -> {
                    try {
                        float parsed = Float.parseFloat(input.getText().toString().trim());
                        if (Float.isFinite(parsed)) {
                            onConfirm.accept(parsed);
                        }
                    } catch (NumberFormatException ignored) {
                        // Ignore malformed user entry safely
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
