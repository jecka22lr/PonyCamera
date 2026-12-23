package net.sourceforge.opencamera.ui;

import static org.ponydroidos.t.Tr.*;


import net.sourceforge.opencamera.MyApplicationInterface;
import net.sourceforge.opencamera.cameracontroller.CameraController;
import net.sourceforge.opencamera.MainActivity;
import net.sourceforge.opencamera.MyDebug;
import net.sourceforge.opencamera.PreferenceKeys;
import net.sourceforge.opencamera.preview.Preview;
import net.sourceforge.opencamera.R;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Rect;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.preference.PreferenceManager;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.OrientationEventListener;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver.OnGlobalLayoutListener;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.view.animation.AnimationSet;
import android.view.animation.AnimationUtils;
import android.view.animation.ScaleAnimation;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.SeekBar;

import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;

/** This contains functionality related to the main UI.
 */
public class MainUI {
    private static final String TAG = "MainUI";

    private final MainActivity main_activity;

    private final OnScreenIcons onScreenIcons;

    private volatile boolean popup_view_is_open; // must be volatile for test project reading the state
    private PopupView popup_view;
    private final static boolean cache_popup = true; // if false, we recreate the popup each time
    private boolean force_destroy_popup = false; // if true, then the popup isn't cached for only the next time the popup is closed

    public int test_layoutTopIconsPanelSize_count; // for testing
    public int test_layoutUI_call_count; // for testing
    public int test_layoutTopIconsPanelSize_call_count; // for testing

    private int current_orientation;
    enum UIPlacement {
        UIPLACEMENT_RIGHT,
        UIPLACEMENT_LEFT,
        UIPLACEMENT_TOP
    }
    private UIPlacement ui_placement = UIPlacement.UIPLACEMENT_RIGHT;
    private View top_icon = null;
    private int navigation_gap_landscape_align_parent_bottom;
    private int navigation_gap_reverse_landscape_align_parent_bottom;
    private boolean view_rotate_animation;
    private float view_rotate_animation_start; // for MainActivity.lock_to_landscape==false
    private final static int view_rotate_animation_duration = 100; // duration in ms of the icon rotation animation
    public final static int privacy_indicator_gap_dp = 24;

    private boolean immersive_mode;
    private boolean show_gui_photo = true; // result of call to showGUI() - false means a "reduced" GUI is displayed, whilst taking photo or video
    private boolean show_gui_video = true;

    private boolean keydown_volume_up;
    private boolean keydown_volume_down;

    // For remote control: keep track of the currently highlighted
    // line and icon within the line
    private boolean remote_control_mode; // whether remote control mode is enabled
    private int mPopupLine = 0;
    private int mPopupIcon = 0;
    private LinearLayout mHighlightedLine;
    private View mHighlightedIcon;
    private boolean mSelectingIcons = false;
    private boolean mSelectingLines = false;
    private int mExposureLine = 0;
    private boolean mSelectingExposureUIElement = false;
    private final int highlightColor = Color.rgb(183, 28, 28); // Red 900
    private final int highlightColorExposureUIElement = Color.rgb(244, 67, 54); // Red 500

    // for testing:
    private final Map<String, View> test_ui_buttons = new Hashtable<>();
    public int test_saved_popup_width;
    public int test_saved_popup_height;
    public volatile int test_navigation_gap;
    public volatile int test_navigation_gap_landscape;
    public volatile int test_navigation_gap_reversed_landscape;

    public MainUI(MainActivity main_activity) {
        if( MyDebug.LOG )
            Log.d(TAG, "MainUI");
        this.main_activity = main_activity;

        this.onScreenIcons = new OnScreenIcons(main_activity);

        this.setSeekbarColors();
    }

    public OnScreenIcons getOnScreenIcons() {
        return this.onScreenIcons;
    }

    private void setSeekbarColors() {
        if( MyDebug.LOG )
            Log.d(TAG, "setSeekbarColors");
        {
            ColorStateList progress_color = ColorStateList.valueOf( Color.argb(255, 240, 240, 240) );
            ColorStateList thumb_color = ColorStateList.valueOf( Color.argb(255, 255, 255, 255) );

            SeekBar seekBar = main_activity.findViewById(R.id.zoom_seekbar);
            seekBar.setProgressTintList(progress_color);
            seekBar.setThumbTintList(thumb_color);

            seekBar = main_activity.findViewById(R.id.focus_seekbar);
            seekBar.setProgressTintList(progress_color);
            seekBar.setThumbTintList(thumb_color);

            seekBar = main_activity.findViewById(R.id.focus_bracketing_target_seekbar);
            seekBar.setProgressTintList(progress_color);
            seekBar.setThumbTintList(thumb_color);

            /*seekBar = main_activity.findViewById(R.id.exposure_seekbar);
            seekBar.setProgressTintList(progress_color);
            seekBar.setThumbTintList(thumb_color);

            seekBar = main_activity.findViewById(R.id.iso_seekbar);
            seekBar.setProgressTintList(progress_color);
            seekBar.setThumbTintList(thumb_color);

            seekBar = main_activity.findViewById(R.id.exposure_time_seekbar);
            seekBar.setProgressTintList(progress_color);
            seekBar.setThumbTintList(thumb_color);

            seekBar = main_activity.findViewById(R.id.white_balance_seekbar);
            seekBar.setProgressTintList(progress_color);
            seekBar.setThumbTintList(thumb_color);*/
        }
    }

    /** Similar view.setRotation(ui_rotation), but achieves this via an animation.
     */
    private void setViewRotation(View view, float ui_rotation) {
        if( !view_rotate_animation ) {
            view.setRotation(ui_rotation);
        }
        if( !MainActivity.lock_to_landscape ) {
            float start_rotation = view_rotate_animation_start + ui_rotation;
            if( start_rotation >= 360.0f )
                start_rotation -= 360.0f;
            view.setRotation(start_rotation);
        }
        float rotate_by = ui_rotation - view.getRotation();
        if( rotate_by > 181.0f )
            rotate_by -= 360.0f;
        else if( rotate_by < -181.0f )
            rotate_by += 360.0f;
        // view.animate() modifies the view's rotation attribute, so it ends up equivalent to view.setRotation()
        // we use rotationBy() instead of rotation(), so we get the minimal rotation for clockwise vs anti-clockwise
        /*if( main_activity.is_test && Build.VERSION.SDK_INT <= Build.VERSION_CODES.JELLY_BEAN_MR2 ) {
            // We randomly get a java.lang.ArrayIndexOutOfBoundsException crash when running MainTests suite
            // on Android emulator with Android 4.3, from deep below ViewPropertyAnimator.start().
            // Unclear why this is - I haven't seen this on real devices and can't find out info about it.
            view.setRotation(ui_rotation);
        }
        else*/ {
            view.animate().rotationBy(rotate_by).setDuration(view_rotate_animation_duration).setInterpolator(new AccelerateDecelerateInterpolator()).start();
        }
    }

    public void layoutUI() {
        layoutUI(false);
    }

    public void layoutUIWithRotation(float view_rotate_animation_start) {
        if( MyDebug.LOG )
            Log.d(TAG, "layoutUIWithRotation: " + view_rotate_animation_start);
        this.view_rotate_animation = true;
        this.view_rotate_animation_start = view_rotate_animation_start;
        layoutUI();
        view_rotate_animation = false;
        this.view_rotate_animation_start = 0.0f;
    }

    private UIPlacement computeUIPlacement() {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(main_activity);
        String ui_placement_string = sharedPreferences.getString(PreferenceKeys.UIPlacementPreferenceKey, "ui_top");
        switch( ui_placement_string ) {
            case "ui_left":
                return UIPlacement.UIPLACEMENT_LEFT;
            case "ui_top":
                return UIPlacement.UIPLACEMENT_TOP;
            default:
                return UIPlacement.UIPLACEMENT_RIGHT;
        }
    }

    // stores with width and height of the last time we laid out the UI
    public int layoutUI_display_w = -1;
    public int layoutUI_display_h = -1;

