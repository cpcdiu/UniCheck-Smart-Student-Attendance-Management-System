package com.Unicheck.attendance.tracker.activities;

import android.graphics.Color;
import android.os.Bundle;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.Unicheck.attendance.tracker.R;

/**
 * Base class for all activities to handle Edge-to-Edge display and window insets.
 * This ensures content doesn't overlap with status or navigation bars, especially on Android 15+.
 */
public abstract class BaseActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        if (isStatusBarLight()) {
            // DayNight background -> dark icons in light mode, light icons in dark mode
            EdgeToEdge.enable(this,
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT));
        } else {
            // Dark header/toolbar -> light status bar icons; DayNight navigation bar icons
            EdgeToEdge.enable(this,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT));
        }
        super.onCreate(savedInstanceState);
    }

    /**
     * Override this in subclasses to return false if the activity has a dark
     * background at the top (e.g. a dark Toolbar), which requires white icons.
     * Default is true (light background -> dark icons).
     */
    protected boolean isStatusBarLight() {
        return true;
    }

    /**
     * Call this in subclasses after setContentView() to automatically apply
     * padding to the root view so it doesn't overlap with system bars.
     * @param rootView The root layout of the activity.
     */
    protected void setupInsets(android.view.View rootView) {
        if (rootView == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets systemBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());

            // Handle bottom/sides on the root
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom);

            // Handle top: Search for a Toolbar or Header designate
            android.view.View topView = v.findViewById(R.id.toolbar);
            if (topView == null) topView = v.findViewById(R.id.header_container);

            if (topView != null) {
                // If we found a header, apply top padding to IT.
                // This allows the background of the topView (like the blue toolbar)
                // to extend behind the status bar area.
                topView.setPadding(topView.getPaddingLeft(), systemBars.top,
                        topView.getPaddingRight(), topView.getPaddingBottom());

                // We also need to make sure the topView is tall enough.
                // If it's a Toolbar, it might have a fixed height (e.g. ?attr/actionBarSize).
                // We don't want to mess with LayoutParams unless necessary, but for
                // ?attr/actionBarSize toolbars, we should ensure they wrap content or
                // have enough height.
            } else {
                // Fallback: apply top padding to the root itself
                v.setPadding(v.getPaddingLeft(), systemBars.top,
                        v.getPaddingRight(), v.getPaddingBottom());
            }

            return WindowInsetsCompat.CONSUMED;
        });
    }
}
