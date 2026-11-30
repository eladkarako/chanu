package com.karako.chanu.fragment;

import android.app.*;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.lifecycle.LifecycleOwner;
import com.karako.chanu.R;
import com.karako.chanu.util.ChanuCoroutines;
import com.karako.chanu.util.ResConfig;
import com.karako.chanu.activity.SettingsActivity;
import com.karako.chanu.component.NotificationComponent;
import com.karako.chanu.data.ChanFileStorage;

/**
* Created with IntelliJ IDEA.
* User: arley
* Date: 12/14/12
* Time: 12:44 PM
* To change this template use File | Settings | File Templates.
*/
public class ClearCacheDialogFragment extends DialogFragment {

    public static final String TAG = ClearCacheDialogFragment.class.getSimpleName();

    private static final boolean DEBUG = false;

    private SettingsFragment fragment;

    public ClearCacheDialogFragment() {}

    public ClearCacheDialogFragment(SettingsFragment fragment) {
        super();
        this.fragment = fragment;
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        LayoutInflater inflater = getActivity().getLayoutInflater();
        View layout = inflater.inflate(R.layout.message_dialog_fragment, null);
        TextView title = (TextView)layout.findViewById(R.id.title);
        TextView message = (TextView)layout.findViewById(R.id.message);
        title.setText(R.string.pref_cache_category);
        message.setText(R.string.dialog_clear_cache_confirm);
        setStyle(STYLE_NO_TITLE, 0);
        return (new AlertDialog.Builder(getActivity()))
                .setView(layout)
                .setPositiveButton(R.string.dialog_clear,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                ClearCacheTask.execute(getActivity());
                            }
                        })
                .setNegativeButton(R.string.dialog_cancel,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                // ignore
                            }
                        })
                .create();
    }

    private static class ClearCacheTask {

        private static boolean runningDelete = false;

        static void execute(final Context context) {
            if (context == null) return;
            if (runningDelete) {
                Toast.makeText(context, R.string.pref_clear_cache_already_running, Toast.LENGTH_SHORT).show();
                return;
            }
            runningDelete = true;

            if (!PreferenceManager.getDefaultSharedPreferences(context).getBoolean(SettingsActivity.PREF_NOTIFICATIONS,
                    ResConfig.bool(context, R.bool.pref_default_notifications))) {
                Toast.makeText(context, R.string.pref_clear_cache_pre_execute_no_notify, Toast.LENGTH_SHORT).show();
            }
            else {
                Toast.makeText(context, R.string.pref_clear_cache_pre_execute, Toast.LENGTH_SHORT).show();
            }

            final String[] contentText = new String[1];
            LifecycleOwner owner = context instanceof LifecycleOwner ? (LifecycleOwner) context : null;
            ChanuCoroutines.backgroundThenMain(owner,
                    () -> {
                        if (ChanFileStorage.deleteCacheDirectory(context)) {
                            if (DEBUG) Log.i(TAG, "Successfully cleared cache");
                            contentText[0] = context.getString(R.string.pref_clear_cache_success);
                        }
                        else {
                            Log.e(TAG, "Failed to run clear cache command");
                            contentText[0] = context.getString(R.string.pref_clear_cache_error);
                        }
                    },
                    () -> {
                        runningDelete = false;
                        if (contentText[0] == null)
                            return;
                        if (DEBUG) Log.i(TAG, "Post execute with clear cache result=" + contentText[0]);
                        NotificationComponent.notifyClearCacheResult(context, contentText[0]);
                    });
        }

    }

}
