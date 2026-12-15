package com.rentproof.connection;

import com.rentproof.database.DBConnection;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * ConnectionRequestDAO manages JDBC persistence for tenant connection requests
 * and performs atomic transaction-based room assignment upon approval.
 *
 * Concurrency & Double-Booking Defense:
 * 1. Application-level per-room ReentrantLock (synchronized via HashMap registry)
 *    serializes concurrent approvals targeting the same room while allowing
 *    approvals for different rooms to proceed concurrently.
 * 2. Database-level transaction (conn.setAutoCommit(false) + SELECT ... FOR UPDATE +
 *    conditional WHERE room_status = 'Vacant' + commit/rollback) guarantees atomicity
 *    across connection_requests, rooms, and tenants tables.
 */
public class ConnectionRequestDAO {

    private static final HashMap<Integer, ReentrantLock> ROOM_LOCKS = new HashMap<>();

    /**
     * Thread-safe lookup for a per-room ReentrantLock using synchronized access
     * on the shared HashMap registry.
     */
    protected static synchronized ReentrantLock getRoomLock(int roomId) {
        ReentrantLock lock = ROOM_LOCKS.get(roomId);
        if (lock == null) {
            lock = new ReentrantLock();
            ROOM_LOCKS.put(roomId, lock);
        }
        return lock;
    }

