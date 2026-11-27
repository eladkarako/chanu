package com.karako.chanu.loader;

import java.util.Objects;

/**
 * Glide model that identifies a remote image plus an optional already-downloaded file.
 */
public class ChanImageUrl {

    private final String url;
    private final String localPath;

    public ChanImageUrl(String url) {
        this(url, null);
    }

    public ChanImageUrl(String url, String localPath) {
        this.url = url;
        this.localPath = localPath;
    }

    public String getUrl() {
        return url;
    }

    public String getLocalPath() {
        return localPath;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ChanImageUrl)) {
            return false;
        }
        ChanImageUrl that = (ChanImageUrl) o;
        return Objects.equals(url, that.url) && Objects.equals(localPath, that.localPath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(url, localPath);
    }

    @Override
    public String toString() {
        return url;
    }
}
