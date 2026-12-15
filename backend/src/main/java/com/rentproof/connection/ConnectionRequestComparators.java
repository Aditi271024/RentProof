package com.rentproof.connection;

import java.util.Comparator;

/**
 * Comparator implementations for sorting ConnectionRequest collections.
 */
public final class ConnectionRequestComparators {

    private ConnectionRequestComparators() {
    }

    /**
     * Sorts connection requests by requestDate descending (newest first), then requestId descending.
     */
    public static class ByRequestDateDescComparator implements Comparator<ConnectionRequest> {
        @Override
        public int compare(ConnectionRequest a, ConnectionRequest b) {
            if (a == b) return 0;
            if (a == null) return 1;
            if (b == null) return -1;

            if (a.getRequestDate() != null && b.getRequestDate() != null) {
                int dateCmp = b.getRequestDate().compareTo(a.getRequestDate());
                if (dateCmp != 0) return dateCmp;
            } else if (a.getRequestDate() != null) {
                return -1;
            } else if (b.getRequestDate() != null) {
                return 1;
            }
            return Integer.compare(b.getRequestId(), a.getRequestId());
        }
    }

    /**
     * Sorts PENDING requests ahead of APPROVED and REJECTED, then by newest requestDate.
     */
    public static class ByStatusPriorityThenDateComparator implements Comparator<ConnectionRequest> {
        private static int rank(String status) {
            if (ConnectionRequest.STATUS_PENDING.equalsIgnoreCase(status)) return 0;
            if (ConnectionRequest.STATUS_APPROVED.equalsIgnoreCase(status)) return 1;
            if (ConnectionRequest.STATUS_REJECTED.equalsIgnoreCase(status)) return 2;
            return 3;
        }

        @Override
        public int compare(ConnectionRequest a, ConnectionRequest b) {
            if (a == b) return 0;
            if (a == null) return 1;
            if (b == null) return -1;

            int rankCmp = Integer.compare(rank(a.getRequestStatus()), rank(b.getRequestStatus()));
            if (rankCmp != 0) return rankCmp;
            return new ByRequestDateDescComparator().compare(a, b);
        }
    }

    /**
     * Sorts connection requests alphabetically by tenant name (case-insensitive).
     */
    public static class ByTenantNameComparator implements Comparator<ConnectionRequest> {
        @Override
        public int compare(ConnectionRequest a, ConnectionRequest b) {
            if (a == b) return 0;
            if (a == null) return 1;
            if (b == null) return -1;

            String left = a.getTenantName() == null ? "" : a.getTenantName();
            String right = b.getTenantName() == null ? "" : b.getTenantName();
            int nameCmp = left.compareToIgnoreCase(right);
            return nameCmp != 0 ? nameCmp : Integer.compare(a.getRequestId(), b.getRequestId());
        }
    }
}
