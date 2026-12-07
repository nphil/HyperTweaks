package com.sevtinge.hyperceiler.about.controller;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.RenderEffect;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import android.graphics.RuntimeShader;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.RawRes;

import com.sevtinge.hyperceiler.R;
import com.sevtinge.hyperceiler.common.log.AndroidLog;

import org.intellij.lang.annotations.Language;

import java.io.InputStream;
import java.util.Scanner;


public class BgEffectPainter {

    BgEffectDataManager.BgEffectData mBgEffectData;
    BgEffectDataManager mBgEffectDataManager;
    RuntimeShader mBgRuntimeShader;
    Handler mHandler;
    private SpringAnimation colorSpring;
    private SpringAnimation speedSpring;
    private static final FloatPropertyCompat<BgEffectPainter> COLOR_PROP = new FloatPropertyCompat<>("colorInterpT") {
        @Override public float getValue(BgEffectPainter o) { return o.colorInterpT; }
        @Override public void setValue(BgEffectPainter o, float v) { o.colorInterpT = v; }
    };
    private static final FloatPropertyCompat<BgEffectPainter> SPEED_PROP = new FloatPropertyCompat<>("gradientSpeed") {
        @Override public float getValue(BgEffectPainter o) { return o.gradientSpeed; }
        @Override public void setValue(BgEffectPainter o, float v) { o.gradientSpeed = v; }
    };

    private static SpringAnimation spring(FloatPropertyCompat<BgEffectPainter> prop, BgEffectPainter target, float response) {
        // damping 0.9, stiffness derived from the response time (period) the effect was tuned with
        float stiffness = (float) Math.pow(2 * Math.PI / response, 2);
        SpringAnimation a = new SpringAnimation(target, prop);
        a.setSpring(new SpringForce().setDampingRatio(0.9f).setStiffness(stiffness));
        a.setMinimumVisibleChange(0.001f);
        return a;
    }


    private float cycleCount = 0.0f;
    private float[] endColorValue;
    private float[] startColorValue;
    private float uAnimTime = 0.0f;
    private float[] uBgBound = {0.0f, 0.4489f, 1.0f, 0.5511f};
    private final float[] uColors = {0.57f, 0.76f, 0.98f, 1.0f, 0.98f, 0.85f, 0.68f, 1.0f, 0.98f, 0.75f, 0.93f, 1.0f, 0.73f, 0.7f, 0.98f, 1.0f};
    private float prevT = 0.0f;
    private float colorInterpT = 0.0f;
    private float gradientSpeed = 1.0f;

    public BgEffectPainter(Context context) {
        @Language("AGSL")
        String loadShader = loadShader(context.getResources(), R.raw.bg_frag);
        loadShader.getClass();
        mBgRuntimeShader = new RuntimeShader(loadShader);
        mHandler = new Handler(Looper.getMainLooper());
        mBgEffectDataManager = new BgEffectDataManager();
        mBgEffectData = mBgEffectDataManager.getData(BgEffectDataManager.DeviceType.PHONE, BgEffectDataManager.ThemeMode.LIGHT);
        cycleCount = 0.0f;
        mBgRuntimeShader.setFloatUniform("uTranslateY", mBgEffectData.uTranslateY);
        mBgRuntimeShader.setFloatUniform("uPoints", mBgEffectData.uPoints);
        mBgRuntimeShader.setFloatUniform("uColors", uColors);
        mBgRuntimeShader.setFloatUniform("uNoiseScale", mBgEffectData.uNoiseScale);
        mBgRuntimeShader.setFloatUniform("uPointOffset", mBgEffectData.uPointOffset);
        mBgRuntimeShader.setFloatUniform("uPointRadiusMulti", mBgEffectData.uPointRadiusMulti);
        mBgRuntimeShader.setFloatUniform("uSaturateOffset", mBgEffectData.uSaturateOffset);
        mBgRuntimeShader.setFloatUniform("uShadowColorMulti", mBgEffectData.uShadowColorMulti);
        mBgRuntimeShader.setFloatUniform("uShadowColorOffset", mBgEffectData.uShadowColorOffset);
        mBgRuntimeShader.setFloatUniform("uShadowOffset", mBgEffectData.uShadowOffset);
        mBgRuntimeShader.setFloatUniform("uBound", uBgBound);
        mBgRuntimeShader.setFloatUniform("uAlphaMulti", mBgEffectData.uAlphaMulti);
        mBgRuntimeShader.setFloatUniform("uLightOffset", mBgEffectData.uLightOffset);
        mBgRuntimeShader.setFloatUniform("uAlphaOffset", mBgEffectData.uAlphaOffset);
        mBgRuntimeShader.setFloatUniform("uShadowNoiseScale", mBgEffectData.uShadowNoiseScale);
        colorSpring = spring(COLOR_PROP, this, 1.3f);
        speedSpring = spring(SPEED_PROP, this, 1.3f);
        startColorValue = mBgEffectData.gradientColors2;
        endColorValue = mBgEffectData.gradientColors2;
    }

    public RenderEffect getRenderEffect() {
        return RenderEffect.createShaderEffect(mBgRuntimeShader);
    }

    public void stop() {
        if (mHandler != null) {
            mHandler.removeCallbacksAndMessages(null);
        }
        if (colorSpring != null) {
            colorSpring.cancel();
            speedSpring.cancel();
            colorSpring = null;
            speedSpring = null;
        }
    }

