package com.glory.launcher.util;

import java.util.Locale;

public class PersianUtils {

    public static String toPersianDigits(int number) {
        return String.valueOf(number);
    }

    public static String toPersianDigits(long number) {
        return String.valueOf(number);
    }

    public static String toPersianDigits(String text) {
        return text == null ? "" : text;
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0) return "0 ไบต์";
        final String[] units = new String[]{"ไบต์", "KB", "MB", "GB", "TB"};
        int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
        if (digitGroups >= units.length) digitGroups = units.length - 1;
        double value = bytes / Math.pow(1024, digitGroups);
        String formatted = String.format(Locale.US, digitGroups == 0 ? "%.0f" : "%.1f", value);
        return formatted + " " + units[digitGroups];
    }

    public static String formatSpeed(double bytesPerSec) {
        if (bytesPerSec <= 0) return "0 KB/s";
        double kb = bytesPerSec / 1024.0;
        if (kb < 1024.0) {
            String val = String.format(Locale.US, "%.1f", kb);
            return val + " KB/s";
        }
        double mb = kb / 1024.0;
        String val = String.format(Locale.US, "%.1f", mb);
        return val + " MB/s";
    }

    public static String formatDuration(long seconds) {
        if (seconds < 0) seconds = 0;
        long mins = seconds / 60;
        long secs = seconds % 60;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }
}
