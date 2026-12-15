package com.rentproof.agreement;

import java.util.Comparator;

/**
 * Comparator implementations for sorting RentalAgreement records.
 */
public final class RentalAgreementComparators {

    private RentalAgreementComparators() {
    }

    /**
     * Sorts agreements by endDate ascending (soonest expiring first).
     */
    public static class ByEndDateAscComparator implements Comparator<RentalAgreement> {
        @Override
        public int compare(RentalAgreement a, RentalAgreement b) {
            if (a == b) return 0;
            if (a == null) return 1;
            if (b == null) return -1;

            if (a.getEndDate() != null && b.getEndDate() != null) {
                int cmp = a.getEndDate().compareTo(b.getEndDate());
                if (cmp != 0) return cmp;
            } else if (a.getEndDate() != null) {
                return -1;
            } else if (b.getEndDate() != null) {
                return 1;
            }
            return Integer.compare(a.getAgreementId(), b.getAgreementId());
        }
    }

    /**
     * Sorts agreements by startDate descending (most recently started first).
     */
    public static class ByStartDateDescComparator implements Comparator<RentalAgreement> {
        @Override
        public int compare(RentalAgreement a, RentalAgreement b) {
            if (a == b) return 0;
            if (a == null) return 1;
            if (b == null) return -1;

            if (a.getStartDate() != null && b.getStartDate() != null) {
                int cmp = b.getStartDate().compareTo(a.getStartDate());
                if (cmp != 0) return cmp;
            } else if (a.getStartDate() != null) {
                return -1;
            } else if (b.getStartDate() != null) {
                return 1;
            }
            return Integer.compare(b.getAgreementId(), a.getAgreementId());
        }
    }
}
