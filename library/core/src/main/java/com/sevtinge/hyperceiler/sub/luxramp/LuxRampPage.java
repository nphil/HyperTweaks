package com.sevtinge.hyperceiler.sub.luxramp;

import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.sevtinge.hyperceiler.common.utils.PrefsBridge;
import com.sevtinge.hyperceiler.core.R;
import com.sevtinge.hyperceiler.features.luxramp.LuxLearn;
import com.sevtinge.hyperceiler.hypertweaks.MaxWidthFrameLayout;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The LuxRamp page, ported card for card from the LuxRamp app: master switch, live readout, learning, tuning and the curve against stock.
 * Settings are written straight to the module preferences (the same keys system_server reads); the learned moves are read from
 * {@code hypertweaks_luxramp_learn}, which the engine keeps up to date.
 */
public final class LuxRampPage {
    private static final String LEARN_KEY = "hypertweaks_luxramp_learn";
    private static final String MASTER = "system_luxramp";
    private static final String OFFSET = "system_luxramp_offset";
    private static final String FLOOR = "system_luxramp_floor";
    private static final String TONE = "system_luxramp_tone";
    private static final String TONE_STRENGTH = "system_luxramp_tone_strength";
    private static final String LEARN = "system_luxramp_learn";
    private static final String PAUSE = "system_luxramp_learn_pause";
    private static final String UNDO = "system_luxramp_learn_undo";
    private static final String RESET = "system_luxramp_learn_reset";
    private static final int FLOOR_DEFAULT = 200;
    private static final int TONE_STRENGTH_DEFAULT = 50;
    private static final long WRITE_EVERY_MS = 120L;
    private static final long CONFIRM_MS = 3000L;
    private static final int SUMMARIES = 3;

    private final LuxUi ui;
    private final Context context;
    private final FrameLayout root;
    private final Handler main = new Handler(Looper.getMainLooper());

    private final LuxUi.Switch masterSwitch;
    private final TextView masterState;
    private final LuxLiveCard liveCard;
    private final LuxUi.Card learnCard;
    private final LuxUi.Switch learnSwitch;
    private final TextView learnSwitchDesc;
    private final LuxUi.Pill pausedPill;
    private final LinearLayout summaryBox;
    private final TextView counts;
    private final TextView pauseButton;
    private final TextView undoButton;
    private final TextView resetButton;
    private final LuxUi.Card tuneCard;
    private final LuxUi.Slider offsetSlider;
    private final TextView offsetValue;
    private final LuxUi.Slider floorSlider;
    private final TextView floorValue;
    private final LuxUi.Switch toneSwitch;
    private final LuxUi.Slider toneSlider;
    private final TextView toneValue;
    private final LuxChartView chart;
    private final TextView curveOffset;

    private float offset;
    private float floorNits;
    private boolean learnOn;
    private boolean paused;
    private List<LuxLearn.Sample> samples = Collections.emptyList();
    private LuxLearn.Table table;
    private boolean[] used = new boolean[0];
    private long lastOffsetWrite;
    private long lastFloorWrite;
    private long lastToneWrite;
    private boolean resetArmed;
    private boolean started;
    private final Runnable disarm = this::disarmReset;

    private final ContentObserver learnObserver = new ContentObserver(main) {
        @Override
        public void onChange(boolean selfChange) {
            readStore();
            renderLearn();
            renderChart();
        }
    };

