package com.vidensa.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.view.View;

/** Glowing crystal progress ring: faint track, violet sweep gradient, blurred halo, start −90°, animates 500 ms. */
public class RingView extends View {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), prog = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float shown; private ValueAnimator anim;

    public RingView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);   // needed for BlurMaskFilter
        float sw = Ui.dp(c, 14);
        track.setStyle(Paint.Style.STROKE); track.setStrokeWidth(sw); track.setColor(Brand.TRACK);
        prog.setStyle(Paint.Style.STROKE); prog.setStrokeWidth(sw); prog.setStrokeCap(Paint.Cap.ROUND);
        halo.setStyle(Paint.Style.STROKE); halo.setStrokeWidth(sw * 1.6f); halo.setStrokeCap(Paint.Cap.ROUND);
        halo.setColor(0xAA7C5CFF); halo.setMaskFilter(new BlurMaskFilter(Ui.dp(c, 14), BlurMaskFilter.Blur.NORMAL));
    }

    public void setProgress(int p) {
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(shown, p); anim.setDuration(500);
        anim.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        SweepGradient g = new SweepGradient(w / 2f, h / 2f, new int[]{0xFF5A3BE6, 0xFF7C5CFF, 0xFFB9A6FF, 0xFFE9E3FF, 0xFF5A3BE6}, new float[]{0f, .35f, .7f, .9f, 1f});
        Matrix m = new Matrix(); m.setRotate(-90, w / 2f, h / 2f); g.setLocalMatrix(m);
        prog.setShader(g);
    }

    @Override protected void onDraw(Canvas c) {
        float pad = Ui.dp(getContext(), 22);
        r.set(pad, pad, getWidth() - pad, getHeight() - pad);
        c.drawArc(r, 0, 360, false, track);
        float sweep = 360f * shown / 100f;
        if (sweep > 0.5f) { c.drawArc(r, -90, sweep, false, halo); c.drawArc(r, -90, sweep, false, prog); }
    }
}
