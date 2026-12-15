package com.rentproof.verification;

import com.rentproof.database.DBConnection;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * RoomVerificationDAO performs JDBC operations using PreparedStatements and DBConnection
 * for room inspections, photo paths, damage reports, tenant disputes, and deposit settlements.
 *
 * Strictly follows RentProof rules:
 * - Uses shared DBConnection.getConnection()
 * - Never executes DDL (CREATE/ALTER/DROP) — Aditi alone manages database schema
 * - Uses explicit transactions (commit/rollback) on write operations
 */
public class RoomVerificationDAO {

    // =========================================================================
    // EXISTING SCHEMA LOOKUPS (rooms, tenants, properties)
    // =========================================================================

    /**
     * Retrieves existing tenant summary (name, room_id, security_deposit, room_number, property_name)
     * from Aditi and Shweta's finalized tables.
     */
    public Map<String, Object> getTenantDepositContext(int tenantId) throws SQLException {
        String sql = "SELECT t.tenant_id, t.full_name, t.room_id, t.property_id, t.security_deposit, " +
                     "t.tenant_status, r.room_number, p.property_name, p.landlord_id " +
                     "FROM tenants t " +
                     "LEFT JOIN rooms r ON t.room_id = r.room_id " +
                     "LEFT JOIN properties p ON t.property_id = p.property_id " +
                     "WHERE t.tenant_id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, tenantId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    Map<String, Object> info = new HashMap<>();
                    info.put("tenantId", rs.getInt("tenant_id"));
                    info.put("tenantName", rs.getString("full_name"));
                    info.put("roomId", rs.getInt("room_id"));
                    info.put("propertyId", rs.getInt("property_id"));
                    info.put("securityDeposit", rs.getDouble("security_deposit"));
                    info.put("tenantStatus", rs.getString("tenant_status"));
                    info.put("roomNumber", rs.getString("room_number"));
                    info.put("propertyName", rs.getString("property_name"));
                    info.put("landlordId", rs.getInt("landlord_id"));
                    return info;
                }
            }
        }
        return null;
    }

    /**
     * Checks if a room exists in Aditi's 'rooms' table and returns room/property metadata.
     */
    public Map<String, Object> getRoomContext(int roomId) throws SQLException {
        String sql = "SELECT r.room_id, r.room_number, r.property_id, p.property_name, p.landlord_id, " +
                     "t.tenant_id, t.full_name AS tenant_name, t.security_deposit " +
                     "FROM rooms r " +
                     "JOIN properties p ON r.property_id = p.property_id " +
                     "LEFT JOIN tenants t ON t.room_id = r.room_id AND t.tenant_status IN ('Active', 'Pending') " +
                     "WHERE r.room_id = ? LIMIT 1";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, roomId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    Map<String, Object> info = new HashMap<>();
                    info.put("roomId", rs.getInt("room_id"));
                    info.put("roomNumber", rs.getString("room_number"));
                    info.put("propertyId", rs.getInt("property_id"));
                    info.put("propertyName", rs.getString("property_name"));
                    info.put("landlordId", rs.getInt("landlord_id"));
                    info.put("tenantId", rs.getInt("tenant_id"));
                    info.put("tenantName", rs.getString("tenant_name"));
                    info.put("securityDeposit", rs.getDouble("security_deposit"));
                    return info;
                }
            }
        }
        return null;
    }

    // =========================================================================
    // A & B. ROOM INSPECTIONS & PHOTOS (MOVE-IN / MOVE-OUT)
    // =========================================================================

    public int insertInspection(RoomInspection inspection) throws SQLException {
        String sql = "INSERT INTO room_inspections " +
                     "(room_id, tenant_id, landlord_id, inspection_type, inspection_date, tenant_confirmed, overall_remarks) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setInt(1, inspection.getRoomId());
                if (inspection.getTenantId() > 0) {
                    pstmt.setInt(2, inspection.getTenantId());
                } else {
                    pstmt.setNull(2, java.sql.Types.INTEGER);
                }
                if (inspection.getLandlordId() > 0) {
                    pstmt.setInt(3, inspection.getLandlordId());
                } else {
                    pstmt.setNull(3, java.sql.Types.INTEGER);
                }
                pstmt.setString(4, inspection.getInspectionType());
                pstmt.setDate(5, inspection.getInspectionDate() != null
                        ? inspection.getInspectionDate() : new Date(System.currentTimeMillis()));
                pstmt.setBoolean(6, inspection.isTenantConfirmed());
                pstmt.setString(7, inspection.getOverallRemarks());

                int rows = pstmt.executeUpdate();
                if (rows > 0) {
                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            int id = keys.getInt(1);
                            inspection.setInspectionId(id);
                            conn.commit();
                            return id;
                        }
                    }
                }
                throw new SQLException("Failed to insert room inspection record.");
            }
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeConnectionQuietly(conn);
        }
    }

    public RoomInspection getLatestInspection(int roomId, String inspectionType) throws SQLException {
        String sql = "SELECT ri.*, r.room_number, p.property_name, t.full_name AS tenant_name " +
                     "FROM room_inspections ri " +
                     "LEFT JOIN rooms r ON ri.room_id = r.room_id " +
                     "LEFT JOIN properties p ON r.property_id = p.property_id " +
                     "LEFT JOIN tenants t ON ri.tenant_id = t.tenant_id " +
                     "WHERE ri.room_id = ? AND ri.inspection_type = ? " +
                     "ORDER BY ri.inspection_date DESC, ri.inspection_id DESC LIMIT 1";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, roomId);
            pstmt.setString(2, inspectionType);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapRowToInspection(rs);
                }
            }
        }
        return null;
    }

    public ArrayList<RoomInspection> getInspectionsByRoom(int roomId) throws SQLException {
        ArrayList<RoomInspection> list = new ArrayList<>();
        String sql = "SELECT ri.*, r.room_number, p.property_name, t.full_name AS tenant_name " +
                     "FROM room_inspections ri " +
                     "LEFT JOIN rooms r ON ri.room_id = r.room_id " +
                     "LEFT JOIN properties p ON r.property_id = p.property_id " +
                     "LEFT JOIN tenants t ON ri.tenant_id = t.tenant_id " +
                     "WHERE ri.room_id = ? " +
                     "ORDER BY ri.inspection_date DESC, ri.inspection_id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, roomId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRowToInspection(rs));
                }
            }
        }
        return list;
    }

    public boolean confirmInitialCondition(int inspectionId, int tenantId) throws SQLException {
        String sql = "UPDATE room_inspections SET tenant_confirmed = TRUE, tenant_confirmed_at = CURRENT_TIMESTAMP " +
                     "WHERE inspection_id = ? AND inspection_type = 'MOVE_IN' " +
                     "AND (tenant_id = ? OR tenant_id IS NULL)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setInt(1, inspectionId);
                pstmt.setInt(2, tenantId);
                int rows = pstmt.executeUpdate();
                conn.commit();
                return rows > 0;
            }
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeConnectionQuietly(conn);
        }
    }

    public int insertInspectionPhoto(InspectionPhoto photo) throws SQLException {
        String sql = "INSERT INTO inspection_photos " +
                     "(inspection_id, room_id, inspection_type, file_name, stored_file_path, " +
                     "original_file_name, file_size_bytes, captured_date, caption) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setInt(1, photo.getInspectionId());
                pstmt.setInt(2, photo.getRoomId());
                pstmt.setString(3, photo.getInspectionType());
                pstmt.setString(4, photo.getFileName());
                pstmt.setString(5, photo.getStoredFilePath());
                pstmt.setString(6, photo.getOriginalFileName());
                pstmt.setLong(7, photo.getFileSizeBytes());
                pstmt.setDate(8, photo.getCapturedDate() != null
                        ? photo.getCapturedDate() : new Date(System.currentTimeMillis()));
                pstmt.setString(9, photo.getCaption());

                int rows = pstmt.executeUpdate();
                if (rows > 0) {
                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            int id = keys.getInt(1);
                            photo.setPhotoId(id);
                            conn.commit();
                            return id;
                        }
                    }
                }
                throw new SQLException("Failed to insert inspection photo record.");
            }
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeConnectionQuietly(conn);
        }
    }

    public ArrayList<InspectionPhoto> getPhotosByRoomAndType(int roomId, String inspectionType) throws SQLException {
        ArrayList<InspectionPhoto> list = new ArrayList<>();
        String sql = "SELECT * FROM inspection_photos WHERE room_id = ? AND inspection_type = ? " +
                     "ORDER BY captured_date ASC, photo_id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, roomId);
            pstmt.setString(2, inspectionType);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRowToPhoto(rs));
                }
            }
        }
        return list;
    }

    public ArrayList<InspectionPhoto> getAllPhotosByRoom(int roomId) throws SQLException {
        ArrayList<InspectionPhoto> list = new ArrayList<>();
        String sql = "SELECT * FROM inspection_photos WHERE room_id = ? " +
                     "ORDER BY inspection_type ASC, captured_date ASC, photo_id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, roomId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRowToPhoto(rs));
                }
            }
        }
        return list;
    }

    // =========================================================================
    // C. DAMAGE REPORTS & TENANT DISPUTES
    // =========================================================================

    public int insertDamageReport(DamageReport report) throws SQLException {
        String sql = "INSERT INTO damage_reports " +
                     "(inspection_id, room_id, tenant_id, damage_description, estimated_repair_cost, " +
                     "inspection_date, severity, report_details) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setInt(1, report.getInspectionId());
                pstmt.setInt(2, report.getRoomId());
                if (report.getTenantId() > 0) {
                    pstmt.setInt(3, report.getTenantId());
                } else {
                    pstmt.setNull(3, java.sql.Types.INTEGER);
                }
                pstmt.setString(4, report.getDamageDescription());
                pstmt.setDouble(5, report.getEstimatedRepairCost());
                pstmt.setDate(6, report.getInspectionDate() != null
                        ? report.getInspectionDate() : new Date(System.currentTimeMillis()));
                pstmt.setString(7, report.getSeverity());
                pstmt.setString(8, report.getReportDetails());

                int rows = pstmt.executeUpdate();
                if (rows > 0) {
                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            int id = keys.getInt(1);
                            report.setDamageId(id);
                            conn.commit();
                            return id;
                        }
                    }
                }
                throw new SQLException("Failed to insert damage report.");
            }
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeConnectionQuietly(conn);
        }
    }

    public ArrayList<DamageReport> getDamageReportsByRoom(int roomId) throws SQLException {
        ArrayList<DamageReport> list = new ArrayList<>();
        String sql = "SELECT * FROM damage_reports WHERE room_id = ? ORDER BY inspection_date DESC, damage_id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, roomId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRowToDamageReport(rs));
                }
            }
        }
        return list;
    }

    public int insertDispute(TenantDispute dispute) throws SQLException {
        String sql = "INSERT INTO tenant_disputes " +
                     "(damage_id, inspection_id, room_id, tenant_id, dispute_reason, " +
                     "proposed_cost_adjustment, dispute_status, raised_date) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setInt(1, dispute.getDamageId());
                pstmt.setInt(2, dispute.getInspectionId());
                pstmt.setInt(3, dispute.getRoomId());
                pstmt.setInt(4, dispute.getTenantId());
                pstmt.setString(5, dispute.getDisputeReason());
                pstmt.setDouble(6, dispute.getProposedCostAdjustment());
                pstmt.setString(7, dispute.getDisputeStatus());
                pstmt.setDate(8, dispute.getRaisedDate() != null
                        ? dispute.getRaisedDate() : new Date(System.currentTimeMillis()));

                int rows = pstmt.executeUpdate();
                if (rows > 0) {
                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            int id = keys.getInt(1);
                            dispute.setDisputeId(id);
                            conn.commit();
                            return id;
                        }
                    }
                }
                throw new SQLException("Failed to insert tenant dispute.");
            }
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeConnectionQuietly(conn);
        }
    }

    public boolean updateDisputeStatus(int disputeId, String newStatus, String resolutionNotes) throws SQLException {
        String sql = "UPDATE tenant_disputes SET dispute_status = ?, resolution_notes = ?, " +
                     "resolved_date = CASE WHEN ? IN ('Resolved', 'Rejected') THEN CURDATE() ELSE resolved_date END " +
                     "WHERE dispute_id = ?";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, newStatus);
                pstmt.setString(2, resolutionNotes);
                pstmt.setString(3, newStatus);
                pstmt.setInt(4, disputeId);
                int rows = pstmt.executeUpdate();
                conn.commit();
                return rows > 0;
            }
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeConnectionQuietly(conn);
        }
    }

    public ArrayList<TenantDispute> getDisputesByRoom(int roomId) throws SQLException {
        ArrayList<TenantDispute> list = new ArrayList<>();
        String sql = "SELECT * FROM tenant_disputes WHERE room_id = ? ORDER BY raised_date DESC, dispute_id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, roomId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRowToDispute(rs));
                }
            }
        }
        return list;
    }

    // =========================================================================
    // D. SECURITY DEPOSIT SETTLEMENT
    // =========================================================================

    public int insertDepositSettlement(DepositSettlement settlement) throws SQLException {
        String sql = "INSERT INTO deposit_settlements " +
                     "(tenant_id, room_id, inspection_id, security_deposit_amount, damage_deduction_amount, " +
                     "additional_deduction_amount, total_deduction_amount, refund_amount, balance_due_from_tenant, " +
                     "deduction_reason, settlement_details, refund_status, settlement_date) " +
                     "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                pstmt.setInt(1, settlement.getTenantId());
                pstmt.setInt(2, settlement.getRoomId());
                if (settlement.getInspectionId() > 0) {
                    pstmt.setInt(3, settlement.getInspectionId());
                } else {
                    pstmt.setNull(3, java.sql.Types.INTEGER);
                }
                pstmt.setDouble(4, settlement.getSecurityDepositAmount());
                pstmt.setDouble(5, settlement.getDamageDeductionAmount());
                pstmt.setDouble(6, settlement.getAdditionalDeductionAmount());
                pstmt.setDouble(7, settlement.getTotalDeductionAmount());
                pstmt.setDouble(8, settlement.getRefundAmount());
                pstmt.setDouble(9, settlement.getBalanceDueFromTenant());
                pstmt.setString(10, settlement.getDeductionReason());
                pstmt.setString(11, settlement.getSettlementDetails());
                pstmt.setString(12, settlement.getRefundStatus());
                pstmt.setDate(13, settlement.getSettlementDate() != null
                        ? settlement.getSettlementDate() : new Date(System.currentTimeMillis()));

                int rows = pstmt.executeUpdate();
                if (rows > 0) {
                    try (ResultSet keys = pstmt.getGeneratedKeys()) {
                        if (keys.next()) {
                            int id = keys.getInt(1);
                            settlement.setSettlementId(id);
                            conn.commit();
                            return id;
                        }
                    }
                }
                throw new SQLException("Failed to insert deposit settlement record.");
            }
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeConnectionQuietly(conn);
        }
    }

    public boolean updateSettlementRefundStatus(int settlementId, String refundStatus) throws SQLException {
        String sql = "UPDATE deposit_settlements SET refund_status = ? WHERE settlement_id = ?";
        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);
            try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
                pstmt.setString(1, refundStatus);
                pstmt.setInt(2, settlementId);
                int rows = pstmt.executeUpdate();
                conn.commit();
                return rows > 0;
            }
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeConnectionQuietly(conn);
        }
    }

    public ArrayList<DepositSettlement> getSettlementsByTenantOrRoom(int tenantId, int roomId) throws SQLException {
        ArrayList<DepositSettlement> list = new ArrayList<>();
        String sql = "SELECT ds.*, t.full_name AS tenant_name, r.room_number " +
                     "FROM deposit_settlements ds " +
                     "LEFT JOIN tenants t ON ds.tenant_id = t.tenant_id " +
                     "LEFT JOIN rooms r ON ds.room_id = r.room_id " +
                     "WHERE (? > 0 AND ds.tenant_id = ?) OR (? > 0 AND ds.room_id = ?) " +
                     "ORDER BY ds.settlement_date DESC, ds.settlement_id DESC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, tenantId);
            pstmt.setInt(2, tenantId);
            pstmt.setInt(3, roomId);
            pstmt.setInt(4, roomId);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRowToSettlement(rs));
                }
            }
        }
        return list;
    }

    // =========================================================================
    // RESULTSET MAPPERS & TRANSACTION HELPERS
    // =========================================================================

    private RoomInspection mapRowToInspection(ResultSet rs) throws SQLException {
        RoomInspection ri = new RoomInspection();
        ri.setInspectionId(rs.getInt("inspection_id"));
        ri.setRoomId(rs.getInt("room_id"));
        ri.setTenantId(rs.getInt("tenant_id"));
        ri.setLandlordId(rs.getInt("landlord_id"));
        ri.setInspectionType(rs.getString("inspection_type"));
        ri.setInspectionDate(rs.getDate("inspection_date"));
        ri.setTenantConfirmed(rs.getBoolean("tenant_confirmed"));
        ri.setTenantConfirmedAt(rs.getTimestamp("tenant_confirmed_at"));
        ri.setOverallRemarks(rs.getString("overall_remarks"));
        ri.setCreatedAt(rs.getTimestamp("created_at"));
        try {
            ri.setRoomNumber(rs.getString("room_number"));
            ri.setPropertyName(rs.getString("property_name"));
            ri.setTenantName(rs.getString("tenant_name"));
        } catch (SQLException ignored) {
        }
        return ri;
    }

    private InspectionPhoto mapRowToPhoto(ResultSet rs) throws SQLException {
        InspectionPhoto p = new InspectionPhoto();
        p.setPhotoId(rs.getInt("photo_id"));
        p.setInspectionId(rs.getInt("inspection_id"));
        p.setRoomId(rs.getInt("room_id"));
        p.setInspectionType(rs.getString("inspection_type"));
        p.setFileName(rs.getString("file_name"));
        p.setStoredFilePath(rs.getString("stored_file_path"));
        p.setOriginalFileName(rs.getString("original_file_name"));
        p.setFileSizeBytes(rs.getLong("file_size_bytes"));
        p.setCapturedDate(rs.getDate("captured_date"));
        p.setCaption(rs.getString("caption"));
        p.setUploadedAt(rs.getTimestamp("uploaded_at"));
        return p;
    }

    private DamageReport mapRowToDamageReport(ResultSet rs) throws SQLException {
        DamageReport d = new DamageReport();
        d.setDamageId(rs.getInt("damage_id"));
        d.setInspectionId(rs.getInt("inspection_id"));
        d.setRoomId(rs.getInt("room_id"));
        d.setTenantId(rs.getInt("tenant_id"));
        d.setDamageDescription(rs.getString("damage_description"));
        d.setEstimatedRepairCost(rs.getDouble("estimated_repair_cost"));
        d.setInspectionDate(rs.getDate("inspection_date"));
        d.setSeverity(rs.getString("severity"));
        d.setReportDetails(rs.getString("report_details"));
        d.setCreatedAt(rs.getTimestamp("created_at"));
        return d;
    }

    private TenantDispute mapRowToDispute(ResultSet rs) throws SQLException {
        TenantDispute disp = new TenantDispute();
        disp.setDisputeId(rs.getInt("dispute_id"));
        disp.setDamageId(rs.getInt("damage_id"));
        disp.setInspectionId(rs.getInt("inspection_id"));
        disp.setRoomId(rs.getInt("room_id"));
        disp.setTenantId(rs.getInt("tenant_id"));
        disp.setDisputeReason(rs.getString("dispute_reason"));
        disp.setProposedCostAdjustment(rs.getDouble("proposed_cost_adjustment"));
        disp.setDisputeStatus(rs.getString("dispute_status"));
        disp.setResolutionNotes(rs.getString("resolution_notes"));
        disp.setRaisedDate(rs.getDate("raised_date"));
        disp.setResolvedDate(rs.getDate("resolved_date"));
        disp.setCreatedAt(rs.getTimestamp("created_at"));
        return disp;
    }

    private DepositSettlement mapRowToSettlement(ResultSet rs) throws SQLException {
        DepositSettlement s = new DepositSettlement();
        s.setSettlementId(rs.getInt("settlement_id"));
        s.setTenantId(rs.getInt("tenant_id"));
        s.setRoomId(rs.getInt("room_id"));
        s.setInspectionId(rs.getInt("inspection_id"));
        s.setSecurityDepositAmount(rs.getDouble("security_deposit_amount"));
        s.setDamageDeductionAmount(rs.getDouble("damage_deduction_amount"));
        s.setAdditionalDeductionAmount(rs.getDouble("additional_deduction_amount"));
        s.setTotalDeductionAmount(rs.getDouble("total_deduction_amount"));
        s.setRefundAmount(rs.getDouble("refund_amount"));
        s.setBalanceDueFromTenant(rs.getDouble("balance_due_from_tenant"));
        s.setDeductionReason(rs.getString("deduction_reason"));
        s.setSettlementDetails(rs.getString("settlement_details"));
        s.setRefundStatus(rs.getString("refund_status"));
        s.setSettlementDate(rs.getDate("settlement_date"));
        Timestamp created = rs.getTimestamp("created_at");
        s.setCreatedAt(created);
        try {
            s.setTenantName(rs.getString("tenant_name"));
            s.setRoomNumber(rs.getString("room_number"));
        } catch (SQLException ignored) {
        }
        return s;
    }

    private void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
            }
        }
    }

    private void closeConnectionQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.setAutoCommit(true);
                conn.close();
            } catch (SQLException ignored) {
            }
        }
    }
}
