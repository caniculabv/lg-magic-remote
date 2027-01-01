package dev.neon.lgremote;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Switch;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Shared physical materials, key-travel physics, brushed-metal rockers,
 * semantic haptics, and synthesized SoundPool micro-click helpers.
 */
public final class UiMaterials {

    private static SoundPool soundPool;
    private static int clickSoundId = 0;
    private static boolean soundLoaded = false;

    private UiMaterials() {}

    public static int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable createRootBackground(boolean isLight) {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                isLight ? new int[]{0xFFF1F5F9, 0xFFE2E8F0} : new int[]{0xFF0D1015, 0xFF11151C});
    }

    public static LayerDrawable createKeycapDrawable(Context ctx, boolean isLight, float radiusDp, boolean isPressed) {
        int rOuter = dp(ctx, radiusDp);
        int rInner = Math.max(1, dp(ctx, Math.max(1f, radiusDp - 1f)));
        int inset = dp(ctx, 1);

        int[] outerColors = isLight
                ? new int[]{0xFFFFFFFF, 0xFFCBD5E1}
                : new int[]{0xFF424B5C, 0xFF141820};
        GradientDrawable outer = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, outerColors);
        outer.setCornerRadius(rOuter);

        int[] innerColors;
        if (isLight) {
            innerColors = isPressed ? new int[]{0xFFE2E8F0, 0xFFF1F5F9} : new int[]{0xFFF8FAFC, 0xFFE2E8F0};
        } else {
            innerColors = isPressed ? new int[]{0xFF141820, 0xFF1D222B} : new int[]{0xFF252B36, 0xFF181C24};
        }
        GradientDrawable inner = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, innerColors);
        inner.setCornerRadius(rInner);

        LayerDrawable ld = new LayerDrawable(new Drawable[]{outer, inner});
        ld.setLayerInset(1, inset, inset, inset, inset);
        return ld;
    }

    public static LayerDrawable createActiveTabDrawable(Context ctx, boolean isLight, float radiusDp) {
        int rOuter = dp(ctx, radiusDp);
        int rInner = Math.max(1, dp(ctx, Math.max(1f, radiusDp - 1f)));
        int inset = dp(ctx, 1);

        GradientDrawable outer = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                isLight ? new int[]{0xFFFFFFFF, 0xFFCBD5E1} : new int[]{0xFF4A5568, 0xFF181D26});
        outer.setCornerRadius(rOuter);

        GradientDrawable inner = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                isLight ? new int[]{0xFFFFFFFF, 0xFFEFF6FF} : new int[]{0xFF2A313E, 0xFF1E2430});
        inner.setCornerRadius(rInner);

        LayerDrawable ld = new LayerDrawable(new Drawable[]{outer, inner});
        ld.setLayerInset(1, inset, inset, inset, inset);
        return ld;
    }

    public static void applyKeyElevation(Context ctx, View v) {
        v.setElevation(dp(ctx, 4));
        if (Build.VERSION.SDK_INT >= 28) {
            v.setOutlineSpotShadowColor(0xCC000000);
        }
    }

    public static void attachKeyPhysics(View v, Runnable onDownHaptic) {
        final OvershootInterpolator overshoot = new OvershootInterpolator(1.6f);
        v.setOnTouchListener((view, e) -> {
            int action = e.getActionMasked();
            boolean animate = ValueAnimator.areAnimatorsEnabled();
            if (action == MotionEvent.ACTION_DOWN) {
                if (animate) {
                    view.animate().cancel();
                    view.animate().scaleX(0.955f).scaleY(0.955f).setDuration(55).start();
                } else {
                    view.setScaleX(0.97f);
                    view.setScaleY(0.97f);
                }
                if (onDownHaptic != null) onDownHaptic.run();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (animate) {
                    view.animate().cancel();
                    view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(130)
                            .setInterpolator(overshoot).start();
                } else {
                    view.setScaleX(1.0f);
                    view.setScaleY(1.0f);
                }
            }
            return false;
        });
    }

    public static boolean isHapticsEnabled(Context ctx) {
        return ctx.getSharedPreferences("lg_remote_prefs", Context.MODE_PRIVATE)
                .getBoolean("haptics_enabled", true);
    }

    public static boolean isClickSoundEnabled(Context ctx) {
        return ctx.getSharedPreferences("lg_remote_prefs", Context.MODE_PRIVATE)
                .getBoolean("click_sound_enabled", false);
    }

    public static void hapticPress(Context ctx, View v) {
        if (isClickSoundEnabled(ctx)) playMicroClick(ctx);
        if (!isHapticsEnabled(ctx) || v == null) return;
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    public static void hapticToggle(Context ctx, View v, boolean on) {
        if (isClickSoundEnabled(ctx)) playMicroClick(ctx);
        if (!isHapticsEnabled(ctx) || v == null) return;
        if (Build.VERSION.SDK_INT >= 34) {
            v.performHapticFeedback(on ? HapticFeedbackConstants.TOGGLE_ON : HapticFeedbackConstants.TOGGLE_OFF);
        } else {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    public static void hapticConfirm(Context ctx, View v) {
        if (isClickSoundEnabled(ctx)) playMicroClick(ctx);
        if (!isHapticsEnabled(ctx) || v == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            v.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
        } else {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    public static void hapticReject(Context ctx, View v) {
        if (!isHapticsEnabled(ctx) || v == null) return;
        if (Build.VERSION.SDK_INT >= 30) {
            v.performHapticFeedback(HapticFeedbackConstants.REJECT);
        } else {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
    }

    public static void hapticTick(Context ctx, View v) {
        if (!isHapticsEnabled(ctx)) return;
        if (Build.VERSION.SDK_INT >= 30) {
            Vibrator vib = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (vib != null && vib.hasVibrator()
                    && vib.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)) {
                vib.vibrate(VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.55f)
                        .compose());
                return;
            }
        }
        if (v != null) {
            if (Build.VERSION.SDK_INT >= 34) {
                v.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK);
            } else {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
        }
    }

    public static void hapticCollapse(Context ctx, View v) {
        if (!isHapticsEnabled(ctx)) return;
        if (Build.VERSION.SDK_INT >= 30) {
            Vibrator vib = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (vib != null && vib.hasVibrator()
                    && vib.areAllPrimitivesSupported(
                            VibrationEffect.Composition.PRIMITIVE_SLOW_RISE,
                            VibrationEffect.Composition.PRIMITIVE_CLICK)) {
                vib.vibrate(VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_SLOW_RISE, 0.5f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f)
                        .compose());
                return;
            }
        }
        if (v != null) v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
    }

    public static void playMicroClick(Context ctx) {
        try {
            if (soundPool == null) {
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                soundPool = new SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attrs).build();
                soundPool.setOnLoadCompleteListener((sp, id, status) -> {
                    if (status == 0) {
                        soundLoaded = true;
                        sp.play(id, 0.35f, 0.35f, 1, 0, 1.0f);
                    }
                });
                File wav = ensureClickWav(ctx);
                if (wav != null) {
                    clickSoundId = soundPool.load(wav.getAbsolutePath(), 1);
                }
            } else if (soundLoaded && clickSoundId != 0) {
                soundPool.play(clickSoundId, 0.35f, 0.35f, 1, 0, 1.0f);
            }
        } catch (Exception ignored) {}
    }

    private static File ensureClickWav(Context ctx) {
        File out = new File(ctx.getCacheDir(), "ui_micro_click.wav");
        if (out.exists() && out.length() > 44) return out;
        try (FileOutputStream fos = new FileOutputStream(out)) {
            int sampleRate = 22050;
            int numSamples = (int) (sampleRate * 0.008f); // 8ms
            int dataSize = numSamples * 2;
            int chunkSize = 36 + dataSize;
            byte[] header = new byte[44];
            header[0] = 'R'; header[1] = 'I'; header[2] = 'F'; header[3] = 'F';
            header[4] = (byte) (chunkSize & 0xff); header[5] = (byte) ((chunkSize >> 8) & 0xff);
            header[6] = (byte) ((chunkSize >> 16) & 0xff); header[7] = (byte) ((chunkSize >> 24) & 0xff);
            header[8] = 'W'; header[9] = 'A'; header[10] = 'V'; header[11] = 'E';
            header[12] = 'f'; header[13] = 'm'; header[14] = 't'; header[15] = ' ';
            header[16] = 16; header[20] = 1; header[22] = 1;
            header[24] = (byte) (sampleRate & 0xff); header[25] = (byte) ((sampleRate >> 8) & 0xff);
            int byteRate = sampleRate * 2;
            header[28] = (byte) (byteRate & 0xff); header[29] = (byte) ((byteRate >> 8) & 0xff);
            header[32] = 2; header[34] = 16;
            header[36] = 'd'; header[37] = 'a'; header[38] = 't'; header[39] = 'a';
            header[40] = (byte) (dataSize & 0xff); header[41] = (byte) ((dataSize >> 8) & 0xff);
            fos.write(header);
            byte[] pcm = new byte[dataSize];
            for (int i = 0; i < numSamples; i++) {
                double t = i / (double) sampleRate;
                double env = Math.exp(-t * 520.0);
                short s = (short) (Math.sin(2.0 * Math.PI * 1650.0 * t) * env * 14000.0);
                pcm[i * 2] = (byte) (s & 0xff);
                pcm[i * 2 + 1] = (byte) ((s >> 8) & 0xff);
            }
            fos.write(pcm);
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    public static Switch createModernSwitch(Context ctx, boolean checked) {
        Switch sw = new Switch(ctx);
        sw.setChecked(checked);

        GradientDrawable trackOn = new GradientDrawable();
        trackOn.setShape(GradientDrawable.RECTANGLE);
        trackOn.setCornerRadius(dp(ctx, 11));
        trackOn.setColor(0xFF3B82F6);
        trackOn.setSize(dp(ctx, 42), dp(ctx, 22));

        GradientDrawable trackOff = new GradientDrawable();
        trackOff.setShape(GradientDrawable.RECTANGLE);
        trackOff.setCornerRadius(dp(ctx, 11));
        trackOff.setColor(0xFF283142);
        trackOff.setSize(dp(ctx, 42), dp(ctx, 22));

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, trackOn);
        track.addState(new int[]{}, trackOff);
        sw.setTrackDrawable(track);

        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(0xFFFFFFFF);
        thumb.setSize(dp(ctx, 18), dp(ctx, 18));
        thumb.setStroke(dp(ctx, 2), Color.TRANSPARENT);
        sw.setThumbDrawable(thumb);
        sw.setShowText(false);
        return sw;
    }

    public static Bitmap trimTransparentBounds(Bitmap src) {
        if (src == null) return null;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) return src;
        int[] pixels = new int[w * h];
        src.getPixels(pixels, 0, w, 0, 0, w, h);

        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                if (((pixels[row + x] >>> 24) & 0xFF) > 20) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }
        if (maxX < minX || maxY < minY) return src;
        if (minX == 0 && minY == 0 && maxX == w - 1 && maxY == h - 1) return src;
        return Bitmap.createBitmap(src, minX, minY, maxX - minX + 1, maxY - minY + 1);
    }

    public static void applyUniformTileMask(View tileView, final float radiusPx) {
        tileView.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
            }
        });
        tileView.setClipToOutline(true);
    }

    public static Drawable createBrushedRockerBackground(Context ctx, boolean isLight, float radiusDp) {
        return new Drawable() {
            private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint lineLight = new Paint();
            private final Paint lineDark = new Paint();
            private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint grooveDark = new Paint();
            private final Paint grooveLight = new Paint();
            private final float r = dp(ctx, radiusDp);

            {
                lineLight.setColor(isLight ? 0x18FFFFFF : 0x14FFFFFF);
                lineLight.setStrokeWidth(1f);
                lineDark.setColor(isLight ? 0x12000000 : 0x14000000);
                lineDark.setStrokeWidth(1f);
                rimPaint.setStyle(Paint.Style.STROKE);
                rimPaint.setStrokeWidth(dp(ctx, 1));
                rimPaint.setColor(isLight ? 0xFFFFFFFF : 0xFF475266);
                grooveDark.setColor(isLight ? 0xFFCBD5E1 : 0xFF0B0E13);
                grooveDark.setStrokeWidth(dp(ctx, 1));
                grooveLight.setColor(isLight ? 0xFFFFFFFF : 0xFF384152);
                grooveLight.setStrokeWidth(dp(ctx, 1));
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                if (b.isEmpty()) return;
                RectF rect = new RectF(b);
                int[] cols = isLight
                        ? new int[]{0xFFF8FAFC, 0xFFE2E8F0, 0xFFF1F5F9}
                        : new int[]{0xFF2D3440, 0xFF1D222B, 0xFF272E3A};
                bgPaint.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                        cols, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                c.drawRoundRect(rect, r, r, bgPaint);

                c.save();
                Path clip = new Path();
                clip.addRoundRect(rect, r, r, Path.Direction.CW);
                c.clipPath(clip);
                for (int y = b.top; y < b.bottom; y += 3) {
                    c.drawLine(b.left, y, b.right, y, (y % 6 == 0) ? lineLight : lineDark);
                }
                float midY = b.exactCenterY();
                c.drawLine(b.left + dp(ctx, 6), midY, b.right - dp(ctx, 6), midY, grooveDark);
                c.drawLine(b.left + dp(ctx, 6), midY + dp(ctx, 1), b.right - dp(ctx, 6), midY + dp(ctx, 1), grooveLight);
                c.restore();

                RectF rim = new RectF(b.left + 0.5f, b.top + 0.5f, b.right - 0.5f, b.bottom - 0.5f);
                c.drawRoundRect(rim, r, r, rimPaint);
            }

            @Override public void setAlpha(int a) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /**
     * Recessed OLED-style display surface contrasting with raised 3D keycaps.
     * Features a vertical base gradient, left-anchored ambient radial glow,
     * subtle inner top shadow/bevel, and crisp outer rim.
     */
    public static LayerDrawable createRecessedOledBackground(Context ctx, boolean isDark, int ambientAccentColor) {
        final float r = dp(ctx, 16);
        final int strokeW = Math.max(1, dp(ctx, 1));

        // Layer 0: recessed vertical gradient base
        GradientDrawable base = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                isDark ? new int[]{0xFF090C12, 0xFF101621} : new int[]{0xFFE8EEF5, 0xFFF4F7FB});
        base.setCornerRadius(r);

        // Layer 1: soft left-anchored radial ambient glow behind artwork slot
        int glowAlpha = isDark ? 0x1A : 0x14; // ~10% dark, ~8% light
        int glowRgb = ambientAccentColor & 0x00FFFFFF;
        final int glowCenter = (glowAlpha << 24) | glowRgb;
        final int glowEdge = glowRgb;
        Drawable ambientGlow = new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path clip = new Path();
            private int lastW = -1, lastH = -1;

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                if (b.isEmpty()) return;
                if (b.width() != lastW || b.height() != lastH) {
                    lastW = b.width();
                    lastH = b.height();
                    float cx = b.left + Math.min(dp(ctx, 42), b.width() * 0.16f);
                    float cy = b.exactCenterY();
                    float rad = Math.max(dp(ctx, 110), b.height() * 2.1f);
                    p.setShader(new RadialGradient(cx, cy, rad, glowCenter, glowEdge, Shader.TileMode.CLAMP));
                    clip.reset();
                    clip.addRoundRect(new RectF(b), r, r, Path.Direction.CW);
                }
                c.save();
                c.clipPath(clip);
                c.drawRect(b, p);
                c.restore();
            }

            @Override public void setAlpha(int a) { p.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };

        // Layer 2: subtle inner top shadow / bevel fading down
        GradientDrawable topShadow = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                isDark ? new int[]{0x66000000, 0x00000000} : new int[]{0x10000000, 0x00000000});
        topShadow.setCornerRadii(new float[]{r, r, r, r, 0f, 0f, 0f, 0f});

        // Layer 3: crisp subtle outer rim
        GradientDrawable rim = new GradientDrawable();
        rim.setColor(Color.TRANSPARENT);
        rim.setCornerRadius(r);
        rim.setStroke(strokeW, isDark ? 0xFF263042 : 0xFFCBD5E1);

        if (isDark) {
            LayerDrawable ld = new LayerDrawable(new Drawable[]{base, ambientGlow, topShadow, rim});
            ld.setLayerHeight(2, dp(ctx, 18));
            ld.setLayerGravity(2, android.view.Gravity.TOP | android.view.Gravity.FILL_HORIZONTAL);
            return ld;
        } else {
            // Light Mode: crisp bottom inner glass highlight hairline
            GradientDrawable bottomHighlight = new GradientDrawable(
                    GradientDrawable.Orientation.BOTTOM_TOP,
                    new int[]{0x88FFFFFF, 0x00FFFFFF});
            bottomHighlight.setCornerRadii(new float[]{0f, 0f, 0f, 0f, r, r, r, r});
            LayerDrawable ld = new LayerDrawable(new Drawable[]{base, ambientGlow, topShadow, bottomHighlight, rim});
            ld.setLayerHeight(2, dp(ctx, 4));
            ld.setLayerGravity(2, android.view.Gravity.TOP | android.view.Gravity.FILL_HORIZONTAL);
            ld.setLayerHeight(3, Math.max(1, dp(ctx, 1.5f)));
            ld.setLayerGravity(3, android.view.Gravity.BOTTOM | android.view.Gravity.FILL_HORIZONTAL);
            return ld;
        }
    }

    /**
     * Fast downsampled pixel scan (~24x24 grid) ignoring transparent, near-black, and near-white
     * pixels. Returns the most vibrant dominant color via hue bucketing, or fallbackColor.
     */
    public static int extractDominantAccent(Bitmap bmp, int fallbackColor) {
        if (bmp == null || bmp.isRecycled()) return fallbackColor;
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        if (w <= 0 || h <= 0) return fallbackColor;

        int gridX = Math.min(24, w);
        int gridY = Math.min(24, h);
        float[] hsv = new float[3];
        final int buckets = 24;
        float[] bucketScore = new float[buckets];
        double[] bucketR = new double[buckets];
        double[] bucketG = new double[buckets];
        double[] bucketB = new double[buckets];
        double[] bucketW = new double[buckets];

        for (int gy = 0; gy < gridY; gy++) {
            int y = (int) ((gy + 0.5f) * h / gridY);
            if (y >= h) y = h - 1;
            for (int gx = 0; gx < gridX; gx++) {
                int x = (int) ((gx + 0.5f) * w / gridX);
                if (x >= w) x = w - 1;
                int p = bmp.getPixel(x, y);
                int a = (p >>> 24) & 0xFF;
                if (a < 128) continue;
                int r = (p >> 16) & 0xFF;
                int g = (p >> 8) & 0xFF;
                int b = p & 0xFF;
                int maxC = Math.max(r, Math.max(g, b));
                int minC = Math.min(r, Math.min(g, b));
                if (maxC < 38 || minC > 230) continue; // ignore near-black & near-white

                Color.RGBToHSV(r, g, b, hsv);
                float sat = hsv[1];
                float val = hsv[2];
                if (sat < 0.20f || val < 0.18f) continue;

                float weight = sat * sat * (0.35f + 0.65f * val);
                int idx = ((int) (hsv[0] / 15f)) % buckets;
                if (idx < 0) idx = 0;
                bucketScore[idx] += weight;
                bucketR[idx] += r * weight;
                bucketG[idx] += g * weight;
                bucketB[idx] += b * weight;
                bucketW[idx] += weight;
            }
        }

        int bestIdx = -1;
        float bestScore = 0f;
        for (int i = 0; i < buckets; i++) {
            if (bucketScore[i] > bestScore) {
                bestScore = bucketScore[i];
                bestIdx = i;
            }
        }
        if (bestIdx < 0 || bucketW[bestIdx] <= 0.1) return fallbackColor;

        int avgR = (int) Math.min(255, Math.round(bucketR[bestIdx] / bucketW[bestIdx]));
        int avgG = (int) Math.min(255, Math.round(bucketG[bestIdx] / bucketW[bestIdx]));
        int avgB = (int) Math.min(255, Math.round(bucketB[bestIdx] / bucketW[bestIdx]));
        Color.RGBToHSV(avgR, avgG, avgB, hsv);
        hsv[1] = Math.max(hsv[1], 0.50f);
        hsv[2] = Math.max(hsv[2], 0.68f);
        return Color.HSVToColor(0xFF, hsv);
    }

    /** Subtle bordered pill button drawable for banner quick actions (TV · 130, WAKE, etc.). */
    public static GradientDrawable createOledActionPill(Context ctx, boolean isDark, int strokeAccent) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(ctx, 10));
        if (isDark) {
            d.setColor(0xFF172030);
            int stroke = strokeAccent != 0 ? ((0x66 << 24) | (strokeAccent & 0x00FFFFFF)) : 0xFF334155;
            d.setStroke(dp(ctx, 1), stroke);
        } else {
            d.setColor(0xFFFFFFFF);
            int stroke = strokeAccent != 0 ? ((0x66 << 24) | (strokeAccent & 0x00FFFFFF)) : 0xFFCBD5E1;
            d.setStroke(dp(ctx, 1), stroke);
        }
        return d;
    }

    /** Sleek 6dp hollow ring centered in a 10dp box for the borderless STANDBY telemetry indicator. */
    public static LayerDrawable createStandbyRingDrawable(Context ctx, boolean isDark) {
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setColor(Color.TRANSPARENT);
        int strokePx = Math.max(2, Math.round(1.5f * ctx.getResources().getDisplayMetrics().density));
        ring.setStroke(strokePx, isDark ? 0xFF7D8DA3 : 0xFF64748B);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{ring});
        int inset = dp(ctx, 2);
        ld.setLayerInset(0, inset, inset, inset, inset);
        return ld;
    }

    /** Glowing 10dp emerald micro-LED (outer radial halo + centered 6dp solid core) for LIVE telemetry. */
    public static LayerDrawable createLiveLedDrawable(Context ctx, boolean isDark) {
        GradientDrawable halo = new GradientDrawable();
        halo.setShape(GradientDrawable.OVAL);
        halo.setColor(isDark ? 0x4422C55E : 0x3316A34A);

        GradientDrawable core = new GradientDrawable();
        core.setShape(GradientDrawable.OVAL);
        core.setColor(isDark ? 0xFF22C55E : 0xFF16A34A);

        LayerDrawable ld = new LayerDrawable(new Drawable[]{halo, core});
        int inset = dp(ctx, 2);
        ld.setLayerInset(1, inset, inset, inset, inset);
        return ld;
    }

    /** Background for the Swipe-to-Live-TV parallax reveal underlay inside the 68dp OLED banner. */
    public static GradientDrawable createSwipeRevealBackground(Context ctx, boolean isDark, boolean armed) {
        int[] colors;
        if (isDark) {
            colors = armed
                    ? new int[]{0xFF0D2F3F, 0xFF114350}
                    : new int[]{0xFF0C1E2B, 0xFF102A3A};
        } else {
            colors = armed
                    ? new int[]{0xFFBFE8F7, 0xFFA6DDF2}
                    : new int[]{0xFFDCEFF9, 0xFFCBE6F5};
        }
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, colors);
        d.setCornerRadius(dp(ctx, 16));
        if (armed) {
            int strokeW = Math.max(2, Math.round(1.5f * ctx.getResources().getDisplayMetrics().density));
            d.setStroke(strokeW, isDark ? 0xFF38BDF8 : 0xFF0284C7);
        }
        return d;
    }

    /** Clean vector HDMI connector icon for External Input banner state. */
    public static Drawable createHdmiIconDrawable(int color) {
        return new Drawable() {
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                stroke.setColor(color);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeCap(Paint.Cap.ROUND);
                stroke.setStrokeJoin(Paint.Join.ROUND);
                fill.setColor(color);
                fill.setStyle(Paint.Style.FILL);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width(), h = b.height();
                if (w <= 0 || h <= 0) return;
                float u = Math.min(w, h);
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                stroke.setStrokeWidth(Math.max(2f, u * 0.085f));
                float hwTop = u * 0.34f;
                float hwBot = u * 0.24f;
                float hh = u * 0.26f;
                float notchY = cy + hh * 0.14f;
                Path p = new Path();
                p.moveTo(cx - hwTop, cy - hh);
                p.lineTo(cx + hwTop, cy - hh);
                p.lineTo(cx + hwTop, notchY);
                p.lineTo(cx + hwBot, cy + hh);
                p.lineTo(cx - hwBot, cy + hh);
                p.lineTo(cx - hwTop, notchY);
                p.close();
                c.drawPath(p, stroke);
                c.drawLine(cx - hwBot * 0.72f, cy - hh * 0.08f, cx + hwBot * 0.72f, cy - hh * 0.08f, stroke);
            }

            @Override public void setAlpha(int a) { stroke.setAlpha(a); fill.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { stroke.setColorFilter(cf); fill.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Clean vector TV / generic app icon for unmapped apps or standby states. */
    public static Drawable createTvIconDrawable(int color, boolean standbySlash) {
        return new Drawable() {
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                stroke.setColor(color);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeCap(Paint.Cap.ROUND);
                stroke.setStrokeJoin(Paint.Join.ROUND);
                fill.setColor(color);
                fill.setStyle(Paint.Style.FILL);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float u = Math.min(b.width(), b.height());
                if (u <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                stroke.setStrokeWidth(Math.max(2f, u * 0.085f));
                RectF screen = new RectF(cx - u * 0.36f, cy - u * 0.25f, cx + u * 0.36f, cy + u * 0.21f);
                c.drawRoundRect(screen, u * 0.08f, u * 0.08f, stroke);
                c.drawLine(cx - u * 0.18f, cy + u * 0.32f, cx + u * 0.18f, cy + u * 0.32f, stroke);
                c.drawLine(cx, cy + u * 0.21f, cx, cy + u * 0.32f, stroke);
                if (standbySlash) {
                    c.drawLine(cx - u * 0.32f, cy - u * 0.30f, cx + u * 0.32f, cy + u * 0.28f, stroke);
                }
            }

            @Override public void setAlpha(int a) { stroke.setAlpha(a); fill.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { stroke.setColorFilter(cf); fill.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Clean vector speaker / mute icon for inline HUD overlay. */
    public static Drawable createSpeakerIconDrawable(int color, boolean muted) {
        return new Drawable() {
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                fill.setColor(color);
                fill.setStyle(Paint.Style.FILL);
                stroke.setColor(color);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeCap(Paint.Cap.ROUND);
                stroke.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float s = Math.min(b.width(), b.height());
                if (s <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                float r = s * 0.42f;
                stroke.setStrokeWidth(Math.max(2f, s * 0.11f));

                Path cone = new Path();
                cone.moveTo(cx - r * 0.95f, cy - r * 0.32f);
                cone.lineTo(cx - r * 0.48f, cy - r * 0.32f);
                cone.lineTo(cx - r * 0.05f, cy - r * 0.72f);
                cone.lineTo(cx - r * 0.05f, cy + r * 0.72f);
                cone.lineTo(cx - r * 0.48f, cy + r * 0.32f);
                cone.lineTo(cx - r * 0.95f, cy + r * 0.32f);
                cone.close();
                c.drawPath(cone, fill);

                if (muted) {
                    float x0 = cx + r * 0.18f, x1 = cx + r * 0.80f;
                    float y0 = cy - r * 0.31f, y1 = cy + r * 0.31f;
                    c.drawLine(x0, y0, x1, y1, stroke);
                    c.drawLine(x1, y0, x0, y1, stroke);
                } else {
                    RectF arc1 = new RectF(cx - r * 0.02f, cy - r * 0.42f, cx + r * 0.46f, cy + r * 0.42f);
                    c.drawArc(arc1, -55f, 110f, false, stroke);
                    RectF arc2 = new RectF(cx + r * 0.08f, cy - r * 0.76f, cx + r * 0.86f, cy + r * 0.76f);
                    c.drawArc(arc2, -55f, 110f, false, stroke);
                }
            }

            @Override public void setAlpha(int a) { fill.setAlpha(a); stroke.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); stroke.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Clean vector 2x2 app grid icon for unmapped streaming apps. */
    public static Drawable createGenericAppIconDrawable(int color) {
        return new Drawable() {
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                stroke.setColor(color);
                stroke.setStyle(Paint.Style.STROKE);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float u = Math.min(b.width(), b.height());
                if (u <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                stroke.setStrokeWidth(Math.max(2f, u * 0.08f));
                float sz = u * 0.25f;
                float gap = u * 0.06f;
                float cr = u * 0.06f;
                c.drawRoundRect(new RectF(cx - gap - sz, cy - gap - sz, cx - gap, cy - gap), cr, cr, stroke);
                c.drawRoundRect(new RectF(cx + gap, cy - gap - sz, cx + gap + sz, cy - gap), cr, cr, stroke);
                c.drawRoundRect(new RectF(cx - gap - sz, cy + gap, cx - gap, cy + gap + sz), cr, cr, stroke);
                c.drawRoundRect(new RectF(cx + gap, cy + gap, cx + gap + sz, cy + gap + sz), cr, cr, stroke);
            }

            @Override public void setAlpha(int a) { stroke.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { stroke.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Crisp vector globe icon for Open URL on TV. */
    public static Drawable createGlobeIconDrawable(int color) {
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width(), h = b.height();
                if (w <= 0 || h <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                float r = Math.min(w, h) * 0.38f;
                p.setStrokeWidth(Math.max(1.8f, r * 0.14f));
                c.drawCircle(cx, cy, r, p);
                c.drawOval(new RectF(cx - r * 0.48f, cy - r, cx + r * 0.48f, cy + r), p);
                c.drawLine(cx - r, cy, cx + r, cy, p);
                c.drawLine(cx - r * 0.85f, cy - r * 0.46f, cx + r * 0.85f, cy - r * 0.46f, p);
                c.drawLine(cx - r * 0.85f, cy + r * 0.46f, cx + r * 0.85f, cy + r * 0.46f, p);
            }

            @Override public void setAlpha(int a) { p.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Crisp vector clipboard-paste icon for 1-tap paste buttons and chips. */
    public static Drawable createClipboardPasteIconDrawable(int color) {
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float u = Math.min(b.width(), b.height());
                if (u <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                float sw = Math.max(1.8f, u * 0.085f);
                p.setStrokeWidth(sw);
                float bodyW = u * 0.56f;
                float bodyH = u * 0.66f;
                float left = cx - bodyW / 2f;
                float right = cx + bodyW / 2f;
                float top = cy - bodyH / 2f + u * 0.04f;
                float bot = cy + bodyH / 2f + u * 0.04f;
                float cr = u * 0.10f;
                c.drawRoundRect(new RectF(left, top, right, bot), cr, cr, p);
                float clipW = u * 0.28f;
                float clipH = u * 0.16f;
                c.drawRoundRect(new RectF(cx - clipW / 2f, top - clipH * 0.5f, cx + clipW / 2f, top + clipH * 0.5f),
                        u * 0.05f, u * 0.05f, p);
                // Small horizontal paste lines
                float lx1 = left + bodyW * 0.26f;
                float lx2 = right - bodyW * 0.26f;
                c.drawLine(lx1, cy + u * 0.02f, lx2, cy + u * 0.02f, p);
                c.drawLine(lx1, cy + u * 0.18f, lx2 - bodyW * 0.12f, cy + u * 0.18f, p);
            }

            @Override public void setAlpha(int a) { p.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Crisp vector keyboard icon for the Keyboard Remote overlay header. */
    public static Drawable createKeyboardIconDrawable(int color) {
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                dot.setColor(color);
                dot.setStyle(Paint.Style.FILL);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float u = Math.min(b.width(), b.height());
                if (u <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                p.setStrokeWidth(Math.max(1.6f, u * 0.08f));
                float w = u * 0.82f;
                float h = u * 0.54f;
                c.drawRoundRect(new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f),
                        u * 0.10f, u * 0.10f, p);
                float r = Math.max(1.2f, u * 0.045f);
                float row1 = cy - h * 0.18f;
                float row2 = cy + h * 0.02f;
                for (int i = -1; i <= 1; i++) {
                    c.drawCircle(cx + i * w * 0.22f, row1, r, dot);
                }
                for (int i = -1; i <= 1; i++) {
                    c.drawCircle(cx + i * w * 0.22f, row2, r, dot);
                }
                c.drawRoundRect(new RectF(cx - w * 0.24f, cy + h * 0.16f, cx + w * 0.24f, cy + h * 0.26f),
                        r, r, dot);
            }

            @Override public void setAlpha(int a) { p.setAlpha(a); dot.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); dot.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Crisp vector crescent moon icon for SCREEN OFF utility key. */
    public static Drawable createScreenOffIconDrawable(int color) {
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float u = Math.min(b.width(), b.height());
                if (u <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                p.setStrokeWidth(Math.max(1.8f, u * 0.11f));
                float r = u * 0.34f;
                Path path = new Path();
                RectF outer = new RectF(cx - r, cy - r, cx + r, cy + r);
                path.arcTo(outer, 40f, 250f, true);
                RectF inner = new RectF(cx - r * 0.45f, cy - r * 1.15f, cx + r * 1.25f, cy + r * 0.55f);
                path.arcTo(inner, 225f, -155f, false);
                path.close();
                c.drawPath(path, p);
            }

            @Override public void setAlpha(int a) { p.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Crisp vector downward chevron icon (1.5dp stroke, rounded caps/joins). */
    public static Drawable createChevronDownIconDrawable(Context ctx, int color) {
        final float strokePx = Math.max(1.5f, dp(ctx, 1) * 1.5f);
        return new Drawable() {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(strokePx);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override
            public void draw(Canvas c) {
                Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                if (w <= 0 || h <= 0) return;
                float cx = b.exactCenterX();
                float cy = b.exactCenterY();
                float hw = w * 0.28f;
                float hh = h * 0.14f;
                Path path = new Path();
                path.moveTo(cx - hw, cy - hh);
                path.lineTo(cx, cy + hh);
                path.lineTo(cx + hw, cy - hh);
                c.drawPath(path, p);
            }

            @Override public void setAlpha(int a) { p.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Distinct hardware/metal surface for Bottom Dock Slot 5 (Inputs & Modes). */
    public static LayerDrawable createDockSlot5Background(Context ctx, boolean isLight) {
        int r = dp(ctx, 14);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                isLight ? new int[]{0xFFEDF2F7, 0xFFE5ECF4} : new int[]{0xFF283141, 0xFF242C3A});
        bg.setCornerRadius(r);
        bg.setStroke(dp(ctx, 1), isLight ? 0xFFCBD5E1 : 0xFF3A465C);
        return new LayerDrawable(new Drawable[]{bg});
    }

    /** Keycap drawable with an explicit semantic border tint (e.g. muted or screen-off state). */
    public static LayerDrawable createTintedKeycapDrawable(Context ctx, boolean isLight, float radiusDp, boolean isPressed, int strokeColor) {
        LayerDrawable ld = createKeycapDrawable(ctx, isLight, radiusDp, isPressed);
        GradientDrawable ring = new GradientDrawable();
        ring.setColor(Color.TRANSPARENT);
        ring.setCornerRadius(dp(ctx, radiusDp));
        ring.setStroke(Math.max(1, dp(ctx, 1.2f)), strokeColor);
        return new LayerDrawable(new Drawable[]{ld, ring});
    }
}
