/**
 * 
 */
package com.karako.chanu.service;

import java.io.IOException;
import java.util.List;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.karako.chanu.activity.ChanActivityId;
import com.karako.chanu.activity.ChanIdentifiedService;
import com.karako.chanu.component.ActivityDispatcher;
import com.karako.chanu.data.ChanBoard;
import com.karako.chanu.data.ChanFileStorage;
import com.karako.chanu.data.ChanThread;
import com.karako.chanu.data.FetchParams;
import com.karako.chanu.service.profile.NetworkProfile;
import com.karako.chanu.service.profile.NetworkProfile.Failure;

/**
 * Refreshes the virtual Popular, Latest and Latest Images boards.
 *
 * <p>4chan retired the front page these boards used to be scraped from, so the data is
 * now assembled from the public JSON catalogs of a small set of active boards. Every
 * catalog request goes through {@link com.karako.chanu.net.ChanHttpClient}, which means it
 * shares the five-minute API cache, the Cronet/QUIC path and the OkHttp fallback with the
 * rest of the app.</p>
 *
 * @author "Grzegorz Nittner" <grzegorz.nittner@gmail.com>
 *
 */
public class FetchPopularThreadsService extends BaseChanService implements ChanIdentifiedService {
	private static final String TAG = FetchPopularThreadsService.class.getSimpleName();
	private static final boolean DEBUG = false;

    private boolean priority;
    private boolean backgroundLoad;

    public static boolean schedulePopularFetchService(Context context, boolean priority, boolean backgroundLoad) {
        if (!boardNeedsRefresh(context, priority)) {
            if (DEBUG) Log.i(TAG, "Skipping priority popular threads fetch service refresh unneeded");
            return false;
        }
        if (DEBUG) Log.i(TAG, "Start popular threads fetch service priority=" + priority + " background=" + backgroundLoad);
        Intent intent = new Intent(context, FetchPopularThreadsService.class);
        if (priority)
            intent.putExtra(PRIORITY_MESSAGE_FETCH, 1);
        if (backgroundLoad)
            intent.putExtra(BACKGROUND_LOAD, true);
        context.startService(intent);
        return true;
    }
    
    public static void clearServiceQueue(Context context) {
        if (DEBUG) Log.i(TAG, "Clearing chan fetch service queue");
        Intent intent = new Intent(context, FetchPopularThreadsService.class);
        intent.putExtra(CLEAR_FETCH_QUEUE, 1);
        context.startService(intent);
    }

	private static boolean boardNeedsRefresh(Context context, boolean forceRefresh) {
		FetchParams params = NetworkProfileManager.instance().getFetchParams();
        ChanBoard board = ChanFileStorage.loadBoardData(context, ChanBoard.POPULAR_BOARD_CODE);
        long now = System.currentTimeMillis();
        if (board != null && !board.defData && board.lastFetched > 0) {
        	long refresh = forceRefresh ? params.forceRefreshDelay : params.refreshDelay;
        	if (now - board.lastFetched < refresh) {
        		if (DEBUG) Log.i(TAG, "Skiping board " + ChanBoard.POPULAR_BOARD_CODE + " fetch as it was fetched "
        				+ ((now - board.lastFetched) / 1000) + "s ago, refresh delay is " + (refresh / 1000) + "s" );
        		return false;
        	}
        }
        return true;
	}

    public FetchPopularThreadsService() {
   		super("chan_popular_threads_fetch");
   	}

    protected FetchPopularThreadsService(String name) {
   		super(name);
   	}
    
	@Override
	protected void onHandleIntent(Intent intent) {
        backgroundLoad = intent.getBooleanExtra(BACKGROUND_LOAD, false);
		if (!isChanForegroundActivity() && !backgroundLoad) {
            if (DEBUG)
                Log.i(TAG, "Not foreground activity, exiting");
			return;
		}

        NetworkProfileManager.NetworkBroadcastReceiver.checkNetwork(this.getBaseContext());
        NetworkProfile profile = NetworkProfileManager.instance().getCurrentProfile();
        if (profile.getConnectionType() == NetworkProfile.Type.NO_CONNECTION
                || profile.getConnectionHealth() == NetworkProfile.Health.NO_CONNECTION) {
            if (DEBUG) Log.i(TAG, "No network connection, exiting");
            return;
        }

		priority = intent.getIntExtra(PRIORITY_MESSAGE_FETCH, 0) > 0;
		if (DEBUG) Log.i(TAG, "Handling popular threads fetch");
		handlePopularThreadsFetch();
	}
	
	private boolean isChanForegroundActivity() {
        return ActivityDispatcher.safeGetIsChanForegroundActivity(this);
	}

    private void handlePopularThreadsFetch() {
        long startTime = System.currentTimeMillis();
        PopularThreadsScraper.Result result;
        try {
            result = PopularThreadsScraper.fetch(getApplicationContext(), priority);
        } catch (Exception e) {
            Log.e(TAG, "Error assembling popular boards", e);
            NetworkProfileManager.instance().failedFetchingData(this, Failure.WRONG_DATA);
            return;
        }

        if (result.boardsFetched == 0) {
            Log.w(TAG, "No catalogs fetched, keeping cached popular boards");
            NetworkProfileManager.instance().failedFetchingData(this, Failure.NETWORK);
            return;
        }

        int fetchTime = (int) (System.currentTimeMillis() - startTime);
        try {
            storeBoard(ChanBoard.POPULAR_BOARD_CODE, result.popular);
            storeBoard(ChanBoard.LATEST_BOARD_CODE, result.latest);
            storeBoard(ChanBoard.LATEST_IMAGES_BOARD_CODE, result.latestImages);
            NetworkProfileManager.instance().finishedFetchingData(this, fetchTime, result.bytes);
            NetworkProfileManager.instance().finishedParsingData(this);
            if (DEBUG) Log.i(TAG, "Stored popular boards from " + result.boardsFetched
                    + " catalogs (" + result.networkBoards + " from network) in " + fetchTime + "ms");
        } catch (IOException e) {
            Log.e(TAG, "Could not store popular boards", e);
            NetworkProfileManager.instance().failedFetchingData(this, Failure.WRONG_DATA);
        }
    }

    private void storeBoard(String boardCode, List<ChanThread> threads) throws IOException {
        if (threads == null || threads.isEmpty()) {
            if (DEBUG) Log.i(TAG, "No threads for " + boardCode + ", keeping cached data");
            return;
        }

        Context context = getApplicationContext();
        ChanBoard board = ChanFileStorage.loadBoardData(context, boardCode);
        if (board == null || board.defData) {
            ChanBoard template = ChanBoard.getBoardByCode(context, boardCode);
            if (template == null) {
                ChanBoard.initBoards(context);
                template = ChanBoard.getBoardByCode(context, boardCode);
            }
            if (template == null) {
                Log.e(TAG, "Unknown virtual board " + boardCode);
                return;
            }
            board = template.copy();
        }

        board.link = boardCode;
        board.defData = false;
        board.threads = threads.toArray(new ChanThread[0]);
        board.loadedThreads = board.threads;
        board.lastFetched = System.currentTimeMillis();
        board.updateCountersAfterLoad(context);
        ChanFileStorage.storeBoardData(context, board);
        if (DEBUG) Log.i(TAG, "Stored " + threads.size() + " threads for /" + boardCode + "/");
    }

	@Override
	public ChanActivityId getChanActivityId() {
		return new ChanActivityId(ChanBoard.POPULAR_BOARD_CODE, -1, priority);
	}
}
