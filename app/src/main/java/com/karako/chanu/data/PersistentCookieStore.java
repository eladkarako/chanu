package com.karako.chanu.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import okhttp3.Cookie;
import okhttp3.CookieJar;
import okhttp3.HttpUrl;

/**
 * Persistent OkHttp cookie jar.
 *
 * <p>Cookies are stored as {@code originUrl<TAB>setCookieValue} so they can be parsed back
 * with the same origin they came from. This keeps 4chan PASS logins and post deletions
 * working across app restarts.</p>
 */
public class PersistentCookieStore implements CookieJar {

    private static final String TAG = PersistentCookieStore.class.getSimpleName();
    private static final String COOKIE_PREFS = "CookiePrefsFile";
    private static final String COOKIE_SET = "cookies";

    private final SharedPreferences prefs;
    private final List<StoredCookie> cookies = new ArrayList<>();

    private static final class StoredCookie {
        final String origin;
        final String value;

        StoredCookie(String origin, String value) {
            this.origin = origin;
            this.value = value;
        }

        Cookie parse() {
            HttpUrl url = HttpUrl.parse(origin);
            return url == null ? null : Cookie.parse(url, value);
        }
    }

    public PersistentCookieStore(Context context) {
        prefs = context.getSharedPreferences(COOKIE_PREFS, 0);
        load();
    }

    private synchronized void load() {
        cookies.clear();
        Set<String> stored = prefs.getStringSet(COOKIE_SET, Collections.emptySet());
        for (String item : stored) {
            int tab = item.indexOf('\t');
            if (tab <= 0 || tab >= item.length() - 1) {
                continue;
            }
            cookies.add(new StoredCookie(item.substring(0, tab), item.substring(tab + 1)));
        }
    }

    private synchronized void persist() {
        Set<String> stored = new HashSet<>();
        for (StoredCookie cookie : cookies) {
            stored.add(cookie.origin + "\t" + cookie.value);
        }
        prefs.edit().putStringSet(COOKIE_SET, stored).apply();
    }

    @Override
    public synchronized void saveFromResponse(@NonNull HttpUrl url, @NonNull List<Cookie> newCookies) {
        String origin = url.toString();
        for (Cookie cookie : newCookies) {
            removeMatching(cookie);
            if (cookie.expiresAt() > System.currentTimeMillis()) {
                cookies.add(new StoredCookie(origin, cookie.toString()));
            }
        }
        persist();
    }

    @NonNull
    @Override
    public synchronized List<Cookie> loadForRequest(@NonNull HttpUrl url) {
        List<Cookie> result = new ArrayList<>();
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (int i = cookies.size() - 1; i >= 0; i--) {
            StoredCookie stored = cookies.get(i);
            Cookie cookie = stored.parse();
            if (cookie == null || cookie.expiresAt() <= now) {
                cookies.remove(i);
                changed = true;
                continue;
            }
            if (cookie.matches(url)) {
                result.add(cookie);
            }
        }
        if (changed) {
            persist();
        }
        return result;
    }

    private void removeMatching(Cookie cookie) {
        for (int i = cookies.size() - 1; i >= 0; i--) {
            Cookie existing = cookies.get(i).parse();
            if (existing == null
                    || (existing.name().equals(cookie.name())
                    && TextUtils.equals(existing.domain(), cookie.domain())
                    && TextUtils.equals(existing.path(), cookie.path()))) {
                cookies.remove(i);
            }
        }
    }

    public synchronized void clear() {
        cookies.clear();
        prefs.edit().remove(COOKIE_SET).apply();
    }

    public synchronized void clearExpired(Date date) {
        long when = date == null ? System.currentTimeMillis() : date.getTime();
        boolean changed = false;
        for (int i = cookies.size() - 1; i >= 0; i--) {
            Cookie cookie = cookies.get(i).parse();
            if (cookie == null || cookie.expiresAt() <= when) {
                cookies.remove(i);
                changed = true;
            }
        }
        if (changed) {
            persist();
        }
    }

    public synchronized List<Cookie> getCookies() {
        List<Cookie> result = new ArrayList<>();
        for (StoredCookie stored : cookies) {
            Cookie cookie = stored.parse();
            if (cookie != null) {
                result.add(cookie);
            }
        }
        return result;
    }

    public synchronized String dump() {
        StringBuilder sb = new StringBuilder();
        for (Cookie cookie : getCookies()) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(cookie.name()).append('=').append(cookie.value());
        }
        if (sb.length() == 0) {
            Log.d(TAG, "Cookie store is empty");
        }
        return sb.toString();
    }
}
