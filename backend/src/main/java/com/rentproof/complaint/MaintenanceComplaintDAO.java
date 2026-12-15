package com.rentproof.complaint;

import com.rentproof.database.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;

/**
 * MaintenanceComplaintDAO handles JDBC persistence for tenant maintenance complaints
 * using PreparedStatement and try-with-resources.
 */
public class MaintenanceComplaintDAO {

    public int submitComplaint(MaintenanceComplaint complaint) throws SQLException {
        String sql = "INSERT INTO maintenance_complaints "
                + "(tenant_id, landlord_id, property_id, room_id, category, description, "
                + "submission_date, complaint_status, resolution_notes) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setInt(1, complaint.getTenantId());
            pstmt.setInt(2, complaint.getLandlordId());
            pstmt.setInt(3, complaint.getPropertyId());
            pstmt.setInt(4, complaint.getRoomId());
            pstmt.setString(5, complaint.getCategory().trim());
            pstmt.setString(6, complaint.getDescription().trim());
            pstmt.setDate(7, complaint.getSubmissionDate());
            pstmt.setString(8, MaintenanceComplaint.STATUS_PENDING);
            pstmt.setString(9, complaint.getResolutionNotes());

            int affected = pstmt.executeUpdate();
            if (affected > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        int generatedId = keys.getInt(1);
                        complaint.setComplaintId(generatedId);
                        return generatedId;
                    }
                }
            }
            throw new SQLException("Submitting maintenance complaint did not return a generated ID.");
        }
    }

    public MaintenanceComplaint getComplaintById(int complaintId) throws SQLException {
        String sql = baseSelectSql() + "WHERE mc.complaint_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, complaintId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public ArrayList<MaintenanceComplaint> getComplaintsByLandlord(int landlordId) throws SQLException {
        ArrayList<MaintenanceComplaint> list = new ArrayList<>();
        String sql = baseSelectSql() + "WHERE mc.landlord_id = ? "
                + "ORDER BY mc.submission_date DESC, mc.complaint_id DESC";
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

    public ArrayList<MaintenanceComplaint> getComplaintsByTenant(int tenantId) throws SQLException {
        ArrayList<MaintenanceComplaint> list = new ArrayList<>();
        String sql = baseSelectSql() + "WHERE mc.tenant_id = ? "
                + "ORDER BY mc.submission_date DESC, mc.complaint_id DESC";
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

    public boolean updateComplaintStatus(int complaintId, int landlordId, String newStatus,
                                         String resolutionNotes) throws SQLException {
        String sql = "UPDATE maintenance_complaints "
                + "SET complaint_status = ?, resolution_notes = ?, updated_at = CURRENT_TIMESTAMP "
                + "WHERE complaint_id = ? AND landlord_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, newStatus);
            pstmt.setString(2, resolutionNotes != null && !resolutionNotes.trim().isEmpty()
                    ? resolutionNotes.trim() : null);
            pstmt.setInt(3, complaintId);
            pstmt.setInt(4, landlordId);
            return pstmt.executeUpdate() == 1;
        }
    }

    private String baseSelectSql() {
        return "SELECT mc.complaint_id, mc.tenant_id, mc.landlord_id, mc.property_id, mc.room_id, "
                + "mc.category, mc.description, mc.submission_date, mc.complaint_status, "
                + "mc.resolution_notes, mc.updated_at, "
                + "t.full_name AS tenant_name, t.phone AS tenant_phone, "
                + "p.property_name, r.room_number "
                + "FROM maintenance_complaints mc "
                + "JOIN tenants t ON mc.tenant_id = t.tenant_id "
                + "JOIN properties p ON mc.property_id = p.property_id "
                + "JOIN rooms r ON mc.room_id = r.room_id ";
    }

    private MaintenanceComplaint mapRow(ResultSet rs) throws SQLException {
        MaintenanceComplaint c = new MaintenanceComplaint(
                rs.getInt("complaint_id"),
                rs.getInt("tenant_id"),
                rs.getInt("landlord_id"),
                rs.getInt("property_id"),
                rs.getInt("room_id"),
                rs.getString("category"),
                rs.getString("description"),
                rs.getDate("submission_date"),
                rs.getString("complaint_status"),
                rs.getString("resolution_notes"),
                rs.getTimestamp("updated_at")
        );
        c.setTenantName(rs.getString("tenant_name"));
        c.setTenantPhone(rs.getString("tenant_phone"));
        c.setPropertyName(rs.getString("property_name"));
        c.setRoomNumber(rs.getString("room_number"));
        return c;
    }
}
