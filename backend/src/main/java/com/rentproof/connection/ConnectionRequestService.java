package com.rentproof.connection;

import com.rentproof.property.Property;
import com.rentproof.property.PropertyDAO;
import com.rentproof.property.Room;
import com.rentproof.property.RoomDAO;
import com.rentproof.tenant.Tenant;
import com.rentproof.tenant.TenantDAO;

import java.sql.Date;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;

/**
 * ConnectionRequestService enforces validation, sorting (Comparator), HashMap analytics,
 * and transactional room assignment rules for tenant-landlord connection requests.
 */
public class ConnectionRequestService {

    private final ConnectionRequestDAO requestDAO;
    private final TenantDAO tenantDAO;
    private final PropertyDAO propertyDAO;
    private final RoomDAO roomDAO;

    public ConnectionRequestService() {
        this(new ConnectionRequestDAO(), new TenantDAO(), new PropertyDAO(), new RoomDAO());
    }

    public ConnectionRequestService(ConnectionRequestDAO requestDAO) {
        this(requestDAO, new TenantDAO(), new PropertyDAO(), new RoomDAO());
    }

    public ConnectionRequestService(ConnectionRequestDAO requestDAO, TenantDAO tenantDAO,
                                    PropertyDAO propertyDAO, RoomDAO roomDAO) {
        this.requestDAO = requestDAO;
        this.tenantDAO = tenantDAO;
        this.propertyDAO = propertyDAO;
        this.roomDAO = roomDAO;
    }

    /**
     * Validates a connection request prior to persistence.
     * Pass verifyForeignRecords=true when checking against live Property/Room/Tenant DAOs.
     */
    public String validateRequest(ConnectionRequest request, boolean verifyForeignRecords) throws SQLException {
        if (request == null) {
            return "Connection request cannot be null.";
        }
        if (request.getTenantId() <= 0) {
            return "Valid tenant ID is required.";
        }
        if (request.getLandlordId() <= 0) {
            return "Valid landlord ID is required.";
        }
        if (request.getPropertyId() <= 0) {
            return "Valid property ID is required.";
        }
        if (request.getRoomId() <= 0) {
            return "Valid room ID is required.";
        }
        if (request.getRequestDate() == null) {
            return "Request date is required.";
        }

        if (verifyForeignRecords) {
            Tenant tenant = tenantDAO.getTenantById(request.getTenantId());
            if (tenant == null) {
                return "Tenant #" + request.getTenantId() + " does not exist.";
            }
            Property property = propertyDAO.getPropertyById(request.getPropertyId());
            if (property == null || property.getLandlordId() != request.getLandlordId()) {
                return "Property #" + request.getPropertyId() + " does not belong to landlord #"
                        + request.getLandlordId() + ".";
            }
            Room room = roomDAO.getRoomById(request.getRoomId());
            if (room == null || room.getPropertyId() != request.getPropertyId()) {
                return "Room #" + request.getRoomId() + " does not belong to property #"
                        + request.getPropertyId() + ".";
            }
            if (!"Vacant".equalsIgnoreCase(room.getRoomStatus())) {
                return "Room #" + request.getRoomId() + " is not vacant (status: " + room.getRoomStatus() + ").";
            }
        }
        return null;
    }

    public int submitConnectionRequest(ConnectionRequest request) throws SQLException {
        return submitConnectionRequest(request, true);
    }

    public int submitConnectionRequest(ConnectionRequest request, boolean verifyForeignRecords) throws SQLException {
        String error = validateRequest(request, verifyForeignRecords);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        return requestDAO.createRequest(request);
    }

    /**
     * Returns all incoming connection requests for the landlord, sorted with pending requests first.
     */
    public ArrayList<ConnectionRequest> getIncomingRequestsForLandlord(int landlordId) throws SQLException {
        if (landlordId <= 0) {
            throw new IllegalArgumentException("Valid landlord ID is required.");
        }
        ArrayList<ConnectionRequest> requests = requestDAO.getRequestsByLandlord(landlordId);
        Collections.sort(requests, new ConnectionRequestComparators.ByStatusPriorityThenDateComparator());
        return requests;
    }

