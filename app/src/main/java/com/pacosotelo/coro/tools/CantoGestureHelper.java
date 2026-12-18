package com.pacosotelo.coro.tools;

import android.content.Context;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Encapsula los gestos de lectura de un canto: pinch-to-zoom para el tamaño de letra
 * y deslizamiento horizontal (swipe) para navegar entre cantos de un esquema.
 */
public final class CantoGestureHelper {

    public interface Listener {
        float getCurrentTextSize();
        void onTextSizeChanged(float newSizeSp);
        void onSwipeNext();
        void onSwipePrevious();
    }

    private static final float MIN_TEXT_SIZE = 10f;
    private static final float MAX_TEXT_SIZE = 72f;

    private final float density;
    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector swipeDetector;

    private boolean isScaling = false;
    private boolean wasMultiTouch = false;
    private boolean touchStartedInContent = false;

    public CantoGestureHelper(@NonNull Context context, @NonNull Listener listener) {
        this.density = context.getResources().getDisplayMetrics().density;

        this.scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScaleBegin(@NonNull ScaleGestureDetector detector) {
                isScaling = true;
                return true;
            }

            @Override
            public void onScaleEnd(@NonNull ScaleGestureDetector detector) {
                isScaling = false;
                super.onScaleEnd(detector);
            }

            @Override
            public boolean onScale(@NonNull ScaleGestureDetector detector) {
                float current = listener.getCurrentTextSize();
                float updated = Math.max(MIN_TEXT_SIZE, Math.min(MAX_TEXT_SIZE, current * detector.getScaleFactor()));
                listener.onTextSizeChanged(updated);
                return true;
            }
        });

        this.swipeDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent e1, @NonNull MotionEvent e2, float velocityX, float velocityY) {
                if (e1 == null || isScaling || wasMultiTouch) {
                    return false;
                }
                float minDistance = 80f * density;
                float minVelocity = 120f * density;
                float diffX = e2.getX() - e1.getX();
                float diffY = e2.getY() - e1.getY();

                if (Math.abs(diffX) > Math.abs(diffY) * 1.5f
                        && Math.abs(diffX) > minDistance
                        && Math.abs(velocityX) > minVelocity) {
                    if (diffX < 0) {
                        listener.onSwipeNext();
                    } else {
                        listener.onSwipePrevious();
                    }
                    return true;
                }
                return false;
            }
        });
    }

    public boolean onTextTouch(@NonNull View view, @NonNull MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        if (event.getPointerCount() > 1 || isScaling) {
            if (view.getParent() != null) {
                view.getParent().requestDisallowInterceptTouchEvent(true);
            }
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                view.performClick();
            }
            return true;
        }
        return false;
    }

    /**
     * @return true si el evento UP fue consumido por un swipe y la Activity debe cancelar el toque actual.
     */
    public boolean handleSwipeDispatch(@NonNull MotionEvent ev, @Nullable View headerView) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            wasMultiTouch = false;
            touchStartedInContent = (headerView == null || ev.getY() >= headerView.getBottom());
        }
        if (ev.getPointerCount() > 1 || isScaling) {
            wasMultiTouch = true;
        }
        if (touchStartedInContent && !wasMultiTouch) {
            boolean swipeHandled = swipeDetector.onTouchEvent(ev);
            return swipeHandled && ev.getActionMasked() == MotionEvent.ACTION_UP;
        }
        return false;
    }
}
