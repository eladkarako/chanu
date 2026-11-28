package com.karako.chanu.util;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import androidx.annotation.BoolRes;
import androidx.annotation.IntegerRes;

/**
 * Reads configuration values from resources instead of Java literals.
 *
 * <p>Android resource ids are not compile-time constants, so they cannot be
 * used in {@code switch} labels, annotations, Intent request codes or any other
 * position that needs a constant expression. Values in those positions stay as
 * Java constants on purpose. Everything that is read at runtime goes through
 * this helper so the number lives in {@code res/values/integers.xml} or
 * {@code res/values/bools.xml}.</p>
 */
public final class ResConfig {

    private ResConfig() {
    }

    /** Resolves a boolean resource. */
    public static boolean bool(Context context, @BoolRes int id) {
        return context.getResources().getBoolean(id);
    }

    /** Resolves an integer resource. */
    public static int integer(Context context, @IntegerRes int id) {
        return context.getResources().getInteger(id);
    }

    /** Resolves an integer resource and widens it to {@code long}. */
    public static long longInteger(Context context, @IntegerRes int id) {
        return (long) integer(context, id);
    }

    /**
     * Reads a preference, falling back to the default declared in
     * {@code res/values/bools.xml}.
     */
    public static boolean prefBoolean(Context context, String key, @BoolRes int defaultId) {
        return PreferenceManager.getDefaultSharedPreferences(context)
                .getBoolean(key, bool(context, defaultId));
    }

    /**
     * Reads an integer stored as a string preference (the settings screens use
     * {@code EditTextPreference}), falling back to an integer resource.
     */
    public static int prefInt(Context context, String key, @IntegerRes int defaultId) {
        return prefInt(PreferenceManager.getDefaultSharedPreferences(context), key, defaultId, context);
    }

    /** Variant for callers that already hold the {@link SharedPreferences}. */
    public static int prefInt(SharedPreferences prefs, String key, @IntegerRes int defaultId, Context context) {
        try {
            return Integer.parseInt(prefs.getString(key, String.valueOf(integer(context, defaultId))));
        } catch (Exception e) {
            return integer(context, defaultId);
        }
    }
}
