package com.partnerfinder.app.widget;

import android.content.Context;
import android.util.AttributeSet;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.NestedScrollView;

/**
 * A NestedScrollView that never grows taller than a fraction of the screen.
 *
 * The filter card is far taller than a phone screen once every interest chip,
 * the dropdowns and the age slider are laid out. Bounding its height keeps the
 * result list visible and lets the card itself scroll instead of pushing the
 * list off-screen (or clipping on small/landscape devices).
 */
public class MaxHeightNestedScrollView extends NestedScrollView {

    /** Share of the window height the panel may occupy. */
    private static final float MAX_HEIGHT_FRACTION = 0.58f;

    public MaxHeightNestedScrollView(@NonNull Context context) {
        super(context);
    }

    public MaxHeightNestedScrollView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
    }

    public MaxHeightNestedScrollView(@NonNull Context context, @Nullable AttributeSet attrs,
                                     int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int maxHeight = Math.round(getResources().getDisplayMetrics().heightPixels
                * MAX_HEIGHT_FRACTION);
        int mode = MeasureSpec.getMode(heightMeasureSpec);
        int size = MeasureSpec.getSize(heightMeasureSpec);
        if (mode == MeasureSpec.UNSPECIFIED) {
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(maxHeight, MeasureSpec.AT_MOST);
        } else {
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(
                    Math.min(size, maxHeight), MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }
}
