package com.karako.chanu.widget;

import android.content.Context;

import com.karako.chanu.R;
import com.karako.chanu.util.ResConfig;

/**
 * User: mpop
 * Date: 11/22/12
 * Time: 11:30 PM
 */
public class BoardWidgetProvider extends AbstractBoardWidgetProvider {

    public static final String TAG = BoardWidgetProvider.class.getSimpleName();

    /** Number of threads shown by this widget; configured in res/values/integers.xml. */
    public static int maxThreads(Context context) {
        return ResConfig.integer(context, R.integer.widget_max_threads_board);
    }

    @Override
    protected String getWidgetType() {
        return WidgetConstants.WIDGET_TYPE_BOARD;
    }
}
