package com.karako.chanu.fragment;

import java.text.DateFormat;
import java.util.Date;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.util.Log;

import com.karako.chanu.R;
import com.karako.chanu.component.ActivityDispatcher;
import com.karako.chanu.component.URLFormatComponent;
import com.karako.chanu.util.ChanuCoroutines;

/**
 * Created with IntelliJ IDEA.
 * User: arley
 * Date: 11/22/12
 * Time: 3:12 PM
 * To change this template use File | Settings | File Templates.
 */
public class AboutFragment extends PreferenceFragment
{
    protected static final boolean DEBUG = false;
    protected static String TAG = AboutFragment.class.getSimpleName();
    protected static final String VERSION_DATE_FORMAT = "yyyy.MM.dd";

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        addPreferencesFromResource(R.xml.about_preferences);

        versionPreference("pref_about_application_version");
        linkPreference("pref_about_icon", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.MARKET_CORP_URL));
        linkPreference("pref_about_application_version", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.MARKET_APP_URL));
        linkPreference("pref_about_application_rate", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.MARKET_APP_URL));
        linkPreference("pref_about_application_gplus", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.GOOGLE_PLUS_CHANU_URL));
        linkPreference("pref_about_credit_rebuild", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.GITHUB_CHANU_REBUILD_URL));
        linkPreference("pref_about_credit_original", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.GITHUB_CHANU_ORIGINAL_URL));
        linkPreference("pref_about_data_4chan", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.GITHUB_CHAN_API_URL));
        linkPreference("pref_about_data_glide", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.GITHUB_GLIDE_URL));
        linkPreference("pref_about_data_color", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.GOOGLE_CODE_COLOR_PICKER_URL));
        linkPreference("pref_about_translations_de", URLFormatComponent.getUrl(getActivity(), URLFormatComponent.GERMAN_TRANSLATOR_URL));
    }

    protected void versionPreference(final String pref) {
        if (DEBUG) Log.i(TAG, "versionPreference");
        final Preference p = findPreference(pref);
        final android.app.Activity activity = getActivity();
        if (p == null || activity == null)
            return;
        final String[] versionAndDate = new String[2];
        ChanuCoroutines.backgroundThenMain(new Runnable() {
            @Override
            public void run() {
                try {
                    PackageInfo info = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
                    ApplicationInfo appInfo = activity.getPackageManager().getApplicationInfo(activity.getPackageName(), 0);

                    ZipFile zf = new ZipFile(appInfo.sourceDir);
                    ZipEntry ze = zf.getEntry("classes.dex");
                    long time = ze.getTime();
                    zf.close();

                    Date d = new Date(time);
                    versionAndDate[0] = info.versionName;
                    versionAndDate[1] = DateFormat.getDateInstance(DateFormat.MEDIUM).format(d);
                }
                catch (Exception e) {
                    Log.e(TAG, "Exception reading version preference", e);
                }
            }
        }, new Runnable() {
            @Override
            public void run() {
                if (versionAndDate[0] == null)
                    return;
                String title = String.format(getString(R.string.pref_about_application_version), versionAndDate[0]);
                String summary = String.format(getString(R.string.pref_about_application_version_sum), versionAndDate[1]);
                p.setTitle(title);
                p.setSummary(summary);
                if (DEBUG) Log.i(TAG, "set version title=" + title + " summary=" + summary);
            }
        });
    }

    protected void linkPreference(final String pref, final String url) {
        findPreference(pref).setOnPreferenceClickListener(
                new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        ActivityDispatcher.launchUrlInBrowser(getActivity(), url);
                        return true;
                    }
                });
    }

    protected void intentOrLinkPreference(final String pref, final String googlePlusId, final String url) {
        findPreference(pref).setOnPreferenceClickListener(
                new Preference.OnPreferenceClickListener() {
                    @Override
                    public boolean onPreferenceClick(Preference preference) {
                        if (getActivity() == null)
                            return true;

                        Intent i = new Intent(Intent.ACTION_VIEW);
                        i.setClassName("com.google.android.apps.plus", "com.google.android.apps.plus.phone.UrlGatewayActivity");
                        i.putExtra("customAppUri", googlePlusId);
                        if (i.resolveActivity(getActivity().getPackageManager()) != null)
                            startActivity(i);
                        else
                            ActivityDispatcher.launchUrlInBrowser(getActivity(), url);
                        return true;
                    }
                });
    }

}
