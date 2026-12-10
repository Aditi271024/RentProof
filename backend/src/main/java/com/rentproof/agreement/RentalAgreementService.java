package com.rentproof.agreement;

import com.rentproof.property.Property;
import com.rentproof.property.PropertyDAO;
import com.rentproof.tenant.Tenant;
import com.rentproof.tenant.TenantDAO;

import java.sql.Date;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;

/**
 * RentalAgreementService implements business validations, status management,
 * Comparator sorting, and HashMap summaries for rental agreements.
 */
public class RentalAgreementService {

    public static final String[] ALLOWED_STATUSES = {
            RentalAgreement.STATUS_DRAFT,
            RentalAgreement.STATUS_ACTIVE,
            RentalAgreement.STATUS_EXPIRED,
            RentalAgreement.STATUS_TERMINATED
    };

    private final RentalAgreementDAO agreementDAO;
    private final TenantDAO tenantDAO;
    private final PropertyDAO propertyDAO;

    public RentalAgreementService() {
        this(new RentalAgreementDAO(), new TenantDAO(), new PropertyDAO());
    }

    public RentalAgreementService(RentalAgreementDAO agreementDAO) {
        this(agreementDAO, new TenantDAO(), new PropertyDAO());
    }

    public RentalAgreementService(RentalAgreementDAO agreementDAO, TenantDAO tenantDAO, PropertyDAO propertyDAO) {
        this.agreementDAO = agreementDAO;
        this.tenantDAO = tenantDAO;
        this.propertyDAO = propertyDAO;
    }

    public String normalizeStatus(String status) {
        if (status == null) return null;
        for (int i = 0; i < ALLOWED_STATUSES.length; i++) {
            if (ALLOWED_STATUSES[i].equalsIgnoreCase(status.trim())) {
                return ALLOWED_STATUSES[i];
            }
        }
        return null;
    }

    public String validateAgreement(RentalAgreement agreement) {
        if (agreement == null) {
            return "Rental agreement details cannot be null.";
        }
        if (agreement.getTenantId() <= 0) {
            return "Valid tenant ID is required.";
        }
        if (agreement.getLandlordId() <= 0) {
            return "Valid landlord ID is required.";
        }
        if (agreement.getPropertyId() <= 0 || agreement.getRoomId() <= 0) {
            return "Valid property ID and room ID are required.";
        }
        if (agreement.getStartDate() == null || agreement.getEndDate() == null) {
            return "Agreement start date and end date are both required.";
        }
        if (!agreement.getEndDate().after(agreement.getStartDate())) {
            return "Agreement end date must be strictly after the start date.";
        }
        if (!Double.isFinite(agreement.getMonthlyRent()) || agreement.getMonthlyRent() < 0
                || agreement.getMonthlyRent() > 99999999.99) {
            return "Monthly rent must be between 0 and 99,999,999.99.";
        }
        if (!Double.isFinite(agreement.getSecurityDeposit()) || agreement.getSecurityDeposit() < 0
                || agreement.getSecurityDeposit() > 99999999.99) {
            return "Security deposit must be between 0 and 99,999,999.99.";
        }
        if (normalizeStatus(agreement.getAgreementStatus()) == null) {
            return "Invalid agreement status. Allowed: Draft, Active, Expired, Terminated.";
        }
        return null;
    }

