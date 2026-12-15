package com.rentproof.complaint;

import com.rentproof.property.Property;
import com.rentproof.property.PropertyDAO;
import com.rentproof.tenant.Tenant;
import com.rentproof.tenant.TenantDAO;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;

/**
 * MaintenanceComplaintService implements validation, status lifecycle rules,
 * HashMap reporting, and Comparator sorting for maintenance complaints.
 */
public class MaintenanceComplaintService {

    public static final String[] ALLOWED_CATEGORIES = {
            "Plumbing", "Electrical", "Appliance", "Furniture",
            "Cleaning", "Internet / Wi-Fi", "Security", "Other"
    };

    public static final String[] ALLOWED_STATUSES = {
            MaintenanceComplaint.STATUS_PENDING,
            MaintenanceComplaint.STATUS_IN_PROGRESS,
            MaintenanceComplaint.STATUS_RESOLVED
    };

    private final MaintenanceComplaintDAO complaintDAO;
    private final TenantDAO tenantDAO;
    private final PropertyDAO propertyDAO;

    public MaintenanceComplaintService() {
        this(new MaintenanceComplaintDAO(), new TenantDAO(), new PropertyDAO());
    }

    public MaintenanceComplaintService(MaintenanceComplaintDAO complaintDAO) {
        this(complaintDAO, new TenantDAO(), new PropertyDAO());
    }

    public MaintenanceComplaintService(MaintenanceComplaintDAO complaintDAO,
                                       TenantDAO tenantDAO, PropertyDAO propertyDAO) {
        this.complaintDAO = complaintDAO;
        this.tenantDAO = tenantDAO;
        this.propertyDAO = propertyDAO;
    }

