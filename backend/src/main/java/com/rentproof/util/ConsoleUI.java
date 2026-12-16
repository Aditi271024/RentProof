package com.rentproof.util;

import java.util.List;
import java.util.Locale;

/**
 * ConsoleUI provides centralized, consistent formatting helpers across all
 * RentProof console portals, dashboards, record cards, and data tables.
 */
public final class ConsoleUI {

    public static final int WIDTH = 63;
    public static final String SEPARATOR = "=".repeat(WIDTH);
    public static final String THIN_SEPARATOR = "-".repeat(WIDTH);
    private static final int MAX_CELL_WIDTH = 36;

    private ConsoleUI() {
    }

    public static void clearScreen() {
        System.out.println();
        System.out.println();
    }

    public static void printSeparator() {
        System.out.println(SEPARATOR);
    }

    public static void printThinSeparator() {
        System.out.println(THIN_SEPARATOR);
    }

    public static void printHeader(String title) {
        System.out.println();
        printSeparator();
        printCentered(title);
        printSeparator();
    }

    public static void printHeader(String title, String subtitle) {
        System.out.println();
        printSeparator();
        printCentered(title);
        if (subtitle != null && !subtitle.trim().isEmpty()) {
            printCentered(subtitle);
        }
        printSeparator();
    }

    public static void printSubHeader(String title) {
        System.out.println();
        printSeparator();
        printCentered(title);
        printSeparator();
    }

    public static void printSectionTitle(String sectionTitle) {
        System.out.println();
        System.out.println("  " + sectionTitle);
    }

    public static void printMenuOption(int number, String label) {
        System.out.printf(Locale.ROOT, "  %4s %s%n", "[" + number + "]", label);
    }

    public static void printFooter() {
        System.out.println();
        printSeparator();
    }

    public static void printKeyValue(String label, String value) {
        String safeVal = (value == null || value.trim().isEmpty()) ? "-" : value.trim();
        System.out.printf(Locale.ROOT, "  %-18s : %s%n", label, safeVal);
    }

    public static void printSuccess(String message) {
        System.out.println();
        System.out.println("  [SUCCESS] " + message);
    }

    public static void printError(String message) {
        System.out.println();
        System.out.println("  [ERROR] " + message);
    }

    public static void printWarning(String message) {
        System.out.println();
        System.out.println("  [WARNING] " + message);
    }

    public static void printInfo(String message) {
        System.out.println("  [INFO] " + message);
    }

    public static void printCardHeader(String title) {
        System.out.println();
        printThinSeparator();
        System.out.println("  " + title);
        printThinSeparator();
    }

    public static void printCardField(String label, String value) {
        printKeyValue(label, value);
    }

    public static void printCardFooter() {
        printThinSeparator();
    }

    /**
     * Renders an aligned ASCII table with dynamic column widths.
     */
    public static void printTable(String[] headers, List<String[]> rows) {
        if (headers == null || headers.length == 0) {
            return;
        }
        int cols = headers.length;
        int[] widths = new int[cols];
        for (int c = 0; c < cols; c++) {
            widths[c] = headers[c] != null ? headers[c].length() : 0;
        }
        if (rows != null) {
            for (String[] row : rows) {
                for (int c = 0; c < cols; c++) {
                    String cell = c < row.length && row[c] != null ? sanitizeCell(row[c]) : "-";
                    if (cell.length() > MAX_CELL_WIDTH) {
                        widths[c] = MAX_CELL_WIDTH;
                    } else if (cell.length() > widths[c]) {
                        widths[c] = cell.length();
                    }
                }
            }
        }

        String border = buildTableBorder(widths);
        System.out.println();
        System.out.println(border);
        printTableRow(headers, widths);
        System.out.println(border);
        if (rows != null) {
            for (String[] row : rows) {
                printTableRow(row, widths);
            }
        }
        System.out.println(border);
    }

    private static String buildTableBorder(int[] widths) {
        StringBuilder sb = new StringBuilder("+");
        for (int width : widths) {
            sb.append("-".repeat(width + 2)).append("+");
        }
        return sb.toString();
    }

    private static void printTableRow(String[] values, int[] widths) {
        StringBuilder sb = new StringBuilder("|");
        for (int c = 0; c < widths.length; c++) {
            String raw = (values != null && c < values.length && values[c] != null)
                    ? sanitizeCell(values[c]) : "-";
            if (raw.length() > widths[c]) {
                raw = widths[c] > 3 ? raw.substring(0, widths[c] - 3) + "..." : raw.substring(0, widths[c]);
            }
            sb.append(" ").append(padRight(raw, widths[c])).append(" |");
        }
        System.out.println(sb);
    }

    private static String sanitizeCell(String text) {
        String cleaned = text.replace('\r', ' ').replace('\n', ' ').trim();
        return cleaned.isEmpty() ? "-" : cleaned;
    }

    private static String padRight(String text, int width) {
        if (text.length() >= width) {
            return text;
        }
        return text + " ".repeat(width - text.length());
    }

    private static void printCentered(String text) {
        if (text == null) {
            return;
        }
        String trimmed = text.trim();
        if (trimmed.length() >= WIDTH) {
            System.out.println(trimmed);
            return;
        }
        int leftPad = (WIDTH - trimmed.length()) / 2;
        System.out.println(" ".repeat(leftPad) + trimmed);
    }
}
