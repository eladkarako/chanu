package com.karako.chanu.activity;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.util.Log;
import android.util.Pair;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.karako.chanu.R;
import com.karako.chanu.util.ResConfig;
import com.karako.chanu.util.ChanuCoroutines;
import com.karako.chanu.component.ActivityDispatcher;
import com.karako.chanu.data.ChanBoard;
import com.karako.chanu.data.ChanFileStorage;
import com.karako.chanu.data.ChanPost;
import com.karako.chanu.data.ChanThread;
import com.karako.chanu.data.LastActivity;
import com.karako.chanu.gallery.ChanMedia;
import com.karako.chanu.loader.ChanImageUrl;
import com.karako.chanu.service.NetworkProfileManager;
import com.karako.chanu.service.ThreadImageDownloadService;
import com.karako.chanu.service.profile.NetworkProfile;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Glide/ViewPager2 based image gallery.
 *
 * <p>It replaces the bundled Gallery3D application while keeping the original entry points
 * and view types: a single photo pager, a thread album grid, a per-board offline album and
 * the album set covering everything in the cache.</p>
 */
public class GalleryViewActivity extends Activity implements ChanIdentifiedActivity {

    public static final String TAG = "GalleryViewActivity";

    public static final String BOARD_CODE = "boardCode";
    public static final String THREAD_NO = "threadNo";
    public static final String POST_NO = "postNo";

    private static final boolean DEBUG = false;

    public static final String VIEW_TYPE = "viewType";

    public enum ViewType {
        PHOTO_VIEW,
        ALBUM_VIEW,
        OFFLINE_ALBUM_VIEW,
        OFFLINE_ALBUMSET_VIEW
    }

    public static final int PROGRESS_REFRESH_MSG = 0;
    public static final int START_DOWNLOAD_MSG = 1;
    public static final int FINISHED_DOWNLOAD_MSG = 2;
    public static final int DOWNLOAD_ERROR_MSG = 3;
    public static final int UPDATE_POSTNO_MSG = 4;

    private ViewType viewType = ViewType.PHOTO_VIEW;
    private String boardCode = null;
    private long threadNo = 0;
    private long postNo = 0;

    private ProgressBar progressBar;
    private ViewPager2 pager;
    private RecyclerView grid;

    private final List<GalleryItem> items = new ArrayList<>();
    private PagerAdapter pagerAdapter;
    private GridAdapter gridAdapter;
    private boolean pagerFromGrid = false;

    protected Handler handler;

    public static void startActivity(Context from, ChanActivityId aid) {
        startActivity(from, aid.boardCode, aid.threadNo, aid.postNo);
    }

    public static void startActivity(Context from, String boardCode, long threadNo, long postId) {
        Intent intent = createIntent(from, boardCode, threadNo, postId, ViewType.PHOTO_VIEW);
        if (DEBUG) Log.i(TAG, "Starting full screen image viewer for: " + boardCode + "/" + threadNo + "/" + postId);
        from.startActivity(intent);
    }

    public static void startActivity(Context from, AdapterView<?> adapterView, View view, int position, long id) {
        Cursor cursor = (Cursor) adapterView.getItemAtPosition(position);
        final long postId = cursor.getLong(cursor.getColumnIndex(ChanPost.POST_ID));
        final String boardCode = cursor.getString(cursor.getColumnIndex(ChanPost.POST_BOARD_CODE));
        final long resto = cursor.getLong(cursor.getColumnIndex(ChanPost.POST_RESTO));
        final long threadNo = resto <= 0 ? postId : resto;
        startActivity(from, boardCode, threadNo, postId);
    }

    public static Intent createIntent(Context from, String boardCode, long threadNo, long postId, ViewType viewType) {
        if (DEBUG) Log.i(TAG, "createIntent() viewType=" + viewType);
        Intent intent = new Intent(from, GalleryViewActivity.class);
        intent.putExtra(VIEW_TYPE, viewType.toString());
        intent.putExtra(BOARD_CODE, boardCode);
        intent.putExtra(THREAD_NO, threadNo);
        intent.putExtra(POST_NO, postId);
        return intent;
    }

    public static void startAlbumViewActivity(Context from, String boardCode, long threadNo) {
        if (DEBUG) Log.i(TAG, "Starting gallery folder viewer for: " + boardCode + "/" + threadNo);
        from.startActivity(getAlbumViewIntent(from, boardCode, threadNo));
    }

