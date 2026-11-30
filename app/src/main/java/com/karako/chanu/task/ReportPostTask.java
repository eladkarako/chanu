package com.karako.chanu.task;

import android.content.Context;
import android.util.Log;
import android.widget.Toast;
import com.karako.chanu.activity.ChanIdentifiedActivity;
import com.karako.chanu.R;
import com.karako.chanu.util.ChanuCoroutines;
import com.karako.chanu.component.URLFormatComponent;
import com.karako.chanu.data.ReportPostResponse;
import com.karako.chanu.fragment.ReportingPostDialogFragment;
import com.karako.chanu.net.ChanHttpClient;
import com.karako.chanu.net.ChanHttpRequest;
import com.karako.chanu.net.ChanHttpResponse;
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
public class ReportPostTask {

    public static final String TAG = ReportPostTask.class.getSimpleName();
    public static final boolean DEBUG = false;

    private String boardCode = null;
    private long[] postNos = {};
    private int reportTypeIndex;
    private String recaptchaResponse;
    private Context context = null;
    private ReportingPostDialogFragment dialogFragment = null;
    private Job job = null;

    public ReportPostTask(ChanIdentifiedActivity refreshableActivity,
                          String boardCode, long threadNo, long[] postNos,
                          String reportType, int reportTypeIndex,
                          String recaptchaResponse)
    {
        this.context = refreshableActivity.getBaseContext();
        this.boardCode = boardCode;
        this.postNos = postNos;
        this.reportTypeIndex = reportTypeIndex;
        this.recaptchaResponse = recaptchaResponse;
    }

    public void execute(ReportingPostDialogFragment dialogFragment) {
        this.dialogFragment = dialogFragment;
        job = ChanuCoroutines.call(
                dialogFragment == null ? null : dialogFragment.getActivity(),
                () -> doInBackground(dialogFragment),
                this::onPostExecute);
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

    protected Integer doInBackground(ReportingPostDialogFragment dialogFragment) {
        try {
            MultipartEntity entity = buildMultipartEntity();
            if (entity == null) {
                Log.e(TAG, "Null entity returned building report post");
                return R.string.report_post_error;
            }

            String response = executeReportPost(entity);
            if (response == null || response.isEmpty()) {
                Log.e(TAG, "Null response posting report post");
                return R.string.report_post_error;
            }

            ReportPostResponse reportPostResponse = new ReportPostResponse(context, response);
            reportPostResponse.processResponse();

            if (!postSuccessful(reportPostResponse))
                return R.string.report_post_error;

            return 0;
        }
        catch (Exception e) {
            Log.e(TAG, "Error posting", e);
            return R.string.report_post_error;
        }
    }

    protected String reportTypeCode(int reportTypeIndex) {
        switch (reportTypeIndex) {
            case 0: return "vio";
            case 1: return "illegal";
            case 2:
            default: return "spam";
        }
    }

    protected MultipartEntity buildMultipartEntity() {
        List<StringPart> partsList = new ArrayList<StringPart>();
        partsList.add(new StringPart("mode", "report", PartBase.ASCII_CHARSET));
        partsList.add(new StringPart("cat", reportTypeCode(reportTypeIndex), PartBase.ASCII_CHARSET));
        partsList.add(new StringPart("board", boardCode, PartBase.ASCII_CHARSET));
        partsList.add(new StringPart("no", Long.toString(postNos[0]), PartBase.ASCII_CHARSET));
        partsList.add(new StringPart("g-recaptcha-response", recaptchaResponse, PartBase.ASCII_CHARSET));
        Part[] parts = partsList.toArray(new Part[partsList.size()]);
        if (DEBUG)
            dumpPartsList(partsList);
        MultipartEntity entity = new MultipartEntity(parts);
        return entity;
    }

    protected void dumpPartsList(List<StringPart> partsList) {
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
        String url = String.format(URLFormatComponent.getUrl(context, URLFormatComponent.CHAN_POST_URL_DELETE_FORMAT), boardCode);
        try {
            ChanHttpResponse response = ChanHttpClient.get(context)
                    .execute(ChanHttpRequest.post(url).body(entity).build());
            if (DEBUG) Log.i(TAG, "Response statusCode=" + response.getCode());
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

    protected boolean postSuccessful(ReportPostResponse reportPostResponse) {
        errorMessage = reportPostResponse.getError(context);
        if (errorMessage != null && !errorMessage.isEmpty()) {
            return false;
        }

        if (DEBUG) Log.i(TAG, "isPosted:" + reportPostResponse.isPosted());
        if (!reportPostResponse.isPosted()) {
            Log.e(TAG, "Unable to post response=" + reportPostResponse.getResponse());
            return false;
        }

        return true;
    }

    private void onCancelled() {
        Log.e(TAG, "Post cancelled");
        Toast.makeText(context, R.string.report_post_cancelled, Toast.LENGTH_SHORT).show();
        if (dialogFragment != null) dialogFragment.dismiss();
    }

    private void onPostExecute(Integer result) {
        if (result != null && result != 0) {
            String error = context.getString(result) + (errorMessage == null ? "" : ": " + errorMessage);
            Toast.makeText(context, error, Toast.LENGTH_SHORT).show();
        }
        else if (result != null) {
            Toast.makeText(context, R.string.report_post_successful, Toast.LENGTH_SHORT).show();
            // actually no reason to refresh when reporting posts, as nothing happens
            //refreshableActivity.refresh();
        }
        if (dialogFragment != null) dialogFragment.dismiss();
    }

}
