package com.vidensa.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** AnimatedGradientBackground: diagonal gradient translated 0→2× size over 28 s, infinite. */
public class GradientView extends View {
    private final Paint p = new Paint();
    private final Matrix m = new Matrix();
    private LinearGradient g;
    private ValueAnimator anim;
    private float t;

    public GradientView(Context c) { super(c); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        int a = Brand.ACCENT & 0x00FFFFFF;
        g = new LinearGradient(0, 0, w, h,
                new int[]{0xFF0C0C0C, 0xFF191414, (0x30 << 24) | a, (0x60 << 24) | a, (0x30 << 24) | a, 0xFF191414, 0xFF0C0C0C},
                new float[]{0f, .3f, .42f, .5f, .58f, .7f, 1f}, Shader.TileMode.MIRROR);
        p.setShader(g);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        anim = ValueAnimator.ofFloat(0f, 2f);
        anim.setDuration(28000); anim.setRepeatCount(ValueAnimator.INFINITE); anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override protected void onDetachedFromWindow() { if (anim != null) anim.cancel(); super.onDetachedFromWindow(); }

    @Override protected void onDraw(Canvas c) {
        if (g == null) return;
        m.setTranslate(t * getWidth(), t * getHeight());
        g.setLocalMatrix(m);
        c.drawRect(0, 0, getWidth(), getHeight(), p);
    }
}
