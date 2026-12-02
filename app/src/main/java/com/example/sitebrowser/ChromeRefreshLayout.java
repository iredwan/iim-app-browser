package com.example.sitebrowser;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.core.content.ContextCompat;
import androidx.core.view.NestedScrollingParent3;
import androidx.core.view.ViewCompat;
import androidx.core.view.animation.PathInterpolatorCompat;
import androidx.swiperefreshlayout.widget.CircularProgressDrawable;

/**
 * Chrome for Android-এর মতো pull-to-refresh লেআউট।
 * কনটেন্ট (WebView) নড়ে না; শুধু ইন্ডিকেটর উপরে নামে।
 * Nested scroll (TYPE_TOUCH) দিয়ে টান ট্র্যাক করে; না পেলে টাচ ফলব্যাক।
 */
public class ChromeRefreshLayout extends FrameLayout implements NestedScrollingParent3 {

    public interface OnRefreshListener {
        void onRefresh();
    }

    // ===== টিউনযোগ্য কনস্ট্যান্ট (dp ভিত্তিক) =====
    private static final float DRAG_START_DP = 8f;
    private static final float THRESHOLD_DP = 64f;
    private static final float MAX_PULL_DP = 112f;
    private static final float RESISTANCE_DP = 28f;
    private static final float REFRESH_REST_DP = 48f;
    private static final float INDICATOR_SIZE_DP = 40f;
    private static final float INDICATOR_MARGIN_DP = 12f;
    private static final long RETURN_DURATION = 280L;
    private static final long REFRESH_ANIM_DURATION = 320L;
    private static final long SPIN_DURATION = 1100L;

    private final float mDensity;
    private final float mDragStart;
    private final float mThreshold;
    private final float mMaxPull;
    private final float mResistance;
    private final float mRefreshRest;
    private final float mIndicatorSize;
    private final float mIndicatorMargin;

    private final Paint mShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final CircularProgressDrawable mDrawable;
    private final int mRingColor;
    private final int mBgColor;

    private OnRefreshListener mListener;
    private boolean mRefreshing;
    private boolean mNestedScrollInProgress;
    private boolean mTouchDragging;
    private int mSavedOverScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS;
    private boolean mOverScrollModeSaved;

    private float mRawPull;
    private float mPullDistance;
    private float mIndicatorAlpha;
    private float mIndicatorScale = 0.5f;
    private float mRotation;

    private float mTouchStartY;
    private float mLastY;
    private boolean mTouchStartAtTop;
    private final int mTouchSlop;

    private ValueAnimator mSpinAnimator;
    private ValueAnimator mReturnAnimator;

    public ChromeRefreshLayout(Context context) {
        this(context, null);
    }

    public ChromeRefreshLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        mDensity = context.getResources().getDisplayMetrics().density;
        mDragStart = DRAG_START_DP * mDensity;
        mThreshold = THRESHOLD_DP * mDensity;
        mMaxPull = MAX_PULL_DP * mDensity;
        mResistance = RESISTANCE_DP * mDensity;
        mRefreshRest = REFRESH_REST_DP * mDensity;
        mIndicatorSize = INDICATOR_SIZE_DP * mDensity;
        mIndicatorMargin = INDICATOR_MARGIN_DP * mDensity;
        mTouchSlop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();

        mRingColor = ContextCompat.getColor(context, R.color.refresh_ring);
        mBgColor = ContextCompat.getColor(context, R.color.refresh_background);

        mShadowPaint.setColor(0x33000000);
        mBgPaint.setColor(mBgColor);

        mDrawable = new CircularProgressDrawable(context);
        mDrawable.setColorSchemeColors(mRingColor);
        mDrawable.setCenterRadius(mIndicatorSize * 0.32f);
        mDrawable.setStrokeWidth(mIndicatorSize * 0.10f);
        mDrawable.setArrowScale(0.7f);
        mDrawable.setArrowEnabled(true);