    private void layoutUI(boolean popup_container_only) {
        test_layoutUI_call_count++;
        long debug_time = 0;
        if( MyDebug.LOG ) {
            Log.d(TAG, "layoutUI");
            debug_time = System.currentTimeMillis();
        }

        MainActivity.SystemOrientation system_orientation = main_activity.getSystemOrientation();
        boolean system_orientation_portrait = system_orientation == MainActivity.SystemOrientation.PORTRAIT;
        boolean system_orientation_reversed_landscape = system_orientation == MainActivity.SystemOrientation.REVERSE_LANDSCAPE;
        if( MyDebug.LOG ) {
            Log.d(TAG, "    system_orientation = " + system_orientation);
            Log.d(TAG, "    system_orientation_portrait? " + system_orientation_portrait);
        }

        // we cache the preference_ui_placement to save having to check it in the draw() method
        this.ui_placement = computeUIPlacement();
        if( MyDebug.LOG )
            Log.d(TAG, "ui_placement: " + ui_placement);
        int relative_orientation;
        if( MainActivity.lock_to_landscape ) {
            // new code for orientation fixed to landscape
            // the display orientation should be locked to landscape, but how many degrees is that?
            int rotation = main_activity.getWindowManager().getDefaultDisplay().getRotation();
            int degrees = 0;
            switch (rotation) {
                case Surface.ROTATION_0: degrees = 0; break;
                case Surface.ROTATION_90: degrees = 90; break;
                case Surface.ROTATION_180: degrees = 180; break;
                case Surface.ROTATION_270: degrees = 270; break;
                default:
                    break;
            }
            // getRotation is anti-clockwise, but current_orientation is clockwise, so we add rather than subtract
            // relative_orientation is clockwise from landscape-left
            //int relative_orientation = (current_orientation + 360 - degrees) % 360;
            relative_orientation = (current_orientation + degrees) % 360;
            if( MyDebug.LOG ) {
                Log.d(TAG, "    current_orientation = " + current_orientation);
                Log.d(TAG, "    degrees = " + degrees);
                Log.d(TAG, "    relative_orientation = " + relative_orientation);
            }
        }
        else {
            relative_orientation = 0;
        }
        final int ui_rotation = (360 - relative_orientation) % 360;
        main_activity.getPreview().setUIRotation(ui_rotation);
        // naming convention for variables is for system_orientation==LANDSCAPE, right-handed UI
        int align_left = system_orientation_portrait ? RelativeLayout.ALIGN_TOP : RelativeLayout.ALIGN_LEFT;
        int align_right = system_orientation_portrait ? RelativeLayout.ALIGN_BOTTOM : RelativeLayout.ALIGN_RIGHT;
        int align_top = system_orientation_portrait ? RelativeLayout.ALIGN_RIGHT : RelativeLayout.ALIGN_TOP;
        int align_bottom = system_orientation_portrait ? RelativeLayout.ALIGN_LEFT : RelativeLayout.ALIGN_BOTTOM;
        int left_of = system_orientation_portrait ? RelativeLayout.ABOVE : RelativeLayout.LEFT_OF;
        int right_of = system_orientation_portrait ? RelativeLayout.BELOW : RelativeLayout.RIGHT_OF;
        int above = system_orientation_portrait ? RelativeLayout.RIGHT_OF : RelativeLayout.ABOVE;
        int below = system_orientation_portrait ? RelativeLayout.LEFT_OF : RelativeLayout.BELOW;
        int ui_independent_left_of = left_of;
        int ui_independent_right_of = right_of;
        int ui_independent_above = above;
        int ui_independent_below = below;
        int align_parent_left = system_orientation_portrait ? RelativeLayout.ALIGN_PARENT_TOP : RelativeLayout.ALIGN_PARENT_LEFT;
        int align_parent_right = system_orientation_portrait ? RelativeLayout.ALIGN_PARENT_BOTTOM : RelativeLayout.ALIGN_PARENT_RIGHT;
        int align_parent_top = system_orientation_portrait ? RelativeLayout.ALIGN_PARENT_RIGHT : RelativeLayout.ALIGN_PARENT_TOP;
        int align_parent_bottom = system_orientation_portrait ? RelativeLayout.ALIGN_PARENT_LEFT : RelativeLayout.ALIGN_PARENT_BOTTOM;
        int center_horizontal = system_orientation_portrait ? RelativeLayout.CENTER_VERTICAL : RelativeLayout.CENTER_HORIZONTAL;
        int center_vertical = system_orientation_portrait ? RelativeLayout.CENTER_HORIZONTAL : RelativeLayout.CENTER_VERTICAL;

        int iconpanel_left_of = left_of;
        int iconpanel_right_of = right_of;
        int iconpanel_above = above;
        int iconpanel_below = below;
        int iconpanel_align_parent_left = align_parent_left;
        int iconpanel_align_parent_right = align_parent_right;
        int iconpanel_align_parent_top = align_parent_top;
        int iconpanel_align_parent_bottom = align_parent_bottom;

        if( system_orientation_reversed_landscape ) {
            int temp = align_left;
            align_left = align_right;
            align_right = temp;
            temp  = align_top;
            align_top = align_bottom;
            align_bottom = temp;
            temp = left_of;
            left_of = right_of;
            right_of = temp;
            temp = above;
            above = below;
            below = temp;

            ui_independent_left_of = left_of;
            ui_independent_right_of = right_of;
            ui_independent_above = above;
            ui_independent_below = below;

            temp = align_parent_left;
            align_parent_left = align_parent_right;
            align_parent_right = temp;
            temp = align_parent_top;
            align_parent_top = align_parent_bottom;
            align_parent_bottom = temp;

            iconpanel_left_of = left_of;
            iconpanel_right_of = right_of;
            iconpanel_above = above;
            iconpanel_below = below;
            iconpanel_align_parent_left = align_parent_left;
            iconpanel_align_parent_right = align_parent_right;
            iconpanel_align_parent_top = align_parent_top;
            iconpanel_align_parent_bottom = align_parent_bottom;
        }

        if( ui_placement == UIPlacement.UIPLACEMENT_LEFT ) {
            int temp = above;
            above = below;
            below = temp;
            temp = align_parent_top;
            align_parent_top = align_parent_bottom;
            align_parent_bottom = temp;
            iconpanel_align_parent_top = align_parent_top;
            iconpanel_align_parent_bottom = align_parent_bottom;
        }
        else if( ui_placement == UIPlacement.UIPLACEMENT_TOP ) {
            iconpanel_left_of = below;
            iconpanel_right_of = above;
            iconpanel_above = left_of;
            iconpanel_below = right_of;
            //noinspection SuspiciousNameCombination
            iconpanel_align_parent_left = align_parent_bottom;
            //noinspection SuspiciousNameCombination
            iconpanel_align_parent_right = align_parent_top;
            //noinspection SuspiciousNameCombination
            iconpanel_align_parent_top = align_parent_left;
            //noinspection SuspiciousNameCombination
            iconpanel_align_parent_bottom = align_parent_right;
        }

        Point display_size = new Point();
        main_activity.getApplicationInterface().getDisplaySize(display_size, true);
        this.layoutUI_display_w = display_size.x;
        this.layoutUI_display_h = display_size.y;
        if( MyDebug.LOG ) {
            Log.d(TAG, "layoutUI_display_w: " + layoutUI_display_w);
            Log.d(TAG, "layoutUI_display_h: " + layoutUI_display_h);
        }
        final int display_height = Math.min(display_size.x, display_size.y);

        final float scale = main_activity.getResources().getDisplayMetrics().density;
        if( MyDebug.LOG )
            Log.d(TAG, "scale: " + scale);

        /*int navigation_gap = 0;
		if( Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 ) {
            final int display_width = Math.max(display_size.x, display_size.y);
            Point real_display_size = new Point();
            display.getRealSize(real_display_size);
            final int real_display_width = Math.max(real_display_size.x, real_display_size.y);
            navigation_gap = real_display_width - display_width;
            if( MyDebug.LOG ) {
                Log.d(TAG, "display_width: " + display_width);
                Log.d(TAG, "real_display_width: " + real_display_width);
                Log.d(TAG, "navigation_gap: " + navigation_gap);
            }
        }*/
        final int navigation_gap = main_activity.getNavigationGap();
        final int navigation_gap_landscape = main_activity.getNavigationGapLandscape();
        final int navigation_gap_reverse_landscape = main_activity.getNavigationGapReverseLandscape();
        // navigation gaps for UI elements that are aligned to align_parent_bottom (the landscape edge, or reversed landscape edge if left-handed):
        this.navigation_gap_landscape_align_parent_bottom = navigation_gap_landscape;
        this.navigation_gap_reverse_landscape_align_parent_bottom = navigation_gap_reverse_landscape;
        if( ui_placement == UIPlacement.UIPLACEMENT_LEFT ) {
            navigation_gap_landscape_align_parent_bottom = 0;
        }
        else {
            navigation_gap_reverse_landscape_align_parent_bottom = 0;
        }
        int gallery_navigation_gap = navigation_gap;

        int gallery_top_gap = 0;
        {
            // Leave space for the Android 12+ camera privacy indicator, as gallery icon would
            // otherwise overlap when in landscape orientation.
            // In theory we should use WindowInsets.getPrivacyIndicatorBounds() for this, but it seems
            // to give a much larger value when required (leaving to a much larger gap), as well as
            // obviously changing depending on orientation - but whilst this is only an issue for
            // landscape orientation, it looks better to keep the position consistent for any
            // orientation (otherwise the icons jump about when changing orientation, which looks
            // especially bad for UIPLACEMENT_RIGHT.
            // Not needed for UIPLACEMENT_LEFT - although still adjust the right hand side margin
            // for consistency.
            // We do for all Android versions for consistency (avoids testing overhead due to
            // different behaviour on different Android versions).
            if( ui_placement != UIPlacement.UIPLACEMENT_LEFT ) {
                // if we did want to do this for UIPLACEMENT_LEFT for consistency, it'd be the
                // "bottom" margin we need to change.
                gallery_top_gap = (int) (privacy_indicator_gap_dp * scale + 0.5f); // convert dps to pixels
            }
            int privacy_indicator_gap = (int) (privacy_indicator_gap_dp * scale + 0.5f); // convert dps to pixels
            gallery_navigation_gap += privacy_indicator_gap;
        }
        test_navigation_gap = navigation_gap;
        test_navigation_gap_landscape = navigation_gap_landscape;
        test_navigation_gap_reversed_landscape = navigation_gap_reverse_landscape;
        if( MyDebug.LOG ) {
            Log.d(TAG, "navigation_gap: " + navigation_gap);
            Log.d(TAG, "gallery_navigation_gap: " + gallery_navigation_gap);
        }

        if( !popup_container_only )
        {
            // reset:
            top_icon = null;

            // we use a dummy view, so that the GUI buttons keep their positioning even if the Settings button is hidden (visibility set to View.GONE)
            View view = main_activity.findViewById(R.id.gui_anchor);
            RelativeLayout.LayoutParams layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(iconpanel_align_parent_left, 0);
            layoutParams.addRule(iconpanel_align_parent_right, RelativeLayout.TRUE);
            layoutParams.addRule(iconpanel_align_parent_top, RelativeLayout.TRUE);
            layoutParams.addRule(iconpanel_align_parent_bottom, 0);
            layoutParams.addRule(iconpanel_above, 0);
            layoutParams.addRule(iconpanel_below, 0);
            layoutParams.addRule(iconpanel_left_of, 0);
            layoutParams.addRule(iconpanel_right_of, 0);
            view.setLayoutParams(layoutParams);
            setViewRotation(view, ui_rotation);
            View previous_view = view;

            List<View> buttons_permanent = new ArrayList<>();
            if( ui_placement == UIPlacement.UIPLACEMENT_TOP ) {
                // not part of the icon panel in TOP mode
                view = main_activity.findViewById(R.id.gallery);
                layoutParams = (RelativeLayout.LayoutParams) view.getLayoutParams();
                layoutParams.addRule(align_parent_left, 0);
                layoutParams.addRule(align_parent_right, RelativeLayout.TRUE);
                layoutParams.addRule(align_parent_top, RelativeLayout.TRUE);
                layoutParams.addRule(align_parent_bottom, 0);
                layoutParams.addRule(above, 0);
                layoutParams.addRule(below, 0);
                layoutParams.addRule(left_of, 0);
                layoutParams.addRule(right_of, 0);
                setMarginsForSystemUI(layoutParams, 0, gallery_top_gap, gallery_navigation_gap, 0);
                view.setLayoutParams(layoutParams);
                setViewRotation(view, ui_rotation);
            }
            else {
                buttons_permanent.add(main_activity.findViewById(R.id.gallery));
            }
            addIconsPanel(buttons_permanent);

            List<View> buttons_all = new ArrayList<>(buttons_permanent);
            // icons which only sometimes show on the icon panel:
            buttons_all.add(main_activity.findViewById(R.id.trash));
            buttons_all.add(main_activity.findViewById(R.id.share));

            for(View this_view : buttons_all) {
                layoutParams = (RelativeLayout.LayoutParams)this_view.getLayoutParams();
                layoutParams.addRule(iconpanel_align_parent_left, 0);
                layoutParams.addRule(iconpanel_align_parent_right, 0);
                layoutParams.addRule(iconpanel_align_parent_top, RelativeLayout.TRUE);
                layoutParams.addRule(iconpanel_align_parent_bottom, 0);
                layoutParams.addRule(iconpanel_above, 0);
                layoutParams.addRule(iconpanel_below, 0);
                layoutParams.addRule(iconpanel_left_of, previous_view.getId());
                layoutParams.addRule(iconpanel_right_of, 0);
                this_view.setLayoutParams(layoutParams);
                setViewRotation(this_view, ui_rotation);
                previous_view = this_view;
            }

            if( ui_placement == UIPlacement.UIPLACEMENT_TOP ) {
                // need to dynamically lay out the permanent icons
                layoutTopIconsPanelSize(buttons_permanent);
            }
            else {
                int button_size = main_activity.getResources().getDimensionPixelSize(R.dimen.onscreen_button_size);
                // need to reset size/margins to their default
                // except for gallery, which still needs its margins set for navigation gap! (and we
                // shouldn't change it's size, which isn't necessarily button_size)
                // other icons still needs margins set for navigation_gap_landscape and navigation_gap_reverse_landscape
                view = main_activity.findViewById(R.id.gallery);
                layoutParams = (RelativeLayout.LayoutParams) view.getLayoutParams();
                setMarginsForSystemUI(layoutParams, 0, Math.max(gallery_top_gap, navigation_gap_reverse_landscape), gallery_navigation_gap, navigation_gap_landscape);
                view.setLayoutParams(layoutParams);
                for(View this_view : buttons_permanent) {
                    if( this_view != view ) {
                        layoutParams = (RelativeLayout.LayoutParams)this_view.getLayoutParams();
                        setMarginsForSystemUI(layoutParams, 0, navigation_gap_reverse_landscape, 0, navigation_gap_landscape);
                        layoutParams.width = button_size;
                        layoutParams.height = button_size;
                        this_view.setLayoutParams(layoutParams);
                    }
                }
            }

            // end icon panel

            view = main_activity.findViewById(R.id.take_photo);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(align_parent_left, 0);
            layoutParams.addRule(align_parent_right, RelativeLayout.TRUE);
            layoutParams.addRule(align_parent_top, 0);
            layoutParams.addRule(align_parent_bottom, 0);
            layoutParams.addRule(center_vertical, RelativeLayout.TRUE);
            layoutParams.addRule(center_horizontal, 0);
            setMarginsForSystemUI(layoutParams, 0, 0, navigation_gap, 0);
            view.setLayoutParams(layoutParams);
            setViewRotation(view, ui_rotation);

            view = main_activity.findViewById(R.id.switch_camera);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(align_parent_left, 0);
            layoutParams.addRule(align_parent_right, RelativeLayout.TRUE);
            layoutParams.addRule(align_parent_top, 0);
            layoutParams.addRule(align_parent_bottom, 0);
            layoutParams.addRule(ui_independent_above, R.id.take_photo);
            layoutParams.addRule(ui_independent_below, 0);
            layoutParams.addRule(ui_independent_left_of, 0);
            layoutParams.addRule(ui_independent_right_of, 0);
            setMarginsForSystemUI(layoutParams, 0, 0, navigation_gap, 0);
            view.setLayoutParams(layoutParams);
            setViewRotation(view, ui_rotation);

            view = main_activity.findViewById(R.id.switch_multi_camera);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(ui_independent_above, 0);
            layoutParams.addRule(ui_independent_below, 0);
            layoutParams.addRule(ui_independent_left_of, R.id.switch_camera);
            layoutParams.addRule(ui_independent_right_of, 0);
            layoutParams.addRule(align_top, R.id.switch_camera);
            layoutParams.addRule(align_bottom, R.id.switch_camera);
            layoutParams.addRule(align_left, 0);
            layoutParams.addRule(align_right, 0);
            {
                int margin = (int) (5 * scale + 0.5f); // convert dps to pixels
                setMarginsForSystemUI(layoutParams, 0, 0, margin, 0);
            }
            view.setLayoutParams(layoutParams);
            setViewRotation(view, ui_rotation);

            view = main_activity.findViewById(R.id.pause_video);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(align_parent_left, 0);
            layoutParams.addRule(align_parent_right, RelativeLayout.TRUE);
            layoutParams.addRule(align_parent_top, 0);
            layoutParams.addRule(align_parent_bottom, 0);
            layoutParams.addRule(ui_independent_above, R.id.take_photo);
            layoutParams.addRule(ui_independent_below, 0);
            layoutParams.addRule(ui_independent_left_of, 0);
            layoutParams.addRule(ui_independent_right_of, 0);
            setMarginsForSystemUI(layoutParams, 0, 0, navigation_gap, 0);
            view.setLayoutParams(layoutParams);
            setViewRotation(view, ui_rotation);

            view = main_activity.findViewById(R.id.cancel_panorama);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(align_parent_left, 0);
            layoutParams.addRule(align_parent_right, RelativeLayout.TRUE);
            layoutParams.addRule(align_parent_top, 0);
            layoutParams.addRule(align_parent_bottom, 0);
            layoutParams.addRule(above, R.id.take_photo);
            layoutParams.addRule(below, 0);
            layoutParams.addRule(left_of, 0);
            layoutParams.addRule(right_of, 0);
            setMarginsForSystemUI(layoutParams, 0, 0, navigation_gap, 0);
            view.setLayoutParams(layoutParams);
            setViewRotation(view, ui_rotation);

            view = main_activity.findViewById(R.id.switch_video);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(align_parent_left, 0);
            layoutParams.addRule(align_parent_right, RelativeLayout.TRUE);
            layoutParams.addRule(align_parent_top, 0);
            layoutParams.addRule(align_parent_bottom, 0);
            layoutParams.addRule(ui_independent_above, 0);
            layoutParams.addRule(ui_independent_below, R.id.take_photo);
            layoutParams.addRule(ui_independent_left_of, 0);
            layoutParams.addRule(ui_independent_right_of, 0);
            setMarginsForSystemUI(layoutParams, 0, 0, navigation_gap, 0);
            view.setLayoutParams(layoutParams);
            setViewRotation(view, ui_rotation);

            view = main_activity.findViewById(R.id.take_photo_when_video_recording);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(align_parent_left, 0);
            layoutParams.addRule(align_parent_right, RelativeLayout.TRUE);
            layoutParams.addRule(align_parent_top, 0);
            layoutParams.addRule(align_parent_bottom, 0);
            layoutParams.addRule(ui_independent_above, 0);
            layoutParams.addRule(ui_independent_below, R.id.take_photo);
            layoutParams.addRule(ui_independent_left_of, 0);
            layoutParams.addRule(ui_independent_right_of, 0);
            setMarginsForSystemUI(layoutParams, 0, 0, navigation_gap, 0);
            view.setLayoutParams(layoutParams);
            setViewRotation(view, ui_rotation);

            view = main_activity.findViewById(R.id.zoom_seekbar);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            // align close to the edge of screen
            layoutParams.addRule(align_parent_left, 0);
            layoutParams.addRule(align_parent_right, RelativeLayout.TRUE);
            layoutParams.addRule(align_parent_top, 0);
            layoutParams.addRule(align_parent_bottom, RelativeLayout.TRUE);
            // margins set below in setFixedRotation()
            // need to clear the others, in case we turn zoom controls on/off
            layoutParams.addRule(above, 0);
            layoutParams.addRule(below, 0);
            layoutParams.addRule(left_of, 0);
            layoutParams.addRule(right_of, 0);
            view.setLayoutParams(layoutParams);
            int margin = (int) (20 * scale + 0.5f); // convert dps to pixels
            setFixedRotation(main_activity.findViewById(R.id.zoom_seekbar), 0, navigation_gap_reverse_landscape_align_parent_bottom, margin+navigation_gap, navigation_gap_landscape_align_parent_bottom);

            view = main_activity.findViewById(R.id.focus_seekbar);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(left_of, R.id.zoom_seekbar);
            layoutParams.addRule(right_of, 0);
            layoutParams.addRule(above, 0);
            layoutParams.addRule(below, 0);
            layoutParams.addRule(align_parent_top, 0);
            layoutParams.addRule(align_parent_bottom, RelativeLayout.TRUE);
            layoutParams.addRule(align_parent_left, 0);
            layoutParams.addRule(align_parent_right, 0);
            view.setLayoutParams(layoutParams);

            view = main_activity.findViewById(R.id.focus_bracketing_target_seekbar);
            layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            layoutParams.addRule(left_of, R.id.zoom_seekbar);
            layoutParams.addRule(right_of, 0);
            layoutParams.addRule(above, R.id.focus_seekbar);
            layoutParams.addRule(below, 0);
            view.setLayoutParams(layoutParams);

            setFocusSeekbarsRotation();
        }

        if( !popup_container_only )
        {
            // set seekbar info
            int width_dp;
            if( !system_orientation_portrait && (ui_rotation == 0 || ui_rotation == 180) ) {
                // landscape
                width_dp = 350;
            }
            else {
                // portrait
                width_dp = 250;
                // prevent being too large on smaller devices (e.g., Galaxy Nexus or smaller)
                int max_width_dp = getMaxHeightDp(true);
                if( width_dp > max_width_dp )
                    width_dp = max_width_dp;
            }
            if( MyDebug.LOG )
                Log.d(TAG, "width_dp: " + width_dp);
            int height_dp = 50;
            int width_pixels = (int) (width_dp * scale + 0.5f); // convert dps to pixels
            int height_pixels = (int) (height_dp * scale + 0.5f); // convert dps to pixels

            View view = main_activity.findViewById(R.id.sliders_container);
            setViewRotation(view, ui_rotation);
            view.setTranslationX(0.0f);
            view.setTranslationY(0.0f);

            if( system_orientation_portrait || ui_rotation == 90 || ui_rotation == 270 ) {
                // portrait
                if( system_orientation_portrait )
                    view.setTranslationY(2*height_pixels);
                else
                    view.setTranslationX(2*height_pixels);
            }
            else if( ui_rotation == 0 ) {
                // landscape
                view.setTranslationY(height_pixels);
            }
            else {
                // upside-down landscape
                view.setTranslationY(-1*height_pixels);
            }

            /*
            // align sliders_container
            RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            if( system_orientation_portrait || ui_rotation == 90 || ui_rotation == 270 ) {
                // portrait
                if( system_orientation_portrait )
                    view.setTranslationY(2*height_pixels);
                else
                    view.setTranslationX(2*height_pixels);
                lp.addRule(left_of, 0);
                lp.addRule(right_of, 0);
                lp.addRule(above, 0);
                lp.addRule(below, 0);
                lp.addRule(align_parent_top, 0);
                lp.addRule(align_parent_bottom, 0);
            }
            else if( ui_rotation == (ui_placement == UIPlacement.UIPLACEMENT_LEFT ? 180 : 0) ) {
                // landscape (or upside-down landscape if ui-left)
                view.setTranslationY(0);
                lp.addRule(left_of, R.id.zoom_seekbar);
                lp.addRule(right_of, 0);

                if( main_activity.showManualFocusSeekbar(true) ) {
                    lp.addRule(above, R.id.focus_bracketing_target_seekbar);
                    lp.addRule(below, 0);
                    lp.addRule(align_parent_top, 0);
                    lp.addRule(align_parent_bottom, 0);
                }
                else if( main_activity.showManualFocusSeekbar(false) ) {
                    lp.addRule(above, R.id.focus_seekbar);
                    lp.addRule(below, 0);
                    lp.addRule(align_parent_top, 0);
                    lp.addRule(align_parent_bottom, 0);
                }
                else {
                    lp.addRule(above, 0);
                    lp.addRule(below, 0);
                    lp.addRule(align_parent_top, 0);
                    lp.addRule(align_parent_bottom, RelativeLayout.TRUE);
                }
            }
            else {
                // upside-down landscape (or landscape if ui-left)
                if( ui_rotation == 0 )
                    view.setTranslationY(height_pixels);
                else
                    view.setTranslationY(-1*height_pixels);
                lp.addRule(left_of, 0);
                lp.addRule(right_of, 0);
                lp.addRule(above, 0);
                lp.addRule(below, 0);
                lp.addRule(align_parent_bottom, 0);
            }
            view.setLayoutParams(lp);*/

            /*view = main_activity.findViewById(R.id.exposure_seekbar);
            RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            lp.width = width_pixels;
            lp.height = height_pixels;
            view.setLayoutParams(lp);

            view = main_activity.findViewById(R.id.iso_seekbar);
            lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            lp.width = width_pixels;
            lp.height = height_pixels;
            view.setLayoutParams(lp);

            view = main_activity.findViewById(R.id.exposure_time_seekbar);
            lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            lp.width = width_pixels;
            lp.height = height_pixels;
            view.setLayoutParams(lp);

            view = main_activity.findViewById(R.id.white_balance_seekbar);
            lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            lp.width = width_pixels;
            lp.height = height_pixels;
            view.setLayoutParams(lp);*/

            view = main_activity.findViewById(R.id.exposure_wheel);
            RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            lp.width = width_pixels;
            lp.height = height_pixels;
            view.setLayoutParams(lp);

            view = main_activity.findViewById(R.id.iso_wheel);
            lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            lp.width = width_pixels;
            lp.height = height_pixels;
            view.setLayoutParams(lp);

            view = main_activity.findViewById(R.id.exposure_time_wheel);
            lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            lp.width = width_pixels;
            lp.height = height_pixels;
            view.setLayoutParams(lp);

            view = main_activity.findViewById(R.id.white_balance_wheel);
            lp = (RelativeLayout.LayoutParams)view.getLayoutParams();
            lp.width = width_pixels;
            lp.height = height_pixels;
            view.setLayoutParams(lp);
        }

        if( popupIsOpen() )
        {
            final View view = main_activity.findViewById(R.id.popup_container);
            RelativeLayout.LayoutParams layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
            if( ui_placement == UIPlacement.UIPLACEMENT_TOP ) {
                layoutParams.addRule(align_right, 0);
                layoutParams.addRule(align_bottom, 0);
                layoutParams.addRule(align_left, 0);
                layoutParams.addRule(align_top, 0);
                layoutParams.addRule(above, 0);
                layoutParams.addRule(below, 0);
                layoutParams.addRule(left_of, 0);
                layoutParams.addRule(right_of, R.id.popup);
                layoutParams.addRule(align_parent_top, system_orientation_portrait ? 0 : RelativeLayout.TRUE);
                layoutParams.addRule(align_parent_bottom, system_orientation_portrait ? 0 : RelativeLayout.TRUE);
                layoutParams.addRule(align_parent_left, 0);
                layoutParams.addRule(align_parent_right, 0);
            }
            else {
                layoutParams.addRule(align_right, R.id.popup);
                layoutParams.addRule(align_bottom, 0);
                layoutParams.addRule(align_left, 0);
                layoutParams.addRule(align_top, 0);
                layoutParams.addRule(above, 0);
                layoutParams.addRule(below, R.id.popup);
                layoutParams.addRule(left_of, 0);
                layoutParams.addRule(right_of, 0);
                layoutParams.addRule(align_parent_top, 0);
                layoutParams.addRule(align_parent_bottom, system_orientation_portrait ? 0 : RelativeLayout.TRUE);
                layoutParams.addRule(align_parent_left, 0);
                layoutParams.addRule(align_parent_right, 0);
            }
            if( system_orientation_portrait ) {
                // limit height so doesn't take up full height of screen
                layoutParams.height = display_height;
            }
            view.setLayoutParams(layoutParams);

            //setPopupViewRotation(ui_rotation, display_height);
            view.getViewTreeObserver().addOnGlobalLayoutListener(
                    new OnGlobalLayoutListener() {
                        @Override
                        public void onGlobalLayout() {
                            if( MyDebug.LOG )
                                Log.d(TAG, "onGlobalLayout()");
                            // We need to call setPopupViewRotation after the above layout param changes
                            // have taken effect, otherwise we can have problems due to popup_height being incorrect.
                            // Example bugs:
                            // Left-handed UI, portrait: Restart and open popup, it doesn't appear until device is rotated.
                            // Top UI, reverse-portrait: Restart and open popup, it appears in wrong location.
                            // Top UI, reverse-landscape: Restart and open popup, it appears in wrong location.
                            setPopupViewRotation(ui_rotation, display_height);

                            // stop listening - only want to call this once!
                            view.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                        }
                    }
            );
        }

        if( !popup_container_only ) {
            setTakePhotoIcon();
            // no need to call setSwitchCameraContentDescription()
        }

        if( MyDebug.LOG ) {
            Log.d(TAG, "layoutUI: total time: " + (System.currentTimeMillis() - debug_time));
        }
    }

    void addIconsPanel(List<View> buttons_permanent) {
        buttons_permanent.add(main_activity.findViewById(R.id.settings));
        buttons_permanent.add(main_activity.findViewById(R.id.popup));
        buttons_permanent.add(main_activity.findViewById(R.id.exposure));
        onScreenIcons.addOnScreenIcons(buttons_permanent);
        buttons_permanent.add(main_activity.findViewById(R.id.kraken_icon));
    }

    void layoutTopIconsPanelSize(List<View> buttons_permanent) {
        test_layoutTopIconsPanelSize_call_count++;
        if( ui_placement == UIPlacement.UIPLACEMENT_TOP ) {
            final int display_height = Math.min(layoutUI_display_w, layoutUI_display_h);
            final int navigation_gap_landscape = main_activity.getNavigationGapLandscape();
            final int navigation_gap_reverse_landscape = main_activity.getNavigationGapReverseLandscape();

            int button_size = main_activity.getResources().getDimensionPixelSize(R.dimen.onscreen_button_size);

            int count = 0;
            View first_visible_view = null;
            View last_visible_view = null;
            for(View this_view : buttons_permanent) {
                if( this_view.getVisibility() == View.VISIBLE ) {
                    if( first_visible_view == null )
                        first_visible_view = this_view;
                    last_visible_view = this_view;
                    count++;
                }
            }
            //count = 10; // test
            this.test_layoutTopIconsPanelSize_count = count;
            if( MyDebug.LOG ) {
                Log.d(TAG, "count: " + count);
                Log.d(TAG, "display_height: " + display_height);
            }
            if( count > 0 ) {
					/*int button_size = display_height / count;
					if( MyDebug.LOG )
						Log.d(TAG, "button_size: " + button_size);
					for(View this_view : buttons) {
						if( this_view.getVisibility() == View.VISIBLE ) {
							layoutParams = (RelativeLayout.LayoutParams)this_view.getLayoutParams();
							layoutParams.width = button_size;
							layoutParams.height = button_size;
							this_view.setLayoutParams(layoutParams);
						}
					}*/
                int total_button_size = count*button_size;
                int margin = 0;
                if( total_button_size > display_height ) {
                    if( MyDebug.LOG )
                        Log.d(TAG, "need to reduce button size");
                    button_size = display_height / count;
                }
                else {
                    if( MyDebug.LOG )
                        Log.d(TAG, "need to increase margin");
                    if( count > 1 )
                        margin = (display_height - total_button_size) / (count-1);
                }
                if( MyDebug.LOG ) {
                    Log.d(TAG, "button_size: " + button_size);
                    Log.d(TAG, "total_button_size: " + total_button_size);
                    Log.d(TAG, "margin: " + margin);
                }
                for(View this_view : buttons_permanent) {
                    if( this_view.getVisibility() == View.VISIBLE ) {
                        if( MyDebug.LOG ) {
                            Log.d(TAG, "set view layout for: " + this_view.getContentDescription());
                            if( this_view==first_visible_view ) {
                                Log.d(TAG,"    first visible view");
                            }
                        }
                        //this_view.setPadding(0, margin/2, 0, margin/2);
                        RelativeLayout.LayoutParams layoutParams = (RelativeLayout.LayoutParams)this_view.getLayoutParams();
                        // be careful if we change how the margins are laid out: it looks nicer when only the settings icon
                        // is displayed (when taking a photo) if it is still shown left-most, rather than centred; also
                        // needed for "pause preview" trash/icons to be shown properly (test by rotating the phone to update
                        // the layout)
                        int margin_first = this_view==first_visible_view ? navigation_gap_reverse_landscape : margin/2;
                        int margin_last = this_view==last_visible_view ? navigation_gap_landscape : margin/2;
                        // avoid risk of privacy dot appearing on top of icon - in practice this is only a risk when in
                        // reverse landscape mode, but we apply in all orientations to avoid icons jumping about;
                        // similarly, as noted above we use a hardcoded dp rather than
                        // WindowInsets.getPrivacyIndicatorBounds(), as we want the icons to stay in the same location even as
                        // the device is rotated
                        final float scale = main_activity.getResources().getDisplayMetrics().density;
                        final int privacy_gap_left = (int) (12 * scale + 0.5f); // convert dps to pixels
                        setMarginsForSystemUI(layoutParams, privacy_gap_left, margin_first, 0, margin_last);
                        layoutParams.width = button_size;
                        layoutParams.height = button_size;
                        this_view.setLayoutParams(layoutParams);
                    }
                }
                top_icon = first_visible_view;
            }
        }
    }