    public LuxRampPage(Context base) {
        ui = new LuxUi(base);
        context = ui.context;

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = ui.px(R.dimen.lr_page_padding);
        column.setPadding(pad, pad, pad, pad);
        int gap = ui.px(R.dimen.lr_card_gap);

        // ---- master ----
        LuxUi.Card master = ui.new Card(LuxUi.Icon.SUN, str(R.string.lr_master_title), null);
        masterState = ui.explainer("");
        master.trailing(masterSwitch = ui.new Switch(PrefsBridge.getBoolean(MASTER, false)));
        masterSwitch.setListener(on -> {
            PrefsBridge.putBoolean(MASTER, on);
            renderMaster();
        });
        master.add(masterState, ui.px(R.dimen.lr_tight_gap));
        master.add(ui.explainer(str(R.string.lr_master_explainer)));
        column.addView(master, ui.stackParams(0));

        // ---- live ----
        liveCard = new LuxLiveCard(ui);
        column.addView(liveCard.view(), ui.stackParams(gap));

        // ---- learning ----
        learnCard = ui.new Card(LuxUi.Icon.SPARK, str(R.string.lr_learn_title), str(R.string.lr_learn_subtitle));
        pausedPill = ui.new Pill(str(R.string.lr_learn_state_paused), R.attr.lrWarning, null, true);
        learnCard.trailing(pausedPill);
        LinearLayout learnRow = new LinearLayout(context);
        learnRow.setOrientation(LinearLayout.HORIZONTAL);
        learnRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout learnText = new LinearLayout(context);
        learnText.setOrientation(LinearLayout.VERTICAL);
        learnText.addView(ui.text(R.attr.lrTextBodyLarge, str(R.string.lr_learn_switch)));
        learnSwitchDesc = ui.explainer("");
        learnText.addView(learnSwitchDesc);
        learnRow.addView(learnText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        learnSwitch = ui.new Switch(PrefsBridge.getBoolean(LEARN, true));
        learnSwitch.setListener(on -> {
            PrefsBridge.putBoolean(LEARN, on);
            learnOn = on;
            renderLearn();
            renderChart();
        });
        learnRow.addView(learnSwitch);
        learnCard.add(learnRow);
        summaryBox = new LinearLayout(context);
        summaryBox.setOrientation(LinearLayout.VERTICAL);
        learnCard.add(summaryBox);
        counts = ui.text(R.attr.lrTextMono, "");
        counts.setTextColor(ui.color(R.attr.lrOnSurfaceVariant));
        learnCard.add(counts);
        LinearLayout buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        pauseButton = ui.button(str(R.string.lr_learn_pause), v -> {
            paused = !paused;
            PrefsBridge.putBoolean(PAUSE, paused);
            renderLearn();
        });
        undoButton = ui.button(str(R.string.lr_learn_undo), v -> PrefsBridge.putInt(UNDO, PrefsBridge.getInt(UNDO, 0) + 1));
        resetButton = ui.button(str(R.string.lr_learn_reset), v -> onResetTap());
        buttons.addView(pauseButton);
        buttons.addView(undoButton);
        buttons.addView(resetButton);
        learnCard.add(buttons, ui.px(R.dimen.lr_tight_gap));
        learnCard.add(ui.explainer(str(R.string.lr_learn_explainer)));
        column.addView(learnCard, ui.stackParams(gap));

        // ---- tune ----
        tuneCard = ui.new Card(LuxUi.Icon.SLIDERS, str(R.string.lr_tune_title), null);
        tuneCard.trailing(ui.button(str(R.string.lr_tune_reset), v -> resetTune()));
        TextView group = ui.text(R.attr.lrTextLabelLarge, str(R.string.lr_tune_group_preference));
        group.setTextColor(ui.color(R.attr.lrPrimary));
        tuneCard.add(group);
        tuneCard.add(ui.explainer(str(R.string.lr_tune_group_preference_desc)), ui.px(R.dimen.lr_tight_gap));

        offsetValue = valueText();
        offsetSlider = ui.new Slider(-1f, 1f, 0.01f, 0f);
        offsetSlider.setListener(new LuxUi.Slider.Listener() {
            @Override
            public void onDrag(float v) {
                setOffset(v, false);
            }

            @Override
            public void onCommit(float v) {
                setOffset(v, true);
            }
        });
        tuneCard.add(sliderRow(str(R.string.lr_tune_offset_title), offsetValue, offsetSlider, str(R.string.lr_tune_offset_desc)));

        floorValue = valueText();
        floorSlider = ui.new Slider(0.05f, 2f, 0.05f, 2f);
        floorSlider.setListener(new LuxUi.Slider.Listener() {
            @Override
            public void onDrag(float v) {
                setFloor(v, false, false);
            }

            @Override
            public void onCommit(float v) {
                setFloor(v, true, false);
            }
        });
        tuneCard.add(sliderRow(str(R.string.lr_tune_floor_title), floorValue, floorSlider, str(R.string.lr_tune_floor_desc)));

        LinearLayout toneRow = new LinearLayout(context);
        toneRow.setOrientation(LinearLayout.HORIZONTAL);
        toneRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout toneText = new LinearLayout(context);
        toneText.setOrientation(LinearLayout.VERTICAL);
        toneText.addView(ui.text(R.attr.lrTextBodyLarge, str(R.string.lr_tune_tone_title)));
        toneText.addView(ui.explainer(str(R.string.lr_tune_tone_desc)));
        toneRow.addView(toneText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        toneSwitch = ui.new Switch(PrefsBridge.getBoolean(TONE, false));
        toneSwitch.setListener(on -> {
            PrefsBridge.putBoolean(TONE, on);
            renderTone();
        });
        toneRow.addView(toneSwitch);
        tuneCard.add(toneRow, ui.px(R.dimen.lr_inner_gap) * 3 / 2);

        toneValue = valueText();
        toneSlider = ui.new Slider(0f, 100f, 5f, TONE_STRENGTH_DEFAULT);
        toneSlider.setListener(new LuxUi.Slider.Listener() {
            @Override
            public void onDrag(float v) {
                toneValue.setText(str(R.string.lr_tune_tone_strength_value, Math.round(v)));
                long now = SystemClock.uptimeMillis();
                if (now - lastToneWrite >= WRITE_EVERY_MS) {
                    lastToneWrite = now;
                    PrefsBridge.putInt(TONE_STRENGTH, Math.round(v));
                }
            }

            @Override
            public void onCommit(float v) {
                PrefsBridge.putInt(TONE_STRENGTH, Math.round(v));
            }
        });
        tuneCard.add(sliderRow(str(R.string.lr_tune_tone_strength_title), toneValue, toneSlider, null));
        column.addView(tuneCard, ui.stackParams(gap));

        // ---- curve ----
        LuxUi.Card curveCard = ui.new Card(LuxUi.Icon.PULSE, str(R.string.lr_curve_title), str(R.string.lr_curve_subtitle));
        curveCard.trailing(ui.button(str(R.string.lr_curve_reset), v -> setOffset(0f, true)));
        LinearLayout legend = new LinearLayout(context);
        legend.setOrientation(LinearLayout.HORIZONTAL);
        legend.setGravity(Gravity.CENTER_VERTICAL);
        legend.addView(ui.new Pill(str(R.string.lr_curve_legend_stock), R.attr.lrStock, null, false));
        View legendGap = new View(context);
        legend.addView(legendGap, new LinearLayout.LayoutParams(ui.px(R.dimen.lr_inner_gap) / 2, 1));
        legend.addView(ui.new Pill(str(R.string.lr_curve_legend_yours), R.attr.lrModified, null, true));
        View spacer = new View(context);
        legend.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        curveOffset = ui.text(R.attr.lrTextMono, "");
        curveOffset.setTextColor(ui.color(R.attr.lrOnSurfaceVariant));
        legend.addView(curveOffset);
        curveCard.add(legend);
        chart = new LuxChartView(ui);
        chart.setListener((value, commit) -> setOffset(value, commit));
        curveCard.add(chart);
        curveCard.add(ui.explainer(str(R.string.lr_curve_explainer_drag)));
        curveCard.add(ui.explainer(str(R.string.lr_curve_explainer_learned)), ui.px(R.dimen.lr_tight_gap));
        liveCard.setLuxListener(chart::setLiveLux);
        column.addView(curveCard, ui.stackParams(gap));

        MaxWidthFrameLayout width = new MaxWidthFrameLayout(context);
        width.addView(column, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root = new FrameLayout(context);
        root.addView(width, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER_HORIZONTAL));
        root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        loadPrefs();
    }

    public View view() {
        return root;
    }

    /** Starts the live readout and watches the learned data; call from onResume. */
    public void start() {
        if (started) {
            return;
        }
        started = true;
        loadPrefs();
        context.getContentResolver().registerContentObserver(Settings.System.getUriFor(LEARN_KEY), false, learnObserver);
        liveCard.start();
    }

    public void stop() {
        if (!started) {
            return;
        }
        started = false;
        context.getContentResolver().unregisterContentObserver(learnObserver);
        liveCard.stop();
        main.removeCallbacksAndMessages(null);
    }

    // ---- state ----------------------------------------------------------------------------------------------------------

    private String str(int id, Object... args) {
        return context.getString(id, args);
    }

    private void loadPrefs() {
        offset = PrefsBridge.getInt(OFFSET, 0) / 1000f;
        floorNits = PrefsBridge.getInt(FLOOR, FLOOR_DEFAULT) / 100f;
        learnOn = PrefsBridge.getBoolean(LEARN, true);
        paused = PrefsBridge.getBoolean(PAUSE, false);
        masterSwitch.setChecked(PrefsBridge.getBoolean(MASTER, false), false);
        learnSwitch.setChecked(learnOn, false);
        toneSwitch.setChecked(PrefsBridge.getBoolean(TONE, false), false);
        int strength = PrefsBridge.getInt(TONE_STRENGTH, TONE_STRENGTH_DEFAULT);
        toneSlider.setValue(strength);
        toneValue.setText(str(R.string.lr_tune_tone_strength_value, strength));
        offsetSlider.setValue(offset);
        floorSlider.setValue(floorNits);
        readStore();
        renderMaster();
        renderTone();
        renderOffsetTexts();
        renderLearn();
        renderChart();
    }

    private void readStore() {
        String blob = Settings.System.getString(context.getContentResolver(), LEARN_KEY);
        LuxLearn.Store store = LuxLearn.parse(blob);
        samples = store.samples;
        used = LuxLearn.used(samples);
        // the engine writes the pause flag too; the preference is the source of truth for the switch row
    }

    private void setOffset(float value, boolean commit) {
        offset = Math.max(-1f, Math.min(1f, value));
        long now = SystemClock.uptimeMillis();
        if (commit || now - lastOffsetWrite >= WRITE_EVERY_MS) {
            lastOffsetWrite = now;
            PrefsBridge.putInt(OFFSET, Math.round(offset * 1000f));
        }
        offsetSlider.setValue(offset);
        renderOffsetTexts();
        renderChart();
    }

    private void setFloor(float value, boolean commit, boolean fromReset) {
        floorNits = Math.max(0.05f, Math.min(2f, value));
        long now = SystemClock.uptimeMillis();
        if (commit || now - lastFloorWrite >= WRITE_EVERY_MS) {
            lastFloorWrite = now;
            PrefsBridge.putInt(FLOOR, Math.round(floorNits * 100f));
        }
        if (fromReset) {
            floorSlider.setValue(floorNits);
        }
        renderOffsetTexts();
        renderChart();
    }

    private void resetTune() {
        setOffset(0f, true);
        setFloor(FLOOR_DEFAULT / 100f, true, true);
    }

    private void onResetTap() {
        if (!resetArmed) {
            resetArmed = true;
            resetButton.setText(str(R.string.lr_learn_reset_confirm));
            main.postDelayed(disarm, CONFIRM_MS);
            return;
        }
        main.removeCallbacks(disarm);
        disarmReset();
        PrefsBridge.putInt(RESET, PrefsBridge.getInt(RESET, 0) + 1);
    }

    private void disarmReset() {
        resetArmed = false;
        resetButton.setText(str(R.string.lr_learn_reset));
    }

    // ---- rendering ------------------------------------------------------------------------------------------------------

    private void renderMaster() {
        boolean on = masterSwitch.isChecked();
        masterState.setText(str(on ? R.string.lr_master_state_on : R.string.lr_master_state_off));
        masterState.setTextColor(on ? ui.color(R.attr.lrActive) : ui.color(R.attr.lrOnSurfaceVariant));
        deepEnable(learnCard, on);
        deepEnable(tuneCard, on);
        learnCard.setAlpha(on ? 1f : 0.6f);
        tuneCard.setAlpha(on ? 1f : 0.6f);
    }

    private void renderTone() {
        toneSlider.setEnabled(masterSwitch.isChecked() && toneSwitch.isChecked());
        toneValue.setAlpha(toneSwitch.isChecked() ? 1f : 0.5f);
    }

    private void renderOffsetTexts() {
        String signed = String.format(Locale.US, "%+.2f", offset);
        offsetValue.setText(str(R.string.lr_tune_offset_value, signed));
        floorValue.setText(str(R.string.lr_tune_floor_value, String.format(Locale.US, "%.2f", floorNits)));
        curveOffset.setText(str(R.string.lr_curve_offset, signed));
    }

    private void renderChart() {
        table = learnOn ? LuxLearn.build(samples, offset, floorNits) : null;
        chart.setCurve(offset, floorNits, table, learnOn ? samples : null, learnOn ? used : null);
    }

    private void renderLearn() {
        learnSwitchDesc.setText(str(learnOn ? R.string.lr_learn_switch_on : R.string.lr_learn_switch_off));
        pausedPill.setVisibility(learnOn && paused ? View.VISIBLE : View.GONE);
        pauseButton.setText(str(paused ? R.string.lr_learn_resume : R.string.lr_learn_pause));
        int usedCount = 0;
        for (boolean u : used) {
            if (u) {
                usedCount++;
            }
        }
        int ignored = samples.size() - usedCount;
        summaryBox.removeAllViews();
        LuxLearn.Table t = LuxLearn.build(samples, offset, floorNits);
        List<LuxLearn.Summary> sums = t == null ? Collections.emptyList() : LuxLearn.summaries(t, SUMMARIES);
        if (sums.isEmpty()) {
            summaryBox.addView(ui.explainer(str(R.string.lr_learn_none)));
        } else {
            for (LuxLearn.Summary s : sums) {
                String lux = s.lux >= 1000f ? String.format(Locale.US, "%.1fk", s.lux / 1000f) : String.valueOf(Math.round(s.lux));
                TextView line = ui.text(R.attr.lrTextBodyLarge,
                    str(s.percent >= 0 ? R.string.lr_learn_summary_brighter : R.string.lr_learn_summary_dimmer, lux, Math.abs(s.percent)));
                summaryBox.addView(line);
            }
        }
        counts.setText(str(R.string.lr_learn_counts, usedCount, ignored));
        counts.setVisibility(samples.isEmpty() ? View.GONE : View.VISIBLE);
        undoButton.setEnabled(masterSwitch.isChecked() && usedCount > 0);
        undoButton.setAlpha(undoButton.isEnabled() ? 1f : 0.38f);
        resetButton.setEnabled(masterSwitch.isChecked() && !samples.isEmpty());
        resetButton.setAlpha(resetButton.isEnabled() ? 1f : 0.38f);
    }

    private static void deepEnable(View v, boolean enabled) {
        v.setEnabled(enabled);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                deepEnable(g.getChildAt(i), enabled);
            }
        }
    }

    // ---- row builders ---------------------------------------------------------------------------------------------------

    private TextView valueText() {
        TextView t = ui.text(R.attr.lrTextMono, "");
        t.setTextColor(ui.color(R.attr.lrPrimary));
        return t;
    }

    private View sliderRow(CharSequence title, TextView value, LuxUi.Slider slider, CharSequence desc) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(context);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.text(R.attr.lrTextBodyLarge, title), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(value);
        box.addView(head);
        box.addView(slider, ui.stackParams(0));
        if (desc != null) {
            box.addView(ui.explainer(desc));
        }
        return box;
    }
}