        setClipChildren(false);
        setClipToPadding(false);
    }

    // ===== পাবলিক API (SwipeRefreshLayout-এর মতো) =====
    public void setOnRefreshListener(OnRefreshListener listener) {
        mListener = listener;
    }

    public boolean isRefreshing() {
        return mRefreshing;
    }

    public void setRefreshing(boolean refreshing) {
        if (mRefreshing == refreshing) {
            if (!refreshing && mPullDistance != 0f) {
                animateReturn();
            }
            return;
        }
        mRefreshing = refreshing;
        if (refreshing) {
            startRefreshAnimation();
        } else {
            stopSpin();
            animateReturn();
        }
    }

    // ===== টার্গেট ভিউ (প্রতিবার ডাইনামিক) =====
    private View getTarget() {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child != null && child.getVisibility() != GONE) {
                return child;
            }
        }
        return null;
    }

    private void beginPull() {
        if (mOverScrollModeSaved) {
            return;
        }
        View target = getTarget();
        if (target != null) {
            mSavedOverScrollMode = target.getOverScrollMode();
            mOverScrollModeSaved = true;
            target.setOverScrollMode(View.OVER_SCROLL_NEVER);
        }
        mNestedScrollInProgress = true;
    }

    private void endPull() {
        mNestedScrollInProgress = false;
        restoreOverScroll();
    }

    private void restoreOverScroll() {
        if (!mOverScrollModeSaved) {
            return;
        }
        View target = getTarget();
        if (target != null) {
            target.setOverScrollMode(mSavedOverScrollMode);
        }
        mOverScrollModeSaved = false;
    }

    private void applyRaw(float delta) {
        mRawPull += delta;
        if (mRawPull < 0f) {
            mRawPull = 0f;
        }
        // ডিমিনিশিং রিটার্ন কার্ভ
        mPullDistance = mMaxPull * (1f - (float) Math.exp(-mRawPull / mResistance));
        if (mPullDistance > mMaxPull) {
            mPullDistance = mMaxPull;
        }
        float progress = mThreshold == 0f ? 0f : Math.min(1f, mPullDistance / mThreshold);
        mIndicatorAlpha = progress;
        mIndicatorScale = 0.5f + 0.5f * progress;
        mRotation = progress * 300f;
        invalidate();
    }

    private void startRefreshAnimation() {
        mRawPull = 0f;
        animateTo(mRefreshRest, 1f, 1f, REFRESH_ANIM_DURATION, () -> startSpin());
    }

    private void startSpin() {
        stopSpin();
        mSpinAnimator = ValueAnimator.ofFloat(0f, 360f);
        mSpinAnimator.setDuration(SPIN_DURATION);
        mSpinAnimator.setRepeatCount(ValueAnimator.INFINITE);
        mSpinAnimator.setInterpolator(new android.view.animation.LinearInterpolator());
        mSpinAnimator.addUpdateListener(a -> {
            mRotation = (float) a.getAnimatedValue();
            invalidate();
        });
        mSpinAnimator.start();
    }

    private void stopSpin() {
        if (mSpinAnimator != null) {
            mSpinAnimator.cancel();
            mSpinAnimator = null;
        }
    }

    private void animateReturn() {
        animateTo(0f, 0f, 0.5f, RETURN_DURATION, null);
    }

    private void animateTo(float targetPull, float targetAlpha, float targetScale,
                           long duration, Runnable end) {
        if (mReturnAnimator != null) {
            mReturnAnimator.cancel();
        }
        final float startPull = mPullDistance;
        final float startAlpha = mIndicatorAlpha;
        final float startScale = mIndicatorScale;
        mReturnAnimator = ValueAnimator.ofFloat(0f, 1f);
        mReturnAnimator.setDuration(duration);
        mReturnAnimator.setInterpolator(PathInterpolatorCompat.create(0.4f, 0f, 0.2f, 1f));
        mReturnAnimator.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            mPullDistance = startPull + (targetPull - startPull) * t;
            mIndicatorAlpha = startAlpha + (targetAlpha - startAlpha) * t;
            mIndicatorScale = startScale + (targetScale - startScale) * t;
            invalidate();
        });
        mReturnAnimator.start();
        if (end != null) {
            mReturnAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator animation) {
                    end.run();
                }
            });
        }
    }

    // ===== ড্রইং =====
    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (mIndicatorAlpha <= 0f && mPullDistance <= 0f) {
            return;
        }
        float cx = getWidth() / 2f;
        float cy = mPullDistance - mIndicatorSize / 2f - mIndicatorMargin;
        float r = mIndicatorSize / 2f;

        // হালকা ছায়া (ফেক)
        mShadowPaint.setAlpha((int) (mIndicatorAlpha * 0.2f * 255));
        canvas.drawCircle(cx, cy + 2f * mDensity, r, mShadowPaint);

        mBgPaint.setAlpha((int) (mIndicatorAlpha * 255));
        canvas.drawCircle(cx, cy, r, mBgPaint);

        canvas.save();
        canvas.scale(mIndicatorScale, mIndicatorScale, cx, cy);
        canvas.rotate(mRotation, cx, cy);
        mDrawable.setAlpha((int) (mIndicatorAlpha * 255));
        mDrawable.setBounds((int) (cx - r), (int) (cy - r), (int) (cx + r), (int) (cy + r));
        mDrawable.draw(canvas);
        canvas.restore();
    }

    // ===== NestedScrollingParent3 =====
    @Override
    public boolean onStartNestedScroll(View child, View target, int axes, int type) {
        if (type == ViewCompat.TYPE_TOUCH
                && isEnabled()
                && !mRefreshing
                && (axes & ViewCompat.SCROLL_AXIS_VERTICAL) != 0) {
            return true;
        }
        return false;
    }

    @Override
    public void onNestedScrollAccepted(View child, View target, int axes, int type) {
        if (type == ViewCompat.TYPE_TOUCH) {
            beginPull();
        }
    }

    @Override
    public void onNestedScroll(View target, int dxConsumed, int dyConsumed,
                               int dxUnconsumed, int dyUnconsumed, int type, int[] consumed) {
        if (type == ViewCompat.TYPE_TOUCH && dyUnconsumed < 0 && !mRefreshing) {
            applyRaw(-dyUnconsumed);
        }
    }

    @Override
    public void onNestedScroll(View target, int dxConsumed, int dyConsumed,
                               int dxUnconsumed, int dyUnconsumed, int type) {
        onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed, type, null);
    }

    @Override
    public void onNestedPreScroll(View target, int dx, int dy, int[] consumed, int type) {
        if (type == ViewCompat.TYPE_TOUCH && dy > 0 && mPullDistance > 0f) {
            float remaining = dy;
            float reduce = Math.min(remaining, mRawPull);
            if (reduce > 0f) {
                mRawPull -= reduce;
                remaining -= reduce;
                mPullDistance = mMaxPull * (1f - (float) Math.exp(-mRawPull / mResistance));
                float progress = mThreshold == 0f ? 0f : Math.min(1f, mPullDistance / mThreshold);
                mIndicatorAlpha = progress;
                mIndicatorScale = 0.5f + 0.5f * progress;
                mRotation = progress * 300f;
                consumed[1] = (int) reduce;
                invalidate();
            }
        }
    }

    @Override
    public void onStopNestedScroll(View target, int type) {
        if (type == ViewCompat.TYPE_TOUCH) {
            boolean wasPulling = mNestedScrollInProgress || mPullDistance > 0f;
            endPull();
            if (wasPulling && !mRefreshing) {
                if (mPullDistance >= mThreshold) {
                    mRefreshing = true;
                    startRefreshAnimation();
                    if (mListener != null) {
                        mListener.onRefresh();
                    }
                } else {
                    animateReturn();
                }
            }
        }
    }

    @Override
    public boolean onNestedFling(View target, float velocityX, float velocityY, boolean consumed) {
        return false;
    }

    @Override
    public boolean onNestedPreFling(View target, float velocityX, float velocityY) {
        return false;
    }

    // ===== NestedScrollingParent (base) ডেলিগেট =====
    @Override
    public boolean onStartNestedScroll(View child, View target, int axes) {
        return onStartNestedScroll(child, target, axes, ViewCompat.TYPE_TOUCH);
    }

    @Override
    public void onNestedScrollAccepted(View child, View target, int axes) {
        onNestedScrollAccepted(child, target, axes, ViewCompat.TYPE_TOUCH);
    }

    @Override
    public void onStopNestedScroll(View target) {
        onStopNestedScroll(target, ViewCompat.TYPE_TOUCH);
    }

    @Override
    public void onNestedScroll(View target, int dxConsumed, int dyConsumed,
                               int dxUnconsumed, int dyUnconsumed) {
        onNestedScroll(target, dxConsumed, dyConsumed, dxUnconsumed, dyUnconsumed,
                ViewCompat.TYPE_TOUCH);
    }

    @Override
    public void onNestedPreScroll(View target, int dx, int dy, int[] consumed) {
        onNestedPreScroll(target, dx, dy, consumed, ViewCompat.TYPE_TOUCH);
    }

    // ===== টাচ ফলব্যাক (nested scroll না পেলে) =====
    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (!isEnabled() || mRefreshing || mNestedScrollInProgress) {
            return false;
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mTouchStartY = ev.getY();
                mLastY = mTouchStartY;
                View t = getTarget();
                mTouchStartAtTop = t == null || t.getScrollY() == 0;
                mTouchDragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                if (mTouchStartAtTop) {
                    float dy = mTouchStartY - ev.getY();
                    // টান কেবল নিচে টেনলে (ev.getY() বাড়লে, dy নেগেটিভ হবে)
                    if (dy < -mTouchSlop) {
                        mTouchDragging = true;
                        mLastY = ev.getY();
                        return true;
                    }
                }
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (!mTouchDragging) {
            return super.onTouchEvent(ev);
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                float dy = mLastY - ev.getY();
                mLastY = ev.getY();
                // নিচে টেনলে dy নেগেটিভ, কিন্তু applyRaw পজেটিভ মান আশা করে
                if (dy < 0f) {
                    applyRaw(-dy);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mTouchDragging = false;
                if (mPullDistance >= mThreshold && !mRefreshing) {
                    mRefreshing = true;
                    startRefreshAnimation();
                    if (mListener != null) {
                        mListener.onRefresh();
                    }
                } else {
                    animateReturn();
                }
                restoreOverScroll();
                break;
        }
        return true;
    }

    @Override
    protected void onDetachedFromWindow() {
        stopSpin();
        restoreOverScroll();
        super.onDetachedFromWindow();
    }
}