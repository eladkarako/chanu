package com.karako.chanu.service;

import android.content.Context;
import android.util.Log;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.karako.chanu.component.URLFormatComponent;
import com.karako.chanu.data.ChanBoard;
import com.karako.chanu.data.ChanThread;
import com.karako.chanu.net.ChanHttpClient;
import com.karako.chanu.net.ChanHttpRequest;
import com.karako.chanu.net.ChanHttpResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Builds the virtual Popular, Latest and Latest Images boards from 4chan's public JSON
 * catalogs.
 *
 * <p>The old front page is gone and now sits behind browser verification, so it cannot be
 * scraped reliably. Instead this class reads {@code /{board}/catalog.json} for a small set
 * of active boards, ranks the threads by recent activity and stores the result in the same
 * board buffers the rest of the app uses. Every request goes through
 * {@link ChanHttpClient}, so it shares the five-minute API cache, the Cronet/QUIC path and
 * the OkHttp fallback.</p>
 */
final class PopularThreadsScraper {

    private static final String TAG = PopularThreadsScraper.class.getSimpleName();
    private static final boolean DEBUG = false;

    /**
     * Browser-like headers. The JSON API does not require them, but they keep the catalog
     * requests indistinguishable from a normal browser if 4chan tightens its edge rules.
     */
    private static final String BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; Pixel 5) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";
    private static final String ACCEPT = "application/json, text/plain, */*";
    private static final String ACCEPT_LANGUAGE = "en-US,en;q=0.9";
    private static final String REFERER = "https://boards.4chan.org/";

    /**
     * Active, mostly safe-for-work boards. Keeping the list small bounds the number of
     * catalog requests; each response is still cached for five minutes by ChanHttpClient.
     */
    private static final String[] SFW_SOURCE_BOARDS = {
            "a", "g", "v", "vg", "tv", "mu", "fit", "sci", "biz", "int", "out", "toy"
    };

    /** Added only when the user has enabled NSFW boards in Settings. */
    private static final String[] NSFW_SOURCE_BOARDS = {
            "b", "pol", "r9k"
    };

    private static final int POPULAR_LIMIT = 15;
    private static final int LATEST_LIMIT = 15;
    private static final int LATEST_IMAGES_LIMIT = 15;
    private static final int MAX_POPULAR_PER_BOARD = 3;
    private static final int FETCH_THREADS = 4;

    private static final Comparator<ScoredThread> BY_SCORE = new Comparator<ScoredThread>() {
        @Override
        public int compare(ScoredThread left, ScoredThread right) {
            return Double.compare(right.score, left.score);
        }
    };

    private static final Comparator<ScoredThread> BY_LAST_MODIFIED = new Comparator<ScoredThread>() {
        @Override
        public int compare(ScoredThread left, ScoredThread right) {
            return Long.compare(right.lastModified, left.lastModified);
        }
    };

    private PopularThreadsScraper() {
    }

    static Result fetch(Context context, boolean forceRefresh) {
        long nowSeconds = System.currentTimeMillis() / 1000L;
        List<BoardCatalog> catalogs = fetchCatalogs(context, sourceBoards(context), forceRefresh);

        List<ScoredThread> all = new ArrayList<ScoredThread>();
        int bytes = 0;
        int networkBoards = 0;
        for (BoardCatalog catalog : catalogs) {
            bytes += catalog.body.length;
            if (!catalog.fromCache) {
                networkBoards++;
            }
            all.addAll(parseCatalog(catalog, nowSeconds));
        }

        if (DEBUG) {
            Log.i(TAG, "Assembled " + all.size() + " threads from " + catalogs.size()
                    + " catalogs (" + networkBoards + " from network, " + bytes + " bytes)");
        }

        return new Result(selectPopular(all), selectLatest(all), selectLatestImages(all),
                catalogs.size(), networkBoards, bytes);
    }

    private static List<String> sourceBoards(Context context) {
        List<String> boards = new ArrayList<String>();
        addBoards(boards, SFW_SOURCE_BOARDS);
        if (ChanBoard.showNSFW(context)) {
            addBoards(boards, NSFW_SOURCE_BOARDS);
        }
        return boards;
    }

    private static void addBoards(List<String> target, String[] codes) {
        for (String code : codes) {
            if (!ChanBoard.isRemoved(code) && !target.contains(code)) {
                target.add(code);
            }
        }
    }

    private static List<BoardCatalog> fetchCatalogs(Context context, List<String> boards,
                                                    boolean forceRefresh) {
        List<BoardCatalog> catalogs = new ArrayList<BoardCatalog>();
        if (boards.isEmpty()) {
            return catalogs;
        }

        ExecutorService executor = Executors.newFixedThreadPool(
                Math.min(FETCH_THREADS, boards.size()));
        try {
            List<Future<BoardCatalog>> futures = new ArrayList<Future<BoardCatalog>>();
            for (final String boardCode : boards) {
                futures.add(executor.submit(() -> fetchCatalog(context, boardCode, forceRefresh)));
            }
            for (Future<BoardCatalog> future : futures) {
                try {
                    BoardCatalog catalog = future.get();
                    if (catalog != null) {
                        catalogs.add(catalog);
                    }
                } catch (Exception e) {
                    Log.w(TAG, "Could not read a catalog response", e);
                }
            }
        } finally {
            executor.shutdown();
        }
        return catalogs;
    }

    private static BoardCatalog fetchCatalog(Context context, String boardCode,
                                              boolean forceRefresh) {
        String url = String.format(URLFormatComponent.getUrl(context,
                URLFormatComponent.CHAN_CATALOG_API_URL_FORMAT), boardCode);
        try {
            ChanHttpResponse response = ChanHttpClient.get(context).execute(
                    ChanHttpRequest.get(url)
                            .header("User-Agent", BROWSER_USER_AGENT)
                            .header("Accept", ACCEPT)
                            .header("Accept-Language", ACCEPT_LANGUAGE)
                            .header("Referer", REFERER)
                            .forceRefresh(forceRefresh)
                            .build());

            if (!response.isSuccessful() || !response.isJson()) {
                Log.w(TAG, "Catalog /" + boardCode + "/ returned code=" + response.getCode()
                        + " type=" + response.getContentType());
                return null;
            }
            return new BoardCatalog(boardCode, response.getBody(), response.isFromCache());
        } catch (IOException e) {
            Log.w(TAG, "Catalog /" + boardCode + "/ failed: " + e.getMessage());
            return null;
        }
    }

    private static List<ScoredThread> parseCatalog(BoardCatalog catalog, long nowSeconds) {
        List<ScoredThread> threads = new ArrayList<ScoredThread>();
        ObjectMapper mapper = BoardParserService.getJsonMapper();
        try {
            JsonNode root = mapper.readTree(catalog.body);
            if (root == null || !root.isArray()) {
                Log.w(TAG, "Catalog /" + catalog.boardCode + "/ is not a JSON array");
                return threads;
            }
            for (JsonNode page : root) {
                for (JsonNode threadNode : page.path("threads")) {
                    try {
                        ChanThread thread = mapper.treeToValue(threadNode, ChanThread.class);
                        if (thread == null || thread.no <= 0) {
                            continue;
                        }
                        // Sticky announcements and closed threads are not "trending".
                        if (thread.sticky > 0 || thread.closed > 0) {
                            continue;
                        }

                        thread.board = catalog.boardCode;
                        thread.resto = 0;
                        thread.loadedFromBoard = true;
                        thread.jumpToPostNo = thread.no;
                        thread.lastFetched = nowSeconds * 1000L;

                        long lastModified = threadNode.path("last_modified").asLong(thread.time);
                        long created = thread.time > 0 ? thread.time : lastModified;
                        double ageHours = Math.max(1.0, (nowSeconds - created) / 3600.0);
                        double score = (Math.max(0, thread.replies)
                                + Math.max(0, thread.images) * 0.5) / ageHours;

                        threads.add(new ScoredThread(thread, lastModified, score));
                    } catch (Exception e) {
                        Log.w(TAG, "Could not parse a thread in /" + catalog.boardCode + "/", e);
                    }
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not parse catalog /" + catalog.boardCode + "/", e);
        }
        return threads;
    }

    private static List<ChanThread> selectPopular(List<ScoredThread> all) {
        Map<String, List<ScoredThread>> byBoard = new HashMap<String, List<ScoredThread>>();
        for (ScoredThread scored : all) {
            if (scored.thread.replies <= 0 && scored.thread.images <= 0) {
                continue;
            }
            List<ScoredThread> boardThreads = byBoard.get(scored.thread.board);
            if (boardThreads == null) {
                boardThreads = new ArrayList<ScoredThread>();
                byBoard.put(scored.thread.board, boardThreads);
            }
            boardThreads.add(scored);
        }

        // Keep one board from filling the whole list.
        List<ScoredThread> pool = new ArrayList<ScoredThread>();
        for (List<ScoredThread> boardThreads : byBoard.values()) {
            Collections.sort(boardThreads, BY_SCORE);
            int limit = Math.min(MAX_POPULAR_PER_BOARD, boardThreads.size());
            for (int i = 0; i < limit; i++) {
                pool.add(boardThreads.get(i));
            }
        }

        Collections.sort(pool, BY_SCORE);
        return toThreads(pool, POPULAR_LIMIT);
    }

    private static List<ChanThread> selectLatest(List<ScoredThread> all) {
        List<ScoredThread> sorted = new ArrayList<ScoredThread>(all);
        Collections.sort(sorted, BY_LAST_MODIFIED);
        return toThreads(sorted, LATEST_LIMIT);
    }

    private static List<ChanThread> selectLatestImages(List<ScoredThread> all) {
        List<ScoredThread> images = new ArrayList<ScoredThread>();
        for (ScoredThread scored : all) {
            if (scored.thread.tim > 0 && scored.thread.filedeleted == 0) {
                images.add(scored);
            }
        }
        Collections.sort(images, BY_LAST_MODIFIED);
        return toThreads(images, LATEST_IMAGES_LIMIT);
    }

    private static List<ChanThread> toThreads(List<ScoredThread> scored, int limit) {
        int size = Math.min(limit, scored.size());
        List<ChanThread> threads = new ArrayList<ChanThread>(size);
        for (int i = 0; i < size; i++) {
            threads.add(scored.get(i).thread);
        }
        return threads;
    }

    static final class Result {
        final List<ChanThread> popular;
        final List<ChanThread> latest;
        final List<ChanThread> latestImages;
        final int boardsFetched;
        final int networkBoards;
        final int bytes;

        Result(List<ChanThread> popular, List<ChanThread> latest,
               List<ChanThread> latestImages, int boardsFetched, int networkBoards, int bytes) {
            this.popular = popular;
            this.latest = latest;
            this.latestImages = latestImages;
            this.boardsFetched = boardsFetched;
            this.networkBoards = networkBoards;
            this.bytes = bytes;
        }
    }

    private static final class BoardCatalog {
        final String boardCode;
        final byte[] body;
        final boolean fromCache;

        BoardCatalog(String boardCode, byte[] body, boolean fromCache) {
            this.boardCode = boardCode;
            this.body = body;
            this.fromCache = fromCache;
        }
    }

    private static final class ScoredThread {
        final ChanThread thread;
        final long lastModified;
        final double score;

        ScoredThread(ChanThread thread, long lastModified, double score) {
            this.thread = thread;
            this.lastModified = lastModified;
            this.score = score;
        }
    }
}