    /** Wrapper for layoutParams.setMargins, but where the margins are supplied for landscape orientation,
     *  and if in portrait these are automatically rotated.
     */
    void setMarginsForSystemUI(RelativeLayout.LayoutParams layoutParams, int left, int top, int right, int bottom) {
        MainActivity.SystemOrientation system_orientation = main_activity.getSystemOrientation();
        if( system_orientation == MainActivity.SystemOrientation.PORTRAIT ) {
            //noinspection SuspiciousNameCombination
            layoutParams.setMargins(bottom, left, top, right);
        }
        else if( system_orientation == MainActivity.SystemOrientation.REVERSE_LANDSCAPE ) {
            layoutParams.setMargins(right, bottom, left, top);
        }
        else {
            layoutParams.setMargins(left, top, right, bottom);
        }
    }

    /** Some views (e.g. seekbars and zoom controls) are ones where we want to have a fixed
     *  orientation as if in landscape mode, even if the system UI is portrait. So this method
     *  sets a rotation so that the view appears as if in landscape orentation, and also sets
     *  margins.
     *  Note that Android has poor support for a rotated seekbar - we use view.setRotation(), but
     *  this doesn't affect the bounds of the view! So as a hack, we modify the margins so the
     *  view is positioned correctly. For this to work, the view must have a specified width
     *  (which can be computed programmatically), rather than having both left and right sides being
     *  aligned to another view.
     *  The left/top/right/bottom margins should be supply for landscape orientation - these will
     *  be automatically rotated if we're actually in portrait orientation.
     */
    private void setFixedRotation(View view, int left, int top, int right, int bottom) {
        MainActivity.SystemOrientation system_orientation = main_activity.getSystemOrientation();
        int rotation = (360 - MainActivity.getRotationFromSystemOrientation(system_orientation)) % 360;
        view.setRotation(rotation);
        // set margins due to rotation
        RelativeLayout.LayoutParams layoutParams = (RelativeLayout.LayoutParams)view.getLayoutParams();
        if( system_orientation == MainActivity.SystemOrientation.PORTRAIT ) {
            int diff = (layoutParams.width-layoutParams.height)/2;
            if( MyDebug.LOG )
                Log.d(TAG, "diff: " + diff);
            setMarginsForSystemUI(layoutParams, diff+left, -diff+top, diff+right, -diff+bottom);
        }
        else {
            setMarginsForSystemUI(layoutParams, left, top, right, bottom);
        }
        view.setLayoutParams(layoutParams);
    }

    void setFocusSeekbarsRotation() {
        setFixedRotation(main_activity.findViewById(R.id.focus_seekbar), 0, navigation_gap_reverse_landscape_align_parent_bottom, 0, navigation_gap_landscape_align_parent_bottom);
        // don't need to set margins for navigation gap landscape for focus_bracketing_target_seekbar, as it sits above the source focus_seekbar
        setFixedRotation(main_activity.findViewById(R.id.focus_bracketing_target_seekbar), 0, 0, 0, 0);
    }

    private void setPopupViewRotation(int ui_rotation, int display_height) {
        if( MyDebug.LOG )
            Log.d(TAG, "setPopupViewRotation");
        View view = main_activity.findViewById(R.id.popup_container);
        setViewRotation(view, ui_rotation);
        // reset:
        view.setTranslationX(0.0f);
        view.setTranslationY(0.0f);

        int popup_width = view.getWidth();
        int popup_height = view.getHeight();
        test_saved_popup_width = popup_width;
        test_saved_popup_height = popup_height;
        if( MyDebug.LOG ) {
            Log.d(TAG, "popup_width: " + popup_width);
            Log.d(TAG, "popup_height: " + popup_height);
            if( popup_view != null )
                Log.d(TAG, "popup total width: " + popup_view.getTotalWidth());
        }
        if( popup_view != null && popup_width > popup_view.getTotalWidth()*1.2  ) {
            // This is a workaround for the rare but annoying bug where the popup window is too large
            // (and appears partially off-screen). Unfortunately have been unable to fix - and trying
            // to force the popup container to have a particular width just means some of the contents
            // (e.g., Timer) are missing. But at least stop caching it, so that reopening the popup
            // should fix it, rather than having to restart or pause/resume Open Camera.
            // Also note, normally we should expect popup_width == popup_view.getTotalWidth(), but
            // have put a fudge factor of 1.2 just in case it's normally slightly larger on some
            // devices.
            Log.e(TAG, "### popup view is too big?!");
            force_destroy_popup = true;
			/*popup_width = popup_view.getTotalWidth();
			ViewGroup.LayoutParams params = new RelativeLayout.LayoutParams(
					popup_width,
					RelativeLayout.LayoutParams.WRAP_CONTENT);
			view.setLayoutParams(params);*/
        }
        else {
            force_destroy_popup = false;
        }

        if( ui_rotation == 0 || ui_rotation == 180 ) {
            view.setPivotX(popup_width/2.0f);
            view.setPivotY(popup_height/2.0f);
        }
        else if( ui_placement == UIPlacement.UIPLACEMENT_TOP ) {
            view.setPivotX(0.0f);
            view.setPivotY(0.0f);
            if( ui_rotation == 90 ) {
                //noinspection SuspiciousNameCombination
                view.setTranslationX(popup_height);
            }
            else if( ui_rotation == 270 ) {
                view.setTranslationY(display_height);
            }
        }
        else {
            view.setPivotX(popup_width);
            view.setPivotY(ui_placement == UIPlacement.UIPLACEMENT_RIGHT ? 0.0f : popup_height);
            if( ui_placement == UIPlacement.UIPLACEMENT_RIGHT ) {
                if( ui_rotation == 90 ) {
                    //noinspection SuspiciousNameCombination
                    view.setTranslationY( popup_width );
                }
                else if( ui_rotation == 270 )
                    view.setTranslationX( - popup_height );
            }
            else {
                if( ui_rotation == 90 )
                    view.setTranslationX( - popup_height );
                else if( ui_rotation == 270 )
                    view.setTranslationY( - popup_width );
            }
        }
    }

    /** Set icons for taking photos vs videos.
     *  Also handles content descriptions for the take photo button and switch video button.
     */
    public void setTakePhotoIcon() {
        if( MyDebug.LOG )
            Log.d(TAG, "setTakePhotoIcon()");
        if( main_activity.getPreview() != null ) {
            ImageButton view = main_activity.findViewById(R.id.take_photo);
            int resource;
            int content_description;
            int switch_video_content_description;
            if( main_activity.getPreview().isVideo() ) {
                if( MyDebug.LOG )
                    Log.d(TAG, "set icon to video");
                resource = main_activity.getPreview().isVideoRecording() ? R.drawable.take_video_recording : R.drawable.take_video_selector;
                content_description = main_activity.getPreview().isVideoRecording() ? R.string.stop_video : R.string.start_video;
                switch_video_content_description = R.string.switch_to_photo;
            }
            else if( main_activity.getApplicationInterface().getPhotoMode() == MyApplicationInterface.PhotoMode.Panorama &&
                    main_activity.getApplicationInterface().getGyroSensor().isRecording() ) {
                if( MyDebug.LOG )
                    Log.d(TAG, "set icon to recording panorama");
                resource = R.drawable.baseline_check_white_48;
                content_description = R.string.finish_panorama;
                switch_video_content_description = R.string.switch_to_video;
            }
            else {
                if( MyDebug.LOG )
                    Log.d(TAG, "set icon to photo");
                resource = R.drawable.take_photo_selector;
                content_description = R.string.take_photo;
                switch_video_content_description = R.string.switch_to_video;
            }
            view.setImageResource(resource);
            view.setContentDescription( main_activity.getResources().getString(content_description) );
            view.setTag(resource); // for testing

            view = main_activity.findViewById(R.id.switch_video);
            view.setContentDescription( main_activity.getResources().getString(switch_video_content_description) );
            resource = main_activity.getPreview().isVideo() ? R.drawable.take_photo : R.drawable.take_video;
            view.setImageResource(resource);
            view.setTag(resource); // for testing
        }
    }

    /** Set content description for switch camera button.
     */
    public void setSwitchCameraContentDescription() {
        if( MyDebug.LOG )
            Log.d(TAG, "setSwitchCameraContentDescription()");
        if( main_activity.getPreview() != null && main_activity.getPreview().canSwitchCamera() ) {
            ImageButton view = main_activity.findViewById(R.id.switch_camera);
            int content_description;
            int cameraId = main_activity.getNextCameraId();
            switch( main_activity.getPreview().getCameraControllerManager().getFacing( cameraId  ) ) {
                case FACING_FRONT:
                    content_description = R.string.switch_to_front_camera;
                    break;
                case FACING_BACK:
                    content_description = R.string.switch_to_back_camera;
                    break;
                case FACING_EXTERNAL:
                    content_description = R.string.switch_to_external_camera;
                    break;
                default:
                    content_description = R.string.switch_to_unknown_camera;
                    break;
            }
            if( MyDebug.LOG )
                Log.d(TAG, "content_description: " + main_activity.getResources().getString(content_description));
            view.setContentDescription( main_activity.getResources().getString(content_description) );
        }
    }

    /** Set content description for pause video button.
     */
    public void setPauseVideoContentDescription() {
        if (MyDebug.LOG)
            Log.d(TAG, "setPauseVideoContentDescription()");
        ImageButton pauseVideoButton = main_activity.findViewById(R.id.pause_video);
        int content_description;
        if( main_activity.getPreview().isVideoRecordingPaused() ) {
            content_description = R.string.resume_video;
            pauseVideoButton.setImageResource(R.drawable.ic_play_circle_outline_white_48dp);
        }
        else {
            content_description = R.string.pause_video;
            pauseVideoButton.setImageResource(R.drawable.ic_pause_circle_outline_white_48dp);
        }
        if( MyDebug.LOG )
            Log.d(TAG, "content_description: " + main_activity.getResources().getString(content_description));
        pauseVideoButton.setContentDescription(main_activity.getResources().getString(content_description));
    }

    UIPlacement getUIPlacement() {
        return this.ui_placement;
    }

    public void updateRemoteConnectionIcon() {
        View remoteConnectedIcon = main_activity.findViewById(R.id.kraken_icon);
        if (main_activity.getBluetoothRemoteControl().remoteConnected() ) {
            if( MyDebug.LOG )
                Log.d(TAG, "Remote control connected");
            remoteConnectedIcon.setVisibility(View.VISIBLE);
        } else {
            if( MyDebug.LOG )
                Log.d(TAG, "Remote control DISconnected");
            remoteConnectedIcon.setVisibility(View.GONE);
        }

    }

