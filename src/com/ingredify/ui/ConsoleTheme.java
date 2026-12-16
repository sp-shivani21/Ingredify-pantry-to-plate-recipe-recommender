package com.ingredify.ui;

import java.util.regex.Pattern;

/**
 * ANSI color and box-drawing helper for a clean, attractive console UI.
 */
public final class ConsoleTheme {
    private static final Pattern ANSI_PATTERN = Pattern.compile("\\u001B\\[[;\\d]*m");
    private static boolean colorEnabled = System.getenv("NO_COLOR") == null;

    private static final String RESET = "\u001B[0m";
    private static final String BOLD = "\u001B[1m";
    private static final String DIM = "\u001B[2m";
    private static final String RED = "\u001B[31m";
    private static final String GREEN = "\u001B[32m";
    private static final String YELLOW = "\u001B[33m";
    private static final String BLUE = "\u001B[34m";
    private static final String MAGENTA = "\u001B[35m";
    private static final String CYAN = "\u001B[36m";
    private static final String BRIGHT_GREEN = "\u001B[92m";
    private static final String BRIGHT_YELLOW = "\u001B[93m";
    private static final String BRIGHT_CYAN = "\u001B[96m";
    private static final String BRIGHT_WHITE = "\u001B[97m";

    private ConsoleTheme() {}

    public static boolean isColorEnabled() {
        return colorEnabled;
    }

    public static void setColorEnabled(boolean enabled) {
        colorEnabled = enabled;
    }

    private static String wrap(String code, String text) {
        if (!colorEnabled || text == null || text.isEmpty()) {
            return text == null ? "" : text;
        }
        return code + text + RESET;
    }

    public static String bold(String s) { return wrap(BOLD + BRIGHT_WHITE, s); }
    public static String dim(String s) { return wrap(DIM, s); }
    public static String green(String s) { return wrap(BRIGHT_GREEN, s); }
    public static String yellow(String s) { return wrap(BRIGHT_YELLOW, s); }
    public static String amber(String s) { return wrap(YELLOW, s); }
    public static String red(String s) { return wrap(RED, s); }
    public static String cyan(String s) { return wrap(BRIGHT_CYAN, s); }
    public static String blue(String s) { return wrap(BLUE, s); }
    public static String magenta(String s) { return wrap(MAGENTA, s); }
    public static String title(String s) { return wrap(BOLD + BRIGHT_CYAN, s); }
    public static String accent(String s) { return wrap(BOLD + BRIGHT_YELLOW, s); }

    public static String ok(String msg) {
        return green("  ✓ ") + msg;
    }

    public static String warn(String msg) {
        return yellow("  ! ") + msg;
    }

    public static String err(String msg) {
        return red("  ✗ ") + msg;
    }

    public static String info(String msg) {
        return cyan("  • ") + msg;
    }

    public static String dietBadge(String diet) {
        String d = diet == null ? "" : diet.toLowerCase();
        if (d.contains("non")) return red("[NON-VEG]");
        if (d.contains("egg")) return yellow("[EGG]");
        if (d.contains("vegan")) return cyan("[VEGAN]");
        if (d.contains("sattvic")) return magenta("[SATTVIC]");
        return green("[VEG]");
    }

    public static String matchBar(int percent) {
        int filled = Math.max(0, Math.min(10, (int) Math.round(percent / 10.0)));
        String bar = "█".repeat(filled) + "░".repeat(10 - filled);
        if (percent >= 75) return green("[" + bar + "]");
        if (percent >= 40) return yellow("[" + bar + "]");
        return red("[" + bar + "]");
    }

    public static String progressBar(int current, int total) {
        if (total <= 0) return "[░░░░░░░░░░]";
        int percent = (int) Math.round((current * 100.0) / total);
        int filled = Math.max(0, Math.min(10, (int) Math.round(percent / 10.0)));
        return cyan("[" + "█".repeat(filled) + "░".repeat(10 - filled) + "]") + " " + bold(percent + "%");
    }

    public static String starRating(int rating) {
        int r = Math.max(0, Math.min(5, rating));
        return yellow("★".repeat(r)) + dim("☆".repeat(5 - r));
    }

    public static int visibleLength(String text) {
        if (text == null) return 0;
        return ANSI_PATTERN.matcher(text).replaceAll("").length();
    }

    public static String padRightVisible(String text, int targetVisibleWidth) {
        String safe = text == null ? "" : text;
        int vis = visibleLength(safe);
        if (vis >= targetVisibleWidth) return safe;
        return safe + " ".repeat(targetVisibleWidth - vis);
    }

    public static void printBoxTop(String heading, int totalInnerWidth) {
        String cleanHeading = " " + heading + " ";
        int rem = Math.max(2, totalInnerWidth - visibleLength(cleanHeading));
        int left = rem / 2;
        int right = rem - left;
        System.out.println(cyan("╔" + "═".repeat(left)) + accent(cleanHeading) + cyan("═".repeat(right) + "╗"));
    }

    public static void printBoxBottom(int totalInnerWidth) {
        System.out.println(cyan("╚" + "═".repeat(totalInnerWidth) + "╝"));
    }

    public static void printBoxDivider(int totalInnerWidth) {
        System.out.println(cyan("╠" + "═".repeat(totalInnerWidth) + "╣"));
    }

    public static void printBoxLine(String content, int totalInnerWidth) {
        String padded = padRightVisible(content, totalInnerWidth - 2);
        System.out.println(cyan("│ ") + padded + cyan(" │"));
    }
}