    /**
     * Filters incoming connection requests for a landlord by status using a standard loop.
     */
    public ArrayList<ConnectionRequest> getRequestsByStatus(int landlordId, String status) throws SQLException {
        ArrayList<ConnectionRequest> all = getIncomingRequestsForLandlord(landlordId);
        ArrayList<ConnectionRequest> filtered = new ArrayList<>();
        if (status == null || status.trim().isEmpty()) {
            return all;
        }
        for (int i = 0; i < all.size(); i++) {
            ConnectionRequest req = all.get(i);
            if (status.trim().equalsIgnoreCase(req.getRequestStatus())) {
                filtered.add(req);
            }
        }
        return filtered;
    }

    /**
     * Returns connection requests submitted by a tenant, sorted newest first.
     */
    public ArrayList<ConnectionRequest> getRequestsForTenant(int tenantId) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        ArrayList<ConnectionRequest> requests = requestDAO.getRequestsByTenant(tenantId);
        Collections.sort(requests, new ConnectionRequestComparators.ByRequestDateDescComparator());
        return requests;
    }

    public ConnectionRequest getRequestById(int requestId) throws SQLException {
        if (requestId <= 0) {
            return null;
        }
        return requestDAO.getRequestById(requestId);
    }

    /**
     * Approves a connection request and atomically assigns the room to the tenant.
     */
    public boolean approveConnectionRequest(int requestId, int landlordId, Date moveInDate,
                                            Double agreedRent) throws SQLException {
        if (requestId <= 0) {
            throw new IllegalArgumentException("Valid request ID is required.");
        }
        if (landlordId <= 0) {
            throw new IllegalArgumentException("Valid landlord ID is required.");
        }
        if (agreedRent != null && (!Double.isFinite(agreedRent) || agreedRent < 0 || agreedRent > 99999999.99)) {
            throw new IllegalArgumentException("Agreed monthly rent must be between 0 and 99,999,999.99.");
        }
        return requestDAO.approveRequestAndAssignRoom(requestId, landlordId, moveInDate, agreedRent);
    }

    /**
     * Rejects a pending connection request.
     */
    public boolean rejectConnectionRequest(int requestId, int landlordId, String reason) throws SQLException {
        if (requestId <= 0) {
            throw new IllegalArgumentException("Valid request ID is required.");
        }
        if (landlordId <= 0) {
            throw new IllegalArgumentException("Valid landlord ID is required.");
        }
        ConnectionRequest existing = requestDAO.getRequestById(requestId);
        if (existing == null || existing.getLandlordId() != landlordId) {
            throw new IllegalArgumentException("Connection request #" + requestId + " was not found for this landlord.");
        }
        if (!ConnectionRequest.STATUS_PENDING.equalsIgnoreCase(existing.getRequestStatus())) {
            throw new IllegalStateException("Cannot reject request #" + requestId + " because it is already "
                    + existing.getRequestStatus() + ".");
        }
        return requestDAO.rejectRequest(requestId, landlordId, reason);
    }

    /**
     * Aggregates request counts by status using HashMap.
     */
    public HashMap<String, Integer> getRequestStatusSummary(int landlordId) throws SQLException {
        ArrayList<ConnectionRequest> requests = getIncomingRequestsForLandlord(landlordId);
        HashMap<String, Integer> summary = new HashMap<>();
        summary.put(ConnectionRequest.STATUS_PENDING, 0);
        summary.put(ConnectionRequest.STATUS_APPROVED, 0);
        summary.put(ConnectionRequest.STATUS_REJECTED, 0);
        summary.put("TOTAL", requests.size());

        for (int i = 0; i < requests.size(); i++) {
            String status = requests.get(i).getRequestStatus();
            if (status != null) {
                String normalized = status.trim().toUpperCase();
                summary.put(normalized, summary.getOrDefault(normalized, 0) + 1);
            }
        }
        return summary;
    }

    /**
     * Groups incoming requests by property ID using HashMap.
     */
    public HashMap<Integer, ArrayList<ConnectionRequest>> groupRequestsByProperty(int landlordId) throws SQLException {
        ArrayList<ConnectionRequest> requests = getIncomingRequestsForLandlord(landlordId);
        HashMap<Integer, ArrayList<ConnectionRequest>> grouped = new HashMap<>();
        for (int i = 0; i < requests.size(); i++) {
            ConnectionRequest req = requests.get(i);
            ArrayList<ConnectionRequest> bucket = grouped.get(req.getPropertyId());
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(req.getPropertyId(), bucket);
            }
            bucket.add(req);
        }
        return grouped;
    }
}