    // ParameterCanBeLocal warning suppressed as it's incorrect here! (Or
    // possibly it's due to effect of MainActivity.lock_to_landscape always
    // being false.)
    public void onOrientationChanged(@SuppressWarnings("ParameterCanBeLocal") int orientation) {
		/*if( MyDebug.LOG ) {
			Log.d(TAG, "onOrientationChanged()");
			Log.d(TAG, "orientation: " + orientation);
			Log.d(TAG, "current_orientation: " + current_orientation);
		}*/
        if( !MainActivity.lock_to_landscape )
            return;
        // if locked to landscape, we need to handle the orientation change ourselves
        if( orientation == OrientationEventListener.ORIENTATION_UNKNOWN )
            return;
        int diff = Math.abs(orientation - current_orientation);
        if( diff > 180 )
            diff = 360 - diff;
        // only change orientation when sufficiently changed
        if( diff > 60 ) {
            orientation = (orientation + 45) / 90 * 90;
            orientation = orientation % 360;
            if( orientation != current_orientation ) {
                this.current_orientation = orientation;
                if( MyDebug.LOG ) {
                    Log.d(TAG, "current_orientation is now: " + current_orientation);
                }
                view_rotate_animation = true;
                layoutUI();
                view_rotate_animation = false;

                // Call DrawPreview.updateSettings() so that we reset calculations that depend on
                // getLocationOnScreen() - since the result is affected by a View's rotation, we need
                // to recompute - this also means we need to delay slightly until after the rotation
                // animation is complete.
                // To reproduce issues, rotate from upside-down-landscape to portrait, and observe
                // the info-text placement (when using icons-along-top), or with on-screen angle
                // displayed when in 16:9 preview.
                // Potentially we could use Animation.setAnimationListener(), but we set a separate
                // animation for every icon.
                // Note, this seems to be unneeded due to the fix in DrawPreview for
                // "getRotation() == 180.0f", but good to clear the cached values (e.g., in case we
                // compute them during when the icons are being rotated).
                final Handler handler = new Handler();
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if( MyDebug.LOG )
                            Log.d(TAG, "onOrientationChanged->postDelayed()");

                        main_activity.getApplicationInterface().getDrawPreview().updateSettings();
                    }
                }, view_rotate_animation_duration+20);
            }
        }
    }

    public void setImmersiveMode(final boolean immersive_mode) {
        if( MyDebug.LOG )
            Log.d(TAG, "setImmersiveMode: " + immersive_mode);
        this.immersive_mode = immersive_mode;
        main_activity.runOnUiThread(new Runnable() {
            public void run() {
                SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(main_activity);
                // if going into immersive mode, the we should set GONE the ones that are set GONE in showGUI(false)
                //final int visibility_gone = immersive_mode ? View.GONE : View.VISIBLE;
                final int visibility = immersive_mode ? View.GONE : View.VISIBLE;
                if( MyDebug.LOG )
                    Log.d(TAG, "setImmersiveMode: set visibility: " + visibility);
                // n.b., don't hide share and trash buttons, as they require immediate user input for us to continue
                View switchCameraButton = main_activity.findViewById(R.id.switch_camera);
                View switchMultiCameraButton = main_activity.findViewById(R.id.switch_multi_camera);
                View switchVideoButton = main_activity.findViewById(R.id.switch_video);
                View exposureButton = main_activity.findViewById(R.id.exposure);
                View popupButton = main_activity.findViewById(R.id.popup);
                View galleryButton = main_activity.findViewById(R.id.gallery);
                View settingsButton = main_activity.findViewById(R.id.settings);
                View zoomSeekBar = main_activity.findViewById(R.id.zoom_seekbar);
                View focusSeekBar = main_activity.findViewById(R.id.focus_seekbar);
                View focusBracketingTargetSeekBar = main_activity.findViewById(R.id.focus_bracketing_target_seekbar);
                if( main_activity.getPreview().getCameraControllerManager().getNumberOfCameras() > 1 )
                    switchCameraButton.setVisibility(visibility);
                if( main_activity.showSwitchMultiCamIcon() )
                    switchMultiCameraButton.setVisibility(visibility);
                switchVideoButton.setVisibility(visibility);
                if( main_activity.supportsExposureButton() )
                    exposureButton.setVisibility(visibility);
                onScreenIcons.setVisibility(visibility, visibility);
                popupButton.setVisibility(visibility);
                galleryButton.setVisibility(visibility);
                settingsButton.setVisibility(visibility);
                if( MyDebug.LOG ) {
                    Log.d(TAG, "has_zoom: " + main_activity.getPreview().supportsZoom());
                }
                if( main_activity.getPreview().supportsZoom() && sharedPreferences.getBoolean(PreferenceKeys.ShowZoomSliderControlsPreferenceKey, false) ) {   // PonyDroidOS: off by default
                    zoomSeekBar.setVisibility(visibility);
                }
                if( main_activity.showManualFocusSeekbar(false) )
                    focusSeekBar.setVisibility(visibility);
                if( main_activity.showManualFocusSeekbar(true) )
                    focusBracketingTargetSeekBar.setVisibility(visibility);
                String pref_immersive_mode = sharedPreferences.getString(PreferenceKeys.ImmersiveModePreferenceKey, "immersive_mode_off");
                if( pref_immersive_mode.equals("immersive_mode_everything") ) {
                    if( sharedPreferences.getBoolean(PreferenceKeys.ShowTakePhotoPreferenceKey, true) ) {
                        View takePhotoButton = main_activity.findViewById(R.id.take_photo);
                        takePhotoButton.setVisibility(visibility);
                    }
                    if( Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && main_activity.getPreview().isVideoRecording() ) {
                        View pauseVideoButton = main_activity.findViewById(R.id.pause_video);
                        pauseVideoButton.setVisibility(visibility);
                    }
                    if( main_activity.getPreview().supportsPhotoVideoRecording() && main_activity.getApplicationInterface().usePhotoVideoRecording() && main_activity.getPreview().isVideoRecording() ) {
                        View takePhotoVideoButton = main_activity.findViewById(R.id.take_photo_when_video_recording);
                        takePhotoVideoButton.setVisibility(visibility);
                    }
                    if( main_activity.getApplicationInterface().getGyroSensor().isRecording() ) {
                        View cancelPanoramaButton = main_activity.findViewById(R.id.cancel_panorama);
                        cancelPanoramaButton.setVisibility(visibility);
                    }
                }
                if( !immersive_mode ) {
                    // make sure the GUI is set up as expected
                    showGUI();
                }
            }
        });
    }

    public boolean inImmersiveMode() {
        return immersive_mode;
    }

    public void showGUI(final boolean show, final boolean is_video) {
        if( MyDebug.LOG ) {
            Log.d(TAG, "showGUI: " + show);
            Log.d(TAG, "is_video: " + is_video);
        }
        if( is_video )
            this.show_gui_video = show;
        else
            this.show_gui_photo = show;
        showGUI();
    }

    public void showGUI() {
        if( MyDebug.LOG ) {
            Log.d(TAG, "showGUI");
            Log.d(TAG, "show_gui_photo: " + show_gui_photo);
            Log.d(TAG, "show_gui_video: " + show_gui_video);
        }
        if( inImmersiveMode() )
            return;
        if( (show_gui_photo || show_gui_video) && main_activity.usingKitKatImmersiveMode() ) {
            // call to reset the timer
            main_activity.initImmersiveMode();
        }
        main_activity.runOnUiThread(new Runnable() {
            public void run() {
                final boolean is_panorama_recording = main_activity.getApplicationInterface().getGyroSensor().isRecording();
                final int visibility = is_panorama_recording ? View.GONE : (show_gui_photo && show_gui_video) ? View.VISIBLE : View.GONE; // for UI that is hidden while taking photo or video
                final int visibility_video = is_panorama_recording ? View.GONE : show_gui_photo ? View.VISIBLE : View.GONE; // for UI that is only hidden while taking photo
                View settingsButton = main_activity.findViewById(R.id.settings);
                View switchCameraButton = main_activity.findViewById(R.id.switch_camera);
                View switchMultiCameraButton = main_activity.findViewById(R.id.switch_multi_camera);
                View switchVideoButton = main_activity.findViewById(R.id.switch_video);
                View exposureButton = main_activity.findViewById(R.id.exposure);
                View popupButton = main_activity.findViewById(R.id.popup);
                settingsButton.setVisibility(visibility_video); // still allow settings when recording video - arguably we shouldn't, but looks wierd given that the other default icons aren't hidden when recording video
                if( main_activity.getPreview().getCameraControllerManager().getNumberOfCameras() > 1 )
                    switchCameraButton.setVisibility(visibility);
                if( main_activity.showSwitchMultiCamIcon() )
                    switchMultiCameraButton.setVisibility(visibility);
                switchVideoButton.setVisibility(visibility);
                if( main_activity.supportsExposureButton() )
                    exposureButton.setVisibility(visibility_video); // still allow exposure when recording video
                onScreenIcons.setVisibility(visibility, visibility_video);
                if( !(show_gui_photo && show_gui_video) ) {
                    closePopup(); // we still allow the popup when recording video, but need to update the UI (so it only shows flash options), so easiest to just close
                }

                View remoteConnectedIcon = main_activity.findViewById(R.id.kraken_icon);
                if (main_activity.getBluetoothRemoteControl().remoteConnected() ) {
                    if( MyDebug.LOG )
                        Log.d(TAG, "Remote control connected");
                    remoteConnectedIcon.setVisibility(View.VISIBLE);
                } else {
                    if( MyDebug.LOG )
                        Log.d(TAG, "Remote control DISconnected");
                    remoteConnectedIcon.setVisibility(View.GONE);
                }
                popupButton.setVisibility(main_activity.getPreview().supportsFlash() ? visibility_video : visibility); // still allow popup in order to change flash mode when recording video

                //if( show_gui_photo && show_gui_video ) {
                if( show_gui_photo ) {
                    // needed for "top" UIPlacement, to auto-arrange the buttons
                    // when video recording starts, we'll have show_gui_photo==true, show_gui_video==false, but we still want to call layoutUI() for icons that no longer show when video recording starts
                    // when taking a photo, we'll have show_gui_photo==false, and there is no need to call layoutUI as these icons are all hidden
                    //layoutUI();
                    List<View> buttons_permanent = new ArrayList<>();
                    addIconsPanel(buttons_permanent);
                    layoutTopIconsPanelSize(buttons_permanent);
                }
            }
        });
    }

    public void audioControlStarted() {
        ImageButton view = main_activity.findViewById(R.id.audio_control);
        view.setImageResource(R.drawable.ic_mic_red_48dp);
        view.setContentDescription( main_activity.getResources().getString(R.string.audio_control_stop) );
    }

    public void audioControlStopped() {
        ImageButton view = main_activity.findViewById(R.id.audio_control);
        view.setImageResource(R.drawable.ic_mic_white_48dp);
        view.setContentDescription( main_activity.getResources().getString(R.string.audio_control_start) );
    }

    public boolean isExposureUIOpen() {
        View exposure_seek_bar = main_activity.findViewById(R.id.exposure_container);
        int exposure_visibility = exposure_seek_bar.getVisibility();
        View manual_exposure_seek_bar = main_activity.findViewById(R.id.manual_exposure_container);
        int manual_exposure_visibility = manual_exposure_seek_bar.getVisibility();
        return exposure_visibility == View.VISIBLE || manual_exposure_visibility == View.VISIBLE;
    }

    /**
     * Opens or close the exposure settings (ISO, white balance, etc)
     */
    public void toggleExposureUI() {
        if( MyDebug.LOG )
            Log.d(TAG, "toggleExposureUI");
        closePopup();
        mSelectingExposureUIElement = false;
        if( isExposureUIOpen() ) {
            closeExposureUI();
        }
        else if( main_activity.getPreview().getCameraController() != null && !main_activity.getPreview().isPreviewStarting() && main_activity.supportsExposureButton() ) {
            // make sure preview is not starting - risk here is if preview is currently opening on
            // background thread - don't want to open exposure UI that would allow being
            // able to change settings that would then require restarting the preview
            setupExposureUI();
            if (main_activity.getBluetoothRemoteControl().remoteEnabled()) {
                initRemoteControlForExposureUI();
            }
        }
    }

    private void initRemoteControlForExposureUI() {
        if( MyDebug.LOG )
            Log.d(TAG, "initRemoteControlForExposureUI");
        if( isExposureUIOpen() ) { // just in case
            remote_control_mode = true;
            mExposureLine = 0;
            highlightExposureUILine(true);
        }
    }

    private void clearRemoteControlForExposureUI() {
        if( MyDebug.LOG )
            Log.d(TAG, "clearRemoteControlForExposureUI");
        if( isExposureUIOpen() && remote_control_mode ) {
            remote_control_mode = false;
            resetExposureUIHighlights();
        }
    }

    private void resetExposureUIHighlights() {
        if( MyDebug.LOG )
            Log.d(TAG, "resetExposureUIHighlights");
        ViewGroup iso_buttons_container = main_activity.findViewById(R.id.iso_buttons); // Shown when Camera API2 enabled
        View exposure_seek_bar = main_activity.findViewById(R.id.exposure_container);
        /*View shutter_seekbar = main_activity.findViewById(R.id.exposure_time_seekbar);
        View iso_seekbar = main_activity.findViewById(R.id.iso_seekbar);
        View wb_seekbar = main_activity.findViewById(R.id.white_balance_seekbar);*/
        HorizontalWheelView shutter_wheel = main_activity.findViewById(R.id.exposure_time_wheel);
        HorizontalWheelView iso_wheel = main_activity.findViewById(R.id.iso_wheel);
        HorizontalWheelView wb_wheel = main_activity.findViewById(R.id.white_balance_wheel);
        // Set all lines to black
        iso_buttons_container.setBackgroundColor(Color.TRANSPARENT);
        exposure_seek_bar.setBackgroundColor(Color.TRANSPARENT);
        shutter_wheel.setBackgroundColor(Color.TRANSPARENT);
        iso_wheel.setBackgroundColor(Color.TRANSPARENT);
        wb_wheel.setBackgroundColor(Color.TRANSPARENT);
        /*shutter_seekbar.setBackgroundColor(Color.TRANSPARENT);
        iso_seekbar.setBackgroundColor(Color.TRANSPARENT);
        wb_seekbar.setBackgroundColor(Color.TRANSPARENT);*/
    }

    /**
     * Highlights the relevant line on the Exposure UI based on
     * the value of mExposureLine
     *
     */
    private void highlightExposureUILine(boolean selectNext) {
        if( MyDebug.LOG )
            Log.d(TAG, "highlightExposureUILine: " + selectNext);
        if (!isExposureUIOpen()) { // Safety check
            return;
        }
        ViewGroup iso_buttons_container = main_activity.findViewById(R.id.iso_buttons); // Shown when Camera API2 enabled
        View exposure_seek_bar = main_activity.findViewById(R.id.exposure_container);
        /*View shutter_seekbar = main_activity.findViewById(R.id.exposure_time_seekbar);
        View iso_seekbar = main_activity.findViewById(R.id.iso_seekbar);
        View wb_seekbar = main_activity.findViewById(R.id.white_balance_seekbar);*/
        HorizontalWheelView shutter_wheel = main_activity.findViewById(R.id.exposure_time_wheel);
        HorizontalWheelView iso_wheel = main_activity.findViewById(R.id.iso_wheel);
        HorizontalWheelView wb_wheel = main_activity.findViewById(R.id.white_balance_wheel);
        // Our order for lines is:
        // - ISO buttons
        // - ISO slider
        // - Shutter speed
        // - exposure seek bar
        if( MyDebug.LOG )
            Log.d(TAG, "mExposureLine: " + mExposureLine);
        mExposureLine = ( mExposureLine  + 5 ) % 5;
        if( MyDebug.LOG )
            Log.d(TAG, "mExposureLine modulo: " + mExposureLine);
        if (selectNext) {
            if (mExposureLine == 0 && !iso_buttons_container.isShown())
                mExposureLine++;
            /*if (mExposureLine == 1 && !iso_seekbar.isShown())
                mExposureLine++;
            if (mExposureLine == 2 && !shutter_seekbar.isShown())
                mExposureLine++;*/
            if (mExposureLine == 1 && !iso_wheel.isShown())
                mExposureLine++;
            if (mExposureLine == 2 && !shutter_wheel.isShown())
                mExposureLine++;
            if ((mExposureLine == 3) && !exposure_seek_bar.isShown())
                mExposureLine++;
            /*if ((mExposureLine == 4) && !wb_seekbar.isShown())
                mExposureLine++;*/
            if ((mExposureLine == 4) && !wb_wheel.isShown())
                mExposureLine++;
        } else {
            // Select previous
            /*if (mExposureLine == 4 && !wb_seekbar.isShown())
                mExposureLine--;*/
            if (mExposureLine == 4 && !wb_wheel.isShown())
                mExposureLine--;
            if (mExposureLine == 3 && !exposure_seek_bar.isShown())
                mExposureLine--;
            /*if (mExposureLine == 2 && !shutter_seekbar.isShown())
                mExposureLine--;
            if (mExposureLine == 1 && !iso_seekbar.isShown())
                mExposureLine--;*/
            if (mExposureLine == 2 && !shutter_wheel.isShown())
                mExposureLine--;
            if (mExposureLine == 1 && !iso_wheel.isShown())
                mExposureLine--;
            if (mExposureLine == 0 && !iso_buttons_container.isShown())
                mExposureLine--;
        }
        if( MyDebug.LOG )
            Log.d(TAG, "after skipping: mExposureLine: " + mExposureLine);
        mExposureLine = ( mExposureLine  + 5 ) % 5;
        if( MyDebug.LOG )
            Log.d(TAG, "after skipping: mExposureLine modulo: " + mExposureLine);
        resetExposureUIHighlights();

        if (mExposureLine == 0) {
            iso_buttons_container.setBackgroundColor(highlightColor);
            //iso_buttons_container.setAlpha(0.5f);
        }
        /*else if (mExposureLine == 1) {
            iso_seekbar.setBackgroundColor(highlightColor);
            //iso_seekbar.setAlpha(0.5f);
        }
        else if (mExposureLine == 2) {
            shutter_seekbar.setBackgroundColor(highlightColor);
            //shutter_seekbar.setAlpha(0.5f);
        }
        else if (mExposureLine == 3) { //
            exposure_seek_bar.setBackgroundColor(highlightColor);
            //exposure_seek_bar.setAlpha(0.5f);
        }
        else if (mExposureLine == 4) {
            wb_seekbar.setBackgroundColor(highlightColor);
            //wb_seekbar.setAlpha(0.5f);
        }*/
        else if (mExposureLine == 1) {
            iso_wheel.setBackgroundColor(highlightColor);
        }
        else if (mExposureLine == 2) {
            shutter_wheel.setBackgroundColor(highlightColor);
        }
        else if (mExposureLine == 3) { //
            exposure_seek_bar.setBackgroundColor(highlightColor);
        }
        else if (mExposureLine == 4) {
            wb_wheel.setBackgroundColor(highlightColor);
        }
    }

    private void nextExposureUILine() {
        mExposureLine++;
        highlightExposureUILine(true);
    }

    private void previousExposureUILine() {
        mExposureLine--;
        highlightExposureUILine(false);
    }

    /**
     * Our order for lines is:
     *  -0: ISO buttons
     *  -1: ISO slider
     *  -2: Shutter speed
     *  -3: exposure seek bar
     */
    private void nextExposureUIItem() {
        if( MyDebug.LOG )
            Log.d(TAG, "nextExposureUIItem");
        switch (mExposureLine) {
            case 0:
                nextIsoItem(false);
                break;
            case 1:
                //changeSeekbar(R.id.iso_seekbar, 10);
                changeWheel(R.id.iso_wheel, 10);
                break;
            case 2:
                //changeSeekbar(R.id.exposure_time_seekbar, 5);
                changeWheel(R.id.exposure_time_wheel, 5);
                break;
            case 3:
                //changeSeekbar(R.id.exposure_seekbar, 1);
                // call via MainActivity.changeExposure(), to handle repeated zeroes
                main_activity.changeExposure(1);
                break;
            case 4:
                //changeSeekbar(R.id.white_balance_seekbar, 3);
                changeSeekbar(R.id.white_balance_wheel, 3);
                break;
        }
    }

    private void previousExposureUIItem() {
        if( MyDebug.LOG )
            Log.d(TAG, "previousExposureUIItem");
        switch (mExposureLine) {
            case 0:
                nextIsoItem(true);
                break;
            case 1:
                //changeSeekbar(R.id.iso_seekbar, -10);
                changeWheel(R.id.iso_wheel, -10);
                break;
            case 2:
                //changeSeekbar(R.id.exposure_time_seekbar, -5);
                changeWheel(R.id.exposure_time_wheel, -5);
                break;
            case 3:
                //changeSeekbar(R.id.exposure_seekbar, -1);
                // call via MainActivity.changeExposure(), to handle repeated zeroes
                main_activity.changeExposure(-1);
                break;
            case 4:
                //changeSeekbar(R.id.white_balance_seekbar, -3);
                changeSeekbar(R.id.white_balance_wheel, -3);
                break;
        }
    }

    private void nextIsoItem(boolean previous) {
        if( MyDebug.LOG )
            Log.d(TAG, "nextIsoItem: " + previous);
        // Find current ISO
        final SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(main_activity);
        String current_iso = sharedPreferences.getString(PreferenceKeys.ISOPreferenceKey, CameraController.ISO_DEFAULT);
        int count = iso_buttons.size();
        int step = previous ? -1 : 1;
        boolean found = false;
        for(int i = 0; i < count; i++) {
            Button button = (Button)iso_buttons.get(i);
            String button_text = String.valueOf(button.getText());
            if( ISOTextEquals(button_text, current_iso) ) {
                found = true;
                // Select next one, unless it's "Manual", which we skip since
                // it's not practical in remote mode.
                Button nextButton = (Button) iso_buttons.get((i + count + step)%count);
                String nextButton_text = String.valueOf(nextButton.getText());
                if( nextButton_text.contains("m") ) {
                    nextButton = (Button) iso_buttons.get((i+count+ 2*step)%count);
                }
                nextButton.callOnClick();
                break;
            }
        }
        if( !found ) {
            // For instance, we are in ISO manual mode and "M" is selected. default
            // back to "Auto" to avoid being stuck since we're with a remote control
            iso_buttons.get(0).callOnClick();
        }
    }

    /**
     * Select element on exposure UI. Based on the value of mExposureLine
     *         // Our order for lines is:
     *         // - ISO buttons
     *         // - ISO slider
     *         // - Shutter speed
     *         // - exposure seek bar
     */
    private void selectExposureUILine() {
        if( MyDebug.LOG )
            Log.d(TAG, "selectExposureUILine");
        if( !isExposureUIOpen() ) { // Safety check
            return;
        }

        if( mExposureLine == 0 ) { // ISO presets
            ViewGroup iso_buttons_container = main_activity.findViewById(R.id.iso_buttons);
            iso_buttons_container.setBackgroundColor(highlightColorExposureUIElement);
            //iso_buttons_container.setAlpha(1f);
            final SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(main_activity);
            String current_iso = sharedPreferences.getString(PreferenceKeys.ISOPreferenceKey, CameraController.ISO_DEFAULT);
            // if the manual ISO value isn't one of the "preset" values, then instead highlight the manual ISO icon
            boolean found = false;
            Button manualButton = null;
            for(View view : iso_buttons) {
                Button button = (Button)view;
                String button_text = String.valueOf(button.getText());
                if( ISOTextEquals(button_text, current_iso) ) {
                    PopupView.setButtonSelected(button, true);
                    //button.setBackgroundColor(highlightColorExposureUIElement);
                    //button.setAlpha(0.3f);
                    found = true;
                }
                else {
                    if( button_text.contains("m") ) {
                        manualButton = button;
                    }
                    PopupView.setButtonSelected(button, false);
                    button.setBackgroundColor(Color.TRANSPARENT);
                }
            }
            if( !found && manualButton != null ) {
                // We are in manual ISO, highlight the "M" button
                PopupView.setButtonSelected(manualButton, true);
                manualButton.setBackgroundColor(highlightColorExposureUIElement);
                //manualButton.setAlpha(0.3f);
            }
            mSelectingExposureUIElement = true;
        }
        else if( mExposureLine == 1 ) {
            // ISO seek bar - change color
            /*View seek_bar = main_activity.findViewById(R.id.iso_seekbar);
            //seek_bar.setAlpha(0.1f);
            seek_bar.setBackgroundColor(highlightColorExposureUIElement);*/
            View wheel = main_activity.findViewById(R.id.iso_wheel);
            wheel.setBackgroundColor(highlightColorExposureUIElement);
            mSelectingExposureUIElement = true;
        }
        else if( mExposureLine == 2 ) {
            // ISO seek bar - change color
            /*View seek_bar = main_activity.findViewById(R.id.exposure_time_seekbar);
            //seek_bar.setAlpha(0.1f);
            seek_bar.setBackgroundColor(highlightColorExposureUIElement);*/
            View wheel = main_activity.findViewById(R.id.exposure_time_wheel);
            wheel.setBackgroundColor(highlightColorExposureUIElement);
            mSelectingExposureUIElement = true;
        }
        else if ( mExposureLine == 3 ) {
            // Exposure compensation
            View container = main_activity.findViewById(R.id.exposure_container);
            //container.setAlpha(0.1f);
            container.setBackgroundColor(highlightColorExposureUIElement);
            mSelectingExposureUIElement = true;
        }
        else if( mExposureLine == 4 ) {
            // Manual white balance
            /*View container = main_activity.findViewById(R.id.white_balance_seekbar);
            //container.setAlpha(0.1f);
            container.setBackgroundColor(highlightColorExposureUIElement);*/
            View wheel = main_activity.findViewById(R.id.white_balance_wheel);
            wheel.setBackgroundColor(highlightColorExposureUIElement);
            mSelectingExposureUIElement = true;
        }
    }

    /** Returns the height of the device in dp (or width in portrait mode), allowing for space for the
     *  on-screen UI icons.
     * @param centred If true, then find the max height for a view that will be centred.
     */
    int getMaxHeightDp(boolean centred) {
        // ensure we have display for landscape orientation (even if we ever allow Open Camera
        Point display_size = new Point();
        main_activity.getApplicationInterface().getDisplaySize(display_size, true);

        // normally we should always have heightPixels < widthPixels, but good not to assume we're running in landscape orientation
        int smaller_dim = Math.min(display_size.x, display_size.y);
        // the smaller dimension should limit the width, due to when held in portrait
        final float scale = main_activity.getResources().getDisplayMetrics().density;
        int dpHeight = (int)(smaller_dim / scale);
        if( MyDebug.LOG ) {
            Log.d(TAG, "display size: " + display_size.x + " x " + display_size.y);
            Log.d(TAG, "dpHeight: " + dpHeight);
        }
        // allow space for the icons at top/right of screen
        int margin = centred ? 120 : 50;
        dpHeight -= margin;
        return dpHeight;
    }

    public boolean isSelectingExposureUIElement() {
        if( MyDebug.LOG )
            Log.d(TAG, "isSelectingExposureUIElement returns:" + mSelectingExposureUIElement);
        return mSelectingExposureUIElement;
    }


    /**
     * Process a press to the "Up" button on a remote. Called from MainActivity.
     * @return true if an action was taken
     */
    public boolean processRemoteUpButton() {
        if( MyDebug.LOG )
            Log.d(TAG, "processRemoteUpButton");
        boolean didProcess = false;
        if (popupIsOpen()) {
            didProcess = true;
            if (selectingIcons()) {
                previousPopupIcon();
            } else if (selectingLines()) {
                previousPopupLine();
            }
        } else if (isExposureUIOpen()) {
            didProcess = true;
            if (isSelectingExposureUIElement()) {
                nextExposureUIItem();
            } else {
                previousExposureUILine();
            }
        }
        return didProcess;
    }

    /**
     * Process a press to the "Down" button on a remote. Called from MainActivity.
     * @return true if an action was taken
     */
    public boolean processRemoteDownButton() {
        if( MyDebug.LOG )
            Log.d(TAG, "processRemoteDownButton");
        boolean didProcess = false;
        if (popupIsOpen()) {
            if (selectingIcons()) {
                nextPopupIcon();
            } else if (selectingLines()) {
                nextPopupLine();
            }
            didProcess = true;
        } else if (isExposureUIOpen()) {
            if (isSelectingExposureUIElement()) {
                previousExposureUIItem();
            } else {
                nextExposureUILine();
            }
            didProcess = true;
        }
        return didProcess;
    }

    private List<View> iso_buttons;
    private int iso_button_manual_index = -1;
    private final static String manual_iso_value = "m";

    /** Opens the exposure UI if not already open, and sets up or updates the UI.
     */
    public void setupExposureUI() {
        if( MyDebug.LOG )
            Log.d(TAG, "setupExposureUI");

        main_activity.enableExposureOnBackPressedCallback(true); // so that back button will close the exposure UI instead of exiting the application

        test_ui_buttons.clear();
        final SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(main_activity);
        final Preview preview = main_activity.getPreview();
        ImageButton view = main_activity.findViewById(R.id.exposure);
        view.setImageResource(R.drawable.ic_exposure_red_48dp);
        View sliders_container = main_activity.findViewById(R.id.sliders_container);
        sliders_container.setVisibility(View.VISIBLE);
        Animation animation = AnimationUtils.loadAnimation(main_activity, R.anim.fade_in);
        sliders_container.startAnimation(animation);
        ViewGroup iso_buttons_container = main_activity.findViewById(R.id.iso_buttons);
        iso_buttons_container.removeAllViews();
        List<String> supported_isos;
        if( preview.isVideoRecording() ) {
            supported_isos = null;
        }
        else if( preview.supportsISORange() ) {
            if( MyDebug.LOG )
                Log.d(TAG, "supports ISO range");
            int min_iso = preview.getMinimumISO();
            int max_iso = preview.getMaximumISO();
            List<String> values = new ArrayList<>();
            values.add(CameraController.ISO_DEFAULT);
            values.add(manual_iso_value);
            iso_button_manual_index = 1; // must match where we place the manual button!
            int [] iso_values = {50, 100, 200, 400, 800, 1600, 3200, 6400};
            values.add(ISOToButtonText(min_iso));
            for(int iso_value : iso_values) {
                if( iso_value > min_iso && iso_value < max_iso ) {
                    values.add(ISOToButtonText(iso_value));
                }
            }
            values.add(ISOToButtonText(max_iso));
            supported_isos = values;
        }
        else {
            supported_isos = preview.getSupportedISOs();
            iso_button_manual_index = -1;
        }
        String current_iso = sharedPreferences.getString(PreferenceKeys.ISOPreferenceKey, CameraController.ISO_DEFAULT);
        // if the manual ISO value isn't one of the "preset" values, then instead highlight the manual ISO icon
        if( !current_iso.equals(CameraController.ISO_DEFAULT) && supported_isos != null && supported_isos.contains(manual_iso_value) && !supported_isos.contains(current_iso) )
            current_iso = manual_iso_value;


        int total_width_dp = 280;
        int max_width_dp = getMaxHeightDp(true);
        if( total_width_dp > max_width_dp )
            total_width_dp = max_width_dp;
        if( MyDebug.LOG )
            Log.d(TAG, "total_width_dp: " + total_width_dp);

        // n.b., we hardcode the string "ISO" as this isn't a user displayed string, rather it's used to filter out "ISO" included in old Camera API parameters
        iso_buttons = PopupView.createButtonOptions(iso_buttons_container, main_activity, total_width_dp, test_ui_buttons, supported_isos, -1, -1, "ISO", false, current_iso, 0, "TEST_ISO", new PopupView.ButtonOptionsPopupListener() {
            @Override
            public void onClick(String option) {
                if( MyDebug.LOG )
                    Log.d(TAG, "clicked iso: " + option);
                SharedPreferences.Editor editor = sharedPreferences.edit();
                String old_iso = sharedPreferences.getString(PreferenceKeys.ISOPreferenceKey, CameraController.ISO_DEFAULT);
                if( MyDebug.LOG )
                    Log.d(TAG, "old_iso: " + old_iso);
                editor.putString(PreferenceKeys.ISOPreferenceKey, option);
                String toast_option = option;

                if( preview.supportsISORange() ) {
                    if( option.equals(CameraController.ISO_DEFAULT) ) {
                        if( MyDebug.LOG )
                            Log.d(TAG, "switched from manual to auto iso");
                        // also reset exposure time when changing from manual to auto from the popup menu:
                        editor.putLong(PreferenceKeys.ExposureTimePreferenceKey, CameraController.EXPOSURE_TIME_DEFAULT);
                        editor.apply();
                        preview.showToast(null, "ISO: " + toast_option, 0, true); // supply offset_y_dp to be consistent with preview.setExposure(), preview.setISO()
                        main_activity.updateForSettings(true, ""); // already showed the toast, so block from showing again
                    }
                    else if( old_iso.equals(CameraController.ISO_DEFAULT) ) {
                        if( MyDebug.LOG )
                            Log.d(TAG, "switched from auto to manual iso");
                        if( option.equals("m") ) {
                            // if we used the generic "manual", then instead try to preserve the current iso if it exists
                            if( preview.getCameraController() != null && preview.getCameraController().captureResultHasIso() ) {
                                int iso = preview.getCameraController().captureResultIso();
                                if( MyDebug.LOG )
                                    Log.d(TAG, "apply existing iso of " + iso);
                                editor.putString(PreferenceKeys.ISOPreferenceKey, String.valueOf(iso));
                                toast_option = String.valueOf(iso);
                            }
                            else {
                                if( MyDebug.LOG )
                                    Log.d(TAG, "no existing iso available");
                                // use a default
                                final int iso = 800;
                                editor.putString(PreferenceKeys.ISOPreferenceKey, "" + iso);
                                toast_option = "" + iso;
                            }
                        }

                        // if changing from auto to manual, preserve the current exposure time if it exists
                        if( preview.getCameraController() != null && preview.getCameraController().captureResultHasExposureTime() ) {
                            long exposure_time = preview.getCameraController().captureResultExposureTime();
                            if( MyDebug.LOG )
                                Log.d(TAG, "apply existing exposure time of " + exposure_time);
                            editor.putLong(PreferenceKeys.ExposureTimePreferenceKey, exposure_time);
                        }
                        else {
                            if( MyDebug.LOG )
                                Log.d(TAG, "no existing exposure time available");
                        }

                        editor.apply();
                        preview.showToast(null, "ISO: " + toast_option, 0, true); // supply offset_y_dp to be consistent with preview.setExposure(), preview.setISO()
                        main_activity.updateForSettings(true, ""); // already showed the toast, so block from showing again
                    }
                    else {
                        if( MyDebug.LOG )
                            Log.d(TAG, "changed manual iso");
                        if( option.equals("m") ) {
                            // if user selected the generic "manual", then just keep the previous non-ISO option
                            if( MyDebug.LOG )
                                Log.d(TAG, "keep existing iso of " + old_iso);
                            editor.putString(PreferenceKeys.ISOPreferenceKey, old_iso);
                        }

                        editor.apply();
                        int iso = preview.parseManualISOValue(option);
                        if( iso >= 0 ) {
                            // if changing between manual ISOs, no need to call updateForSettings, just change the ISO directly (as with changing the ISO via manual slider)
                            //preview.setISO(iso);
                            //updateSelectedISOButton();
                            // rather than set ISO directly, we move the seekbar, and the ISO will be changed via the seekbar listener
                            //SeekBar iso_seek_bar = main_activity.findViewById(R.id.iso_seekbar);
                            HorizontalWheelView iso_wheel = main_activity.findViewById(R.id.iso_wheel);
                            main_activity.getManualSeekbars().setISOProgressBarToClosest(null, iso_wheel, iso);
                        }
                    }
                }
                else {
                    editor.apply();
                    if( preview.getCameraController() != null ) {
                        preview.getCameraController().setISO(option);
                    }
                }

                setupExposureUI();
            }
        });
        if( supported_isos != null ) {
            View iso_container_view = main_activity.findViewById(R.id.iso_container);
            iso_container_view.setVisibility(View.VISIBLE);
        }

        View exposure_seek_bar = main_activity.findViewById(R.id.exposure_container);
        View manual_exposure_seek_bar = main_activity.findViewById(R.id.manual_exposure_container);
        String iso_value = main_activity.getApplicationInterface().getISOPref();
        if( main_activity.getPreview().usingCamera2API() && !iso_value.equals(CameraController.ISO_DEFAULT) ) {
            exposure_seek_bar.setVisibility(View.GONE);

            // with Camera2 API, when using manual ISO we instead show sliders for ISO range and exposure time
            if( main_activity.getPreview().supportsISORange() ) {
                manual_exposure_seek_bar.setVisibility(View.VISIBLE);
                //SeekBar exposure_time_seek_bar = main_activity.findViewById(R.id.exposure_time_seekbar);
                HorizontalWheelView exposure_time_wheel = main_activity.findViewById(R.id.exposure_time_wheel);
                if( main_activity.getPreview().supportsExposureTime() ) {
                    //exposure_time_seek_bar.setVisibility(View.VISIBLE);
                    exposure_time_wheel.setVisibility(View.VISIBLE);
                }
                else {
                    //exposure_time_seek_bar.setVisibility(View.GONE);
                    exposure_time_wheel.setVisibility(View.GONE);
                }
            }
            else {
                manual_exposure_seek_bar.setVisibility(View.GONE);
            }
        }
        else {
            manual_exposure_seek_bar.setVisibility(View.GONE);

            if( main_activity.getPreview().supportsExposures() ) {
                exposure_seek_bar.setVisibility(View.VISIBLE);
            }
            else {
                exposure_seek_bar.setVisibility(View.GONE);
            }
        }

        View manual_white_balance_seek_bar = main_activity.findViewById(R.id.manual_white_balance_container);
        if( main_activity.getPreview().supportsWhiteBalanceTemperature()) {
            // we also show slider for manual white balance, if in that mode
            String white_balance_value = main_activity.getApplicationInterface().getWhiteBalancePref();
            if( main_activity.getPreview().usingCamera2API() && white_balance_value.equals("manual") ) {
                manual_white_balance_seek_bar.setVisibility(View.VISIBLE);
            }
            else {
                manual_white_balance_seek_bar.setVisibility(View.GONE);
            }
        }
        else {
            manual_white_balance_seek_bar.setVisibility(View.GONE);
        }

        //layoutUI(); // needed to update alignment of exposure UI
    }

    /** Returns whether the ISO button with the supplied text is a match for the supplied iso.
     *  Should only be used for Preview.supportsISORange()==true (i.e., full manual ISO).
     */
    public static boolean ISOTextEquals(String button_text, String iso) {
        // Can't use equals(), due to the \n that Popupview.getButtonOptionString() inserts, and
        // also good to make this general in case in future we support other text formats.
        // We really want to check that iso is the last word in button_text.
        if( button_text.endsWith(iso) ) {
            return button_text.length()==iso.length() || Character.isWhitespace( button_text.charAt(button_text.length()-iso.length()-1) );
        }
        return false;
    }

    /** Returns the ISO button text for the supplied iso.
     *  Should only be used for Preview.supportsISORange()==true (i.e., full manual ISO).
     */
    public static String ISOToButtonText(int iso) {
        // n.b., if we change how the ISO is converted to a string for the button, will also need
        // to update updateSelectedISOButton()
        return String.valueOf(iso);
    }

    /** If the exposure panel is open, updates the selected ISO button to match the current ISO value,
     *  if a continuous range of ISO values are supported by the camera.
     */
    public void updateSelectedISOButton() {
        if( MyDebug.LOG )
            Log.d(TAG, "updateSelectedISOButton");
        Preview preview = main_activity.getPreview();
        if( preview.supportsISORange() && isExposureUIOpen() ) {
            SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(main_activity);
            String current_iso = sharedPreferences.getString(PreferenceKeys.ISOPreferenceKey, CameraController.ISO_DEFAULT);
            // if the manual ISO value isn't one of the "preset" values, then instead highlight the manual ISO icon
            if( MyDebug.LOG )
                Log.d(TAG, "current_iso: " + current_iso);
            boolean found = false;
            for(View view : iso_buttons) {
                Button button = (Button)view;
                if( MyDebug.LOG )
                    Log.d(TAG, "button: " + button.getText());
                String button_text = String.valueOf(button.getText());
                if( ISOTextEquals(button_text, current_iso) ) {
                    PopupView.setButtonSelected(button, true);
                    found = true;
                }
                else {
                    PopupView.setButtonSelected(button, false);
                }
            }
            if( !found && !current_iso.equals(CameraController.ISO_DEFAULT) ) {
                if( MyDebug.LOG )
                    Log.d(TAG, "must be manual");
                if( iso_button_manual_index >= 0 && iso_button_manual_index < iso_buttons.size() ) {
                    Button button = (Button)iso_buttons.get(iso_button_manual_index);
                    PopupView.setButtonSelected(button, true);
                }
            }
        }
    }

    public void setSeekbarZoom(int new_zoom) {
        if( MyDebug.LOG )
            Log.d(TAG, "setSeekbarZoom: " + new_zoom);
        SeekBar zoomSeekBar = main_activity.findViewById(R.id.zoom_seekbar);
        if( MyDebug.LOG )
            Log.d(TAG, "progress was: " + zoomSeekBar.getProgress());
        zoomSeekBar.setProgress(main_activity.getPreview().getMaxZoom()-new_zoom);
        if( MyDebug.LOG )
            Log.d(TAG, "progress is now: " + zoomSeekBar.getProgress());
    }

    public void changeSeekbar(int seekBarId, int change) {
        if( MyDebug.LOG )
            Log.d(TAG, "changeSeekbar: " + change);
        SeekBar seekBar = main_activity.findViewById(seekBarId);
        int value = seekBar.getProgress();
        int new_value = value + change;
        if( new_value < 0 )
            new_value = 0;
        else if( new_value > seekBar.getMax() )
            new_value = seekBar.getMax();
        if( MyDebug.LOG ) {
            Log.d(TAG, "value: " + value);
            Log.d(TAG, "new_value: " + new_value);
            Log.d(TAG, "max: " + seekBar.getMax());
        }
        if( new_value != value ) {
            seekBar.setProgress(new_value);
        }
    }

    public void changeWheel(int wheelId, int change) {
        if( MyDebug.LOG )
            Log.d(TAG, "changeSeekbar: " + change);
        HorizontalWheelView wheel = main_activity.findViewById(wheelId);
        int value = wheel.getProgress();
        int new_value = value + change;
        if( new_value < 0 )
            new_value = 0;
        else if( new_value > wheel.getMax() )
            new_value = wheel.getMax();
        if( MyDebug.LOG ) {
            Log.d(TAG, "value: " + value);
            Log.d(TAG, "new_value: " + new_value);
            Log.d(TAG, "max: " + wheel.getMax());
        }
        if( new_value != value ) {
            wheel.setProgress(new_value);
        }
    }

    /** Closes the exposure UI.
     */
    public void closeExposureUI() {
        main_activity.enableExposureOnBackPressedCallback(false);

        ImageButton image_button = main_activity.findViewById(R.id.exposure);
        image_button.setImageResource(R.drawable.ic_exposure_white_48dp);

        clearRemoteControlForExposureUI(); // must be called before we actually close the exposure panel
        View view = main_activity.findViewById(R.id.sliders_container);
        view.setVisibility(View.GONE);
        view = main_activity.findViewById(R.id.iso_container);
        view.setVisibility(View.GONE);
        view = main_activity.findViewById(R.id.exposure_container);
        view.setVisibility(View.GONE);
        view = main_activity.findViewById(R.id.manual_exposure_container);
        view.setVisibility(View.GONE);
        view = main_activity.findViewById(R.id.manual_white_balance_container);
        view.setVisibility(View.GONE);
    }

    public void setPopupIcon() {
        if( MyDebug.LOG )
            Log.d(TAG, "setPopupIcon");
        ImageButton popup = main_activity.findViewById(R.id.popup);
        String flash_value = main_activity.getPreview().getCurrentFlashValue();
        if( MyDebug.LOG )
            Log.d(TAG, "flash_value: " + flash_value);
        if( main_activity.getMainUI().getOnScreenIcons().showCycleFlashIcon() ) {
            popup.setImageResource(R.drawable.popup);
        }
        else if( flash_value != null && flash_value.equals("flash_off") ) {
            popup.setImageResource(R.drawable.popup_flash_off);
        }
        else if( flash_value != null && ( flash_value.equals("flash_torch") || flash_value.equals("flash_frontscreen_torch") ) ) {
            popup.setImageResource(R.drawable.popup_flash_torch);
        }
        else if( flash_value != null && ( flash_value.equals("flash_auto") || flash_value.equals("flash_frontscreen_auto") ) ) {
            popup.setImageResource(R.drawable.popup_flash_auto);
        }
        else if( flash_value != null && ( flash_value.equals("flash_on") || flash_value.equals("flash_frontscreen_on") ) ) {
            popup.setImageResource(R.drawable.popup_flash_on);
        }
        else if( flash_value != null && flash_value.equals("flash_red_eye") ) {
            popup.setImageResource(R.drawable.popup_flash_red_eye);
        }
        else {
            popup.setImageResource(R.drawable.popup);
        }
    }

    public void closePopup() {
        if( MyDebug.LOG )
            Log.d(TAG, "close popup");

        main_activity.enablePopupOnBackPressedCallback(false);

        if( popupIsOpen() ) {
            clearRemoteControlForPopup(); // must be called before we set popup_view_is_open to false; and before clearSelectionState() so we know which highlighting to disable
            clearSelectionState();

            popup_view_is_open = false;
            /* Not destroying the popup doesn't really gain any performance.
             * Also there are still outstanding bugs to fix if we wanted to do this:
             *   - Not resetting the popup menu when switching between photo and video mode. See test testVideoPopup().
             *   - When changing options like flash/focus, the new option isn't selected when reopening the popup menu. See test
             *     testPopup().
             *   - Changing settings potentially means we have to recreate the popup, so the natural place to do this is in
             *     MainActivity.updateForSettings(), but doing so makes the popup close when checking photo or video resolutions!
             *     See test testSwitchResolution().
             */
            if( cache_popup && !force_destroy_popup ) {
                popup_view.setVisibility(View.GONE);
            }
            else {
                destroyPopup();
            }
            main_activity.initImmersiveMode(); // to reset the timer when closing the popup
        }
    }

    public boolean popupIsOpen() {
        return popup_view_is_open;
    }

    public boolean selectingIcons() {
        return mSelectingIcons;
    }

    public boolean selectingLines() {
        return mSelectingLines;
    }

    public void destroyPopup() {
        if( MyDebug.LOG )
            Log.d(TAG, "destroyPopup");
        force_destroy_popup = false;
        if( popupIsOpen() ) {
            closePopup();
        }
        ViewGroup popup_container = main_activity.findViewById(R.id.popup_container);
        popup_container.removeAllViews();
        popup_view = null;
    }

    /**
     * Higlights the next LinearLayout view
     */
    private void highlightPopupLine(boolean highlight, boolean goUp) {
        if( MyDebug.LOG ) {
            Log.d(TAG, "highlightPopupLine");
            Log.d(TAG, "highlight: " + highlight);
            Log.d(TAG, "goUp: " + goUp);
        }
        if (!popupIsOpen()) { // Safety check
            clearSelectionState();
            return;
        }
        final ViewGroup popup_container = main_activity.findViewById(R.id.popup_container);
        Rect scrollBounds = new Rect();
        popup_container.getDrawingRect(scrollBounds);
        final LinearLayout inside = (LinearLayout) popup_container.getChildAt(0);
        if (inside == null)
            return; // Safety check
        int count = inside.getChildCount();
        boolean foundLine = false;
        while (!foundLine) {
            // Ensure we stay within our bounds:
            mPopupLine = (mPopupLine + count ) % count;
            View v = inside.getChildAt(mPopupLine);
            if( MyDebug.LOG )
                Log.d(TAG, "line: " + mPopupLine + " view: " + v);
            // to test example with HorizontalScrollView, see popup menu on Nokia 8 with Camera2 API, the flash icons row uses a HorizontalScrollView
            if( v instanceof HorizontalScrollView && ((HorizontalScrollView) v).getChildCount() > 0 )
                v = ((HorizontalScrollView) v).getChildAt(0);
            if (v.isShown() && v instanceof LinearLayout ) {
                if (highlight) {
                    v.setBackgroundColor(highlightColor);
                    //v.setAlpha(0.3f);
                    if (v.getBottom() > scrollBounds.bottom || v.getTop() < scrollBounds.top)
                        popup_container.scrollTo(0, v.getTop());
                    mHighlightedLine = (LinearLayout) v;
                } else {
                    v.setBackgroundColor(Color.TRANSPARENT);
                    v.setAlpha(1f);
                }
                foundLine = true;
                if( MyDebug.LOG )
                    Log.d(TAG, "found at line: " + foundLine);
            } else {
                mPopupLine += goUp ? -1 : 1;
            }
        }
        if( MyDebug.LOG )
            Log.d(TAG,"Current line: " + mPopupLine);
    }

    /**
     * Highlights an icon on a horizontal line, such as flash mode,
     * focus mode, etc. Checks that the popup is open in case it is
     * wrongly called, so that it doesn't crash the app.
     */
    private void highlightPopupIcon(boolean highlight, boolean goLeft) {
        if( MyDebug.LOG ) {
            Log.d(TAG, "highlightPopupIcon");
            Log.d(TAG, "highlight: " + highlight);
            Log.d(TAG, "goLeft: " + goLeft);
        }
        if (!popupIsOpen()) { // Safety check
            clearSelectionState();
            return;
        }
        highlightPopupLine(false, false);
        int count = mHighlightedLine.getChildCount();
        boolean foundIcon = false;
        while (!foundIcon) {
            // Ensure we stay within our bounds:
            // (careful, modulo in Java will allow negative numbers, hence the line below:
            mPopupIcon= (mPopupIcon + count ) % count;
            View v = mHighlightedLine.getChildAt(mPopupIcon);
            if( MyDebug.LOG )
                Log.d(TAG, "row: " + mPopupIcon + " view: " + v);
            if (v instanceof ImageButton || v instanceof Button ) {
                if (highlight) {
                    v.setBackgroundColor(highlightColor);
                    //v.setAlpha(0.5f);
                    mHighlightedIcon = v;
                    mSelectingIcons = true;
                } else {
                    v.setBackgroundColor(Color.TRANSPARENT);
                }
                if( MyDebug.LOG )
                    Log.d(TAG, "found icon at row: " + mPopupIcon);
                foundIcon = true;
            } else {
                mPopupIcon+= goLeft ? -1 : 1;
            }
        }
    }

    /**
     * Select the next line on the settings popup. Called by MainActivity
     * when receiving a remote control command.
     */
    private void nextPopupLine() {
        highlightPopupLine(false, false);
        mPopupLine++;
        highlightPopupLine(true, false);
    }

    private void previousPopupLine() {
        highlightPopupLine(false, true);
        mPopupLine--;
        highlightPopupLine(true, true);
    }

    private void nextPopupIcon() {
        highlightPopupIcon(false, false);
        mPopupIcon++;
        highlightPopupIcon(true, false);
    }

    private void previousPopupIcon() {
        highlightPopupIcon(false, true);
        mPopupIcon--;
        highlightPopupIcon(true, true);
    }

    /**
     * Simulates a press on the currently selected icon
     */
    private void clickSelectedIcon() {
        if( MyDebug.LOG )
            Log.d(TAG, "clickSelectedIcon: " + mHighlightedIcon);
        if (mHighlightedIcon != null) {
            mHighlightedIcon.callOnClick();
        }
    }

    /**
     * Ensure all our selection tracking variables are cleared when we
     * exit menu selection (used in remote control mode)
     */
    private void clearSelectionState() {
        if( MyDebug.LOG )
            Log.d(TAG, "clearSelectionState");
        mPopupLine = 0;
        mPopupIcon = 0;
        mSelectingIcons = false;
        mSelectingLines = false;
        mHighlightedIcon= null;
        mHighlightedLine = null;
    }

    /**
     * Opens or closes the settings popup on the camera preview. The popup that
     * differs depending whether we're in photo or video mode
     */
    public void togglePopupSettings() {
        final ViewGroup popup_container = main_activity.findViewById(R.id.popup_container);
        if( popupIsOpen() ) {
            closePopup();
            return;
        }
        if( main_activity.getPreview().getCameraController() == null ) {
            if( MyDebug.LOG )
                Log.d(TAG, "camera not opened!");
            return;
        }
        else if( main_activity.getPreview().isPreviewStarting() ) {
            if( MyDebug.LOG )
                Log.d(TAG, "preview is starting!");
            // risk if preview is currently opening on background thread - don't want to open popup menu that would allow being
            // able to change settings that would then require restarting the preview
            // still allow opening popup if preview is not started (but not starting in background) - in practice this means the
            // preview failed to start, so can be useful to allow opening the popup to change modes (in case failing to start is
            // due to a specific photo mode or other setting)
            return;
        }

        if( MyDebug.LOG )
            Log.d(TAG, "open popup");

        main_activity.enablePopupOnBackPressedCallback(true); // so that back button will close the popup instead of exiting the application

        closeExposureUI();
        main_activity.getPreview().cancelTimer(); // best to cancel any timer, in case we take a photo while settings window is open, or when changing settings
        main_activity.stopAudioListeners();

        final long time_s = System.currentTimeMillis();

        {
            // prevent popup being transparent
            popup_container.setBackgroundColor(Color.argb(230, 0, 0, 0));
        }

        if( popup_view == null ) {
            if( MyDebug.LOG )
                Log.d(TAG, "create new popup_view");
            test_ui_buttons.clear();
            popup_view = new PopupView(main_activity);
            popup_container.addView(popup_view);
        }
        else {
            if( MyDebug.LOG )
                Log.d(TAG, "use cached popup_view");
            popup_view.setVisibility(View.VISIBLE);
        }
        popup_view_is_open = true;

        if (main_activity.getBluetoothRemoteControl().remoteEnabled()) {
            initRemoteControlForPopup();
        }

        // need to call layoutUI to make sure the new popup is oriented correctly
        // but need to do after the layout has been done, so we have a valid width/height to use
        // n.b., even though we only need the portion of layoutUI for the popup container, there
        // doesn't seem to be any performance benefit in only calling that part
        popup_container.getViewTreeObserver().addOnGlobalLayoutListener(
                new OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        if( MyDebug.LOG )
                            Log.d(TAG, "onGlobalLayout()");
                        if( MyDebug.LOG )
                            Log.d(TAG, "time after global layout: " + (System.currentTimeMillis() - time_s));
                        layoutUI(true);
                        if( MyDebug.LOG )
                            Log.d(TAG, "time after layoutUI: " + (System.currentTimeMillis() - time_s));
                        // stop listening - only want to call this once!
                        popup_container.getViewTreeObserver().removeOnGlobalLayoutListener(this);

                        UIPlacement ui_placement = computeUIPlacement();
                        MainActivity.SystemOrientation system_orientation = main_activity.getSystemOrientation();
                        float pivot_x;
                        float pivot_y;
                        switch( ui_placement ) {
                            case UIPLACEMENT_TOP:
                                if( main_activity.getPreview().getUIRotation() == 270 ) {
                                    // portrait (when not locked)
                                    pivot_x = 0.0f;
                                    pivot_y = 1.0f;
                                }
                                else if( system_orientation == MainActivity.SystemOrientation.REVERSE_LANDSCAPE ) {
                                    pivot_x = 1.0f;
                                    pivot_y = 1.0f;
                                }
                                else {
                                    pivot_x = 0.0f;
                                    pivot_y = 0.0f;
                                }
                                break;
                            case UIPLACEMENT_LEFT:
                                if( system_orientation == MainActivity.SystemOrientation.PORTRAIT ) {
                                    pivot_x = 0.0f;
                                    pivot_y = 1.0f;
                                }
                                else if( system_orientation == MainActivity.SystemOrientation.REVERSE_LANDSCAPE ) {
                                    pivot_x = 0.0f;
                                    pivot_y = 0.0f;
                                }
                                else {
                                    pivot_x = 1.0f;
                                    pivot_y = 1.0f;
                                }
                                break;
                            default:
                                if( system_orientation == MainActivity.SystemOrientation.PORTRAIT ) {
                                    pivot_x = 1.0f;
                                    pivot_y = 1.0f;
                                }
                                else if( system_orientation == MainActivity.SystemOrientation.REVERSE_LANDSCAPE ) {
                                    pivot_x = 0.0f;
                                    pivot_y = 1.0f;
                                }
                                else {
                                    pivot_x = 1.0f;
                                    pivot_y = 0.0f;
                                }
                                break;
                        }
                        ScaleAnimation animation = new ScaleAnimation(0.0f, 1.0f, 0.0f, 1.0f, Animation.RELATIVE_TO_SELF, pivot_x, Animation.RELATIVE_TO_SELF, pivot_y);
                        animation.setDuration(200);
                        //popup_container.setAnimation(animation);
                        AlphaAnimation fade_animation = new AlphaAnimation(0.0f, 1.0f);
                        fade_animation.setDuration(200);
                        AnimationSet animation_set = new AnimationSet(false);
                        animation_set.addAnimation(animation);
                        animation_set.addAnimation(fade_animation);
                        popup_container.setAnimation(animation_set);
                    }
                }
        );

        if( MyDebug.LOG )
            Log.d(TAG, "time to create popup: " + (System.currentTimeMillis() - time_s));
    }

    private void initRemoteControlForPopup() {
        if( MyDebug.LOG )
            Log.d(TAG, "initRemoteControlForPopup");
        if( popupIsOpen() ) { // just in case
            // For remote control, we want to highlight lines and icons on the popup view
            // so that we can control those just with the up/down buttons and "OK"
            clearSelectionState();
            remote_control_mode = true;
            mSelectingLines = true;
            highlightPopupLine(true, false);
        }
    }

    private void clearRemoteControlForPopup() {
        if( MyDebug.LOG )
            Log.d(TAG, "clearRemoteControlForPopup");
        if( popupIsOpen() && remote_control_mode ) {
            remote_control_mode = false;

            // reset highlighting
            final ViewGroup popup_container = main_activity.findViewById(R.id.popup_container);
            Rect scrollBounds = new Rect();
            popup_container.getDrawingRect(scrollBounds);
            final LinearLayout inside = (LinearLayout) popup_container.getChildAt(0);
            if( inside == null )
                return; // Safety check
            View v = inside.getChildAt(mPopupLine);
            if( v.isShown() && v instanceof LinearLayout ) {
                if( MyDebug.LOG )
                    Log.d(TAG, "reset " + mPopupLine + "th view: " + v);
                v.setBackgroundColor(Color.TRANSPARENT);
                v.setAlpha(1f);
            }
            if( mHighlightedLine != null ) {
                v = mHighlightedLine.getChildAt(mPopupIcon);
                if( v instanceof ImageButton || v instanceof Button ) {
                    v.setBackgroundColor(Color.TRANSPARENT);
                }
            }
			/*for(int i=0;i<inside.getChildCount();i++) {
				View v = inside.getChildAt(i);
				if( v.isShown() && v instanceof LinearLayout ) {
					if( MyDebug.LOG )
						Log.d(TAG, "reset " + i + "th view: " + v);
					v.setBackgroundColor(Color.TRANSPARENT);
					v.setAlpha(1f);
				}
			}*/
        }
    }

    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if( MyDebug.LOG )
            Log.d(TAG, "onKeyDown: " + keyCode);
        switch( keyCode ) {
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS: // media codes are for "selfie sticks" buttons
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_STOP:
            {
                if( keyCode == KeyEvent.KEYCODE_VOLUME_UP )
                    keydown_volume_up = true;
                else if( keyCode == KeyEvent.KEYCODE_VOLUME_DOWN )
                    keydown_volume_down = true;

                SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(main_activity);
                String volume_keys = sharedPreferences.getString(PreferenceKeys.VolumeKeysPreferenceKey, "volume_take_photo");

                if((keyCode==KeyEvent.KEYCODE_MEDIA_PREVIOUS
                        ||keyCode==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                        ||keyCode==KeyEvent.KEYCODE_MEDIA_STOP)
                        &&!(volume_keys.equals("volume_take_photo"))) {
                    AudioManager audioManager = (AudioManager) main_activity.getSystemService(Context.AUDIO_SERVICE);
                    if(audioManager==null) break;
                    if(!audioManager.isWiredHeadsetOn()) break; // isWiredHeadsetOn() is deprecated, but comment says "Use only to check is a headset is connected or not."
                }

                switch(volume_keys) {
                    case "volume_take_photo":
                        boolean done = false;
                        if( keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && main_activity.getPreview().isVideoRecording() ) {
                            done = true;
                            main_activity.pauseVideo();
                        }
                        if( !done ) {
                            main_activity.takePicture(false);
                        }
                        return true;
                    case "volume_focus":
                        if(keydown_volume_up && keydown_volume_down) {
                            if (MyDebug.LOG)
                                Log.d(TAG, "take photo rather than focus, as both volume keys are down");
                            main_activity.takePicture(false);
                        }
                        else if (main_activity.getPreview().getCurrentFocusValue() != null && main_activity.getPreview().getCurrentFocusValue().equals("focus_mode_manual2")) {
                            if(keyCode == KeyEvent.KEYCODE_VOLUME_UP)
                                main_activity.changeFocusDistance(-1, false);
                            else
                                main_activity.changeFocusDistance(1, false);
                        }
                        else {
                            // important not to repeatedly request focus, even though main_activity.getPreview().requestAutoFocus() will cancel, as causes problem if key is held down (e.g., flash gets stuck on)
                            // also check DownTime vs EventTime to prevent repeated focusing whilst the key is held down
                            if(event.getDownTime() == event.getEventTime() && !main_activity.getPreview().isFocusWaiting()) {
                                if(MyDebug.LOG)
                                    Log.d(TAG, "request focus due to volume key");
                                main_activity.getPreview().requestAutoFocus();
                            }
                        }
                        return true;
                    case "volume_zoom":
                        if(keyCode == KeyEvent.KEYCODE_VOLUME_UP)
                            main_activity.zoomIn();
                        else
                            main_activity.zoomOut();
                        return true;
                    case "volume_exposure":
                        if(main_activity.getPreview().getCameraController() != null) {
                            String value = sharedPreferences.getString(PreferenceKeys.ISOPreferenceKey, CameraController.ISO_DEFAULT);
                            boolean manual_iso = !value.equals(CameraController.ISO_DEFAULT);
                            if(keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                                if(manual_iso) {
                                    main_activity.changeISO(1);
                                }
                                else
                                    main_activity.changeExposure(1);
                            }
                            else {
                                if(manual_iso) {
                                    main_activity.changeISO(-1);
                                }
                                else
                                    main_activity.changeExposure(-1);
                            }
                        }
                        return true;
                    case "volume_auto_stabilise":
                        if( main_activity.supportsAutoStabilise() ) {
                            boolean auto_stabilise = sharedPreferences.getBoolean(PreferenceKeys.AutoStabilisePreferenceKey, false);
                            auto_stabilise = !auto_stabilise;
                            SharedPreferences.Editor editor = sharedPreferences.edit();
                            editor.putBoolean(PreferenceKeys.AutoStabilisePreferenceKey, auto_stabilise);
                            editor.apply();
                            String message = main_activity.getResources().getString(R.string.preference_auto_stabilise) + ": " + main_activity.getResources().getString(auto_stabilise ? R.string.on : R.string.off);
                            main_activity.getPreview().showToast(main_activity.getChangedAutoStabiliseToastBoxer(), message, true);
                            main_activity.getApplicationInterface().getDrawPreview().updateSettings(); // because we cache the auto-stabilise setting
                            this.destroyPopup(); // need to recreate popup in order to update the auto-level checkbox
                        }
                        else if( !main_activity.deviceSupportsAutoStabilise() ) {
                            // n.b., need to check deviceSupportsAutoStabilise() - if we're in e.g. Panorama mode, we shouldn't display a toast (as then supportsAutoStabilise() returns false even if auto-level is supported on the device)
                            main_activity.getPreview().showToast(main_activity.getChangedAutoStabiliseToastBoxer(), R.string.auto_stabilise_not_supported);
                        }
                        return true;
                    case "volume_really_nothing":
                        // do nothing, but still return true so we don't change volume either
                        return true;
                }
                // else do nothing here, but still allow changing of volume (i.e., the default behaviour)
                break;
            }
            case KeyEvent.KEYCODE_MENU:
            {
                // needed to support hardware menu button
                // tested successfully on Samsung S3 (via RTL)
                // see http://stackoverflow.com/questions/8264611/how-to-detect-when-user-presses-menu-key-on-their-android-device
                main_activity.openSettings();
                return true;
            }
            case KeyEvent.KEYCODE_CAMERA:
            {
                if( event.getRepeatCount() == 0 ) {
                    main_activity.takePicture(false);
                    return true;
                }
            }
            case KeyEvent.KEYCODE_FOCUS:
            {
                // important not to repeatedly request focus, even though main_activity.getPreview().requestAutoFocus() will cancel - causes problem with hardware camera key where a half-press means to focus
                // also check DownTime vs EventTime to prevent repeated focusing whilst the key is held down - see https://sourceforge.net/p/opencamera/tickets/174/ ,
                // or same issue above for volume key focus
                if( event.getDownTime() == event.getEventTime() && !main_activity.getPreview().isFocusWaiting() ) {
                    if( MyDebug.LOG )
                        Log.d(TAG, "request focus due to focus key");
                    main_activity.getPreview().requestAutoFocus();
                }
                return true;
            }
            case KeyEvent.KEYCODE_ZOOM_IN:
            case KeyEvent.KEYCODE_PLUS:
            case KeyEvent.KEYCODE_NUMPAD_ADD:
            {
                main_activity.zoomIn();
                return true;
            }
            case KeyEvent.KEYCODE_ZOOM_OUT:
            case KeyEvent.KEYCODE_MINUS:
            case KeyEvent.KEYCODE_NUMPAD_SUBTRACT:
            {
                main_activity.zoomOut();
                return true;
            }
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_NUMPAD_5:
            case KeyEvent.KEYCODE_DPAD_CENTER:   // PonyDroidOS: the d-pad centre, 0 and the side key (F12, lid open) shoot
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_0:
            case KeyEvent.KEYCODE_F12:
            {
                if( keyCode != KeyEvent.KEYCODE_SPACE && keyCode != KeyEvent.KEYCODE_NUMPAD_5 && (popupIsOpen() || isExposureUIOpen()) && !remote_control_mode ) {
                    // PonyDroidOS: with a popup up, the centre key picks in it like a remote's OK
                    if( popupIsOpen() ) initRemoteControlForPopup(); else initRemoteControlForExposureUI();
                    return true;
                }
                if( isExposureUIOpen() && remote_control_mode ) {
                    commandMenuExposure();
                    return true;
                }
                else if( popupIsOpen() && remote_control_mode ) {
                    commandMenuPopup();
                    return true;
                }
                else if( keyCode == KeyEvent.KEYCODE_SPACE || keyCode == KeyEvent.KEYCODE_NUMPAD_5 ) {
                    if( event.getRepeatCount() == 0 ) main_activity.takePicture(false);
                    return true;
                }
                else {   // PonyDroidOS: tap = focus then shoot (centre) or shoot (0, side key); hold = focus and keep shooting
                    if( event.getRepeatCount() == 0 ) ponyShutterDown(keyCode);
                    return true;
                }
            }
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_NUMPAD_8:
                //case KeyEvent.KEYCODE_VOLUME_UP: // test
                if( !remote_control_mode ) {
                    if( popupIsOpen() ) {
                        initRemoteControlForPopup();
                        return true;
                    }
                    else if( isExposureUIOpen() ) {
                        initRemoteControlForExposureUI();
                        return true;
                    }
                }
                else if( processRemoteUpButton() )
                    return true;
                if( !remote_control_mode && !popupIsOpen() && !isExposureUIOpen() ) { main_activity.zoomIn(); return true; }   // PonyDroidOS: up = zoom in
                break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_NUMPAD_2:
                //case KeyEvent.KEYCODE_VOLUME_DOWN: // test
                if( !remote_control_mode ) {
                    if( popupIsOpen() ) {
                        initRemoteControlForPopup();
                        return true;
                    }
                    else if( isExposureUIOpen() ) {
                        initRemoteControlForExposureUI();
                        return true;
                    }
                }
                else if( processRemoteDownButton() )
                    return true;
                if( !remote_control_mode && !popupIsOpen() && !isExposureUIOpen() ) { main_activity.zoomOut(); return true; }   // PonyDroidOS: down = zoom out
                break;
            case KeyEvent.KEYCODE_BACK:   // PonyDroidOS: Back stops a QR scan first
                if( ponyQr ) { ponyStopQr(); return true; }
                if( main_activity.ponyOverlay != null && main_activity.ponyOverlay.lesson() != null ) { main_activity.ponyOverlay.lesson().close(); return true; }
                break;
            case KeyEvent.KEYCODE_1:   // PonyDroidOS: the digit badges on the controls
            case KeyEvent.KEYCODE_2:
            case KeyEvent.KEYCODE_3:
            case KeyEvent.KEYCODE_4:
            case KeyEvent.KEYCODE_5:
            case KeyEvent.KEYCODE_6:
            case KeyEvent.KEYCODE_7:
            case KeyEvent.KEYCODE_8:
            case KeyEvent.KEYCODE_9: {
                if( event.getRepeatCount() != 0 || popupIsOpen() ) return true;
                if( keyCode == KeyEvent.KEYCODE_9 ) {   // the outer screen viewfinder, lid open: on / off
                    android.content.SharedPreferences sp9 = PreferenceManager.getDefaultSharedPreferences(main_activity);
                    boolean on9 = !sp9.getBoolean("pony_outer_vf", false);
                    sp9.edit().putBoolean("pony_outer_vf", on9).apply();
                    ponyVfSync();
                    if( main_activity.ponyOverlay != null ) main_activity.ponyOverlay.invalidate();
                    return true;
                }
                if( keyCode == KeyEvent.KEYCODE_7 ) { if( !main_activity.getPreview().isVideo() ) PonyMenus.sizeMenu(main_activity); else main_activity.openSettings(); return true; }
                if( keyCode == KeyEvent.KEYCODE_8 ) {   // metering: centre <-> whole frame
                    android.content.SharedPreferences sp8 = PreferenceManager.getDefaultSharedPreferences(main_activity);
                    boolean whole = !"whole".equals(sp8.getString("pony_metering", "centre"));
                    sp8.edit().putString("pony_metering", whole ? "whole" : "centre").apply();
                    net.sourceforge.opencamera.MyApplicationInterface.ponyMetering(main_activity);
                    main_activity.getPreview().showToast(tr(R.string.pony_metering_2, whole ? tr(R.string.pony_whole_frame_2) : "centre"), true);
                    return true;
                }
                int[] ids = {R.id.exposure_lock, R.id.exposure, R.id.cycle_flash, R.id.switch_video, R.id.switch_camera, R.id.gallery};
                View v = main_activity.findViewById(ids[keyCode - KeyEvent.KEYCODE_1]);
                switch( keyCode ) {
                    case KeyEvent.KEYCODE_1: ponyCycleTimer(); break;   // the top row's Timer
                    case KeyEvent.KEYCODE_2: PonyMenus.exposureMenu(main_activity); break;   // a system menu, not the slider panel
                    case KeyEvent.KEYCODE_3: ponyCycleGrid(); break;   // the top row's Grid
                    case KeyEvent.KEYCODE_4: main_activity.clickedSwitchVideo(null); ponySyncChip(); break;
                    case KeyEvent.KEYCODE_5:   // a QR code just seen: open it; otherwise switch camera
                        if( ponyQrFound != null && android.os.SystemClock.uptimeMillis() - ponyQrFoundAt < 6000 ) { String t = ponyQrFound; ponyQrFound = null; ponyQrDialog(t); }
                        else main_activity.clickedSwitchCamera(v);
                        break;
                    case KeyEvent.KEYCODE_6: main_activity.clickedGallery(null); break;
                }
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_LEFT:   // PonyDroidOS: the mode wheel
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if( main_activity.getPreview().isVideoRecording() ) {   // recording: left = pause / resume, right = a photo
                    if( event.getRepeatCount() == 0 ) {
                        if( keyCode == KeyEvent.KEYCODE_DPAD_LEFT ) {
                            if( Build.VERSION.SDK_INT >= Build.VERSION_CODES.N ) main_activity.pauseVideo();
                        }
                        else if( main_activity.getPreview().supportsPhotoVideoRecording() && main_activity.getApplicationInterface().usePhotoVideoRecording() )
                            main_activity.takePicture(true);
                    }
                    return true;
                }
                if( popupIsOpen() || isExposureUIOpen() )
                    break;
                if( event.getRepeatCount() == 0 )
                    ponyTurnWheel(keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                return true;
            case KeyEvent.KEYCODE_FUNCTION:
            case KeyEvent.KEYCODE_NUMPAD_MULTIPLY:
                togglePopupSettings();
                return true;
            case KeyEvent.KEYCODE_STAR:   // PonyDroidOS: * = the quick menu, as a system dialog
                if( event.getRepeatCount() == 0 ) { if( ponyQr ) ponyStopQr(); PonyMenus.quickMenu(main_activity); }
                return true;
            case KeyEvent.KEYCODE_POUND:   // PonyDroidOS: # = settings
                main_activity.openSettings();
                return true;
            case KeyEvent.KEYCODE_SLASH:
            case KeyEvent.KEYCODE_NUMPAD_DIVIDE:
                toggleExposureUI();
                break;
        }
        return false;
    }

    // ---------------------------------------------------------------- PonyDroidOS: the mode wheel
    /** One stop on the wheel: label, then "photo" (Auto), "scene:<mode>", "hdr", "pano" or "video". Built from what
     *  this camera can do, so modes it can't do are left out. */
    private java.util.List<String[]> ponyWheelCache;   // the last full wheel, for while the camera reopens
    private java.util.List<String[]> ponyWheel() {
        java.util.List<String> scenes = main_activity.getPreview().getSupportedSceneModes();
        if( scenes == null || main_activity.getPreview().getCameraController() == null )
            return ponyWheelCache;   // camera not open (yet): null until we've seen it once
        java.util.List<String[]> w = new java.util.ArrayList<>();
        w.add(new String[]{tr(R.string.pony_auto), "photo"});
        {   // an old HAL night scene from before: becomes our Night (next time the camera opens)
            android.content.SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(main_activity);
            if( "night".equals(sp.getString(PreferenceKeys.SceneModePreferenceKey, "auto")) )
                sp.edit().putString(PreferenceKeys.SceneModePreferenceKey, "auto").putBoolean("pony_night", true).apply();
        }
        w.add(new String[]{tr(R.string.pony_night), "pnight"});   // PonyDroidOS: our own (the HAL's night scene turns autofocus off and pumps)
        String[][] wanted = {{tr(R.string.pony_sport), "sports"}, {tr(R.string.pony_portrait), "portrait"}, {tr(R.string.pony_landscape), "landscape"},
                {tr(R.string.pony_sunset), "sunset"}, {tr(R.string.pony_party), "party"}, {tr(R.string.pony_snow), "snow"}, {tr(R.string.pony_beach), "beach"}, {tr(R.string.pony_fireworks), "fireworks"}};
        for( String[] sc : wanted )
            if( scenes != null && scenes.contains(sc[1]) ) w.add(new String[]{sc[0], "scene:" + sc[1]});
        w.add(new String[]{tr(R.string.pony_document), "doc"});   // PonyDroidOS: a clean black-and-white copy of papers
        if( main_activity.supportsHDR() ) w.add(new String[]{"HDR", "hdr"});
        if( main_activity.supportsPanorama() ) w.add(new String[]{tr(R.string.pony_panorama), "pano"});
        w.add(new String[]{tr(R.string.pony_video), "video"});
        ponyWheelCache = w;
        return w;
    }

    /** Which stop the camera is on now (from its settings). */
    private int ponyWheelNow(java.util.List<String[]> w) {
        if( w == null ) return 0;
        android.content.SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(main_activity);
        String want;
        if( ponyQr ) want = "qr";
        else if( sp.getBoolean("pony_doc", false) && !main_activity.getPreview().isVideo() ) want = "doc";
        else if( main_activity.getPreview().isVideo() ) want = "video";
        else if( sp.getBoolean("pony_night", false) ) want = "pnight";
        else {
            String pm = sp.getString(PreferenceKeys.PhotoModePreferenceKey, "preference_photo_mode_std");
            String scene = sp.getString(PreferenceKeys.SceneModePreferenceKey, "auto");
            want = "preference_photo_mode_hdr".equals(pm) ? "hdr" : "preference_photo_mode_panorama".equals(pm) ? "pano"
                    : (!"auto".equals(scene) ? "scene:" + scene : "photo");
        }
        for( int i = 0; i < w.size(); i++ ) if( w.get(i)[1].equals(want) ) return i;
        return 0;
    }

    private String ponyPending;   // the stop (its key) the dial is on while you're still turning
    private final Runnable ponyApply = () -> { String k = ponyPending; ponyPending = null; if( k != null ) ponyApplyStop(k); };

    /** Like a real mode dial: the dial turns at once, the camera follows when you stop turning (it used to reopen
     *  the camera on every step, freezing the screen so the dial never showed). */
    private void ponyTurnWheel(int dir) {
        java.util.List<String[]> w = ponyWheel();
        if( w == null ) return;   // the camera hasn't said what it can do yet
        int from = ponyWheelNow(w);
        if( ponyPending != null ) for( int k = 0; k < w.size(); k++ ) if( w.get(k)[1].equals(ponyPending) ) from = k;
        int i = (from + dir + w.size()) % w.size();
        ponyPending = w.get(i)[1];
        java.util.List<String> labels = new java.util.ArrayList<>();
        for( String[] st : w ) labels.add(st[0]);
        if( main_activity.ponyOverlay != null ) main_activity.ponyOverlay.showDial(labels, i, dir);
        View v = main_activity.findViewById(android.R.id.content);
        v.removeCallbacks(ponyApply);
        v.postDelayed(ponyApply, 650);
    }

    private void ponyApplyStop(String key) {
        java.util.List<String[]> w = ponyWheel();
        if( w == null ) return;
        String[] stop = null;
        for( String[] st : w ) if( st[1].equals(key) ) stop = st;
        if( stop == null ) return;
        ponyLandscapeFocus("scene:landscape".equals(key));
        PreferenceManager.getDefaultSharedPreferences(main_activity).edit().putBoolean("pony_doc", "doc".equals(key)).apply();
        if( "doc".equals(key) && "ask".equals(PreferenceManager.getDefaultSharedPreferences(main_activity).getString("pony_doc_keep", "ask")) ) {
            // Jecka (Dec 20): asked once, on first use; changeable in Settings > Photo > Document mode saves
            new android.app.AlertDialog.Builder(PonyMenus.sys(main_activity)).setTitle(tr(R.string.pony_document_mode))
                    .setMessage(tr(R.string.pony_each_photo_gets_a_cleaned_up_black))
                    .setPositiveButton(tr(R.string.pony_only_the_document), (d, w2) -> PreferenceManager.getDefaultSharedPreferences(main_activity).edit().putString("pony_doc_keep", "doc").apply())
                    .setNegativeButton(tr(R.string.pony_keep_both), (d, w2) -> PreferenceManager.getDefaultSharedPreferences(main_activity).edit().putString("pony_doc_keep", "both").apply())
                    .setCancelable(false).show();
        }
        boolean nightChange = "pnight".equals(key) != PreferenceManager.getDefaultSharedPreferences(main_activity).getBoolean("pony_night", false);
        PreferenceManager.getDefaultSharedPreferences(main_activity).edit().putBoolean("pony_night", "pnight".equals(key)).apply();
        if( "doc".equals(key) || "pnight".equals(key) ) key = "photo";   // Document shoots like Auto; the clean-up happens after each photo
        String[] was = w.get(ponyWheelNow(w));
        if( ponyQr ) ponyStopQr();
        // a scene change in Auto-style photo mode: straight to the camera, no reopen, when the camera allows it
        if( stop[1].startsWith("scene:") || stop[1].equals("photo") ) {
            boolean wasPlain = was[1].startsWith("scene:") || was[1].equals("photo");
            net.sourceforge.opencamera.cameracontroller.CameraController cc = main_activity.getPreview().getCameraController();
            if( wasPlain && !nightChange && cc != null && !main_activity.getPreview().isVideo() && !cc.sceneModeAffectsFunctionality() ) {
                String scene = stop[1].startsWith("scene:") ? stop[1].substring(6) : "auto";
                PreferenceManager.getDefaultSharedPreferences(main_activity).edit()
                        .putString(PreferenceKeys.SceneModePreferenceKey, scene).apply();
                cc.setSceneMode(scene);
                ponySyncChip();
                return;
            }
        }
        android.content.SharedPreferences.Editor e = PreferenceManager.getDefaultSharedPreferences(main_activity).edit();
        boolean video = "video".equals(stop[1]);
        if( !video ) {
            e.putString(PreferenceKeys.PhotoModePreferenceKey, "hdr".equals(stop[1]) ? "preference_photo_mode_hdr"
                    : "pano".equals(stop[1]) ? "preference_photo_mode_panorama" : "preference_photo_mode_std");
            e.putString(PreferenceKeys.SceneModePreferenceKey, stop[1].startsWith("scene:") ? stop[1].substring(6) : "auto");
            e.putBoolean(PreferenceKeys.HDRInfoPreferenceKey, true);   // no touch-era info dialogs in the way
            e.putBoolean(PreferenceKeys.PanoramaInfoPreferenceKey, true);
        }
        e.apply();
        if( video != main_activity.getPreview().isVideo() ) main_activity.clickedSwitchVideo(null);
        main_activity.updateForSettings(true);
        ponySyncChip();
    }

    // ---------------------------------------------------------------- PonyDroidOS: the outer screen viewfinder
    /** Up to 30 times a second (Settings > Viewfinder > Outer screen frame rate), the middle band of the viewfinder (128 x 36, greyscale) goes to Outer Lab, which shows it
     *  on the outer screen (only ROM-signed apps can send or receive it). Settings > Viewfinder > Outer screen viewfinder. */
    private boolean ponyVf; private android.graphics.Bitmap ponyVfBmp; private long ponyVfEvery = 33;
    private final int[] ponyVfPx = new int[128 * 36];
    public void ponyVfStart() {
        if( !ponyVfWanted() ) return;
        ponyVf = true;
        int fps = 30;
        try { fps = Integer.parseInt(PreferenceManager.getDefaultSharedPreferences(main_activity).getString("pony_outer_vf_fps", "30")); } catch(Throwable ignored) { }
        ponyVfEvery = 1000 / Math.max(5, Math.min(30, fps));
        View root = main_activity.findViewById(android.R.id.content);
        root.removeCallbacks(ponyVfTick); root.postDelayed(ponyVfTick, 600);
    }
    /** Key 9 / the top row's Outer is about the lid-open mirror; with the lid closed it's the only viewfinder there is. */
    private boolean ponyVfWanted() {
        return main_activity.ponyLidIsClosed() || PreferenceManager.getDefaultSharedPreferences(main_activity).getBoolean("pony_outer_vf", false);
    }
    /** After the lid or the setting changed. */
    public void ponyVfSync() {
        if( ponyVfWanted() ) { if( !ponyVf ) ponyVfStart(); } else ponyVfStop();
    }
    public void ponyVfStop() {
        if( !ponyVf ) return;
        ponyVf = false;
        main_activity.findViewById(android.R.id.content).removeCallbacks(ponyVfTick);
        ponyVfLast = null;
        try {
            main_activity.sendBroadcast(new android.content.Intent("org.ponydroidos.outerlab.VIEWFINDER").setPackage("org.ponydroidos.outerlab").putExtra("end", true));
        } catch(Throwable ignored) { }
    }
    private byte[] ponyVfLast;
    private final Runnable ponyVfTick = new Runnable() {
        @Override public void run() {
            if( !ponyVf ) return;
            View root = main_activity.findViewById(android.R.id.content);
            View v = main_activity.getPreview().getView();
            if( v instanceof android.view.TextureView && v.getWidth() > 0 && main_activity.hasWindowFocus()
                    && main_activity.getPreview().getCameraController() != null ) {
                int bw = 128, bh = Math.max(36, 128 * v.getHeight() / v.getWidth());
                if( ponyVfBmp == null || ponyVfBmp.getHeight() != bh ) ponyVfBmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Bitmap b = ((android.view.TextureView) v).getBitmap(ponyVfBmp);
                if( b != null ) {
                    b.getPixels(ponyVfPx, 0, 128, 0, (bh - 36) / 2, 128, 36);   // the middle band
                    byte[] g = new byte[128 * 36];
                    for( int i = 0; i < g.length; i++ ) {
                        int c = ponyVfPx[i];
                        g[i] = (byte) ((((c >> 16) & 255) * 77 + ((c >> 8) & 255) * 150 + (c & 255) * 29) >> 8);
                    }
                    ponyVfLast = g;
                }
            }
            // K9i: while a photo is taken the preview can't be read (or the window loses focus for a moment): keep
            // sending the last frame, so Outer Lab doesn't give up and show its clock; the shutter flash goes out regardless
            if( ponyVfLast != null ) {
                byte[] g = ponyVfLast;
                if( android.os.SystemClock.uptimeMillis() - PonyOverlay.lastFlash < 220 ) { g = new byte[g.length]; java.util.Arrays.fill(g, (byte) 255); }
                try {
                    main_activity.sendBroadcast(new android.content.Intent("org.ponydroidos.outerlab.VIEWFINDER")
                            .setPackage("org.ponydroidos.outerlab").putExtra("gray", g).putExtra("w", 128).putExtra("h", 36));
                } catch(Throwable ignored) { }
            }
            root.postDelayed(this, ponyVfEvery);   // not tied to drawing: keeps going while the window is busy
        }
    };

    // ---------------------------------------------------------------- PonyDroidOS: QR codes
    private boolean ponyQr; private boolean ponyQrBusy; private long ponyQrSince;
    private boolean ponyQrWatch;                 // the quiet watch: notices codes without being asked
    private String ponyQrFound; private long ponyQrFoundAt;   // the last code seen, for 5
    private String ponyQrToasted; private long ponyQrToastedAt;

    /** Quietly watch the viewfinder for QR codes (photo modes only, about once a second, off the main thread).
     *  A code shows a small "press 5" hint; nothing pops up by itself. Settings > Viewfinder > Notice QR codes. */
    public void ponyQrWatchStart() {
        if( !PreferenceManager.getDefaultSharedPreferences(main_activity).getBoolean("pony_qr_watch", true) ) return;
        ponyQrWatch = true;
        View root = main_activity.findViewById(android.R.id.content);
        root.removeCallbacks(ponyQrTick); root.postDelayed(ponyQrTick, 1500);
    }
    public void ponyQrWatchStop() {
        ponyQrWatch = false;
        if( !ponyQr ) main_activity.findViewById(android.R.id.content).removeCallbacks(ponyQrTick);
    }
    private final java.util.concurrent.ExecutorService ponyQrExec = java.util.concurrent.Executors.newSingleThreadExecutor();

    /** Reads QR codes from the viewfinder (a small frame twice a second, decoded off the main thread) until one is
     *  found, Back, another mode, or 60 s. */
    public void ponyStartQr() {
        if( ponyQr || main_activity.getPreview().isVideo() ) {   // (the explicit scan, from the * menu)
            if( main_activity.getPreview().isVideo() ) main_activity.getPreview().showToast(tr(R.string.pony_switch_to_a_photo_mode_to_scan), true);
            return;
        }
        ponyQr = true; ponyQrSince = android.os.SystemClock.uptimeMillis();
        if( main_activity.ponyOverlay != null ) main_activity.ponyOverlay.setMode("QR code");
        main_activity.getPreview().showToast(tr(R.string.pony_point_at_a_qr_code), true);
        View root = main_activity.findViewById(android.R.id.content);
        root.removeCallbacks(ponyQrTick); root.post(ponyQrTick);
    }

    public void ponyStopQr() {
        ponyQr = false;
        View root = main_activity.findViewById(android.R.id.content);
        root.removeCallbacks(ponyQrTick);
        if( ponyQrWatch ) root.postDelayed(ponyQrTick, 3000);   // back to the quiet watch
        ponySyncChip();
    }

    public boolean ponyQrOn() { return ponyQr; }

    private final Runnable ponyQrTick = new Runnable() {
        @Override public void run() {
            if( !ponyQr && !ponyQrWatch ) return;
            View root = main_activity.findViewById(android.R.id.content);
            if( ponyQr && android.os.SystemClock.uptimeMillis() - ponyQrSince > 60_000 ) { ponyStopQr(); main_activity.getPreview().showToast(tr(R.string.pony_no_qr_code_found), true); return; }
            View v = main_activity.getPreview().getView();
            boolean look = ponyQr || (!main_activity.getPreview().isVideo() && main_activity.hasWindowFocus()   // not under a menu, not while filming
                    && main_activity.getPreview().getCameraController() != null);
            if( look && !ponyQrBusy && v instanceof android.view.TextureView && v.getWidth() > 0 ) {
                float k = Math.min(1f, 640f / Math.max(v.getWidth(), v.getHeight()));
                final android.graphics.Bitmap b = ((android.view.TextureView) v).getBitmap((int) (v.getWidth() * k), (int) (v.getHeight() * k));
                if( b != null ) {
                    ponyQrBusy = true;
                    ponyQrExec.execute(() -> {
                        String text = null;
                        try {
                            int w = b.getWidth(), h = b.getHeight(); int[] px = new int[w * h];
                            b.getPixels(px, 0, w, 0, 0, w, h); b.recycle();
                            com.google.zxing.BinaryBitmap bb = new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(
                                    new com.google.zxing.RGBLuminanceSource(w, h, px)));
                            java.util.Map<com.google.zxing.DecodeHintType, Object> hints = new java.util.EnumMap<>(com.google.zxing.DecodeHintType.class);
                            hints.put(com.google.zxing.DecodeHintType.POSSIBLE_FORMATS, java.util.Collections.singletonList(com.google.zxing.BarcodeFormat.QR_CODE));
                            hints.put(com.google.zxing.DecodeHintType.TRY_HARDER, Boolean.TRUE);
                            text = new com.google.zxing.qrcode.QRCodeReader().decode(bb, hints).getText();
                        }
                        catch(Throwable ignored) { }
                        final String found = text;
                        root.post(() -> {
                            ponyQrBusy = false;
                            if( found == null ) return;
                            if( ponyQr ) { ponyStopQr(); ponyQrDialog(found); return; }
                            long now = android.os.SystemClock.uptimeMillis();   // the quiet watch: a hint, once per code
                            ponyQrFound = found; ponyQrFoundAt = now;
                            if( !found.equals(ponyQrToasted) || now - ponyQrToastedAt > 15_000 ) {
                                ponyQrToasted = found; ponyQrToastedAt = now;
                                String shown = found.replaceFirst("(?i)^https?://(www\\.)?", "");
                                if( shown.length() > 28 ) shown = shown.substring(0, 27) + "…";
                                main_activity.getPreview().showToast(tr(R.string.pony_qr_code_press_5_to_open_it, shown), true);
                            }
                        });
                    });
                }
            }
            root.postDelayed(this, ponyQr ? 500 : 1200);
        }
    };

    /** The system's dialog for what the code says: Open, Copy, Share, Cancel. */
    private void ponyQrDialog(String text) {
        final android.content.Context c = PonyMenus.sys(main_activity);
        android.net.Uri u = null;
        String t = text.trim();
        if( t.matches("(?i)^(https?|tel|mailto|smsto?|geo|market|wifi):.*") ) u = android.net.Uri.parse(t);
        else if( t.matches("(?i)^www\\..*") ) u = android.net.Uri.parse("http://" + t);
        final android.net.Uri link = u;
        java.util.List<String> labels = new java.util.ArrayList<>(); java.util.List<Runnable> acts = new java.util.ArrayList<>();
        if( link != null && !t.toLowerCase(java.util.Locale.ROOT).startsWith("wifi:") ) {
            labels.add("Open"); acts.add(() -> {
                try { main_activity.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, link)); }
                catch(Throwable e) { main_activity.getPreview().showToast(tr(R.string.pony_no_app_can_open_this), true); }
            });
        }
        labels.add("Copy"); acts.add(() -> {
            android.content.ClipboardManager cm = main_activity.getSystemService(android.content.ClipboardManager.class);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("QR code", text));
            main_activity.getPreview().showToast(tr(R.string.pony_copied), true);
        });
        labels.add("Share"); acts.add(() -> main_activity.startActivity(android.content.Intent.createChooser(
                new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), "Share")));
        labels.add("Cancel"); acts.add(() -> { });
        android.widget.TextView head = new android.widget.TextView(c);
        int pad = (int) (22 * main_activity.getResources().getDisplayMetrics().density);
        head.setPadding(pad, pad, pad, pad / 3);
        head.setTextAppearance(android.R.style.TextAppearance_DeviceDefault_Medium);
        head.setText(text.length() > 300 ? text.substring(0, 300) + "…" : text);
        new android.app.AlertDialog.Builder(c).setCustomTitle(head)
                .setItems(labels.toArray(new String[0]), (d, w) -> acts.get(w).run()).show();
    }

    // ---------------------------------------------------------------- PonyDroidOS: free space and what still fits
    /** "SD 12.3 GB · 4,103 photos" or "Phone 2.1 GB · 1 h 52 min of video", for where the camera saves now. */
    public void ponyUpdateInfo() {
        if( main_activity.ponyOverlay == null || main_activity.getPreview() == null ) return;
        try {
            String vol = net.sourceforge.opencamera.StorageUtils.ponyVolume(main_activity);
            java.io.File dir = android.os.Environment.getExternalStorageDirectory();
            boolean sd = !android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY.equals(vol);
            if( sd ) for( android.os.storage.StorageVolume sv : main_activity.getSystemService(android.os.storage.StorageManager.class).getStorageVolumes() )
                if( vol.equals(sv.getMediaStoreVolumeName()) && sv.getDirectory() != null ) dir = sv.getDirectory();
            long free = new android.os.StatFs(dir.getPath()).getAvailableBytes();
            String where = main_activity.getString(sd ? R.string.pony_info_sd : R.string.pony_info_phone, String.format(java.util.Locale.getDefault(), "%.1f", free / 1e9));
            String fits;
            if( main_activity.getPreview().isVideo() ) {
                net.sourceforge.opencamera.preview.VideoProfile vp = main_activity.getPreview().getVideoProfile();
                long bps = vp == null ? 0 : (long) vp.videoBitRate + vp.audioBitRate;
                if( bps <= 0 ) fits = "";
                else {
                    long secs = free * 8 / bps, h = secs / 3600, m = (secs % 3600) / 60;
                    fits = h > 0 ? main_activity.getString(R.string.pony_info_video_h, (int) h, (int) m) : main_activity.getString(R.string.pony_info_video, (int) m);
                }
            }
            else {
                net.sourceforge.opencamera.cameracontroller.CameraController.Size s = main_activity.getPreview().getCurrentPictureSize();
                long per = s == null ? 0 : Math.max(200_000L, (long) (s.width * (long) s.height * 0.42));   // a JPEG is ~0.4 bytes a pixel here
                fits = per == 0 ? "" : main_activity.getString(R.string.pony_info_photos, String.format(java.util.Locale.getDefault(), "%,d", free / per));
            }
            main_activity.ponyOverlay.setInfo(fits.isEmpty() ? where : where + " · " + fits);
        }
        catch(Throwable ignored) { }
    }

    private final Runnable ponyInfoLoop = new Runnable() {
        @Override public void run() {
            ponyUpdateInfo();
            View v = main_activity.findViewById(android.R.id.content);
            v.removeCallbacks(this); v.postDelayed(this, 10_000);
        }
    };
    public void ponyInfoStart() { ponyInfoLoop.run(); }
    public void ponyInfoStop() { main_activity.findViewById(android.R.id.content).removeCallbacks(ponyInfoLoop); }

    /** Landscape focuses at infinity (autofocus tends to land on a window's glass or dirt); other stops go back to
     *  continuous focus, or auto where that's missing. */
    private void ponyLandscapeFocus(boolean landscape) {
        net.sourceforge.opencamera.preview.Preview pv = main_activity.getPreview();
        java.util.List<String> fv = pv.getSupportedFocusValues();
        if( fv == null ) return;
        String now = pv.getCurrentFocusValue();
        if( landscape ) {
            if( fv.contains("focus_mode_infinity") && !"focus_mode_infinity".equals(now) ) pv.updateFocus("focus_mode_infinity", true, false);
        }
        else if( "focus_mode_infinity".equals(now) ) {
            pv.updateFocus(fv.contains("focus_mode_continuous_picture") ? "focus_mode_continuous_picture" : "focus_mode_auto", true, false);
        }
    }

    /** Top row, key 1: self-timer Off, 3, 5, 10 s. */
    private void ponyCycleTimer() {
        android.content.SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(main_activity);
        java.util.List<String> have = java.util.Arrays.asList(main_activity.getResources().getStringArray(R.array.preference_timer_values));
        java.util.List<String> steps = new java.util.ArrayList<>();
        for( String s : new String[]{"0", "3", "5", "10"} ) if( have.contains(s) ) steps.add(s);
        int i = (steps.indexOf(sp.getString(PreferenceKeys.TimerPreferenceKey, "0")) + 1) % steps.size();
        sp.edit().putString(PreferenceKeys.TimerPreferenceKey, steps.get(i)).apply();
        main_activity.getPreview().showToast(tr(R.string.pony_self_timer_2, "0".equals(steps.get(i)) ? "off" : steps.get(i) + " s"), true);
    }

    /** Top row, key 3: the grid choices in turn. */
    private void ponyCycleGrid() {
        android.content.SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(main_activity);
        String[] v = main_activity.getResources().getStringArray(R.array.preference_grid_values), e = main_activity.getResources().getStringArray(R.array.preference_grid_entries);
        int i = (java.util.Arrays.asList(v).indexOf(sp.getString(PreferenceKeys.ShowGridPreferenceKey, "preference_grid_none")) + 1) % v.length;
        sp.edit().putString(PreferenceKeys.ShowGridPreferenceKey, v[i]).apply();
        main_activity.updateForSettings(false);
        main_activity.getPreview().showToast(tr(R.string.pony_grid_2, e[i]), true);
    }

    /** The mode chip shows where the wheel is (after the camera opens, or settings changed it). */
    public void ponySyncChip() {
        if( main_activity.ponyOverlay == null || main_activity.getPreview() == null ) return;
        try {
            java.util.List<String[]> w = ponyWheel();
            if( w != null ) main_activity.ponyOverlay.setMode(w.get(ponyWheelNow(w))[0]);
            ponyUpdateInfo();
        }
        catch(Throwable ignored) { }
    }

    // ---------------------------------------------------------------- PonyDroidOS: the shutter keys
    private int ponyShutterKey = -1; private boolean ponyHolding; private long ponyShotAt, ponyBusyAt;
    private static final long PONY_HOLD_MS = 450, PONY_FOCUS_WINDOW_MS = 4000, PONY_HOLD_GAP_MS = 1500;

    private void ponyShutterDown(int keyCode) {
        View root = main_activity.findViewById(android.R.id.content);
        ponyShutterKey = keyCode; ponyHolding = false;
        root.removeCallbacks(ponyHoldStart); root.removeCallbacks(ponyHoldLoop);
        if( main_activity.getPreview().isVideo() ) return;   // video: a tap on release starts / stops recording
        root.postDelayed(ponyHoldStart, PONY_HOLD_MS);
    }

    /** Returns true when the key was one of ours (so it's consumed). */
    public boolean ponyShutterUp(int keyCode) {
        if( keyCode != ponyShutterKey ) return false;
        View root = main_activity.findViewById(android.R.id.content);
        root.removeCallbacks(ponyHoldStart); root.removeCallbacks(ponyHoldLoop);
        ponyShutterKey = -1;
        if( ponyHolding ) { ponyHolding = false; return true; }   // the hold ends with the key
        net.sourceforge.opencamera.preview.Preview pv = main_activity.getPreview();
        if( pv.isVideo() ) { main_activity.takePicture(false); return true; }   // video: straight away
        if( keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER ) {
            ponyFocusThenShoot();
            return true;
        }
        // the centre key: focus first; a second press while it's in focus (green square) takes the photo
        long now = android.os.SystemClock.uptimeMillis();
        if( pv.ponyFocusResult == 1 && now - pv.ponyFocusAt < PONY_FOCUS_WINDOW_MS && pv.ponyFocusAt > ponyShotAt ) {
            ponyShotAt = now;
            main_activity.takePicture(false);
        }
        else if( pv.isFocusWaiting() ) { /* still focusing: wait for the square */ }
        else pv.requestAutoFocus();   // green = in focus (press again to shoot), red = missed (press again to retry)
        return true;
    }

    /** 0, the side key, the outer side key: focus first, then shoot as soon as focus answers (or after 3.3 s anyway). */
    public void ponyFocusThenShoot() {
        final net.sourceforge.opencamera.preview.Preview pv = main_activity.getPreview();
        if( pv.isVideo() ) { main_activity.takePicture(false); return; }
        final long asked = android.os.SystemClock.uptimeMillis();
        pv.requestAutoFocus();
        final View r3 = main_activity.findViewById(android.R.id.content);
        r3.postDelayed(new Runnable() {
            @Override public void run() {
                long now = android.os.SystemClock.uptimeMillis();
                if( pv.ponyFocusAt >= asked || now - asked > 3300 ) { ponyShotAt = now; main_activity.takePicture(false); }
                else r3.postDelayed(this, 80);
            }
        }, 80);
    }

    /** K8z: the side key with the lid closed (from Outer Lab): tap = photo (or start / stop video in Video), hold =
     *  record / stop (switching to Video first if needed), double tap = leave the camera. */
    public void ponyRemote(String k) {
        net.sourceforge.opencamera.preview.Preview pv = main_activity.getPreview();
        if( pv.getCameraController() == null ) return;
        // Jecka (Dec 20): lid closed = single tap only, in the mode set before closing: a photo, or start / stop recording.
        // Hold and double tap do nothing here (Photo and Video are separate entries in the outer launcher).
        if( "hold".equals(k) ) { main_activity.ponyLeaveLid(); return; }   // K9i (Jecka): hold = back out of the camera, like every outer applet
        if( !"tap".equals(k) ) return;
        if( pv.isVideo() ) main_activity.takePicture(false);
        else ponyFocusThenShoot();
    }

    /** Held past PONY_HOLD_MS: keep trying to focus, shoot once it's sharp, then keep shooting while held. */
    private final Runnable ponyHoldStart = new Runnable() {
        @Override public void run() {
            ponyHolding = true;
            main_activity.getPreview().requestAutoFocus();
            main_activity.findViewById(android.R.id.content).postDelayed(ponyHoldLoop, 300);
        }
    };
    private final Runnable ponyHoldLoop = new Runnable() {
        @Override public void run() {
            if( !ponyHolding ) return;
            View root = main_activity.findViewById(android.R.id.content);
            net.sourceforge.opencamera.preview.Preview pv = main_activity.getPreview();
            long now = android.os.SystemClock.uptimeMillis();
            if( pv.isTakingPhoto() ) ponyBusyAt = now;   // the pause counts from when the last photo was really done
            if( pv.isTakingPhoto() || pv.isFocusWaiting() ) { root.postDelayed(this, 150); return; }   // busy: look again soon
            if( now - Math.max(ponyShotAt, ponyBusyAt) < PONY_HOLD_GAP_MS ) { root.postDelayed(this, 100); return; }   // let the last one sink in
            boolean sharp = pv.ponyFocusResult == 1 && now - pv.ponyFocusAt < PONY_FOCUS_WINDOW_MS;
            if( !sharp ) {   // missed (red): a short pause, then try again
                if( now - pv.ponyFocusAt > 600 || pv.ponyFocusResult != 2 ) pv.requestAutoFocus();
                root.postDelayed(this, 700);
                return;
            }
            ponyShotAt = now; main_activity.takePicture(false);   // sharp: one photo, then the pause
            root.postDelayed(this, 250);
        }
    };

    public void onKeyUp(int keyCode, KeyEvent event) {
        if( MyDebug.LOG )
            Log.d(TAG, "onKeyUp: " + keyCode);
        if( ponyShutterUp(keyCode) ) return;   // PonyDroidOS
        if( keyCode == KeyEvent.KEYCODE_VOLUME_UP )
            keydown_volume_up = false;
        else if( keyCode == KeyEvent.KEYCODE_VOLUME_DOWN )
            keydown_volume_down = false;
    }

    /** If the exposure menu is open, selects a current line or option. Else does nothing.
     */
    public void commandMenuExposure() {
        if( MyDebug.LOG )
            Log.d(TAG, "commandMenuExposure");
        if( isExposureUIOpen() ) {
            if( isSelectingExposureUIElement() ) {
                // Close Exposure UI if new press on MENU
                // while already selecting
                toggleExposureUI();
            }
            else {
                // Select current element in Exposure UI
                selectExposureUILine();
            }
        }
    }

    /** If the popup menu is open, selects a current line or option. Else does nothing.
     */
    public void commandMenuPopup() {
        if( MyDebug.LOG )
            Log.d(TAG, "commandMenuPopup");
        if( popupIsOpen() ) {
            if( selectingIcons() ) {
                clickSelectedIcon();
            }
            else {
                highlightPopupIcon(true, false);
            }
        }
    }

    /** Shows an information dialog, with a button to request not to show again.
     *  Note it's up to the caller to check whether the info_preference_key (to not show again) was
     *  already set.
     * @param title_id Resource id for title string.
     * @param info_id Resource id for dialog text string.
     * @param info_preference_key Preference key to set in SharedPreferences if the user selects to
     *                            not show the dialog again.
     * @return The AlertDialog that was created.
     */
    public AlertDialog showInfoDialog(int title_id, int info_id, final String info_preference_key) {
        AlertDialog.Builder alertDialog = new AlertDialog.Builder(main_activity);
        alertDialog.setTitle(title_id);
        if( info_id != 0 )
            alertDialog.setMessage(info_id);
        else {
            // Setting an empty string here is still needed to allow setting a message later after it's been created.
            // Needed for MagneticSensor's dialog
            alertDialog.setMessage("");
        }
        alertDialog.setPositiveButton(android.R.string.ok, null);
        alertDialog.setNegativeButton(R.string.dont_show_again, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if( MyDebug.LOG )
                    Log.d(TAG, "user clicked dont_show_again for info dialog");
                final SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(main_activity);
                SharedPreferences.Editor editor = sharedPreferences.edit();
                editor.putBoolean(info_preference_key, true);
                editor.apply();
            }
        });

        //main_activity.showPreview(false);
        //main_activity.setWindowFlagsForSettings(false); // set set_lock_protect to false, otherwise if screen is locked, user will need to unlock to see the info dialog!

        AlertDialog alert = alertDialog.create();
        // AlertDialog.Builder.setOnDismissListener() requires API level 17, so do it this way instead
        alert.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface arg0) {
                if( MyDebug.LOG )
                    Log.d(TAG, "info dialog dismissed");
                //main_activity.setWindowFlagsForCamera();
                //main_activity.showPreview(true);
            }
        });
        //main_activity.showAlert(alert);
        alert.show();
        return alert;
    }

    /** Returns a (possibly translated) user readable string for a white balance preference value.
     *  If the value is not recognised (this can happen for the old Camera API, some devices can
     *  have device-specific options), then the received value is returned.
     */
    public String getEntryForWhiteBalance(String value) {
        int id = -1;
        switch( value ) {
            case CameraController.WHITE_BALANCE_DEFAULT:
                id = R.string.white_balance_auto;
                break;
            case "cloudy-daylight":
                id = R.string.white_balance_cloudy;
                break;
            case "daylight":
                id = R.string.white_balance_daylight;
                break;
            case "fluorescent":
                id = R.string.white_balance_fluorescent;
                break;
            case "incandescent":
                id = R.string.white_balance_incandescent;
                break;
            case "shade":
                id = R.string.white_balance_shade;
                break;
            case "twilight":
                id = R.string.white_balance_twilight;
                break;
            case "warm-fluorescent":
                id = R.string.white_balance_warm;
                break;
            case "manual":
                id = R.string.white_balance_manual;
                break;
            default:
                break;
        }
        String entry;
        if( id != -1 ) {
            entry = main_activity.getResources().getString(id);
        }
        else {
            entry = value;
        }
        return entry;
    }

    /** Returns a (possibly translated) user readable string for a scene mode preference value.
     *  If the value is not recognised (this can happen for the old Camera API, some devices can
     *  have device-specific options), then the received value is returned.
     */
    public String getEntryForSceneMode(String value) {
        int id = -1;
        switch( value ) {
            case "action":
                id = R.string.scene_mode_action;
                break;
            case "barcode":
                id = R.string.scene_mode_barcode;
                break;
            case "beach":
                id = R.string.scene_mode_beach;
                break;
            case "candlelight":
                id = R.string.scene_mode_candlelight;
                break;
            case CameraController.SCENE_MODE_DEFAULT:
                id = R.string.scene_mode_auto;
                break;
            case "fireworks":
                id = R.string.scene_mode_fireworks;
                break;
            case "landscape":
                id = R.string.scene_mode_landscape;
                break;
            case "night":
                id = R.string.scene_mode_night;
                break;
            case "night-portrait":
                id = R.string.scene_mode_night_portrait;
                break;
            case "party":
                id = R.string.scene_mode_party;
                break;
            case "portrait":
                id = R.string.scene_mode_portrait;
                break;
            case "snow":
                id = R.string.scene_mode_snow;
                break;
            case "sports":
                id = R.string.scene_mode_sports;
                break;
            case "steadyphoto":
                id = R.string.scene_mode_steady_photo;
                break;
            case "sunset":
                id = R.string.scene_mode_sunset;
                break;
            case "theatre":
                id = R.string.scene_mode_theatre;
                break;
            default:
                break;
        }
        String entry;
        if( id != -1 ) {
            entry = main_activity.getResources().getString(id);
        }
        else {
            entry = value;
        }
        return entry;
    }

    /** Returns a (possibly translated) user readable string for a color effect preference value.
     *  If the value is not recognised (this can happen for the old Camera API, some devices can
     *  have device-specific options), then the received value is returned.
     */
    public String getEntryForColorEffect(String value) {
        int id = -1;
        switch( value ) {
            case "aqua":
                id = R.string.color_effect_aqua;
                break;
            case "blackboard":
                id = R.string.color_effect_blackboard;
                break;
            case "mono":
                id = R.string.color_effect_mono;
                break;
            case "negative":
                id = R.string.color_effect_negative;
                break;
            case CameraController.COLOR_EFFECT_DEFAULT:
                id = R.string.color_effect_none;
                break;
            case "posterize":
                id = R.string.color_effect_posterize;
                break;
            case "sepia":
                id = R.string.color_effect_sepia;
                break;
            case "solarize":
                id = R.string.color_effect_solarize;
                break;
            case "whiteboard":
                id = R.string.color_effect_whiteboard;
                break;
            default:
                break;
        }
        String entry;
        if( id != -1 ) {
            entry = main_activity.getResources().getString(id);
        }
        else {
            entry = value;
        }
        return entry;
    }

    /** Returns a (possibly translated) user readable string for an antibanding preference value.
     *  If the value is not recognised, then the received value is returned.
     */
    public String getEntryForAntiBanding(String value) {
        int id = -1;
        switch( value ) {
            case CameraController.ANTIBANDING_DEFAULT:
                id = R.string.anti_banding_auto;
                break;
            case "50hz":
                id = R.string.anti_banding_50hz;
                break;
            case "60hz":
                id = R.string.anti_banding_60hz;
                break;
            case "off":
                id = R.string.anti_banding_off;
                break;
            default:
                break;
        }
        String entry;
        if( id != -1 ) {
            entry = main_activity.getResources().getString(id);
        }
        else {
            entry = value;
        }
        return entry;
    }

    /** Returns a (possibly translated) user readable string for an noise reduction mode preference value.
     *  If the value is not recognised, then the received value is returned.
     *  Also used for edge mode.
     */
    public String getEntryForNoiseReductionMode(String value) {
        int id = -1;
        switch( value ) {
            case CameraController.NOISE_REDUCTION_MODE_DEFAULT:
                id = R.string.noise_reduction_mode_default;
                break;
            case "off":
                id = R.string.noise_reduction_mode_off;
                break;
            case "minimal":
                id = R.string.noise_reduction_mode_minimal;
                break;
            case "fast":
                id = R.string.noise_reduction_mode_fast;
                break;
            case "high_quality":
                id = R.string.noise_reduction_mode_high_quality;
                break;
            default:
                break;
        }
        String entry;
        if( id != -1 ) {
            entry = main_activity.getResources().getString(id);
        }
        else {
            entry = value;
        }
        return entry;
    }

    View getTopIcon() {
        return this.top_icon;
    }

    /** Performs haptic feedback, if allowed by settings.
     */
    public static long performHapticFeedback(View view, long last_haptic_time) {
        SharedPreferences sharedPreferences = PreferenceManager.getDefaultSharedPreferences(view.getContext());
        if( sharedPreferences.getBoolean(PreferenceKeys.AllowHapticFeedbackPreferenceKey, true) ) {
            long time_ms = System.currentTimeMillis();
            if( time_ms > last_haptic_time + 16 ) {
                last_haptic_time = time_ms;
                // SEGMENT_TICK or SEGMENT_TICK doesn't work on Galaxy S24+ at least, even though on Android 14!
                /*if( Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ) {
                    seekBar.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK);
                }
                else*/ {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
            }
        }
        return last_haptic_time;
    }

    // for testing
    public View getUIButton(String key) {
        if( MyDebug.LOG ) {
            Log.d(TAG, "getPopupButton(" + key + "): " + test_ui_buttons.get(key));
            Log.d(TAG, "this: " + this);
            Log.d(TAG, "popup_buttons: " + test_ui_buttons);
        }
        return test_ui_buttons.get(key);
    }

    Map<String, View> getTestUIButtonsMap() {
        return test_ui_buttons;
    }

    public PopupView getPopupView() {
        return popup_view;
    }

    public boolean testGetRemoteControlMode() {
        return remote_control_mode;
    }

    public int testGetPopupLine() {
        return mPopupLine;
    }

    public int testGetPopupIcon() {
        return mPopupIcon;
    }

    public int testGetExposureLine() {
        return mExposureLine;
    }
}