    /**
     * Creates a rental agreement by verifying tenant and landlord property ownership from existing DAOs.
     */
    public int createAgreementForTenant(int landlordId, int tenantId, Date startDate, Date endDate,
                                        String status, String termsSummary) throws SQLException {
        if (landlordId <= 0 || tenantId <= 0) {
            throw new IllegalArgumentException("Valid landlord ID and tenant ID are required.");
        }
        Tenant tenant = tenantDAO.getTenantById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant #" + tenantId + " does not exist.");
        }
        Property property = propertyDAO.getPropertyById(tenant.getPropertyId());
        if (property == null || property.getLandlordId() != landlordId) {
            throw new IllegalStateException("Tenant #" + tenantId + " is not assigned to a property owned by you.");
        }
        RentalAgreement agreement = new RentalAgreement(
                tenantId,
                landlordId,
                tenant.getPropertyId(),
                tenant.getRoomId(),
                startDate,
                endDate,
                tenant.getMonthlyRent(),
                tenant.getSecurityDeposit(),
                status,
                termsSummary
        );
        return createAgreement(agreement);
    }

    public int createAgreement(RentalAgreement agreement) throws SQLException {
        String error = validateAgreement(agreement);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        String normalized = normalizeStatus(agreement.getAgreementStatus());
        agreement.setAgreementStatus(normalized);

        if (RentalAgreement.STATUS_ACTIVE.equals(normalized)
                && agreementDAO.hasOverlappingActiveAgreement(
                        agreement.getRoomId(), agreement.getStartDate(), agreement.getEndDate())) {
            throw new IllegalStateException("An overlapping Active rental agreement already exists for room #"
                    + agreement.getRoomId() + ".");
        }
        return agreementDAO.createAgreement(agreement);
    }

    public RentalAgreement getAgreementById(int agreementId) throws SQLException {
        if (agreementId <= 0) {
            return null;
        }
        return agreementDAO.getAgreementById(agreementId);
    }

    public ArrayList<RentalAgreement> getAgreementsForLandlord(int landlordId) throws SQLException {
        if (landlordId <= 0) {
            throw new IllegalArgumentException("Valid landlord ID is required.");
        }
        ArrayList<RentalAgreement> list = agreementDAO.getAgreementsByLandlord(landlordId);
        Collections.sort(list, new RentalAgreementComparators.ByEndDateAscComparator());
        return list;
    }

    public ArrayList<RentalAgreement> getAgreementsForTenant(int tenantId) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        ArrayList<RentalAgreement> list = agreementDAO.getAgreementsByTenant(tenantId);
        Collections.sort(list, new RentalAgreementComparators.ByStartDateDescComparator());
        return list;
    }

    public boolean updateAgreementStatus(int agreementId, int landlordId, String newStatus) throws SQLException {
        if (agreementId <= 0 || landlordId <= 0) {
            throw new IllegalArgumentException("Valid agreement ID and landlord ID are required.");
        }
        String normalized = normalizeStatus(newStatus);
        if (normalized == null) {
            throw new IllegalArgumentException("Invalid agreement status. Allowed: Draft, Active, Expired, Terminated.");
        }
        RentalAgreement existing = agreementDAO.getAgreementById(agreementId);
        if (existing == null || existing.getLandlordId() != landlordId) {
            throw new IllegalArgumentException("Agreement #" + agreementId + " was not found for this landlord.");
        }
        return agreementDAO.updateAgreementStatus(agreementId, landlordId, normalized);
    }

    public boolean updateAgreementDetails(int agreementId, int landlordId, Date startDate, Date endDate,
                                          String newStatus, String termsSummary) throws SQLException {
        RentalAgreement existing = agreementDAO.getAgreementById(agreementId);
        if (existing == null || existing.getLandlordId() != landlordId) {
            throw new IllegalArgumentException("Agreement #" + agreementId + " was not found for this landlord.");
        }
        existing.setStartDate(startDate);
        existing.setEndDate(endDate);
        existing.setAgreementStatus(newStatus);
        existing.setTermsSummary(termsSummary);
        String error = validateAgreement(existing);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        return agreementDAO.updateAgreementDatesAndStatus(
                agreementId, landlordId, startDate, endDate, normalizeStatus(newStatus), termsSummary);
    }

    /**
     * Summarizes agreement counts by status using HashMap.
     */
    public HashMap<String, Integer> getAgreementStatusSummary(int landlordId) throws SQLException {
        ArrayList<RentalAgreement> list = getAgreementsForLandlord(landlordId);
        HashMap<String, Integer> summary = new HashMap<>();
        summary.put(RentalAgreement.STATUS_DRAFT, 0);
        summary.put(RentalAgreement.STATUS_ACTIVE, 0);
        summary.put(RentalAgreement.STATUS_EXPIRED, 0);
        summary.put(RentalAgreement.STATUS_TERMINATED, 0);
        summary.put("TOTAL", list.size());

        for (int i = 0; i < list.size(); i++) {
            String normalized = normalizeStatus(list.get(i).getAgreementStatus());
            if (normalized != null) {
                summary.put(normalized, summary.getOrDefault(normalized, 0) + 1);
            }
        }
        return summary;
    }
}