    public void updateMaterials(float f) {
        uAnimTime += f * gradientSpeed;
        computeGradientColor();
        mBgRuntimeShader.setFloatUniform("uAnimTime", uAnimTime);
        mBgRuntimeShader.setFloatUniform("uColors", uColors);
    }

    public void setResolution(float f, float f2) {
        mBgRuntimeShader.setFloatUniform("uResolution", f, f2);
    }

    private String loadShader(Resources resources, @RawRes int id) {
        try {
            InputStream stream = resources.openRawResource(id);
            Scanner scanner = new Scanner(stream);
            StringBuilder sb = new StringBuilder();
            while (scanner.hasNextLine()) {
                sb.append(scanner.nextLine());
                sb.append("\n");
            }
            String s = sb.toString();
            scanner.close();
            if (stream != null) {
                stream.close();
            }
            return s;
        } catch (Exception e) {
            AndroidLog.e("BgEffectPainter", "loadShader failed", e);
            return null;
        }
    }

    private void computeGradientColor() {
        double d = uAnimTime / mBgEffectData.colorInterpPeriod;
        float floor = (float) Math.floor((d - Math.floor(d)) * 2.0d);
        if (Math.abs(prevT - floor) > 0.5d) {
            if (cycleCount % 4.0f == 0.0f) {
                startColorValue = mBgEffectData.gradientColors2;
                endColorValue = mBgEffectData.gradientColors1;
                executeAnim();
            } else if (cycleCount % 4.0f == 1.0f) {
                startColorValue = mBgEffectData.gradientColors1;
                endColorValue = mBgEffectData.gradientColors2;
                executeAnim();
            } else if (cycleCount % 4.0f == 2.0f) {
                startColorValue = mBgEffectData.gradientColors2;
                endColorValue = mBgEffectData.gradientColors3;
                executeAnim();
            } else if (cycleCount % 4.0f == 3.0f) {
                startColorValue = mBgEffectData.gradientColors3;
                endColorValue = mBgEffectData.gradientColors2;
                executeAnim();
            }
            cycleCount += 1.0f;
        }
        prevT = floor;
        linearInterpolate(uColors, startColorValue, endColorValue, colorInterpT);
    }

    private void executeAnim() {
        if (colorSpring != null) {
            mHandler.removeCallbacksAndMessages(null);
            colorInterpT = 0.0f;
            colorSpring.animateToFinalPosition(1.0f);
            speedSpring.getSpring().setStiffness((float) Math.pow(2 * Math.PI / 1.3f, 2));
            speedSpring.animateToFinalPosition(mBgEffectData.gradientSpeedChange);
            mHandler.postDelayed(() -> {
                if (speedSpring == null) return;
                speedSpring.getSpring().setStiffness((float) Math.pow(2 * Math.PI / 0.6f, 2));
                speedSpring.animateToFinalPosition(mBgEffectData.gradientSpeedRest);
            }, 300L);
        }
    }

    public static void linearInterpolate(float[] colors, float[] startColor, float[] endColor, float color) {
        for (int i = 0; i < startColor.length; i++) {
            float f2 = startColor[i];
            colors[i] = f2 + ((endColor[i] - f2) * color);
        }
    }

    public void setType(BgEffectDataManager.DeviceType deviceType, BgEffectDataManager.ThemeMode themeMode, float[] uBound) {
        uBgBound = uBound;
        mBgRuntimeShader.setFloatUniform("uBound", uBound);
        mBgEffectData = mBgEffectDataManager.getData(deviceType, themeMode);
        uAnimTime = 0.0f;
        cycleCount = 0.0f;
        prevT = 0.0f;
        colorInterpT = 0.0f;
        gradientSpeed = mBgEffectData.gradientSpeedRest;
        startColorValue = mBgEffectData.gradientColors2;
        endColorValue = mBgEffectData.gradientColors2;
        linearInterpolate(uColors, startColorValue, endColorValue, colorInterpT);
        if (colorSpring != null) {
            colorSpring.cancel();
            speedSpring.cancel();
        }
        mBgRuntimeShader.setFloatUniform("uTranslateY", mBgEffectData.uTranslateY);
        mBgRuntimeShader.setFloatUniform("uPoints", mBgEffectData.uPoints);
        mBgRuntimeShader.setFloatUniform("uColors", uColors);
        mBgRuntimeShader.setFloatUniform("uNoiseScale", mBgEffectData.uNoiseScale);
        mBgRuntimeShader.setFloatUniform("uPointOffset", mBgEffectData.uPointOffset);
        mBgRuntimeShader.setFloatUniform("uPointRadiusMulti", mBgEffectData.uPointRadiusMulti);
        mBgRuntimeShader.setFloatUniform("uSaturateOffset", mBgEffectData.uSaturateOffset);
        mBgRuntimeShader.setFloatUniform("uShadowColorMulti", mBgEffectData.uShadowColorMulti);
        mBgRuntimeShader.setFloatUniform("uShadowColorOffset", mBgEffectData.uShadowColorOffset);
        mBgRuntimeShader.setFloatUniform("uShadowOffset", mBgEffectData.uShadowOffset);
        mBgRuntimeShader.setFloatUniform("uAlphaMulti", mBgEffectData.uAlphaMulti);
        mBgRuntimeShader.setFloatUniform("uLightOffset", mBgEffectData.uLightOffset);
        mBgRuntimeShader.setFloatUniform("uAlphaOffset", mBgEffectData.uAlphaOffset);
        mBgRuntimeShader.setFloatUniform("uShadowNoiseScale", mBgEffectData.uShadowNoiseScale);
    }
}
