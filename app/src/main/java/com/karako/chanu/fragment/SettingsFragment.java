package com.karako.chanu.fragment;

import java.io.File;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.widget.Toast;

import com.karako.chanu.activity.AboutActivity;
import com.karako.chanu.R;
import com.karako.chanu.util.LocaleConfig;
import com.karako.chanu.util.ChanuCoroutines;
import com.karako.chanu.activity.SettingsActivity;
import com.karako.chanu.data.ChanFileStorage;


/**
 * Created with IntelliJ IDEA.
 * User: arley
 * Date: 11/22/12
 * Time: 3:12 PM
 * To change this template use File | Settings | File Templates.
 */
public class SettingsFragment
        extends PreferenceFragment
//        implements SharedPreferences.OnSharedPreferenceChangeListener
{

    protected static final boolean DEBUG = false;
    protected static final String TAG = SettingsFragment.class.getSimpleName();

    protected Preference downloadLocationButton;
    private final File[] downloadFolderHolder = new File[1];

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        initPreferenceScreen();
//        getPreferenceScreen().getSharedPreferences().registerOnSharedPreferenceChangeListener(this);
    }

    public void initPreferenceScreen() {
        addPreferencesFromResource(R.xml.preferences);
        /*
        Preference blocklistButton = findPreference(SettingsActivity.PREF_BLOCKLIST_BUTTON);
        blocklistButton.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                List<Pair<String, ChanBlocklist.BlockType>> blocks = ChanBlocklist.getSorted(getActivity());
                (new BlocklistViewAllDialogFragment(blocks)).show(getFragmentManager(),TAG);
                return true;
            }
        });
        */
        Preference resetPrefsButton = findPreference(SettingsActivity.PREF_RESET_TO_DEFAULTS);
        resetPrefsButton.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                (new ResetPreferencesDialogFragment(SettingsFragment.this))
                        .show(getFragmentManager(), SettingsFragment.TAG);
                return true;
            }
        });

        Preference clearCacheButton = findPreference(SettingsActivity.PREF_CLEAR_CACHE);
        clearCacheButton.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                (new ClearCacheDialogFragment(SettingsFragment.this))
                        .show(getFragmentManager(), SettingsFragment.TAG);
                return true;
            }
        });
        /*
        Preference clearWatchlistButton = findPreference(SettingsActivity.PREF_CLEAR_WATCHLIST);
        clearWatchlistButton.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                (new WatchlistClearDialogFragment())
                        .show(getFragmentManager(), WatchlistClearDialogFragment.TAG);
                return true;
            }
        });

        Preference clearFavoritesButton = findPreference(SettingsActivity.PREF_CLEAR_FAVORITES);
        clearFavoritesButton.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                (new FavoritesClearDialogFragment())
                        .show(getFragmentManager(), FavoritesClearDialogFragment.TAG);
                return true;
            }
        });
        */
        Preference aboutButton = findPreference(SettingsActivity.PREF_ABOUT);
        aboutButton.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                Intent intent = new Intent(getActivity(), AboutActivity.class);
                startActivity(intent);
                return true;
            }
        });

        downloadLocationButton = findPreference(SettingsActivity.PREF_DOWNLOAD_LOCATION);
        downloadLocationButton.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                final File[] folder = new File[1];
                ChanuCoroutines.backgroundThenMain(new Runnable() {
                    @Override
                    public void run() {
                        if (getActivity() == null)
                            return;
                        folder[0] = ChanFileStorage.getDownloadFolder(getActivity(), null, 0, true);
                    }
                }, new Runnable() {
                    @Override
                    public void run() {
                        if (getActivity() == null || folder[0] == null)
                            return;
                        new DialogChooseDirectory(getActivity(), chooseDirectoryHandler,
                                folder[0].getAbsolutePath());
                    }
                });
                return true;
            }
        });
        ChanuCoroutines.backgroundThenMain(new Runnable() {
            @Override
            public void run() {
                if (getActivity() == null)
                    return;
                downloadFolderHolder[0] = ChanFileStorage.getDownloadFolder(getActivity(), null, 0, true);
            }
        }, new Runnable() {
            @Override
            public void run() {
                if (downloadLocationButton != null && downloadFolderHolder[0] != null)
                    downloadLocationButton.setSummary(downloadFolderHolder[0].getAbsolutePath());
            }
        });

        Preference language = findPreference(SettingsActivity.PREF_LANGUAGE);
        language.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                applyLocaleChange();
                return true;
            }
        });

        Preference direction = findPreference(SettingsActivity.PREF_LAYOUT_DIRECTION);
        direction.setOnPreferenceChangeListener(new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                applyLocaleChange();
                return true;
            }
        });

    };


        /*
        Preference.OnPreferenceClickListener namesListener = new Preference.OnPreferenceClickListener() {
            @Override
            public boolean onPreferenceClick(Preference preference) {
                //NetworkProfileManager.instance().getUserStatistics().featureUsed(UserStatistics.ChanFeature.SETTINGS_NAMES);
                return false;
            }
        };
        Preference name = findPreference(SettingsActivity.PREF_USER_NAME);
        Preference email = findPreference(SettingsActivity.PREF_USER_EMAIL);
        Preference password = findPreference(SettingsActivity.PREF_USER_PASSWORD);
        name.setOnPreferenceClickListener(namesListener);
        email.setOnPreferenceClickListener(namesListener);
        password.setOnPreferenceClickListener(namesListener);
        */

        /*
        Preference.OnPreferenceChangeListener abbrevBoardsListener = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                if (DEBUG) Log.i(TAG, "onPrefrenceChange pref=" + preference.getKey() + " newVal=" + newValue);
                Boolean b = newValue instanceof Boolean ? (Boolean) newValue : null;
                BoardActivity.updateAbbrev(getActivity(), b != null ? b : false);
                return true;
            }
        };
        Preference abbrevBoards = findPreference(SettingsActivity.PREF_USE_ABBREV_BOARDS);
        abbrevBoards.setOnPreferenceChangeListener(abbrevBoardsListener);
        */
        /*
        Preference.OnPreferenceChangeListener fastScrollBoardsListener = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                if (DEBUG) Log.i(TAG, "onPrefrenceChange pref=" + preference.getKey() + " newVal=" + newValue);
                Boolean b = newValue instanceof Boolean ? (Boolean) newValue : null;
                BoardActivity.updateFastScroll(getActivity(), b != null ? b : false);
                return true;
            }
        };
        Preference fastScrollBoards = findPreference(SettingsActivity.PREF_USE_FAST_SCROLL);
        fastScrollBoards.setOnPreferenceChangeListener(fastScrollBoardsListener);
        */
        /*
        Preference.OnPreferenceChangeListener catalogListener = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                if (DEBUG) Log.i(TAG, "onPrefrenceChange pref=" + preference.getKey() + " newVal=" + newValue);
                Boolean b = newValue instanceof Boolean ? (Boolean) newValue : null;
                BoardActivity.updateCatalog(getActivity(), b != null ? b : false);
                return true;
            }
        };
        Preference catalog = findPreference(SettingsActivity.PREF_USE_CATALOG);
        catalog.setOnPreferenceChangeListener(catalogListener);
        */
        /*
        Preference.OnPreferenceChangeListener hideLastRepliesListener = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                if (DEBUG) Log.i(TAG, "onPrefrenceChange pref=" + preference.getKey() + " newVal=" + newValue);
                Boolean b = newValue instanceof Boolean ? (Boolean) newValue : null;
                BoardActivity.updateHideLastReplies(getActivity(), b != null ? b : false);
                return true;
            }
        };
        Preference hideLastReplies = findPreference(SettingsActivity.PREF_HIDE_LAST_REPLIES);
        hideLastReplies.setOnPreferenceChangeListener(hideLastRepliesListener);
        */
        /*
        Preference.OnPreferenceChangeListener nsfwListener = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                BoardActivity.refreshAllBoards();
                return true;
            }
        };
        Preference showNsfw = findPreference(SettingsActivity.PREF_SHOW_NSFW_BOARDS);
        showNsfw.setOnPreferenceChangeListener(nsfwListener);
        */
        /*
        Preference.OnPreferenceChangeListener themeListener = new Preference.OnPreferenceChangeListener() {
            @Override
            public boolean onPreferenceChange(Preference preference, Object newValue) {
                SettingsActivity activity = (SettingsActivity)getActivity();
                activity.recreate();
                return true;
            }
        };
        Preference theme = findPreference(SettingsActivity.PREF_THEME);
        theme.setOnPreferenceChangeListener(themeListener);
        */

    /**
     * Applies the new language/direction after the preference value has been
     * persisted, then recreates every live activity. No process restart and no
     * {@code System.exit(0)}: the back stack survives.
     */
    private void applyLocaleChange() {
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        final Context application = activity.getApplicationContext();
        ChanuCoroutines.mainThread(new Runnable() {
            @Override
            public void run() {
                LocaleConfig.apply(application);
                LocaleConfig.recreateAll();
            }
        });
    }

    /*
    public void onSharedPreferenceChanged(SharedPreferences prefs, String key) {
        boolean passEnabled = prefs.getBoolean(SettingsActivity.PREF_PASS_ENABLED, false);
        int stringId = validatePass(prefs);
        boolean passInvalid = stringId > 0;
        Toast.makeText(getActivity(), "key: " + key + " invalid:" + passInvalid, Toast.LENGTH_SHORT).show();
        if (SettingsActivity.PREF_PASS_TOKEN.equals(key) && passEnabled && passInvalid) {
            disablePass(prefs, stringId);
        }
        else if (SettingsActivity.PREF_PASS_PIN.equals(key) && passEnabled && passInvalid) {
            disablePass(prefs, stringId);
        }
        else if (SettingsActivity.PREF_PASS_ENABLED.equals(key) && passEnabled && passInvalid) {
            disablePass(prefs, stringId);
        }
    }

    private int validatePass(SharedPreferences prefs) {
        String token = prefs.getString(SettingsActivity.PREF_PASS_TOKEN, null);
        String pin = prefs.getString(SettingsActivity.PREF_PASS_PIN, null);
        if ("".equals(token) || token.length() != 10) {
            return R.string.pref_pass_token_invalid;
        }
        else if ("".equals(pin) || pin.length() != 6) {
            return R.string.pref_pass_pin_invalid;
        }
        else {
            return 0;
        }
    }

    private void disablePass(SharedPreferences prefs, int stringId) {
        prefs.edit().putBoolean(SettingsActivity.PREF_PASS_ENABLED, false).commit();
        if (getActivity() != null)
            Toast.makeText(getActivity(), stringId, Toast.LENGTH_SHORT).show();
        ensureHandler().sendEmptyMessageDelayed(0, 1000);
    }
*/

    @Override
    public void onAttach(Activity activity) {
        super.onAttach(activity);
    }

    @Override
    public void onDetach() {
        super.onDetach();
    }

    protected DialogChooseDirectory.Result chooseDirectoryHandler = new DialogChooseDirectory.Result() {
        @Override
        public void onChooseDirectory(String dir) {
            try {
                File file = new File(dir);
                if (file.exists() && file.isDirectory() && file.canWrite()) {
                    String msg = String.format(getString(R.string.pref_download_location_set), file.getAbsolutePath());
                    Toast.makeText(getActivity(), msg, Toast.LENGTH_SHORT).show();
                    getPreferenceManager()
                            .getSharedPreferences()
                            .edit()
                            .putString(SettingsActivity.PREF_DOWNLOAD_LOCATION, file.getAbsolutePath())
                            .commit();
                    downloadLocationButton.setSummary(file.getAbsolutePath());
                }
                else {
                    Toast.makeText(getActivity(), R.string.pref_download_location_error, Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                Toast.makeText(getActivity(), R.string.pref_download_location_error, Toast.LENGTH_SHORT).show();
            }
        }
    };

}
