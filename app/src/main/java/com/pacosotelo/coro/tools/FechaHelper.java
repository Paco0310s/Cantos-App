package com.pacosotelo.coro.tools;

import android.os.Build;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Locale;

/**
 * Utilidad de fechas compatible desde Android 7 (API 24) en adelante.
 */
public final class FechaHelper {

    private FechaHelper() {
    }

    public static String ahoraIso() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return LocalDateTime.now().toString();
        }
        return new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(new Date());
    }
}
