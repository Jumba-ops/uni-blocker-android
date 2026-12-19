package com.wordblocker.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The look: colours, buttons and the two moving pictures. */
final class Ui {
    private Ui() {}

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable box(Context c, int fill, int line) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(c, 12));
        d.setColor(c.getColor(fill));
        if (line != 0) d.setStroke(dp(c, 1), c.getColor(line));
        return d;
    }

    static TextView text(Context c, String text, int size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(c.getColor(color));
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static EditText field(Context c, String hint) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setSingleLine();
        e.setTextColor(c.getColor(R.color.text));
        e.setHintTextColor(c.getColor(R.color.soft));
        e.setBackground(box(c, R.color.card, R.color.line));
        e.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        return e;
    }

    /** A button that dips slightly under the finger. */
    static TextView button(Context c, String text, boolean main, View.OnClickListener action) {
        TextView b = text(c, text, 16, main ? R.color.on_main : R.color.text, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 8), dp(c, 8), dp(c, 8), dp(c, 8));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(c.getColor(R.color.line)),
                box(c, main ? R.color.main : R.color.card, main ? 0 : R.color.line), null));
        b.setOnClickListener(action);
        b.setOnTouchListener((v, e) -> {
            boolean down = e.getAction() == MotionEvent.ACTION_DOWN;
            if (down || e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(down ? 0.96f : 1).scaleY(down ? 0.96f : 1).setDuration(100);
            }
            return false; // The normal click still happens.
        });
        b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        return b;
    }

    /** Marks a choice, such as "1 day" or "Strict", as picked. */
    static void pick(TextView b, boolean picked) {
        Context c = b.getContext();
        b.setSelected(picked);
        b.setTextColor(c.getColor(picked ? R.color.main : R.color.text));
        b.setBackground(box(c, picked ? R.color.tint : R.color.card, picked ? R.color.main : R.color.line));
    }

    static LinearLayout.LayoutParams wide(Context c, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, top);
        return p;
    }

    /** Puts views next to each other in equal widths. */
    static LinearLayout row(Context c, View... views) {
        LinearLayout row = new LinearLayout(c);
        for (int i = 0; i < views.length; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            if (i > 0) p.leftMargin = dp(c, 8);
            row.addView(views[i], p);
        }
        return row;
    }

    /** Slides a view up into place. Android skips this if animations are turned off. */
    static void slideIn(View v) {
        v.setAlpha(0);
        v.setTranslationY(dp(v.getContext(), 16));
        v.animate().alpha(1).translationY(0).setDuration(400).setInterpolator(new DecelerateInterpolator());
    }

    /** A lock that closes. */
    static final class Lock extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float open = 0; // 1 = open, 0 = closed

        Lock(Context c) {
            super(c);
            paint.setColor(c.getColor(R.color.main));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void set(boolean isOpen) {
            open = isOpen ? 1 : 0;
            invalidate();
        }

        void close() {
            ValueAnimator a = ValueAnimator.ofFloat(1, 0);
            a.setDuration(450);
            a.setInterpolator(new DecelerateInterpolator());
            a.addUpdateListener(x -> {
                open = (float) x.getAnimatedValue();
                invalidate();
            });
            a.start();
            setScaleX(1.12f);
            setScaleY(1.12f);
            animate().scaleX(1).scaleY(1).setStartDelay(350).setDuration(300).setInterpolator(new OvershootInterpolator());
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float u = getHeight() / 48f, x = getWidth() / 2f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4 * u);
            canvas.save();
            canvas.translate(0, -3 * u * open);
            canvas.rotate(22 * open, x + 8 * u, 24 * u);
            canvas.drawArc(x - 8 * u, 8 * u, x + 8 * u, 24 * u, 180, 180, false, paint);
            canvas.drawLine(x - 8 * u, 16 * u, x - 8 * u, 24 * u, paint);
            canvas.drawLine(x + 8 * u, 16 * u, x + 8 * u, 24 * u, paint);
            canvas.restore();
            paint.setStyle(Paint.Style.FILL);
            canvas.drawRoundRect(x - 14 * u, 23 * u, x + 14 * u, 44 * u, 4 * u, 4 * u, paint);
        }
    }

    /** A ring that shows how much time is left. */
    static final class Ring extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float part;
        private boolean filling;

        Ring(Context c) {
            super(c);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(c, 6));
            paint.setStrokeCap(Paint.Cap.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void fill(float to) {
            filling = true;
            ValueAnimator a = ValueAnimator.ofFloat(0, to);
            a.setDuration(1000);
            a.setInterpolator(new DecelerateInterpolator());
            a.addUpdateListener(x -> {
                part = (float) x.getAnimatedValue();
                if (x.getAnimatedFraction() >= 1) filling = false;
                invalidate();
            });
            a.start();
        }

        void set(float to) {
            if (filling) return;
            part = to;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float m = paint.getStrokeWidth();
            paint.setColor(getContext().getColor(R.color.line));
            canvas.drawOval(m, m, getWidth() - m, getHeight() - m, paint);
            paint.setColor(getContext().getColor(R.color.main));
            canvas.drawArc(m, m, getWidth() - m, getHeight() - m, -90, 360 * part, false, paint);
        }
    }
}
