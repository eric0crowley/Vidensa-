package com.vidensa.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;

/** Window background: deep space + the "dense matter" key art anchored to the bottom, with a readability veil. */
public final class CosmosDrawable extends Drawable {
    private static Bitmap art;
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint veil = new Paint(), glow = new Paint();
    private final Matrix m = new Matrix();
    private final float strength;

    /** strength 0..1: how visible the art is (home ≈ .9, forms ≈ .45). */
    public CosmosDrawable(Context c, float strength) {
        this.strength = strength;
        if (art == null) {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inPreferredConfig = Bitmap.Config.RGB_565;
            art = BitmapFactory.decodeResource(c.getResources(), R.drawable.bg_cosmos, o);
        }
        bmp.setAlpha((int) (255 * strength));
    }

    @Override protected void onBoundsChange(@NonNull Rect b) {
        if (art != null) {
            float s = Math.max(b.width() / (float) art.getWidth(), b.height() * 0.80f / art.getHeight());
            m.setScale(s, s);
            m.postTranslate(b.left + (b.width() - art.getWidth() * s) / 2f, b.bottom - art.getHeight() * s);
        }
        veil.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                new int[]{0xF507051A, 0xD907051A, 0x6607051A, 0x3307051A},
                new float[]{0f, .35f, .7f, 1f}, Shader.TileMode.CLAMP));
        glow.setShader(new RadialGradient(b.exactCenterX(), b.top + b.height() * 0.08f, b.width() * 0.9f,
                0x2E7C5CFF, 0x007C5CFF, Shader.TileMode.CLAMP));
    }

    @Override public void draw(@NonNull Canvas c) {
        Rect b = getBounds();
        c.drawColor(Brand.SPACE);
        if (art != null) c.drawBitmap(art, m, bmp);
        c.drawRect(b, veil);
        c.drawRect(b, glow);
    }
    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter cf) {}
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