    public static void startOfflineAlbumViewActivity(Context from, String boardCode) {
        if (DEBUG) Log.i(TAG, "Starting offline gallery viewer for " + (boardCode != null ? "board " + boardCode : "whole cache"));
        from.startActivity(getOfflineAlbumViewIntent(from, boardCode));
    }

    public static Intent getAlbumViewIntent(Context from, String boardCode, long threadNo) {
        Intent intent = new Intent(from, GalleryViewActivity.class);
        intent.putExtra(BOARD_CODE, boardCode);
        intent.putExtra(THREAD_NO, threadNo);
        intent.putExtra(VIEW_TYPE, ViewType.ALBUM_VIEW.toString());
        return intent;
    }

    public static Intent getOfflineAlbumViewIntent(Context from, String boardCode) {
        Intent intent = new Intent(from, GalleryViewActivity.class);
        if (boardCode == null || boardCode.isEmpty()) {
            intent.putExtra(VIEW_TYPE, ViewType.OFFLINE_ALBUMSET_VIEW.toString());
        } else {
            intent.putExtra(BOARD_CODE, boardCode);
            intent.putExtra(VIEW_TYPE, ViewType.OFFLINE_ALBUM_VIEW.toString());
        }
        return intent;
    }

    @Override
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        requestWindowFeature(Window.FEATURE_ACTION_BAR_OVERLAY);
        setContentView(R.layout.gallery_layout);

        handler = new Handler(Looper.getMainLooper());
        progressBar = findViewById(R.id.full_screen_progress_bar);
        pager = findViewById(R.id.gallery_pager);
        grid = findViewById(R.id.gallery_grid);

        grid.setLayoutManager(new GridLayoutManager(this, ResConfig.integer(this, R.integer.gallery_grid_columns)));
        gridAdapter = new GridAdapter();
        grid.setAdapter(gridAdapter);

