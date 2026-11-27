package com.karako.chanu.loader;

/**
 * Immutable image loading options. The class mirrors the small subset of the old
 * image loader configuration that Chanu actually used, and maps it onto Glide.
 */
public class DisplayImageOptions {

    final boolean cacheInMemory;
    final boolean cacheOnDisk;
    final boolean resetViewBeforeLoading;
    final int stubImage;
    final FadeInBitmapDisplayer displayer;
    final String fullSizeImageLocation;
    final ImageSize imageSize;
    final ImageScaleType imageScaleType;

    private DisplayImageOptions(Builder builder) {
        this.cacheInMemory = builder.cacheInMemory;
        this.cacheOnDisk = builder.cacheOnDisk;
        this.resetViewBeforeLoading = builder.resetViewBeforeLoading;
        this.stubImage = builder.stubImage;
        this.displayer = builder.displayer;
        this.fullSizeImageLocation = builder.fullSizeImageLocation;
        this.imageSize = builder.imageSize;
        this.imageScaleType = builder.imageScaleType;
    }

    public static class Builder {
        private boolean cacheInMemory = true;
        private boolean cacheOnDisk = true;
        private boolean resetViewBeforeLoading = false;
        private int stubImage = 0;
        private FadeInBitmapDisplayer displayer = null;
        private String fullSizeImageLocation = null;
        private ImageSize imageSize = null;
        private ImageScaleType imageScaleType = ImageScaleType.NONE;

        public Builder cacheInMemory() {
            this.cacheInMemory = true;
            return this;
        }

        public Builder cacheInMemory(boolean cache) {
            this.cacheInMemory = cache;
            return this;
        }

        public Builder cacheOnDisc() {
            this.cacheOnDisk = true;
            return this;
        }

        public Builder cacheOnDisc(boolean cache) {
            this.cacheOnDisk = cache;
            return this;
        }

        public Builder resetViewBeforeLoading() {
            this.resetViewBeforeLoading = true;
            return this;
        }

        public Builder showStubImage(int drawableResId) {
            this.stubImage = drawableResId;
            return this;
        }

        public Builder displayer(FadeInBitmapDisplayer displayer) {
            this.displayer = displayer;
            return this;
        }

        public Builder fullSizeImageLocation(String path) {
            this.fullSizeImageLocation = path;
            return this;
        }

        public Builder imageSize(ImageSize imageSize) {
            this.imageSize = imageSize;
            return this;
        }

        public Builder imageScaleType(ImageScaleType imageScaleType) {
            this.imageScaleType = imageScaleType;
            return this;
        }

        public DisplayImageOptions build() {
            return new DisplayImageOptions(this);
        }
    }
}
