package com.example.circularoverlay.viewModel;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.android.launcher3.icons.BitmapInfo;
import com.example.circularoverlay.R;
import com.example.circularoverlay.data.appData;

import java.util.ArrayList;
import java.util.List;



public class CustomView extends View {

    // Handler to post UI updates on main thread after background operations
    Handler mainHandler = new Handler(Looper.getMainLooper());

    // LRU cache to hold Drawable icons and reduce redundant loading
    LruCache<String, Drawable> iconCache;


    private float angularVelocity = 0f;
    private float lastDeltaAngle = 0f;
    private ValueAnimator flingAnimator;
    private final float THRESHOLD = 80f;
    private float touchRadius = 0f;
    float screenWidth, screenHeight;
    float[] radii = new float[3];
    float distFromCenter;
    float CenterX, CenterY;
    float translationX = 0f, translationY = 0f;
    float lastTouchX, lastTouchY, lastAngle;
    float innerAngle = 0f, middleAngle = 0f, outerAngle = 0f;
    boolean isDragging = false, isRotating = false;
    OnCircleOutsideTouchListener outsideTouchListener;
    final float EXTRA_TOUCH_RADIUS = 200f;
    final float ICON_RATIO = 0.18f;

    List<appData> innerRing = new ArrayList<>();
    List<appData> middleRing = new ArrayList<>();
    List<appData> outerRing = new ArrayList<>();


