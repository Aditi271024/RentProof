package com.rentproof.marketplace;

import com.rentproof.connection.ConnectionRequest;
import com.rentproof.database.DBConnection;
import com.rentproof.property.Property;
import com.rentproof.property.Room;
import com.rentproof.tenant.Tenant;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;

/**
 * TenantMarketplaceDAO handles all JDBC queries for the Tenant Marketplace and
 * Tenant Dashboard using Aditi's finalized schema and existing DBConnection.
 *
 * Schema tables referenced (no DDL modifications):
 * - properties, rooms, landlords, tenants, connection_requests
 */
public class TenantMarketplaceDAO {

    public static final String MOVE_OUT_PENDING = "MOVE_OUT_PENDING";
    public static final String MOVE_OUT_APPROVED = "MOVE_OUT_APPROVED";
    public static final String MOVE_OUT_REJECTED = "MOVE_OUT_REJECTED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    /**
     * Resolves a tenant dynamically from MySQL by email and registered phone number
     * (never hardcoding tenant IDs) when dedicated tenant password columns are not yet added.
     */
    public Tenant findTenantByEmailAndPhone(String email, String phone) throws SQLException {
        String sql = "SELECT tenant_id, property_id, room_id, full_name, email, phone, "
                + "emergency_contact, permanent_address, id_proof_number, move_in_date, "
                + "move_out_date, monthly_rent, security_deposit, tenant_status, created_at "
                + "FROM tenants WHERE LOWER(email) = LOWER(?) AND phone = ? "
                + "ORDER BY CASE WHEN tenant_status = 'Active' THEN 0 "
                + "WHEN tenant_status = 'Pending' THEN 1 ELSE 2 END, tenant_id DESC LIMIT 1";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, email.trim().toLowerCase(Locale.ROOT));
            pstmt.setString(2, phone.trim());
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapBasicTenant(rs);
                }
            }
        }
        return null;
    }

    /**
     * Checks whether a tenant record already exists for the given email address.
     */
    public boolean tenantEmailExists(String email) throws SQLException {
        String sql = "SELECT 1 FROM tenants WHERE LOWER(email) = LOWER(?) LIMIT 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, email.trim().toLowerCase(Locale.ROOT));
            try (ResultSet rs = pstmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Inserts a self-registered tenant profile without an assigned property/room yet
     * (tenant_status='Pending', connection_status='PENDING').
     */
    public int createSelfRegisteredTenant(Tenant tenant) throws SQLException {
        String sql = "INSERT INTO tenants "
                + "(landlord_id, property_id, room_id, full_name, email, phone, "
                + "emergency_contact, permanent_address, id_proof_number, move_in_date, "
                + "monthly_rent, security_deposit, tenant_status, connection_status) "
                + "VALUES (NULL, NULL, NULL, ?, ?, ?, ?, ?, ?, NULL, NULL, 0.00, 'Pending', 'PENDING')";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setString(1, tenant.getFullName().trim());
            pstmt.setString(2, tenant.getEmail().trim().toLowerCase(Locale.ROOT));
            pstmt.setString(3, tenant.getPhone().trim());
            pstmt.setString(4, tenant.getEmergencyContact() != null ? tenant.getEmergencyContact().trim() : null);
            pstmt.setString(5, tenant.getPermanentAddress() != null ? tenant.getPermanentAddress().trim() : null);
            pstmt.setString(6, tenant.getIdProofNumber() != null ? tenant.getIdProofNumber().trim() : null);

            if (pstmt.executeUpdate() > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        int generatedId = keys.getInt(1);
                        tenant.setTenantId(generatedId);
                        return generatedId;
                    }
                }
            }
            throw new SQLException("Tenant registration did not return a generated tenant ID.");
        }
    }

    /**
     * Retrieves a tenant profile by authenticated tenant_id.
     */
    public Tenant getTenantProfile(int tenantId) throws SQLException {
        String sql = "SELECT tenant_id, property_id, room_id, full_name, email, phone, "
                + "emergency_contact, permanent_address, id_proof_number, move_in_date, "
                + "move_out_date, monthly_rent, security_deposit, tenant_status, created_at "
                + "FROM tenants WHERE tenant_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, tenantId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapBasicTenant(rs);
                }
            }
        }
        return null;
    }

    /**
     * Fetches all properties joined with landlord info and individual rooms.
     * Uses HashMap to assemble relational rows into PropertyListing objects.
     */
    public ArrayList<PropertyListing> getAllPropertyListings() throws SQLException {
        String sql = "SELECT p.property_id, p.landlord_id, p.property_name, p.property_type, "
                + "p.address, p.city, p.state, p.pincode, p.total_rooms, p.monthly_rent AS prop_rent, "
                + "p.description, p.created_at AS prop_created_at, "
                + "l.full_name AS landlord_name, l.email AS landlord_email, l.phone AS landlord_phone, "
                + "r.room_id, r.room_number, r.monthly_rent AS room_rent, r.room_status, "
                + "r.created_at AS room_created_at "
                + "FROM properties p "
                + "JOIN landlords l ON p.landlord_id = l.landlord_id "
                + "LEFT JOIN rooms r ON p.property_id = r.property_id "
                + "ORDER BY p.property_id ASC, r.room_number ASC";

        ArrayList<PropertyListing> orderedListings = new ArrayList<>();
        HashMap<Integer, PropertyListing> byPropertyId = new HashMap<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql);
             ResultSet rs = pstmt.executeQuery()) {
            while (rs.next()) {
                int propertyId = rs.getInt("property_id");
                PropertyListing listing = byPropertyId.get(propertyId);
                if (listing == null) {
                    Property property = mapProperty(rs);
                    listing = new PropertyListing(
                            property,
                            rs.getString("landlord_name"),
                            rs.getString("landlord_email"),
                            rs.getString("landlord_phone")
                    );
                    byPropertyId.put(propertyId, listing);
                    orderedListings.add(listing);
                }

                int roomId = rs.getInt("room_id");
                if (!rs.wasNull() && roomId > 0) {
                    listing.addRoom(mapRoomListing(rs, listing.getProperty()));
                }
            }
        }
        return orderedListings;
    }

    /**
     * Fetches complete details for a single property including its landlord and rooms.
     */
    public PropertyListing getPropertyListingById(int propertyId) throws SQLException {
        String sql = "SELECT p.property_id, p.landlord_id, p.property_name, p.property_type, "
                + "p.address, p.city, p.state, p.pincode, p.total_rooms, p.monthly_rent AS prop_rent, "
                + "p.description, p.created_at AS prop_created_at, "
                + "l.full_name AS landlord_name, l.email AS landlord_email, l.phone AS landlord_phone, "
                + "r.room_id, r.room_number, r.monthly_rent AS room_rent, r.room_status, "
                + "r.created_at AS room_created_at "
                + "FROM properties p "
                + "JOIN landlords l ON p.landlord_id = l.landlord_id "
                + "LEFT JOIN rooms r ON p.property_id = r.property_id "
                + "WHERE p.property_id = ? "
                + "ORDER BY r.room_number ASC";

        PropertyListing listing = null;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, propertyId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    if (listing == null) {
                        listing = new PropertyListing(
                                mapProperty(rs),
                                rs.getString("landlord_name"),
                                rs.getString("landlord_email"),
                                rs.getString("landlord_phone")
                        );
                    }
                    int roomId = rs.getInt("room_id");
                    if (!rs.wasNull() && roomId > 0) {
                        listing.addRoom(mapRoomListing(rs, listing.getProperty()));
                    }
                }
            }
        }
        return listing;
    }

    /**
     * Checks whether the tenant already has a PENDING connection request for the given room.
     */
    public boolean hasPendingConnectionRequest(int tenantId, int roomId) throws SQLException {
        String sql = "SELECT 1 FROM connection_requests "
                + "WHERE tenant_id = ? AND room_id = ? AND request_status = 'PENDING' LIMIT 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, tenantId);
            pstmt.setInt(2, roomId);
            try (ResultSet rs = pstmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Cancels a tenant's own PENDING connection request.
     */
    public boolean cancelPendingConnectionRequest(int requestId, int tenantId) throws SQLException {
        String sql = "UPDATE connection_requests "
                + "SET request_status = ?, processed_at = CURRENT_TIMESTAMP, "
                + "remarks = COALESCE(NULLIF(remarks, ''), 'Cancelled by tenant') "
                + "WHERE request_id = ? AND tenant_id = ? AND request_status = 'PENDING'";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, STATUS_CANCELLED);
            pstmt.setInt(2, requestId);
            pstmt.setInt(3, tenantId);
            return pstmt.executeUpdate() == 1;
        }
    }

    /**
     * Loads full Tenant Dashboard details (property, room, landlord, rent, move-in, status).
     */
    public TenantDashboardSummary getTenantDashboard(int tenantId) throws SQLException {
        String sql = "SELECT t.tenant_id, t.landlord_id AS t_landlord_id, t.property_id, t.room_id, "
                + "t.full_name, t.email, t.phone, t.emergency_contact, t.permanent_address, "
                + "t.id_proof_number, t.move_in_date, t.move_out_date, t.monthly_rent AS tenant_rent, "
                + "t.security_deposit, t.tenant_status, t.connection_status, t.created_at AS tenant_created_at, "
                + "p.landlord_id AS p_landlord_id, p.property_name, p.property_type, p.address, p.city, "
                + "p.state, p.pincode, p.total_rooms, p.monthly_rent AS prop_rent, p.description, "
                + "p.created_at AS prop_created_at, "
                + "r.room_number, r.monthly_rent AS room_rent, r.room_status, r.created_at AS room_created_at, "
                + "l.full_name AS landlord_name, l.email AS landlord_email, l.phone AS landlord_phone "
                + "FROM tenants t "
                + "LEFT JOIN properties p ON t.property_id = p.property_id "
                + "LEFT JOIN rooms r ON t.room_id = r.room_id "
                + "LEFT JOIN landlords l ON COALESCE(t.landlord_id, p.landlord_id) = l.landlord_id "
                + "WHERE t.tenant_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, tenantId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                TenantDashboardSummary summary = new TenantDashboardSummary();
                Tenant tenant = mapBasicTenant(rs);
                double effectiveRent = rs.getDouble("tenant_rent");
                if (effectiveRent <= 0) {
                    effectiveRent = rs.getDouble("room_rent");
                }
                if (effectiveRent <= 0) {
                    effectiveRent = rs.getDouble("prop_rent");
                }
                tenant.setMonthlyRent(effectiveRent);
                summary.setTenant(tenant);
                summary.setEffectiveMonthlyRent(effectiveRent);
                summary.setConnectionStatus(rs.getString("connection_status"));

                int propertyId = rs.getInt("property_id");
                if (!rs.wasNull() && propertyId > 0) {
                    Property prop = new Property(
                            propertyId,
                            rs.getInt("p_landlord_id"),
                            rs.getString("property_name"),
                            rs.getString("property_type"),
                            rs.getString("address"),
                            rs.getString("city"),
                            rs.getString("state"),
                            rs.getString("pincode"),
                            rs.getInt("total_rooms"),
                            rs.getDouble("prop_rent"),
                            rs.getString("description"),
                            rs.getTimestamp("prop_created_at")
                    );
                    summary.setAssignedProperty(prop);
                    tenant.setPropertyName(prop.getPropertyName());
                }

                int roomId = rs.getInt("room_id");
                if (!rs.wasNull() && roomId > 0) {
                    Room room = new Room(
                            roomId,
                            propertyId,
                            rs.getString("room_number"),
                            rs.getDouble("room_rent"),
                            rs.getString("room_status"),
                            rs.getTimestamp("room_created_at")
                    );
                    room.setPropertyName(rs.getString("property_name"));
                    summary.setAssignedRoom(room);
                    tenant.setRoomNumber(room.getRoomNumber());
                }

                int landlordId = rs.getInt("t_landlord_id");
                if (rs.wasNull() || landlordId <= 0) {
                    landlordId = rs.getInt("p_landlord_id");
                }
                summary.setLandlordId(landlordId);
                summary.setLandlordName(rs.getString("landlord_name"));
                summary.setLandlordEmail(rs.getString("landlord_email"));
                summary.setLandlordPhone(rs.getString("landlord_phone"));
                return summary;
            }
        }
    }

    /**
     * Checks if the active tenant already has an open move-out request.
     */
    public boolean hasPendingMoveOutRequest(int tenantId) throws SQLException {
        String sql = "SELECT 1 FROM connection_requests "
                + "WHERE tenant_id = ? AND request_status = ? LIMIT 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, tenantId);
            pstmt.setString(2, MOVE_OUT_PENDING);
            try (ResultSet rs = pstmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Stores a move-out request in the agreed connection_requests table without modifying schema.
     */
    public int submitMoveOutRequest(int tenantId, int landlordId, int propertyId, int roomId,
                                    Date moveOutDate, String remarks) throws SQLException {
        String sql = "INSERT INTO connection_requests "
                + "(tenant_id, landlord_id, property_id, room_id, request_date, request_status, remarks) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            pstmt.setInt(1, tenantId);
            pstmt.setInt(2, landlordId);
            pstmt.setInt(3, propertyId);
            pstmt.setInt(4, roomId);
            pstmt.setDate(5, moveOutDate);
            pstmt.setString(6, MOVE_OUT_PENDING);
            String note = (remarks != null && !remarks.trim().isEmpty())
                    ? "MOVE_OUT_REQUEST: " + remarks.trim()
                    : "MOVE_OUT_REQUEST: Requested by tenant";
            pstmt.setString(7, note);

            if (pstmt.executeUpdate() > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        return keys.getInt(1);
                    }
                }
            }
            throw new SQLException("Move-out request submission did not return a generated ID.");
        }
    }

    /**
     * Retrieves move-out requests submitted by the tenant.
     */
    public ArrayList<ConnectionRequest> getMoveOutRequestsByTenant(int tenantId) throws SQLException {
        ArrayList<ConnectionRequest> list = new ArrayList<>();
        String sql = "SELECT cr.request_id, cr.tenant_id, cr.landlord_id, cr.property_id, cr.room_id, "
                + "cr.request_date, cr.request_status, cr.remarks, cr.processed_at, cr.created_at, "
                + "t.full_name AS tenant_name, t.phone AS tenant_phone, t.email AS tenant_email, "
                + "p.property_name, r.room_number, r.room_status, "
                + "COALESCE(NULLIF(r.monthly_rent, 0), p.monthly_rent) AS room_monthly_rent "
                + "FROM connection_requests cr "
                + "JOIN tenants t ON cr.tenant_id = t.tenant_id "
                + "JOIN properties p ON cr.property_id = p.property_id "
                + "JOIN rooms r ON cr.room_id = r.room_id "
                + "WHERE cr.tenant_id = ? AND cr.request_status LIKE 'MOVE_OUT_%' "
                + "ORDER BY cr.request_date DESC, cr.request_id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, tenantId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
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
                    list.add(cr);
                }
            }
        }
        return list;
    }

    private Property mapProperty(ResultSet rs) throws SQLException {
        return new Property(
                rs.getInt("property_id"),
                rs.getInt("landlord_id"),
                rs.getString("property_name"),
                rs.getString("property_type"),
                rs.getString("address"),
                rs.getString("city"),
                rs.getString("state"),
                rs.getString("pincode"),
                rs.getInt("total_rooms"),
                rs.getDouble("prop_rent"),
                rs.getString("description"),
                rs.getTimestamp("prop_created_at")
        );
    }

    private RoomListing mapRoomListing(ResultSet rs, Property property) throws SQLException {
        double roomRent = rs.getDouble("room_rent");
        Room room = new Room(
                rs.getInt("room_id"),
                property.getPropertyId(),
                rs.getString("room_number"),
                roomRent,
                rs.getString("room_status"),
                rs.getTimestamp("room_created_at")
        );
        room.setPropertyName(property.getPropertyName());
        double effectiveRent = roomRent > 0 ? roomRent : property.getMonthlyRent();
        return new RoomListing(
                room,
                property.getPropertyType(),
                null,
                property.getDescription(),
                effectiveRent
        );
    }

    private Tenant mapBasicTenant(ResultSet rs) throws SQLException {
        Tenant tenant = new Tenant();
        tenant.setTenantId(rs.getInt("tenant_id"));
        tenant.setPropertyId(rs.getInt("property_id"));
        tenant.setRoomId(rs.getInt("room_id"));
        tenant.setFullName(rs.getString("full_name"));
        tenant.setEmail(rs.getString("email"));
        tenant.setPhone(rs.getString("phone"));
        tenant.setEmergencyContact(rs.getString("emergency_contact"));
        tenant.setPermanentAddress(rs.getString("permanent_address"));
        tenant.setIdProofNumber(rs.getString("id_proof_number"));
        tenant.setMoveInDate(rs.getDate("move_in_date"));
        tenant.setMoveOutDate(rs.getDate("move_out_date"));
        try {
            tenant.setMonthlyRent(rs.getDouble("tenant_rent"));
        } catch (SQLException ignored) {
            tenant.setMonthlyRent(rs.getDouble("monthly_rent"));
        }
        tenant.setSecurityDeposit(rs.getDouble("security_deposit"));
        tenant.setTenantStatus(rs.getString("tenant_status"));
        try {
            tenant.setCreatedAt(rs.getTimestamp("tenant_created_at"));
        } catch (SQLException ignored) {
            tenant.setCreatedAt(rs.getTimestamp("created_at"));
        }
        return tenant;
    }
}
