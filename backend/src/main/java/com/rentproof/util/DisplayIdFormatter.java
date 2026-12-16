package com.rentproof.util;

import java.util.Locale;

/**
 * DisplayIdFormatter formats MySQL AUTO_INCREMENT integer primary keys into
 * human-readable sequential display codes (e.g. LND-001, PROP-001) and parses
 * user input accepting either formatted display IDs or plain numeric IDs.
 */
public final class DisplayIdFormatter {

    public static final String PREFIX_LANDLORD = "LND";
    public static final String PREFIX_TENANT = "TEN";
    public static final String PREFIX_PROPERTY = "PROP";
    public static final String PREFIX_ROOM = "ROOM";
    public static final String PREFIX_PAYMENT = "PAY";
    public static final String PREFIX_CONNECTION_REQUEST = "REQ";
    public static final String PREFIX_COMPLAINT = "CMP";
    public static final String PREFIX_AGREEMENT = "AGR";
    public static final String PREFIX_INSPECTION = "INS";
    public static final String PREFIX_PHOTO = "PHO";
    public static final String PREFIX_DEPOSIT_SETTLEMENT = "DEP";
    public static final String PREFIX_DAMAGE_REPORT = "DMG";
    public static final String PREFIX_DISPUTE = "DSP";
    public static final String PREFIX_REMINDER = "REM";

    private DisplayIdFormatter() {
    }

    public static String formatLandlordId(int id) {
        return formatId(PREFIX_LANDLORD, id);
    }

    public static String formatTenantId(int id) {
        return formatId(PREFIX_TENANT, id);
    }

    public static String formatPropertyId(int id) {
        return formatId(PREFIX_PROPERTY, id);
    }

    public static String formatRoomId(int id) {
        return formatId(PREFIX_ROOM, id);
    }

    public static String formatPaymentId(int id) {
        return formatId(PREFIX_PAYMENT, id);
    }

    public static String formatConnectionRequestId(int id) {
        return formatId(PREFIX_CONNECTION_REQUEST, id);
    }

    public static String formatComplaintId(int id) {
        return formatId(PREFIX_COMPLAINT, id);
    }

    public static String formatAgreementId(int id) {
        return formatId(PREFIX_AGREEMENT, id);
    }

    public static String formatInspectionId(int id) {
        return formatId(PREFIX_INSPECTION, id);
    }

    public static String formatPhotoId(int id) {
        return formatId(PREFIX_PHOTO, id);
    }

    public static String formatDepositSettlementId(int id) {
        return formatId(PREFIX_DEPOSIT_SETTLEMENT, id);
    }

    public static String formatDamageReportId(int id) {
        return formatId(PREFIX_DAMAGE_REPORT, id);
    }

    public static String formatDisputeId(int id) {
        return formatId(PREFIX_DISPUTE, id);
    }

    public static String formatReminderId(int id) {
        return formatId(PREFIX_REMINDER, id);
    }

    public static String formatId(String prefix, int id) {
        if (id <= 0) {
            return "-";
        }
        return String.format(Locale.ROOT, "%s-%03d", prefix, id);
    }

    public static int parseLandlordId(String input) {
        return parsePositiveId(input, PREFIX_LANDLORD);
    }

    public static int parseTenantId(String input) {
        return parsePositiveId(input, PREFIX_TENANT);
    }

    public static int parsePropertyId(String input) {
        return parsePositiveId(input, PREFIX_PROPERTY);
    }

    public static int parseRoomId(String input) {
        return parsePositiveId(input, PREFIX_ROOM);
    }

    public static int parsePaymentId(String input) {
        return parsePositiveId(input, PREFIX_PAYMENT);
    }

    public static int parseConnectionRequestId(String input) {
        return parsePositiveId(input, PREFIX_CONNECTION_REQUEST);
    }

    public static int parseComplaintId(String input) {
        return parsePositiveId(input, PREFIX_COMPLAINT);
    }

    public static int parseAgreementId(String input) {
        return parsePositiveId(input, PREFIX_AGREEMENT);
    }

    public static int parseInspectionId(String input) {
        return parsePositiveId(input, PREFIX_INSPECTION);
    }

    public static int parsePhotoId(String input) {
        return parsePositiveId(input, PREFIX_PHOTO);
    }

    public static int parseDepositSettlementId(String input) {
        return parsePositiveId(input, PREFIX_DEPOSIT_SETTLEMENT);
    }

    public static int parseDamageReportId(String input) {
        return parsePositiveId(input, PREFIX_DAMAGE_REPORT);
    }

    public static int parseDisputeId(String input) {
        return parsePositiveId(input, PREFIX_DISPUTE);
    }

    public static int parseReminderId(String input) {
        return parsePositiveId(input, PREFIX_REMINDER);
    }

    /**
     * Parses a positive database ID from either plain digits ("12") or formatted
     * ID ("PROP-012"). Rejects mismatched prefixes and non-positive values.
     */
    public static int parsePositiveId(String input, String expectedPrefix) {
        int id = parseIdInternal(input, expectedPrefix, false);
        if (id <= 0) {
            throw new IllegalArgumentException(expectedFormatMessage(expectedPrefix, false));
        }
        return id;
    }

    /**
     * Parses an optional database ID allowing "0" (none/skip) or a valid formatted/numeric ID.
     */
    public static int parseOptionalId(String input, String expectedPrefix) {
        return parseIdInternal(input, expectedPrefix, true);
    }

    private static int parseIdInternal(String input, String expectedPrefix, boolean allowZero) {
        if (input == null || input.trim().isEmpty()) {
            throw new IllegalArgumentException(expectedFormatMessage(expectedPrefix, allowZero));
        }
        String trimmed = input.trim().toUpperCase(Locale.ROOT);
        String numericPart;

        int dashIndex = trimmed.indexOf('-');
        if (dashIndex >= 0) {
            String suppliedPrefix = trimmed.substring(0, dashIndex).trim();
            if (!expectedPrefix.equals(suppliedPrefix)) {
                throw new IllegalArgumentException(expectedFormatMessage(expectedPrefix, allowZero));
            }
            numericPart = trimmed.substring(dashIndex + 1).trim();
        } else if (trimmed.startsWith("#")) {
            numericPart = trimmed.substring(1).trim();
        } else {
            numericPart = trimmed;
        }

        if (!numericPart.matches("\\d+")) {
            throw new IllegalArgumentException(expectedFormatMessage(expectedPrefix, allowZero));
        }

        try {
            int parsed = Integer.parseInt(numericPart);
            if (allowZero ? parsed < 0 : parsed <= 0) {
                throw new IllegalArgumentException(expectedFormatMessage(expectedPrefix, allowZero));
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(expectedFormatMessage(expectedPrefix, allowZero));
        }
    }

    private static String expectedFormatMessage(String prefix, boolean allowZero) {
        return allowZero
                ? "Enter a valid ID like " + prefix + "-001, a positive number, or 0."
                : "Enter a valid ID like " + prefix + "-001 or a positive number.";
    }
}
