package com.karako.chanu.task;

import android.content.Context;
import android.preference.PreferenceManager;
import android.util.Log;
import android.widget.Toast;
import androidx.lifecycle.LifecycleOwner;
import com.karako.chanu.activity.ChanIdentifiedActivity;
import com.karako.chanu.R;
import com.karako.chanu.util.ChanuCoroutines;
import com.karako.chanu.activity.SettingsActivity;
import com.karako.chanu.component.URLFormatComponent;
import com.karako.chanu.data.AuthorizePassResponse;
import com.karako.chanu.data.PersistentCookieStore;
import com.karako.chanu.net.ChanHttpClient;
import com.karako.chanu.net.ChanHttpRequest;
import com.karako.chanu.net.ChanHttpResponse;
import com.karako.chanu.fragment.AuthorizingPassDialogFragment;
import com.karako.chanu.multipartmime.MultipartEntity;
import com.karako.chanu.multipartmime.Part;
import com.karako.chanu.multipartmime.PartBase;
import com.karako.chanu.multipartmime.StringPart;
import kotlinx.coroutines.Job;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

/**
 * Created with IntelliJ IDEA.
 * User: arley
 * Date: 11/8/12
 * Time: 2:42 PM
 * To change this template use File | Settings | File Templates.
 */
public class AuthorizePassTask {

    public static final String TAG = AuthorizePassTask.class.getSimpleName();
    private static final boolean DEBUG = false;

    private ChanIdentifiedActivity refreshableActivity;
    private Context context;
    private String passToken;
    private String passPIN;
    private AuthorizingPassDialogFragment dialogFragment;
    private PersistentCookieStore cookieStore;
    private Job job = null;

    public AuthorizePassTask(ChanIdentifiedActivity refreshableActivity, String passToken, String passPIN) {
        this.refreshableActivity = refreshableActivity;
        this.context = refreshableActivity.getBaseContext();
        this.passToken = passToken;
        this.passPIN = passPIN;
    }

    public void execute(AuthorizingPassDialogFragment dialogFragment) {
        this.dialogFragment = dialogFragment;
        LifecycleOwner owner = refreshableActivity instanceof LifecycleOwner
                ? (LifecycleOwner) refreshableActivity : null;
        job = ChanuCoroutines.call(owner, () -> doInBackground(dialogFragment), this::onPostExecute);
    }

    public boolean isCancelled() {
        return job == null || !job.isActive();
    }

    public void cancel(boolean mayInterruptIfRunning) {
        if (job != null && job.isActive()) {
            job.cancel((CancellationException) null);
            onCancelled();
        }
    }

    protected Integer doInBackground(AuthorizingPassDialogFragment dialogFragment) {
        int errorCode = 0;
        try {
            MultipartEntity entity = buildMultipartEntity();
            if (entity == null) {
                Log.e(TAG, "Null entity returned building report post");
                errorCode = R.string.authorize_pass_error;
            }
            else {
                String response = executeReportPost(entity);
                if (response == null || response.isEmpty()) {
                    Log.e(TAG, "Null response posting report post");
                    errorCode = R.string.authorize_pass_error;
                }
                else {
                    AuthorizePassResponse authorizePassResponse = new AuthorizePassResponse(context, response);
                    authorizePassResponse.processResponse();

                    if (!postSuccessful(authorizePassResponse))
                        errorCode = R.string.authorize_pass_error;
                }
            }
        }
        catch (Exception e) {
            Log.e(TAG, "Error posting", e);
            return R.string.authorize_pass_error;
        }
        finally {
            if (errorCode != 0) {
                persistAuthorizedState(false);
                if (DEBUG) Log.i(TAG, "Unable to authorize 4chan pass");
                return errorCode;
            }
            else {
                persistAuthorizedState(true);
                if (DEBUG) Log.i(TAG, "4chan pass successfully authorized");
                return 0;
            }
        }
    }

    protected MultipartEntity buildMultipartEntity() {
        List<Part> partsList = new ArrayList<Part>();
        partsList.add(new StringPart("act", "do_login", PartBase.ASCII_CHARSET));
        partsList.add(new StringPart("id", passToken, PartBase.ASCII_CHARSET));
        partsList.add(new StringPart("pin", passPIN, PartBase.ASCII_CHARSET));
        partsList.add(new StringPart("long_login", "yes", PartBase.ASCII_CHARSET));
        Part[] parts = partsList.toArray(new Part[partsList.size()]);
        if (DEBUG)
            dumpPartsList(partsList);
        MultipartEntity entity = new MultipartEntity(parts);
        return entity;
    }

    protected void dumpPartsList(List<Part> partsList) {
        if (DEBUG) Log.i(TAG, "Dumping mime parts list:");
        for (Part p : partsList) {
            if (!(p instanceof StringPart))
                continue;
            StringPart s = (StringPart)p;
            String line = s.getName() + ": " + s.getValue() + ", ";
            if (DEBUG) Log.i(TAG, line);
        }
    }

    protected String executeReportPost(MultipartEntity entity) {
        String url = URLFormatComponent.getUrl(context, URLFormatComponent.CHAN_AUTH_URL);
        try {
            ChanHttpResponse response = ChanHttpClient.get(context)
                    .execute(ChanHttpRequest.post(url).body(entity).build());
            if (DEBUG) Log.i(TAG, "Response statusCode=" + response.getCode());
            if (DEBUG) Log.i(TAG, "Cookies: " + ChanHttpClient.get(context).cookieStore().dump());
            return response.getBodyAsString();
        } catch (Exception e) {
            Log.e(TAG, "Exception while posting to url=" + url, e);
            return null;
        }
    }

    protected void dumpRequestContent(InputStream is) {
        if (DEBUG) Log.i(TAG, "Request Message Body:");
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(is));
            String l;
            while ((l = r.readLine()) != null)
                if (DEBUG) Log.i(TAG, l);
        }
        catch (IOException e) {
            if (DEBUG) Log.i(TAG, "Exception reading message for logging", e);
        }
    }

    protected String errorMessage = null;

    protected boolean postSuccessful(AuthorizePassResponse authorizePassResponse) {
        errorMessage = authorizePassResponse.getError(context);
        if (errorMessage != null && !errorMessage.isEmpty()) {
            return false;
        }

        if (DEBUG) Log.i(TAG, "isAuthorized:" + authorizePassResponse.isAuthorized());
        if (!authorizePassResponse.isAuthorized()) {
            Log.e(TAG, "Unable to post response=" + authorizePassResponse.getResponse());
            return false;
        }
        return true;
    }

    protected void persistAuthorizedState(boolean authorized) {
        PreferenceManager
                .getDefaultSharedPreferences(context)
                .edit()
                .putBoolean(SettingsActivity.PREF_PASS_ENABLED, authorized)
                .commit();
    }

    private void onCancelled() {
        Log.e(TAG, "Post cancelled");
        Toast.makeText(context, R.string.authorize_pass_cancelled, Toast.LENGTH_SHORT).show();
        if (dialogFragment != null) dialogFragment.dismiss();
    }

    private void onPostExecute(Integer result) {
        if (result != null && result != 0) {
            String error = context.getString(result) + ("".equals(errorMessage) ? "" : ": " + errorMessage);
            Toast.makeText(context, error, Toast.LENGTH_SHORT).show();
        }
        else if (result != null) {
            Toast.makeText(context, R.string.authorize_pass_successful, Toast.LENGTH_SHORT).show();
        }
        if (dialogFragment != null) dialogFragment.dismiss();
        refreshableActivity.refresh();
    }

}
