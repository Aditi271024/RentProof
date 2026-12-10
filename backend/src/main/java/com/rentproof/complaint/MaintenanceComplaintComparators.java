package com.rentproof.complaint;

import java.util.Comparator;

/**
 * Comparator implementations for sorting MaintenanceComplaint lists.
 */
public final class MaintenanceComplaintComparators {

    private MaintenanceComplaintComparators() {
    }

    /**
     * Sorts complaints by submissionDate descending (newest first), then complaintId descending.
     */
    public static class BySubmissionDateDescComparator implements Comparator<MaintenanceComplaint> {
        @Override
        public int compare(MaintenanceComplaint a, MaintenanceComplaint b) {
            if (a == b) return 0;
            if (a == null) return 1;
            if (b == null) return -1;

            if (a.getSubmissionDate() != null && b.getSubmissionDate() != null) {
                int cmp = b.getSubmissionDate().compareTo(a.getSubmissionDate());
                if (cmp != 0) return cmp;
            } else if (a.getSubmissionDate() != null) {
                return -1;
            } else if (b.getSubmissionDate() != null) {
                return 1;
            }
            return Integer.compare(b.getComplaintId(), a.getComplaintId());
        }
    }

    /**
     * Sorts unresolved complaints first (Pending -> In Progress -> Resolved),
     * then by submissionDate descending.
     */
    public static class ByStatusPriorityThenDateComparator implements Comparator<MaintenanceComplaint> {
        private static int rank(String status) {
            if (MaintenanceComplaint.STATUS_PENDING.equalsIgnoreCase(status)) return 0;
            if (MaintenanceComplaint.STATUS_IN_PROGRESS.equalsIgnoreCase(status)) return 1;
            if (MaintenanceComplaint.STATUS_RESOLVED.equalsIgnoreCase(status)) return 2;
            return 3;
        }

        @Override
        public int compare(MaintenanceComplaint a, MaintenanceComplaint b) {
            if (a == b) return 0;
            if (a == null) return 1;
            if (b == null) return -1;

            int rankCmp = Integer.compare(rank(a.getComplaintStatus()), rank(b.getComplaintStatus()));
            if (rankCmp != 0) return rankCmp;
            return new BySubmissionDateDescComparator().compare(a, b);
        }
    }
}
