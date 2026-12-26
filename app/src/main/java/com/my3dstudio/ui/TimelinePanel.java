package com.my3dstudio.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.my3dstudio.animation.AnimationEngine;
import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.scene.SceneManager;
import com.my3dstudio.timeline.TimelineEngine;

import java.util.Locale;

/**
 * Collapsible mobile Animation Timeline strip wired directly to
 * {@link TimelineEngine} and {@link AnimationEngine}.
 */
public final class TimelinePanel {
    public interface Listener {
        void onFrameChanged(int frame);
        void onPlaybackToggled(boolean playing);
        void onCloseRequested();
    }

    private final Context ctx;
    private final CoreEngine engine;
    private final Listener listener;
    private final LinearLayout root;
    private final TextView frameLabel;
    private final TextView playBtn;
    private final TextView fpsBtn;
    private final TextView keyInfo;
    private final SeekBar scrubber;

    public TimelinePanel(Context ctx, CoreEngine engine, Listener listener) {
        this.ctx = ctx;
        this.engine = engine;
        this.listener = listener;

        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UIManager.panelBackground(
                ctx, UIManager.COLOR_PANEL_SURFACE, UIManager.COLOR_PANEL_BORDER, 13f));
        int pad = UIManager.dp(ctx, 8f);
        root.setPadding(pad, pad, pad, pad);

        // Top controls row
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView prevBtn = compactBtn("◀");
        prevBtn.setOnClickListener(v -> {
            engine.getTimelineEngine().stepBackward();
            evaluateAndNotify();
        });

        playBtn = compactBtn("▶");
        playBtn.setOnClickListener(v -> {
            boolean p = engine.getTimelineEngine().togglePlaying();
            refresh();
            listener.onPlaybackToggled(p);
        });

        TextView nextBtn = compactBtn("▶|");
        nextBtn.setOnClickListener(v -> {
            engine.getTimelineEngine().stepForward();
            evaluateAndNotify();
        });

        TextView keyBtn = compactBtn("+ KEY");
        keyBtn.setOnClickListener(v -> {
            SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
            if (sel != null) {
                engine.getAnimationEngine().insertKeyframe(sel, engine.getTimelineEngine().getCurrentFrame());
                refresh();
            }
        });

        TextView delKeyBtn = compactBtn("− KEY");
        delKeyBtn.setOnClickListener(v -> {
            SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
            if (sel != null) {
                engine.getAnimationEngine().deleteKeyframe(sel.id, engine.getTimelineEngine().getCurrentFrame());
                refresh();
            }
        });

        TextView camKeyBtn = compactBtn("+CAM");
        camKeyBtn.setOnClickListener(v -> {
            engine.getAnimationEngine().insertCameraKeyframe(
                    engine.getCameraManager(), engine.getTimelineEngine().getCurrentFrame());
            refresh();
        });

        fpsBtn = compactBtn("24 FPS");
        fpsBtn.setOnClickListener(v -> {
            TimelineEngine tl = engine.getTimelineEngine();
            float f = tl.getFps();
            float next = (f < 20f) ? 24f : (f < 28f) ? 30f : (f < 50f) ? 60f : 12f;
            tl.setFps(next);
            refresh();
        });

        TextView closeBtn = compactBtn("✕");
        closeBtn.setOnClickListener(v -> listener.onCloseRequested());

        addGap(top, prevBtn, false);
        addGap(top, playBtn, true);
        addGap(top, nextBtn, true);
        addGap(top, keyBtn, true);
        addGap(top, delKeyBtn, true);
        addGap(top, camKeyBtn, true);
        addGap(top, fpsBtn, true);
        LinearLayout.LayoutParams spacer = new LinearLayout.LayoutParams(0, 1, 1f);
        top.addView(new View(ctx), spacer);
        top.addView(closeBtn);
        root.addView(top);

        // Scrubber row
        LinearLayout bottom = new LinearLayout(ctx);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = UIManager.dp(ctx, 4f);

        frameLabel = new TextView(ctx);
        frameLabel.setTextColor(UIManager.COLOR_ACCENT_AMBER);
        frameLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        frameLabel.setTypeface(Typeface.MONOSPACE);
        bottom.addView(frameLabel, new LinearLayout.LayoutParams(UIManager.dp(ctx, 64f), LinearLayout.LayoutParams.WRAP_CONTENT));

        scrubber = new SeekBar(ctx);
        scrubber.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                TimelineEngine tl = engine.getTimelineEngine();
                tl.setCurrentFrame(tl.getStartFrame() + progress);
                evaluateAndNotify();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        bottom.addView(scrubber, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        keyInfo = new TextView(ctx);
        keyInfo.setTextColor(UIManager.COLOR_TEXT_SECONDARY);
        keyInfo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        keyInfo.setTypeface(Typeface.MONOSPACE);
        bottom.addView(keyInfo);
        root.addView(bottom, bLp);

        refresh();
    }

    public View getView() {
        return root;
    }

    private void evaluateAndNotify() {
        int f = engine.getTimelineEngine().getCurrentFrame();
        engine.getAnimationEngine().evaluate(engine.getSceneManager(), f);
        engine.getAnimationEngine().evaluateCamera(engine.getCameraManager(), f);
        refresh();
        listener.onFrameChanged(f);
    }

    public void refresh() {
        TimelineEngine tl = engine.getTimelineEngine();
        AnimationEngine anim = engine.getAnimationEngine();
        int max = Math.max(1, tl.getEndFrame() - tl.getStartFrame());
        scrubber.setMax(max);
        scrubber.setProgress(tl.getCurrentFrame() - tl.getStartFrame());
        frameLabel.setText(String.format(Locale.US, "F %d/%d", tl.getCurrentFrame(), tl.getEndFrame()));
        playBtn.setText(tl.isPlaying() ? "❚❚" : "▶");
        UIManager.styleChip(ctx, playBtn, tl.isPlaying());
        fpsBtn.setText(String.format(Locale.US, "%.0f FPS", tl.getFps()));
        keyInfo.setText("◆ " + anim.getTotalKeyframeCount());
    }

    private TextView compactBtn(String label) {
        TextView btn = UIManager.createChipButton(ctx, label, false);
        btn.setMinHeight(UIManager.dp(ctx, 32f));
        btn.setMinWidth(UIManager.dp(ctx, 36f));
        int h = UIManager.dp(ctx, 8f);
        btn.setPadding(h, 0, h, 0);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        return btn;
    }

    private void addGap(LinearLayout row, View v, boolean leftGap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (leftGap) lp.leftMargin = UIManager.dp(ctx, 5f);
        row.addView(v, lp);
    }
}
