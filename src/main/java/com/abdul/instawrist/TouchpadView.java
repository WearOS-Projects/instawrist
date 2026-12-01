package com.abdul.instawrist;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Full-screen relative touchpad, adapted from Drift's gesture model. */
final class TouchpadView extends View {
    interface Sender { void send(int x, int y, String action); }
    private final Sender sender;
    private final Paint paint = new Paint(3);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float density, slop;
    private float x, y, downX, downY, velocityX, velocityY;
    private long lastTime;
    private boolean touching, moved, held, dragging, twoFinger, scrolled;
    private Runnable holdTask, glideTask;

    TouchpadView(Context context, Sender sender) {
        super(context); this.sender = sender;
        density = getResources().getDisplayMetrics().density;
        slop = ViewConfiguration.get(context).getScaledTouchSlop();
        setBackgroundColor(Color.BLACK);
    }
    private void stopGlide() { if (glideTask != null) handler.removeCallbacks(glideTask); glideTask = null; }
    private void cancelHold() { if (holdTask != null) handler.removeCallbacks(holdTask); holdTask = null; }
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        paint.setColor(0xff283b40); paint.setStrokeWidth(2 * density);
        float step = 23 * density;
        for (float py = step / 2; py < getHeight(); py += step)
            for (float px = step / 2; px < getWidth(); px += step) c.drawPoint(px, py, paint);
        if (touching) {
            paint.setColor(0x445ee3f4); c.drawCircle(x, y, 25 * density, paint);
            paint.setColor(dragging ? 0xfff7ca80 : 0xffa5eeff); c.drawCircle(x, y, 6 * density, paint);
        } else {
            paint.setColor(0xffd7f7ff); paint.setTextAlign(Paint.Align.CENTER); paint.setTextSize(15 * density);
            c.drawText("Move  ·  Tap  ·  Hold  ·  Scroll", getWidth() / 2f, getHeight() / 2f, paint);
        }
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                stopGlide(); cancelHold();
                x = downX = e.getX(); y = downY = e.getY(); lastTime = SystemClock.uptimeMillis();
                velocityX = velocityY = 0; touching = true; moved = held = dragging = twoFinger = scrolled = false;
                sender.send(0, 0, "down");
                holdTask = () -> { if (touching && !moved && !twoFinger) {
                    held = true; performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); invalidate();
                }};
                handler.postDelayed(holdTask, 420); invalidate(); return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                twoFinger = true; cancelHold(); return true;
            case MotionEvent.ACTION_MOVE:
                if (!touching) return true;
                if (twoFinger && e.getPointerCount() >= 2) {
                    float ny = (e.getY(0) + e.getY(1)) / 2;
                    int dy = Math.round(ny - y);
                    if (Math.abs(dy) > 1) { sender.send(0, Math.round(-dy * 3f), "scroll"); scrolled = true; y = ny; }
                    return true;
                }
                float nx = e.getX(), ny = e.getY();
                float dx = nx - x, dy = ny - y;
                if (!moved && Math.hypot(nx - downX, ny - downY) > slop) {
                    moved = true; cancelHold();
                    if (held) { dragging = true; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); }
                }
                if (moved && (Math.abs(dx) + Math.abs(dy) > 1)) {
                    long now = SystemClock.uptimeMillis(); float dt = Math.max(1, now - lastTime);
                    float speed = (float)Math.hypot(dx, dy) / dt;
                    float gain = Math.min(3.5f, 1.5f * (1f + 0.55f * speed));
                    sender.send(Math.round(dx * gain), Math.round(dy * gain), dragging ? "move" : "hover");
                    velocityX = dx / dt; velocityY = dy / dt; lastTime = now;
                }
                x = nx; y = ny; invalidate(); return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                cancelHold(); touching = false;
                sender.send(held && !dragging || twoFinger && !scrolled ? 1 : 0,
                        held && !dragging || twoFinger && !scrolled ? 1 : 0, "up");
                if (!moved && !held && !twoFinger) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (moved && !dragging && !twoFinger) startGlide(velocityX, velocityY);
                invalidate(); return true;
            default: return true;
        }
    }
    private void startGlide(float vx, float vy) {
        if (Math.hypot(vx, vy) < 0.6) return;
        final float[] velocity = {vx, vy}; final int[] frames = {0};
        glideTask = new Runnable() {
            @Override public void run() {
                if (++frames[0] > 16 || Math.hypot(velocity[0], velocity[1]) < 0.1) { glideTask = null; return; }
                sender.send(Math.round(velocity[0] * 16 * 1.5f), Math.round(velocity[1] * 16 * 1.5f), "hover");
                velocity[0] *= 0.86f; velocity[1] *= 0.86f;
                handler.postDelayed(this, 16);
            }
        };
        handler.post(glideTask);
    }
}
