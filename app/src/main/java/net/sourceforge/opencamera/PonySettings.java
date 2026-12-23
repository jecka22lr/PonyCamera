package net.sourceforge.opencamera;

import static org.ponydroidos.t.Tr.*;


import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.preference.EditTextPreference;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.preference.PreferenceFragment;
import android.preference.PreferenceScreen;
import android.preference.SwitchPreference;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** PonyDroidOS: the camera's settings as a plain Android 11 Settings screen (Theme.DeviceDefault.Settings, so it
 *  follows the phone's theme and Kisekae; native rows, so the d-pad just works). It writes the same settings Open
 *  Camera reads; the camera picks them up when it comes back. The rarely used rest is under Advanced. */
public class PonySettings extends Activity {
    public static final String EXTRA = "oc_bundle";
    /** Set when Advanced is picked: the camera opens Open Camera's full settings once it's back. */
    public static boolean wantAdvanced;

    /** The camera's settings, as an ordinary Android settings page. */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle(tr(R.string.pony_camera_settings));
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        if (b == null) getFragmentManager().beginTransaction().replace(android.R.id.content, new Screen()).commit();
    }

    @Override public boolean onNavigateUp() { finish(); return true; }

    /** The page itself. It uses the same settings as Open Camera does. */
    public static class Screen extends PreferenceFragment {
        private Bundle oc;

        /** Builds the page out of what this camera can do. */
        @Override public void onCreate(Bundle b) {
            super.onCreate(b);
            oc = getActivity().getIntent().getBundleExtra(EXTRA);
            if (oc == null) oc = new Bundle();
            Context c = getActivity();
            PreferenceScreen s = getPreferenceManager().createPreferenceScreen(c);
            setPreferenceScreen(s);

            // ---------------- Photo
            PreferenceCategory photo = cat(s, tr(R.string.pony_photo));
            int[] w = oc.getIntArray("resolution_widths"), h = oc.getIntArray("resolution_heights");
            String resKey = oc.getString("pony_resolution_key");
            if (w != null && h != null && resKey != null) {
                String[] e = new String[w.length], v = new String[w.length];
                for (int i = 0; i < w.length; i++) {
                    e[i] = w[i] + " × " + h[i] + String.format(Locale.ROOT, "  (%.1f MP)", w[i] * (double) h[i] / 1e6);
                    v[i] = w[i] + " " + h[i];
                }
                list(photo, resKey, tr(R.string.pony_photo_size), e, v, oc.getInt("resolution_width") + " " + oc.getInt("resolution_height"));
            }
            list(photo, PreferenceKeys.QualityPreferenceKey, tr(R.string.pony_photo_quality),
                    new String[]{tr(R.string.pony_best_100), tr(R.string.pony_high_95), tr(R.string.pony_normal_90), tr(R.string.pony_smaller_files_85), tr(R.string.pony_small_files_75)},
                    new String[]{"100", "95", "90", "85", "75"}, "90");
            list(photo, PreferenceKeys.TimerPreferenceKey, tr(R.string.pony_self_timer),
                    c.getResources().getStringArray(R.array.preference_timer_entries), c.getResources().getStringArray(R.array.preference_timer_values), "0");
            sw(photo, PreferenceKeys.TimerBeepPreferenceKey, tr(R.string.pony_self_timer_beeps), null, true);
            sw(photo, PreferenceKeys.ShutterSoundPreferenceKey, tr(R.string.pony_shutter_sound), null, true);
            final boolean ky = MainActivity.ponyKyocera() != null;   // only ROMs that have Kyocera's own click offer it
            list(photo, "pony_shutter_sound", tr(R.string.pony_shutter_sound_style), ky ? new String[]{tr(R.string.pony_android_system), tr(R.string.pony_kyocera_stock), tr(R.string.pony_android_classic), tr(R.string.pony_android_material), tr(R.string.pony_garakei_chime), tr(R.string.pony_film_slr)}
                    : new String[]{tr(R.string.pony_android_system), tr(R.string.pony_android_classic), tr(R.string.pony_android_material), tr(R.string.pony_garakei_chime), tr(R.string.pony_film_slr)},
                    ky ? new String[]{"system", "kyocera", "classic", "material", "garakei", "film"} : new String[]{"system", "classic", "material", "garakei", "film"}, "system");
            list(photo, "pony_doc_keep", tr(R.string.pony_document_mode_saves), new String[]{tr(R.string.pony_ask_on_first_use), tr(R.string.pony_the_photo_and_the_document), tr(R.string.pony_only_the_document)},
                    new String[]{"ask", "both", "doc"}, "ask");   // Jecka (Dec 20)
            list(photo, PreferenceKeys.StampPreferenceKey, tr(R.string.pony_date_stamp_on_photos),
                    c.getResources().getStringArray(R.array.preference_stamp_entries), c.getResources().getStringArray(R.array.preference_stamp_values), "preference_stamp_no");

            // ---------------- Video
            PreferenceCategory video = cat(s, tr(R.string.pony_video));
            String[] vq = oc.getStringArray("video_quality"), vqs = oc.getStringArray("video_quality_string");
            String vqKey = oc.getString("video_quality_preference_key");
            if (vq != null && vqs != null && vqKey != null && vq.length == vqs.length)
                list(video, vqKey, tr(R.string.pony_video_resolution), vqs, vq, oc.getString("current_video_quality", vq.length > 0 ? vq[0] : ""));
            sw(video, PreferenceKeys.RecordAudioPreferenceKey, tr(R.string.pony_record_sound), null, true);
            if (oc.getBoolean("supports_video_stabilization"))
                sw(video, PreferenceKeys.VideoStabilizationPreferenceKey, tr(R.string.pony_video_stabilisation), tr(R.string.pony_steadier_slightly_cropped), false);

            // ---------------- Storage
            PreferenceCategory store = cat(s, tr(R.string.pony_storage));
            sw(store, "pony_save_sd", tr(R.string.pony_save_to_the_microsd_card), tr(R.string.pony_when_a_card_is_in_otherwise_to), true);
            EditTextPreference folder = new EditTextPreference(c);
            folder.setKey(PreferenceKeys.SaveLocationPreferenceKey); folder.setTitle(tr(R.string.pony_folder)); folder.setDefaultValue(tr(R.string.pony_camera));
            folder.setDialogTitle(tr(R.string.pony_folder_in_dcim));
            folder.setPersistent(true);
            store.addPreference(folder);
            folder.setSummary("DCIM/" + folder.getSharedPreferences().getString(PreferenceKeys.SaveLocationPreferenceKey, "Camera"));
            folder.setOnPreferenceChangeListener((p, nv) -> { p.setSummary("DCIM/" + nv); return true; });
            sw(store, PreferenceKeys.LocationPreferenceKey, tr(R.string.pony_save_location_in_photos), tr(R.string.pony_adds_where_the_photo_was_taken_gps), false);

            // ---------------- Viewfinder
            PreferenceCategory view = cat(s, tr(R.string.pony_viewfinder));
            sw(view, "pony_badges", tr(R.string.pony_key_hints), tr(R.string.pony_small_key_numbers_on_the_on_screen), true);
            sw(view, "pony_info", tr(R.string.pony_space_left), tr(R.string.pony_free_space_and_how_many_photos_or), true);
            sw(view, "pony_info_hide", tr(R.string.pony_hide_the_list), tr(R.string.pony_hide_the_list_sub), true);
            sw(view, "pony_qr_watch", tr(R.string.pony_notice_qr_codes), tr(R.string.pony_shows_press_5_to_open_it_when), true);
            sw(view, "pony_outer_vf", tr(R.string.pony_outer_screen_viewfinder), tr(R.string.pony_with_the_lid_open_a_mirror_for), false);
            list(view, "pony_outer_vf_fps", tr(R.string.pony_outer_screen_frame_rate), new String[]{tr(R.string.pony_t_30_fps_smoothest), tr(R.string.pony_t_24_fps), tr(R.string.pony_t_15_fps), tr(R.string.pony_t_10_fps_saves_battery)},
                    new String[]{"30", "24", "15", "10"}, "30");
            list(view, PreferenceKeys.ShowGridPreferenceKey, tr(R.string.pony_grid),
                    c.getResources().getStringArray(R.array.preference_grid_entries), c.getResources().getStringArray(R.array.preference_grid_values), "preference_grid_none");
            sw(view, PreferenceKeys.ShowISOPreferenceKey, tr(R.string.pony_show_iso_and_shutter_speed), null, true);
            sw(view, PreferenceKeys.ShowZoomSliderControlsPreferenceKey, tr(R.string.pony_always_show_the_zoom_slider), tr(R.string.pony_otherwise_a_small_zoom_label_the_bar), false);
            sw(view, PreferenceKeys.KeepDisplayOnPreferenceKey, tr(R.string.pony_keep_the_screen_on), null, true);
            sw(view, PreferenceKeys.MaxBrightnessPreferenceKey, tr(R.string.pony_full_brightness_in_the_camera), null, false);
            sw(view, PreferenceKeys.PausePreviewPreferenceKey, tr(R.string.pony_show_each_photo_after_taking_it), null, false);

            // ---------------- Camera
            PreferenceCategory cam = cat(s, tr(R.string.pony_camera));
            list(cam, PreferenceKeys.CameraAPIPreferenceKey, tr(R.string.pony_camera_driver),
                    new String[]{tr(R.string.pony_camera2_recommended), tr(R.string.pony_old_camera_api)},
                    new String[]{"preference_camera_api_camera2", "preference_camera_api_old"}, PreferenceKeys.CameraAPIPreferenceDefault);
            list(cam, "pony_lid_mode", tr(R.string.pony_closing_the_lid), new String[]{tr(R.string.pony_viewfinder_on_keep_shooting_on_the_outer), tr(R.string.pony_sleep)},
                    new String[]{"viewfinder", "sleep"}, "sleep");
            list(cam, "pony_metering", tr(R.string.pony_metering), new String[]{tr(R.string.pony_centre_for_a_subject_in_the_middle), tr(R.string.pony_whole_frame)}, new String[]{"centre", "whole"}, "centre");
            String[] ab = oc.getStringArray("antibanding"), abe = oc.getStringArray("antibanding_entries");
            if (ab != null && abe != null && ab.length == abe.length && ab.length > 0)
                list(cam, PreferenceKeys.AntiBandingPreferenceKey, tr(R.string.pony_light_flicker_filter), abe, ab, "auto")
                        .setSummary(tr(R.string.pony_for_lights_that_flicker_on_the_mains));

            // ---------------- About
            PreferenceCategory about = cat(s, tr(R.string.pony_about));
            Preference learn = new Preference(c);
            learn.setTitle(tr(R.string.pony_lesson_again)); learn.setSummary(tr(R.string.pony_lesson_again_sub));
            learn.setOnPreferenceClickListener(p -> { android.preference.PreferenceManager.getDefaultSharedPreferences(getActivity()).edit().putBoolean(net.sourceforge.opencamera.ui.PonyLesson.DONE, false).apply(); getActivity().finish(); return true; });
            about.addPreference(learn);
            Preference adv = new Preference(c);
            adv.setTitle(tr(R.string.pony_advanced)); adv.setSummary(tr(R.string.pony_everything_else_in_open_cameras_full_settings));
            adv.setOnPreferenceClickListener(p -> { wantAdvanced = true; getActivity().finish(); return true; });
            about.addPreference(adv);
            Preference cred = new Preference(c);
            cred.setTitle(tr(R.string.pony_ponydroidos_camera)); cred.setSummary(tr(R.string.pony_a_modified_version_of_open_camera_by));
            cred.setSelectable(false);
            about.addPreference(cred);
        }

        /** A heading. */
        private PreferenceCategory cat(PreferenceScreen s, String t) {
            PreferenceCategory c = new PreferenceCategory(getActivity()); c.setTitle(t); s.addPreference(c); return c;
        }

        /** A switch. */
        private SwitchPreference sw(PreferenceCategory cat, String key, String title, String summary, boolean def) {
            SwitchPreference p = new SwitchPreference(getActivity());
            p.setKey(key); p.setTitle(title); if (summary != null) p.setSummary(summary); p.setDefaultValue(def);
            cat.addPreference(p);
            return p;
        }

        /** A list to choose from. */
        private ListPreference list(PreferenceCategory cat, String key, String title, String[] entries, String[] values, String def) {
            ListPreference p = new ListPreference(getActivity());
            p.setKey(key); p.setTitle(title); p.setDialogTitle(title);
            p.setEntries(entries); p.setEntryValues(values); p.setDefaultValue(def);
            p.setSummary("%s");
            cat.addPreference(p);
            if (p.getValue() == null) p.setValue(def);   // so "%s" shows something before it's ever picked
            return p;
        }
    }
}