    // Constructors to support XML inflation or programmatic creation
    public CustomView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(); // Setup sizes, cache, and load apps
    }

    public CustomView(Context context) {
        super(context);
        init(); // Setup sizes, cache, and load apps
    }

    // Initialization method called by constructors
    private void init() {
        setScreenDimentions(); // Get device screen size in pixels
        setRadius();           // Calculate fixed radius values for each ring
        setCentre();           // Compute center point of screen

        initIconCache();       // Setup LRU cache for app icons
        loadInstalledAppsAsync(); // Start background thread to load apps and assign to rings
    }

    // Reads device screen width and height
    private void setScreenDimentions() {
        screenWidth = getResources().getDisplayMetrics().widthPixels;
        screenHeight = getResources().getDisplayMetrics().heightPixels;
    }

    // Calculates center point (x,y) on screen
    private void setCentre() {
        CenterX = screenWidth / 2f;
        CenterY = screenHeight / 2f;
    }

    // Defines radii of outer, middle, inner rings based on screen width percentages
    private void setRadius() {
        float outerRadius = screenWidth * 0.45f;
        float middleRadius = screenWidth * 0.35f;
        float innerRadius = screenWidth * 0.25f;

        radii[0] = outerRadius;
        radii[1] = middleRadius;
        radii[2] = innerRadius;
    }

    // Initializes icon cache with a max size proportional to available memory
    private void initIconCache() {
        int maxMemory = (int) (Runtime.getRuntime().maxMemory() / 1024);
        int cacheSize = maxMemory / 8; // Use 1/8th of max memory for icon cache

        iconCache = new LruCache<String, Drawable>(cacheSize) {
           // Drawable icon =   BitmapInfo.LOW_RES_INFO.newIcon(getContext(), 0);
            @Override
            protected int sizeOf(String key, Drawable drawable) {
                // Approximate size of drawable in KB for caching
                return drawable.getIntrinsicWidth() * drawable.getIntrinsicHeight() * 4 / 1024;
            }
        };
    }

    // Query installed launchable apps on the device
    private List<ResolveInfo> fetchInstalledApps() {
        Intent it = new Intent(Intent.ACTION_MAIN, null);
        it.addCategory(Intent.CATEGORY_LAUNCHER);
        return getContext().getPackageManager().queryIntentActivities(it, 0);
    }

    // Distribute fetched apps into inner, middle, and outer rings evenly
    private void distributeAppsByRings(List<ResolveInfo> apps, List<appData> innerTmp, List<appData> middleTmp, List<appData> outerTmp) {
        int total = apps.size();

        // Split counts approx 2:3:4 ratio for inner, middle, outer rings
        int innerCount = Math.round(total * 2f / 9f);
        int middleCount = Math.round(total * 3f / 9f);
        int outerCount = total - innerCount - middleCount;

        // Calculate equal angular spacing for icons in each ring
        float innerAngleStep = 360f / innerCount;
        float middleAngleStep = 360f / middleCount;
        float outerAngleStep = 360f / outerCount;

        // Iterate over all apps, assign to respective ring with calculated angle
        for (int i = 0; i < total; i++) {
            ResolveInfo info = apps.get(i);
            String pkg = info.activityInfo.packageName;

            // Try fetching icon from cache first
            Drawable icon = iconCache.get(pkg);

            try {
                Context packageContext = getContext().createPackageContext(pkg, 0);
                icon = BitmapInfo.LOW_RES_INFO.newIcon(packageContext, 0);
                if (icon != null) iconCache.put(pkg, icon);
            } catch (PackageManager.NameNotFoundException e) {
                e.printStackTrace();
            }


            float angle;
            if (i < innerCount) {
                angle = innerAngleStep * i;
                innerTmp.add(new appData(icon, pkg, angle));
            } else if (i < innerCount + middleCount) {
                angle = middleAngleStep * (i - innerCount);
                middleTmp.add(new appData(icon, pkg, angle));
            } else {
                angle = outerAngleStep * (i - innerCount - middleCount);
                outerTmp.add(new appData(icon, pkg, angle));
            }
        }
    }

    // Load installed apps on a background thread and update UI rings on main thread
    private void loadInstalledAppsAsync() {
        new Thread(() -> {
            List<ResolveInfo> apps = fetchInstalledApps();

            // Temporary lists to store app data per ring
            List<appData> innerTmp = new ArrayList<>();
            List<appData> middleTmp = new ArrayList<>();
            List<appData> outerTmp = new ArrayList<>();

            // Distribute apps into rings by count and angle
            distributeAppsByRings(apps, innerTmp, middleTmp, outerTmp);

            // Post update on UI thread to update ring lists and redraw view
            mainHandler.post(() -> updateRings(innerTmp, middleTmp, outerTmp));
        }).start();
    }

    // Replace current ring data with newly loaded data and redraw view
    private void updateRings(List<appData> inner, List<appData> middle, List<appData> outer) {
        innerRing.clear();
        middleRing.clear();
        outerRing.clear();

        innerRing.addAll(inner);
        middleRing.addAll(middle);
        outerRing.addAll(outer);

        invalidate(); // Request redraw to show updated icons
    }

    // Draw the entire circular launcher view
    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);

        // Save current canvas state
        canvas.save();

        // Apply any translation for drag/move offset
        canvas.translate(translationX, translationY);

        // Draw the large background circle behind rings
        drawBackgroundCircle(canvas);

        // Draw each ring of app icons with its current rotation angle
        drawRing(canvas, innerRing, radii[2], innerAngle);
        drawRing(canvas, middleRing, radii[1], middleAngle);
        drawRing(canvas, outerRing, radii[0], outerAngle);


        // Restore canvas to original state
        canvas.restore();
    }

    // Draw the black background circle with slight padding behind all rings
    private void drawBackgroundCircle(Canvas canvas) {
        Paint paint = new Paint();
        paint.setColor(ContextCompat.getColor(getContext(), R.color.background_color));
        paint.setStyle(Paint.Style.FILL);
        paint.setAntiAlias(true);

        // Draw circle at center with radius slightly bigger than outer ring
        canvas.drawCircle(CenterX, CenterY, radii[0] + 30, paint);
    }

    // Draw one ring of app icons positioned along a circle with rotation
    private void drawRing(Canvas canvas, List<appData> ring, float radius, float ringAngle) {
        // Calculate icon size proportional to outer ring radius
        float iconSize = radii[0] * ICON_RATIO;

        // Adjust radius so icons stay centered on ring circumference
        float adjustedRadius = radius - iconSize / 2;

        // Draw each app icon at calculated x,y based on angle + ring rotation
        for (appData entry : ring) {
            // Convert angle + rotation offset to radians for trig calculations
            float angle = (float) Math.toRadians(entry.getAngle() + ringAngle);

            // Calculate icon top-left corner coordinates on circle circumference
            float x = CenterX + (float) Math.cos(angle) * adjustedRadius - iconSize / 2;
            float y = CenterY + (float) Math.sin(angle) * adjustedRadius - iconSize / 2;

            // Update icon bounds and draw drawable on canvas
            entry.bounds.set((int) x, (int) y, (int) (x + iconSize), (int) (y + iconSize));
            entry.icon.setBounds(entry.bounds);
            entry.icon.draw(canvas);
        }
    }

    // Handle user touch events for rotating rings, dragging circle, or tapping apps
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        // Get raw touch coordinates (screen relative)
        float rawX = event.getRawX();
        float rawY = event.getRawY();

        // Adjust touch for current translation (drag offset)
        float x = rawX - translationX;
        float y = rawY - translationY;

        // Calculate distance from circle center to touch point
        float dx = x - CenterX;
        float dy = y - CenterY;
        distFromCenter = (float) Math.sqrt(dx * dx + dy * dy);

        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                // If touch is outside the circle + margin, notify listener and ignore touch
                if (!isTouchInsideCircle(rawX, rawY)) {
                    if (outsideTouchListener != null)
                        outsideTouchListener.onOutsideTouch();
                    return false;
                }
                // Record touch start position and initial angle for rotation
                lastTouchX = rawX;
                lastTouchY = rawY;
                lastAngle = (float) Math.toDegrees(Math.atan2(dy, dx));

                // Reset flags
                isDragging = false;
                isRotating = false;
                return true;

            case MotionEvent.ACTION_UP:
                // On touch release, check for tap on app icons and start fling animation if applicable
                handleTap(x, y);
                performClick(); // Accessibility event
                startFling();   // Start fling rotation if any
                return true;

            case MotionEvent.ACTION_MOVE:
                // Ignore moves outside circle area
                if (!isTouchInsideCircle(rawX, rawY)) return false;

                // Handle dragging to move circle or rotate rings based on touch position and movement
                handleDragRotationOrMove(rawX, rawY, dx, dy);
                invalidate(); // Redraw to show rotation or movement changes
                return true;
        }

        return super.onTouchEvent(event);
    }

    // Distinguish between ring rotation or moving the entire circle depending on touch radius
    private void handleDragRotationOrMove(float rawX, float rawY, float dx, float dy) {
        // Calculate movement delta since last touch event
        float dxMove = rawX - lastTouchX;
        float dyMove = rawY - lastTouchY;

        // Calculate angle from center to current touch point
        float moveAngle = (float) Math.toDegrees(Math.atan2(dy, dx));

        // Determine change in angle since last event
        float deltaAngle = moveAngle - lastAngle;

        lastAngle = moveAngle;
        lastDeltaAngle = deltaAngle;
        touchRadius = distFromCenter;

        // Apply scaling factor to make rotation feel more natural
        float delta = deltaAngle * 1.8f;

        // Check which ring the touch falls within and rotate that ring accordingly
        if (isInRing(distFromCenter, radii[2], THRESHOLD)) {
            innerAngle += delta;
        } else if (isInRing(distFromCenter, radii[1], THRESHOLD)) {
            middleAngle += delta;
        } else if (isInRing(distFromCenter, radii[0], THRESHOLD)) {
            outerAngle += delta;
        } else {
            // If touch is outside rings, move entire circle by drag distance
            translationX += dxMove;
            translationY += dyMove;
        }

        // Update last touch position for next event
        lastTouchX = rawX;
        lastTouchY = rawY;
    }

    // Helper method to check if a distance lies within a ring's thickness range
    private boolean isInRing(float dist, float ringRadius, float thickness) {
        return dist >= (ringRadius - thickness / 2f) && dist <= (ringRadius + thickness / 2f);
    }

    // Check if touch point is inside the circle including extra margin for easier touching
    private boolean isTouchInsideCircle(float x, float y) {
        float dx = x - (CenterX + translationX);
        float dy = y - (CenterY + translationY);
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        return dist <= radii[0] + EXTRA_TOUCH_RADIUS;
    }

    // Check if user tapped on any app icon and launch it if found
    private void handleTap(float x, float y) {
        List<appData>[] rings = new List[]{innerRing, middleRing, outerRing};
        for (List<appData> ring : rings) {
            for (appData entry : ring) {
                if (entry.bounds.contains((int) x, (int) y)) {
                    launchApp(entry.packageName);
                    return;
                }
            }
        }
    }

    // Launch the app identified by package name
    private void launchApp(String packageName) {
        Intent launchIntent = getContext().getPackageManager().getLaunchIntentForPackage(packageName);
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(launchIntent);
        }
    }

    // Allows external classes to set a listener for touches outside the circular launcher
    public void setOutsideTouchListener(OnCircleOutsideTouchListener listener) {
        this.outsideTouchListener = listener;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    // Interface to notify if user touches outside the circle area
    public interface OnCircleOutsideTouchListener {
        void onOutsideTouch();
    }

    // Starts a fling animation for rotation after user releases touch with some velocity
    private void startFling() {
        // Ignore very small flicks
        if (Math.abs(lastDeltaAngle) < 0.5f) return;

        // Initialize angular velocity with opposite sign for natural fling direction
        angularVelocity = -lastDeltaAngle * 5f;

        // Cancel any ongoing fling animations before starting new
        if (flingAnimator != null && flingAnimator.isRunning()) {
            flingAnimator.cancel();
        }

        // Calculate fling duration based on angular velocity, max 2 seconds
        long duration = Math.min(2000, (long) (Math.abs(angularVelocity) * 50));

        // Determine which ring the fling should apply to based on touch radius
        final int ringIndex = getTargetRingIndex();

        // Setup ValueAnimator to animate angular velocity from current to zero
        flingAnimator = ValueAnimator.ofFloat(angularVelocity, 0f);
        flingAnimator.setDuration(duration);
        flingAnimator.setInterpolator(null);

        // Update listener applies incremental rotation and redraws view
        flingAnimator.addUpdateListener(animation -> {
            float value = (float) animation.getAnimatedValue();
            float delta = value - angularVelocity;
            angularVelocity = value;

            // Apply incremental rotation delta to target ring
            applyRotationToRing(ringIndex, delta);
            invalidate();
        });

        flingAnimator.start();
    }

    // Returns index of ring to apply fling based on current touch radius
    private int getTargetRingIndex() {
        if (touchRadius < radii[0] + THRESHOLD) {
            return 0; // inner ring index
        } else if (touchRadius < radii[1] + THRESHOLD) {
            return 1; // middle ring index
        } else {
            return 2; // outer ring index
        }
    }

    // Applies rotation delta to the specified ring's angle
    private void applyRotationToRing(int ringIndex, float delta) {
        if (ringIndex == 0) {
            innerAngle += delta;
        } else if (ringIndex == 1) {
            middleAngle += delta;
        } else {
            outerAngle += delta;
        }
    }
}