        pagerAdapter = new PagerAdapter();
        pager.setAdapter(pagerAdapter);
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (position >= 0 && position < items.size()) {
                    postNo = items.get(position).postNo;
                }
                updateActionBarTitle();
            }
        });

        if (bundle != null) {
            viewType = ViewType.valueOf(bundle.getString(VIEW_TYPE, ViewType.PHOTO_VIEW.toString()));
            boardCode = bundle.getString(BOARD_CODE);
            threadNo = bundle.getLong(THREAD_NO, 0);
            postNo = bundle.getLong(POST_NO, 0);
        } else {
            setFromIntent(getIntent());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        setFromIntent(intent);
        loadItemsAsync();
    }

    @Override
    protected void onStart() {
        super.onStart();
        loadItemsAsync();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle bundle) {
        super.onSaveInstanceState(bundle);
        if (pager != null && pager.getVisibility() == View.VISIBLE) {
            postNo = currentPostNo();
        }
        bundle.putString(VIEW_TYPE, viewType.toString());
        bundle.putString(BOARD_CODE, boardCode);
        bundle.putLong(THREAD_NO, threadNo);
        bundle.putLong(POST_NO, postNo);
        ActivityDispatcher.store(this);
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (grid != null && grid.getLayoutManager() instanceof GridLayoutManager) {
            ((GridLayoutManager) grid.getLayoutManager())
                    .setSpanCount(calculateColumns());
        }
    }

    private int calculateColumns() {
        int width = getResources().getConfiguration().screenWidthDp;
        return Math.max(2, width / 120);
    }

    protected void setFromIntent(Intent intent) {
        String s = intent.getStringExtra(VIEW_TYPE);
        if (s != null && !s.isEmpty()) {
            viewType = ViewType.valueOf(s);
        } else {
            viewType = ViewType.OFFLINE_ALBUMSET_VIEW;
        }
        boardCode = intent.getStringExtra(BOARD_CODE);
        threadNo = intent.getLongExtra(THREAD_NO, 0);
        postNo = intent.getLongExtra(POST_NO, 0);
        if (DEBUG) Log.i(TAG, "setFromIntent() loaded /" + boardCode + "/" + threadNo + "#" + postNo
                + " viewType=" + viewType);
    }

    private void loadItemsAsync() {
        setProgressBar(true);
        final ViewType requestedType = viewType;
        final String requestedBoard = boardCode;
        final long requestedThread = threadNo;
        final List<GalleryItem> loaded = new ArrayList<>();
        ChanuCoroutines.backgroundThenMain(new Runnable() {
            @Override
            public void run() {
                loaded.addAll(buildItems(requestedType, requestedBoard, requestedThread));
            }
        }, new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed())
                    return;
                items.clear();
                items.addAll(loaded);
                render(requestedType);
                setProgressBar(false);
                updateActionBarTitle();
                activityChangeAsync();
            }
        });
    }

    private List<GalleryItem> buildItems(ViewType type, String board, long thread) {
        List<GalleryItem> result = new ArrayList<>();
        switch (type) {
            case PHOTO_VIEW:
            case ALBUM_VIEW:
                addThreadItems(result, board, thread);
                break;
            case OFFLINE_ALBUM_VIEW:
                addBoardItems(result, board);
                break;
            case OFFLINE_ALBUMSET_VIEW:
                addAlbumSetItems(result);
                break;
        }
        return result;
    }

    private void addThreadItems(List<GalleryItem> result, String board, long thread) {
        if (board == null || board.isEmpty() || thread <= 0) {
            return;
        }
        ChanThread chanThread = null;
        try {
            chanThread = ChanFileStorage.loadThreadData(getApplicationContext(), board, thread);
        } catch (Exception e) {
            Log.e(TAG, "Could not load thread " + board + "/" + thread, e);
        }
        if (chanThread == null || chanThread.posts == null) {
            return;
        }
        for (ChanPost post : chanThread.posts) {
            if (post == null || post.ext == null || post.filedeleted != 0) {
                continue;
            }
            if (!isImageExtension(post.ext)) {
                continue;
            }
            String url = post.imageUrl(getApplicationContext());
            if (url == null) {
                continue;
            }
            String thumb = post.thumbnailUrl(getApplicationContext());
            if (thumb != null && thumb.startsWith("drawable://")) {
                thumb = url;
            }
            File local = hiddenImageFile(post.board != null ? post.board : board, post.no, post.ext);
            result.add(new GalleryItem(url, thumb, local == null ? null : local.getAbsolutePath(),
                    post.no, post.board != null ? post.board : board, thread));
        }
    }

    private void addBoardItems(List<GalleryItem> result, String board) {
        if (board == null || board.isEmpty()) {
            return;
        }
        File dir = ChanFileStorage.getBoardCacheDirectory(getApplicationContext(), board);
        addDirectoryItems(result, dir, board, 0);
    }

    private void addAlbumSetItems(List<GalleryItem> result) {
        File root = ChanFileStorage.getCacheDirectory(getApplicationContext());
        File[] children = root == null ? null : root.listFiles();
        if (children == null) {
            return;
        }
        Arrays.sort(children, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File child : children) {
            if (child.isDirectory()) {
                addDirectoryItems(result, child, child.getName(), 0);
            }
        }
    }

    private void addDirectoryItems(List<GalleryItem> result, File dir, String board, long thread) {
        File[] files = dir == null ? null : dir.listFiles();
        if (files == null) {
            return;
        }
        Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        for (File file : files) {
            if (!file.isFile()) {
                continue;
            }
            String name = file.getName();
            int dot = name.lastIndexOf('.');
            if (dot <= 0) {
                continue;
            }
            String ext = name.substring(dot + 1);
            if (!isImageExtension(ext)) {
                continue;
            }
            long postNo = parsePostNo(name.substring(0, dot));
            String path = file.getAbsolutePath();
            result.add(new GalleryItem("file://" + path, "file://" + path, path, postNo, board, thread));
        }
    }

    private File hiddenImageFile(String board, long postNo, String ext) {
        if (board == null || ext == null) {
            return null;
        }
        File file = new File(ChanFileStorage.getBoardCacheDirectory(getApplicationContext(), board),
                postNo + ext);
        return file.isFile() && file.length() > 0 ? file : null;
    }

    private static long parsePostNo(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return 0;
        }
    }

    private static boolean isImageExtension(String ext) {
        String normalized = ChanMedia.normalizeExtension(ext);
        if (normalized == null) {
            return false;
        }
        switch (normalized) {
            case "jpg":
            case "jpeg":
            case "png":
            case "gif":
            case "webp":
            case "bmp":
                return true;
            default:
                return false;
        }
    }

    private void render(ViewType type) {
        if (items.isEmpty()) {
            Toast.makeText(this, R.string.no_images_to_display, Toast.LENGTH_SHORT).show();
        }
        gridAdapter.notifyDataSetChanged();
        pagerAdapter.notifyDataSetChanged();

        if (type == ViewType.PHOTO_VIEW) {
            showPager(indexOfPost(postNo), false);
        } else {
            showGrid();
        }
    }

    private int indexOfPost(long targetPostNo) {
        if (targetPostNo <= 0) {
            return 0;
        }
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).postNo == targetPostNo) {
                return i;
            }
        }
        return 0;
    }

    private void showGrid() {
        pager.setVisibility(View.GONE);
        grid.setVisibility(View.VISIBLE);
        updateActionBarTitle();
    }

    private void showPager(int position, boolean fromGrid) {
        if (items.isEmpty()) {
            showGrid();
            return;
        }
        pagerFromGrid = fromGrid;
        grid.setVisibility(View.GONE);
        pager.setVisibility(View.VISIBLE);
        int index = Math.max(0, Math.min(items.size() - 1, position));
        pager.setCurrentItem(index, false);
        postNo = items.get(index).postNo;
        updateActionBarTitle();
    }

    private long currentPostNo() {
        int position = pager.getCurrentItem();
        if (position >= 0 && position < items.size()) {
            return items.get(position).postNo;
        }
        return postNo;
    }

    private void updateActionBarTitle() {
        if (getActionBar() == null) {
            return;
        }
        getActionBar().setDisplayShowHomeEnabled(true);
        getActionBar().setDisplayHomeAsUpEnabled(true);
        if (pager.getVisibility() == View.VISIBLE && !items.isEmpty()) {
            getActionBar().setTitle((pager.getCurrentItem() + 1) + " / " + items.size());
            return;
        }
        switch (viewType) {
            case OFFLINE_ALBUMSET_VIEW:
                getActionBar().setTitle(R.string.offline_chan_view_menu);
                break;
            case OFFLINE_ALBUM_VIEW:
                getActionBar().setTitle(boardTitle());
                break;
            case PHOTO_VIEW:
            case ALBUM_VIEW:
            default:
                getActionBar().setTitle(boardTitle());
        }
    }

    private String boardTitle() {
        if (boardCode == null || boardCode.isEmpty()) {
            return getString(R.string.board_thread_gallery_menu);
        }
        String name = ChanBoard.getName(getApplicationContext(), boardCode);
        return (name == null ? "Board" : name) + " /" + boardCode + "/";
    }

    private void setProgressBar(boolean on) {
        if (progressBar != null) {
            progressBar.setVisibility(on ? View.VISIBLE : View.GONE);
        }
    }

    private void activityChangeAsync() {
        final ChanIdentifiedActivity activity = this;
        ChanuCoroutines.background(new Runnable() {
            @Override
            public void run() {
                if (NetworkProfileManager.instance().getActivity() != activity) {
                    NetworkProfileManager.instance().activityChange(activity);
                }
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (pager.getVisibility() == View.VISIBLE && pagerFromGrid) {
            pagerFromGrid = false;
            showGrid();
            return;
        }
        if (pager.getVisibility() == View.VISIBLE && items.size() > 1) {
            // Photo view opened directly: keep the standard back behaviour.
        }
        navigateUp();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.gallery_view_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == android.R.id.home) {
            navigateUp();
            return true;
        } else if (id == R.id.download_all_images_to_gallery_menu) {
            if (boardCode != null && threadNo > 0) {
                ThreadImageDownloadService.startDownloadViaThreadMenu(getBaseContext(), boardCode, threadNo, new long[]{});
                Toast.makeText(this, R.string.download_all_images_notice, Toast.LENGTH_SHORT).show();
            }
            return true;
        } else if (id == R.id.offline_board_view_menu) {
            GalleryViewActivity.startOfflineAlbumViewActivity(this, boardCode);
            return true;
        } else if (id == R.id.offline_chan_view_menu) {
            GalleryViewActivity.startOfflineAlbumViewActivity(this, null);
            return true;
        } else if (id == R.id.web_menu) {
            String url;
            if (postNo > 0) {
                url = ChanPost.postUrl(this, boardCode, threadNo, postNo);
            } else {
                url = ChanThread.threadUrl(this, boardCode, threadNo);
            }
            ActivityDispatcher.launchUrlInBrowser(this, url);
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void navigateUp() {
        Pair<Integer, ActivityManager.RunningTaskInfo> p = ActivityDispatcher.safeGetRunningTasks(this);
        ActivityManager.RunningTaskInfo task = p.second;
        if (task != null && task.baseActivity != null
                && !this.getClass().getName().equals(task.baseActivity.getClassName())) {
            finish();
            return;
        }

        Intent intent = null;
        switch (viewType) {
            case PHOTO_VIEW:
                intent = new Intent(this, ThreadActivity.class);
                intent.putExtra(BOARD_CODE, boardCode);
                intent.putExtra(THREAD_NO, threadNo);
                intent.putExtra(ChanPost.POST_NO, postNo);
                break;
            case ALBUM_VIEW:
                intent = new Intent(this, ThreadActivity.class);
                intent.putExtra(BOARD_CODE, boardCode);
                intent.putExtra(THREAD_NO, threadNo);
                break;
            case OFFLINE_ALBUM_VIEW:
                intent = new Intent(this, BoardActivity.class);
                intent.putExtra(BOARD_CODE, boardCode);
                break;
            case OFFLINE_ALBUMSET_VIEW:
                if (boardCode == null || boardCode.isEmpty()) {
                    boardCode = ChanBoard.defaultBoardCode(this);
                }
                intent = BoardActivity.createIntent(this, boardCode, "");
                intent.putExtra(ActivityDispatcher.IGNORE_DISPATCH, true);
                break;
        }
        if (intent != null) {
            startActivity(intent);
        }
        finish();
    }

    @Override
    public ChanActivityId getChanActivityId() {
        return new ChanActivityId(LastActivity.GALLERY_ACTIVITY, boardCode, threadNo, postNo, viewType);
    }

    @Override
    public Handler getChanHandler() {
        return handler;
    }

    @Override
    public void refresh() {
    }

    @Override
    public void closeSearch() {
    }

    @Override
    public void setProgress(boolean on) {
        setProgressBar(on);
    }

    @Override
    public void switchBoard(String boardCode, String query) {
    }

    private static final class GalleryItem {
        final String url;
        final String thumbUrl;
        final String localPath;
        final long postNo;
        final String boardCode;
        final long threadNo;

        GalleryItem(String url, String thumbUrl, String localPath, long postNo,
                    String boardCode, long threadNo) {
            this.url = url;
            this.thumbUrl = thumbUrl;
            this.localPath = localPath;
            this.postNo = postNo;
            this.boardCode = boardCode;
            this.threadNo = threadNo;
        }

        ChanImageUrl model(boolean thumbnail) {
            String target = thumbnail && thumbUrl != null ? thumbUrl : url;
            return new ChanImageUrl(target, localPath);
        }
    }

    private final class GridAdapter extends RecyclerView.Adapter<ThumbHolder> {

        @NonNull
        @Override
        public ThumbHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.gallery_thumb_item, parent, false);
            return new ThumbHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ThumbHolder holder, int position) {
            final GalleryItem item = items.get(position);
            holder.bind(item, true);
            holder.itemView.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showPager(holder.getBindingAdapterPosition(), true);
                }
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private final class ThumbHolder extends RecyclerView.ViewHolder {
        final ImageView image;

        ThumbHolder(@NonNull View itemView) {
            super(itemView);
            image = itemView.findViewById(R.id.gallery_thumb);
        }

        void bind(GalleryItem item, boolean thumbnail) {
            Glide.with(image.getContext())
                    .load(item.model(thumbnail))
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .centerCrop()
                    .into(image);
        }
    }

    private final class PagerAdapter extends RecyclerView.Adapter<PagerHolder> {

        @NonNull
        @Override
        public PagerHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.gallery_image_item, parent, false);
            return new PagerHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull PagerHolder holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }
    }

    private final class PagerHolder extends RecyclerView.ViewHolder {
        final ImageView image;

        PagerHolder(@NonNull View itemView) {
            super(itemView);
            image = itemView.findViewById(R.id.gallery_image);
        }

        void bind(GalleryItem item) {
            Glide.with(image.getContext())
                    .load(item.model(false))
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .fitCenter()
                    .into(image);
        }
    }
}