    /**
     * Inserts a new tenant connection request with status 'PENDING'.
     * Designed for coordination with Shweta's tenant request submission workflow.
     */
    public int createRequest(ConnectionRequest request) throws SQLException {
        String sql = "INSERT INTO connection_requests "
                + "(tenant_id, landlord_id, property_id, room_id, request_date, request_status, remarks) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setInt(1, request.getTenantId());
            pstmt.setInt(2, request.getLandlordId());
            pstmt.setInt(3, request.getPropertyId());
            pstmt.setInt(4, request.getRoomId());
            pstmt.setDate(5, request.getRequestDate());
            pstmt.setString(6, ConnectionRequest.STATUS_PENDING);
            pstmt.setString(7, request.getRemarks() != null ? request.getRemarks().trim() : null);

            int affected = pstmt.executeUpdate();
            if (affected > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        int generatedId = keys.getInt(1);
                        request.setRequestId(generatedId);
                        return generatedId;
                    }
                }
            }
            throw new SQLException("Creating connection request did not return a generated ID.");
        }
    }

    /**
     * Retrieves all incoming connection requests for a specific landlord,
     * joined with tenant contact details, property name, and room details.
     */
    public ArrayList<ConnectionRequest> getRequestsByLandlord(int landlordId) throws SQLException {
        ArrayList<ConnectionRequest> list = new ArrayList<>();
        String sql = baseSelectSql() + "WHERE cr.landlord_id = ? "
                + "ORDER BY cr.request_date DESC, cr.request_id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, landlordId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    /**
     * Retrieves all connection requests submitted by a specific tenant.
     */
    public ArrayList<ConnectionRequest> getRequestsByTenant(int tenantId) throws SQLException {
        ArrayList<ConnectionRequest> list = new ArrayList<>();
        String sql = baseSelectSql() + "WHERE cr.tenant_id = ? "
                + "ORDER BY cr.request_date DESC, cr.request_id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, tenantId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    /**
     * Finds a single connection request by primary key.
     */
    public ConnectionRequest getRequestById(int requestId) throws SQLException {
        String sql = baseSelectSql() + "WHERE cr.request_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, requestId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    /**
     * Rejects a pending connection request owned by the given landlord.
     */
    public boolean rejectRequest(int requestId, int landlordId, String reason) throws SQLException {
        String sql = "UPDATE connection_requests "
                + "SET request_status = 'REJECTED', remarks = ?, processed_at = CURRENT_TIMESTAMP "
                + "WHERE request_id = ? AND landlord_id = ? AND request_status = 'PENDING'";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, reason != null && !reason.trim().isEmpty() ? reason.trim() : "Rejected by landlord");
            pstmt.setInt(2, requestId);
            pstmt.setInt(3, landlordId);
            return pstmt.executeUpdate() == 1;
        }
    }

    /**
     * Approves a connection request and assigns the requested room atomically inside a
     * JDBC transaction, protected by a per-room ReentrantLock and row-level FOR UPDATE locks.
     *
     * Workflow executed inside transaction:
     * 1. Lock & validate request is PENDING and belongs to landlordId.
     * 2. Lock & validate room belongs to propertyId/landlordId and is 'Vacant'.
     * 3. Verify no other Active/Pending tenant already occupies the room.
     * 4. Mark room as 'Occupied' (WHERE room_status = 'Vacant').
     * 5. Update tenant landlord_id, property_id, room_id, monthly_rent, move_in_date,
     *    tenant_status = 'Active', connection_status = 'ACTIVE'.
     * 6. Free tenant's previous room (if tenant moved from another room).
     * 7. Update request status to 'APPROVED' and stamp processed_at.
     * 8. Commit transaction; rollback completely on any failure.
     */
    public boolean approveRequestAndAssignRoom(int requestId, int landlordId, Date moveInDate,
                                               Double agreedRent) throws SQLException {
        ConnectionRequest initialLookup = getRequestById(requestId);
        if (initialLookup == null) {
            throw new IllegalArgumentException("Connection request #" + requestId + " was not found.");
        }
        if (initialLookup.getLandlordId() != landlordId) {
            throw new IllegalStateException("Unauthorized: Request #" + requestId + " does not belong to you.");
        }

        ReentrantLock roomLock = getRoomLock(initialLookup.getRoomId());
        roomLock.lock();
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            // 1. Lock and re-read request row inside transaction
            int tenantId;
            int propertyId;
            int roomId;
            String lockRequestSql = "SELECT tenant_id, landlord_id, property_id, room_id, request_status "
                    + "FROM connection_requests WHERE request_id = ? FOR UPDATE";
            try (PreparedStatement ps = conn.prepareStatement(lockRequestSql)) {
                ps.setInt(1, requestId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Connection request #" + requestId + " not found.");
                    }
                    if (rs.getInt("landlord_id") != landlordId) {
                        throw new IllegalStateException("Unauthorized access to connection request #" + requestId);
                    }
                    String status = rs.getString("request_status");
                    if (!ConnectionRequest.STATUS_PENDING.equalsIgnoreCase(status)) {
                        throw new IllegalStateException("Request #" + requestId + " is already " + status + ".");
                    }
                    tenantId = rs.getInt("tenant_id");
                    propertyId = rs.getInt("property_id");
                    roomId = rs.getInt("room_id");
                }
            }

            // 2. Lock room row and verify ownership & vacancy
            double effectiveRent;
            String lockRoomSql = "SELECT r.room_status, r.monthly_rent AS room_rent, p.monthly_rent AS prop_rent, "
                    + "p.landlord_id AS owner_id "
                    + "FROM rooms r JOIN properties p ON r.property_id = p.property_id "
                    + "WHERE r.room_id = ? AND r.property_id = ? FOR UPDATE";
            try (PreparedStatement ps = conn.prepareStatement(lockRoomSql)) {
                ps.setInt(1, roomId);
                ps.setInt(2, propertyId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalStateException("Requested room #" + roomId
                                + " does not exist in property #" + propertyId + ".");
                    }
                    if (rs.getInt("owner_id") != landlordId) {
                        throw new IllegalStateException("Unauthorized: Property #" + propertyId
                                + " is not owned by landlord #" + landlordId + ".");
                    }
                    String roomStatus = rs.getString("room_status");
                    if (!"Vacant".equalsIgnoreCase(roomStatus)) {
                        throw new IllegalStateException("Cannot assign room #" + roomId
                                + ": Current status is '" + roomStatus + "' (must be Vacant).");
                    }
                    double fallbackRent = rs.getDouble("room_rent") > 0
                            ? rs.getDouble("room_rent")
                            : rs.getDouble("prop_rent");
                    effectiveRent = (agreedRent != null && agreedRent >= 0) ? agreedRent : fallbackRent;
                }
            }

            // 3. Double-booking guard on tenants table
            String activeOccupantSql = "SELECT tenant_id FROM tenants "
                    + "WHERE room_id = ? AND tenant_status IN ('Active', 'Pending') AND tenant_id <> ? FOR UPDATE";
            try (PreparedStatement ps = conn.prepareStatement(activeOccupantSql)) {
                ps.setInt(1, roomId);
                ps.setInt(2, tenantId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        throw new IllegalStateException("Double-booking prevented: Room #" + roomId
                                + " is already assigned to tenant #" + rs.getInt("tenant_id") + ".");
                    }
                }
            }

            // 4. Lock tenant row and record previous room if any
            int previousRoomId = 0;
            String lockTenantSql = "SELECT room_id FROM tenants WHERE tenant_id = ? FOR UPDATE";
            try (PreparedStatement ps = conn.prepareStatement(lockTenantSql)) {
                ps.setInt(1, tenantId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new IllegalArgumentException("Tenant #" + tenantId + " does not exist.");
                    }
                    previousRoomId = rs.getInt("room_id");
                }
            }

            // 5. Mark target room Occupied (conditional atomic update)
            String occupyRoomSql = "UPDATE rooms SET room_status = 'Occupied' "
                    + "WHERE room_id = ? AND room_status = 'Vacant'";
            try (PreparedStatement ps = conn.prepareStatement(occupyRoomSql)) {
                ps.setInt(1, roomId);
                if (ps.executeUpdate() != 1) {
                    throw new IllegalStateException("Room #" + roomId + " could not be reserved (no longer Vacant).");
                }
            }

            // 6. Update tenant assignment, landlord_id, and connection status
            Date effectiveMoveIn = moveInDate != null ? moveInDate : new Date(System.currentTimeMillis());
            String updateTenantSql = "UPDATE tenants SET landlord_id = ?, property_id = ?, room_id = ?, "
                    + "monthly_rent = ?, move_in_date = ?, move_out_date = NULL, "
                    + "tenant_status = 'Active', connection_status = 'ACTIVE' "
                    + "WHERE tenant_id = ?";
            try (PreparedStatement ps = conn.prepareStatement(updateTenantSql)) {
                ps.setInt(1, landlordId);
                ps.setInt(2, propertyId);
                ps.setInt(3, roomId);
                ps.setDouble(4, effectiveRent);
                ps.setDate(5, effectiveMoveIn);
                ps.setInt(6, tenantId);
                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Failed to update tenant #" + tenantId + " assignment.");
                }
            }

            // 7. Free tenant's previous room if they moved rooms
            if (previousRoomId > 0 && previousRoomId != roomId) {
                String freeOldRoomSql = "UPDATE rooms SET room_status = 'Vacant' WHERE room_id = ? "
                        + "AND NOT EXISTS (SELECT 1 FROM tenants other_t "
                        + "WHERE other_t.room_id = rooms.room_id AND other_t.tenant_id <> ? "
                        + "AND other_t.tenant_status IN ('Active', 'Pending'))";
                try (PreparedStatement ps = conn.prepareStatement(freeOldRoomSql)) {
                    ps.setInt(1, previousRoomId);
                    ps.setInt(2, tenantId);
                    ps.executeUpdate();
                }
            }

            // 8. Approve the connection request
            String approveReqSql = "UPDATE connection_requests "
                    + "SET request_status = 'APPROVED', processed_at = CURRENT_TIMESTAMP "
                    + "WHERE request_id = ? AND request_status = 'PENDING'";
            try (PreparedStatement ps = conn.prepareStatement(approveReqSql)) {
                ps.setInt(1, requestId);
                if (ps.executeUpdate() != 1) {
                    throw new IllegalStateException("Connection request #" + requestId + " status changed concurrently.");
                }
            }

            conn.commit();
            return true;
        } catch (SQLException | RuntimeException e) {
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    e.addSuppressed(rollbackEx);
                }
            }
            throw e;
        } finally {
            if (conn != null) {
                try {
                    conn.setAutoCommit(true);
                    conn.close();
                } catch (SQLException ignored) {
                }
            }
            roomLock.unlock();
        }
    }

    private String baseSelectSql() {
        return "SELECT cr.request_id, cr.tenant_id, cr.landlord_id, cr.property_id, cr.room_id, "
                + "cr.request_date, cr.request_status, cr.remarks, cr.processed_at, cr.created_at, "
                + "t.full_name AS tenant_name, t.phone AS tenant_phone, t.email AS tenant_email, "
                + "p.property_name, r.room_number, r.room_status, "
                + "COALESCE(NULLIF(r.monthly_rent, 0), p.monthly_rent) AS room_monthly_rent "
                + "FROM connection_requests cr "
                + "JOIN tenants t ON cr.tenant_id = t.tenant_id "
                + "JOIN properties p ON cr.property_id = p.property_id "
                + "JOIN rooms r ON cr.room_id = r.room_id ";
    }

    private ConnectionRequest mapRow(ResultSet rs) throws SQLException {
        ConnectionRequest cr = new ConnectionRequest(
                rs.getInt("request_id"),
                rs.getInt("tenant_id"),
                rs.getInt("landlord_id"),
                rs.getInt("property_id"),
                rs.getInt("room_id"),
                rs.getDate("request_date"),
                rs.getString("request_status"),
                rs.getString("remarks"),
                rs.getTimestamp("processed_at"),
                rs.getTimestamp("created_at")
        );
        cr.setTenantName(rs.getString("tenant_name"));
        cr.setTenantPhone(rs.getString("tenant_phone"));
        cr.setTenantEmail(rs.getString("tenant_email"));
        cr.setPropertyName(rs.getString("property_name"));
        cr.setRoomNumber(rs.getString("room_number"));
        cr.setRoomStatus(rs.getString("room_status"));
        cr.setRoomMonthlyRent(rs.getDouble("room_monthly_rent"));
        return cr;
    }
}