    public String normalizeCategory(String category) {
        if (category == null) return null;
        for (int i = 0; i < ALLOWED_CATEGORIES.length; i++) {
            if (ALLOWED_CATEGORIES[i].equalsIgnoreCase(category.trim())) {
                return ALLOWED_CATEGORIES[i];
            }
        }
        return null;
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

    public String validateComplaint(MaintenanceComplaint complaint) {
        if (complaint == null) {
            return "Complaint details cannot be null.";
        }
        if (complaint.getTenantId() <= 0) {
            return "Valid tenant ID is required.";
        }
        if (complaint.getLandlordId() <= 0) {
            return "Valid landlord ID is required.";
        }
        if (complaint.getPropertyId() <= 0 || complaint.getRoomId() <= 0) {
            return "Tenant must be assigned to a valid property and room before submitting a complaint.";
        }
        if (normalizeCategory(complaint.getCategory()) == null) {
            return "Invalid complaint category. Allowed: Plumbing, Electrical, Appliance, Furniture, "
                    + "Cleaning, Internet / Wi-Fi, Security, Other.";
        }
        if (complaint.getDescription() == null || complaint.getDescription().trim().length() < 5) {
            return "Complaint description must be at least 5 characters long.";
        }
        if (complaint.getSubmissionDate() == null) {
            return "Submission date is required.";
        }
        return null;
    }

    /**
     * Convenience overload that resolves propertyId, roomId, and landlordId from existing
     * Tenant and Property records before submitting a complaint.
     */
    public int submitComplaintForTenant(int tenantId, String category, String description,
                                        Date submissionDate) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        Tenant tenant = tenantDAO.getTenantById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant #" + tenantId + " does not exist.");
        }
        if (tenant.getPropertyId() <= 0 || tenant.getRoomId() <= 0) {
            throw new IllegalStateException("Tenant #" + tenantId + " does not have an assigned property/room.");
        }
        Property property = propertyDAO.getPropertyById(tenant.getPropertyId());
        if (property == null) {
            throw new IllegalStateException("Assigned property #" + tenant.getPropertyId() + " was not found.");
        }
        Date effectiveDate = submissionDate != null ? submissionDate : Date.valueOf(LocalDate.now());
        MaintenanceComplaint complaint = new MaintenanceComplaint(
                tenantId,
                property.getLandlordId(),
                tenant.getPropertyId(),
                tenant.getRoomId(),
                category,
                description,
                effectiveDate
        );
        return submitComplaint(complaint);
    }

    public int submitComplaint(MaintenanceComplaint complaint) throws SQLException {
        String error = validateComplaint(complaint);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        complaint.setCategory(normalizeCategory(complaint.getCategory()));
        complaint.setComplaintStatus(MaintenanceComplaint.STATUS_PENDING);
        return complaintDAO.submitComplaint(complaint);
    }

    public ArrayList<MaintenanceComplaint> getComplaintsForLandlord(int landlordId) throws SQLException {
        if (landlordId <= 0) {
            throw new IllegalArgumentException("Valid landlord ID is required.");
        }
        ArrayList<MaintenanceComplaint> list = complaintDAO.getComplaintsByLandlord(landlordId);
        Collections.sort(list, new MaintenanceComplaintComparators.ByStatusPriorityThenDateComparator());
        return list;
    }

    public ArrayList<MaintenanceComplaint> getComplaintsForLandlordByStatus(int landlordId, String status)
            throws SQLException {
        ArrayList<MaintenanceComplaint> all = getComplaintsForLandlord(landlordId);
        if (status == null || status.trim().isEmpty()) {
            return all;
        }
        String normalized = normalizeStatus(status);
        if (normalized == null) {
            throw new IllegalArgumentException("Invalid status filter. Allowed: Pending, In Progress, Resolved.");
        }
        ArrayList<MaintenanceComplaint> filtered = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            MaintenanceComplaint c = all.get(i);
            if (normalized.equalsIgnoreCase(c.getComplaintStatus())) {
                filtered.add(c);
            }
        }
        return filtered;
    }

    public ArrayList<MaintenanceComplaint> getComplaintsForTenant(int tenantId) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        ArrayList<MaintenanceComplaint> list = complaintDAO.getComplaintsByTenant(tenantId);
        Collections.sort(list, new MaintenanceComplaintComparators.BySubmissionDateDescComparator());
        return list;
    }

    public boolean updateComplaintStatus(int complaintId, int landlordId, String newStatus,
                                         String resolutionNotes) throws SQLException {
        if (complaintId <= 0 || landlordId <= 0) {
            throw new IllegalArgumentException("Valid complaint ID and landlord ID are required.");
        }
        String normalized = normalizeStatus(newStatus);
        if (normalized == null) {
            throw new IllegalArgumentException("Invalid complaint status. Allowed: Pending, In Progress, Resolved.");
        }
        MaintenanceComplaint existing = complaintDAO.getComplaintById(complaintId);
        if (existing == null || existing.getLandlordId() != landlordId) {
            throw new IllegalArgumentException("Complaint #" + complaintId + " was not found for this landlord.");
        }
        return complaintDAO.updateComplaintStatus(complaintId, landlordId, normalized, resolutionNotes);
    }

    /**
     * Computes status summary counts using HashMap.
     */
    public HashMap<String, Integer> getStatusSummary(int landlordId) throws SQLException {
        ArrayList<MaintenanceComplaint> list = getComplaintsForLandlord(landlordId);
        HashMap<String, Integer> summary = new HashMap<>();
        summary.put(MaintenanceComplaint.STATUS_PENDING, 0);
        summary.put(MaintenanceComplaint.STATUS_IN_PROGRESS, 0);
        summary.put(MaintenanceComplaint.STATUS_RESOLVED, 0);
        summary.put("TOTAL", list.size());

        for (int i = 0; i < list.size(); i++) {
            String normalized = normalizeStatus(list.get(i).getComplaintStatus());
            if (normalized != null) {
                summary.put(normalized, summary.getOrDefault(normalized, 0) + 1);
            }
        }
        return summary;
    }

    /**
     * Computes complaint counts grouped by category using HashMap.
     */
    public HashMap<String, Integer> getCategoryBreakdown(int landlordId) throws SQLException {
        ArrayList<MaintenanceComplaint> list = getComplaintsForLandlord(landlordId);
        HashMap<String, Integer> breakdown = new HashMap<>();
        for (int i = 0; i < list.size(); i++) {
            String cat = list.get(i).getCategory();
            if (cat != null) {
                breakdown.put(cat, breakdown.getOrDefault(cat, 0) + 1);
            }
        }
        return breakdown;
    }
}
