package com.rentproof.agreement;

import com.rentproof.database.DBConnection;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;

/**
 * RentalAgreementDAO handles JDBC CRUD and lookup operations for rental agreement records.
 */
public class RentalAgreementDAO {

    public int createAgreement(RentalAgreement agreement) throws SQLException {
        String sql = "INSERT INTO rental_agreements "
                + "(tenant_id, landlord_id, property_id, room_id, start_date, end_date, "
                + "monthly_rent, security_deposit, agreement_status, terms_summary) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setInt(1, agreement.getTenantId());
            pstmt.setInt(2, agreement.getLandlordId());
            pstmt.setInt(3, agreement.getPropertyId());
            pstmt.setInt(4, agreement.getRoomId());
            pstmt.setDate(5, agreement.getStartDate());
            pstmt.setDate(6, agreement.getEndDate());
            pstmt.setDouble(7, agreement.getMonthlyRent());
            pstmt.setDouble(8, agreement.getSecurityDeposit());
            pstmt.setString(9, agreement.getAgreementStatus().trim());
            pstmt.setString(10, agreement.getTermsSummary() != null ? agreement.getTermsSummary().trim() : null);

            int affected = pstmt.executeUpdate();
            if (affected > 0) {
                try (ResultSet keys = pstmt.getGeneratedKeys()) {
                    if (keys.next()) {
                        int generatedId = keys.getInt(1);
                        agreement.setAgreementId(generatedId);
                        return generatedId;
                    }
                }
            }
            throw new SQLException("Creating rental agreement did not return a generated ID.");
        }
    }

    public RentalAgreement getAgreementById(int agreementId) throws SQLException {
        String sql = baseSelectSql() + "WHERE ra.agreement_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, agreementId);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    return mapRow(rs);
                }
            }
        }
        return null;
    }

    public ArrayList<RentalAgreement> getAgreementsByLandlord(int landlordId) throws SQLException {
        ArrayList<RentalAgreement> list = new ArrayList<>();
        String sql = baseSelectSql() + "WHERE ra.landlord_id = ? "
                + "ORDER BY ra.start_date DESC, ra.agreement_id DESC";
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

    public ArrayList<RentalAgreement> getAgreementsByTenant(int tenantId) throws SQLException {
        ArrayList<RentalAgreement> list = new ArrayList<>();
        String sql = baseSelectSql() + "WHERE ra.tenant_id = ? "
                + "ORDER BY ra.start_date DESC, ra.agreement_id DESC";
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

    public boolean updateAgreementStatus(int agreementId, int landlordId, String newStatus) throws SQLException {
        String sql = "UPDATE rental_agreements SET agreement_status = ? "
                + "WHERE agreement_id = ? AND landlord_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, newStatus);
            pstmt.setInt(2, agreementId);
            pstmt.setInt(3, landlordId);
            return pstmt.executeUpdate() == 1;
        }
    }

    public boolean updateAgreementDatesAndStatus(int agreementId, int landlordId, Date startDate,
                                                 Date endDate, String status, String termsSummary)
            throws SQLException {
        String sql = "UPDATE rental_agreements "
                + "SET start_date = ?, end_date = ?, agreement_status = ?, terms_summary = ? "
                + "WHERE agreement_id = ? AND landlord_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setDate(1, startDate);
            pstmt.setDate(2, endDate);
            pstmt.setString(3, status);
            pstmt.setString(4, termsSummary != null ? termsSummary.trim() : null);
            pstmt.setInt(5, agreementId);
            pstmt.setInt(6, landlordId);
            return pstmt.executeUpdate() == 1;
        }
    }

    public boolean hasOverlappingActiveAgreement(int roomId, Date startDate, Date endDate) throws SQLException {
        String sql = "SELECT 1 FROM rental_agreements "
                + "WHERE room_id = ? AND agreement_status = 'Active' "
                + "AND start_date <= ? AND end_date >= ? LIMIT 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, roomId);
            pstmt.setDate(2, endDate);
            pstmt.setDate(3, startDate);
            try (ResultSet rs = pstmt.executeQuery()) {
                return rs.next();
            }
        }
    }

    private String baseSelectSql() {
        return "SELECT ra.agreement_id, ra.tenant_id, ra.landlord_id, ra.property_id, ra.room_id, "
                + "ra.start_date, ra.end_date, ra.monthly_rent, ra.security_deposit, "
                + "ra.agreement_status, ra.terms_summary, ra.created_at, "
                + "t.full_name AS tenant_name, t.phone AS tenant_phone, "
                + "l.full_name AS landlord_name, p.property_name, r.room_number "
                + "FROM rental_agreements ra "
                + "JOIN tenants t ON ra.tenant_id = t.tenant_id "
                + "JOIN landlords l ON ra.landlord_id = l.landlord_id "
                + "JOIN properties p ON ra.property_id = p.property_id "
                + "JOIN rooms r ON ra.room_id = r.room_id ";
    }

    private RentalAgreement mapRow(ResultSet rs) throws SQLException {
        RentalAgreement ra = new RentalAgreement(
                rs.getInt("agreement_id"),
                rs.getInt("tenant_id"),
                rs.getInt("landlord_id"),
                rs.getInt("property_id"),
                rs.getInt("room_id"),
                rs.getDate("start_date"),
                rs.getDate("end_date"),
                rs.getDouble("monthly_rent"),
                rs.getDouble("security_deposit"),
                rs.getString("agreement_status"),
                rs.getString("terms_summary"),
                rs.getTimestamp("created_at")
        );
        ra.setTenantName(rs.getString("tenant_name"));
        ra.setTenantPhone(rs.getString("tenant_phone"));
        ra.setLandlordName(rs.getString("landlord_name"));
        ra.setPropertyName(rs.getString("property_name"));
        ra.setRoomNumber(rs.getString("room_number"));
        return ra;
    }
}
