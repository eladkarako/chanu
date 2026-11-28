package com.karako.chanu.component;

import com.karako.chanu.R;
import com.karako.chanu.util.ResConfig;

import android.view.KeyEvent;
import android.widget.AbsListView;

/**
* Created with IntelliJ IDEA.
* User: johnarleyburns
* Date: 9/13/13
* Time: 8:42 PM
* To change this template use File | Settings | File Templates.
*/
public class ListViewKeyScroller {

    public static boolean dispatchKeyEvent(KeyEvent event, AbsListView absListView) {
        if (absListView == null)
            return false;
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_VOLUME_UP:
                    scrollToPrevious(absListView);
                    return true;
                case KeyEvent.KEYCODE_VOLUME_DOWN:
                    scrollToNext(absListView);
                    return true;
            }
        }
        if (event.getAction() == KeyEvent.ACTION_UP
                && (event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP
                || event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            return true;
        }
        return false;
    }

    private static void scrollToPrevious(AbsListView absListView) {
        if (absListView == null)
            return;
        int offset = ResConfig.integer(absListView.getContext(), R.integer.page_scroll_offset_px);
        int duration = ResConfig.integer(absListView.getContext(), R.integer.page_scroll_duration_ms);
        int height = absListView.getHeight() - offset;
        if (height <= 0)
            height = absListView.getHeight();
        absListView.smoothScrollBy(-1 * height, duration);
    }

    private static void scrollToNext(AbsListView absListView) {
        if (absListView == null)
            return;
        int offset = ResConfig.integer(absListView.getContext(), R.integer.page_scroll_offset_px);
        int duration = ResConfig.integer(absListView.getContext(), R.integer.page_scroll_duration_ms);
        int height = absListView.getHeight() - offset;
        if (height <= 0)
            height = absListView.getHeight();
        absListView.smoothScrollBy(height, duration);
    }
}
