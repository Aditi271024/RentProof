package com.rentproof;

import com.rentproof.agreement.RentalAgreement;
import com.rentproof.agreement.RentalAgreementService;
import com.rentproof.complaint.MaintenanceComplaint;
import com.rentproof.complaint.MaintenanceComplaintService;
import com.rentproof.connection.ConnectionRequest;
import com.rentproof.connection.ConnectionRequestService;
import com.rentproof.landlord.AuthService;
import com.rentproof.landlord.Landlord;
import com.rentproof.tenant.Tenant;
import com.rentproof.tenant.TenantDAO;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Scanner;

/**
 * LandlordWorkflowConsole - Console interface for Gungun's assigned RentProof workflows:
 * 1. Landlord Connection Requests & Transactional Room Assignment
 * 2. Maintenance Complaints (Tenant submission/tracking + Landlord status updates)
 * 3. Rental Agreement Records (Landlord & Tenant views + Agreement lifecycle)
 *
 * Designed to run standalone or integrate directly into RentProofConsole menus
 * without modifying Aditi's, Shweta's, or Aanvi's existing modules.
 */
public class LandlordWorkflowConsole {

    private static final Scanner SCANNER = new Scanner(System.in);
    private static final AuthService AUTH_SERVICE = new AuthService();
    private static final TenantDAO TENANT_DAO = new TenantDAO();
    private static final ConnectionRequestService CONNECTION_SERVICE = new ConnectionRequestService();
    private static final MaintenanceComplaintService COMPLAINT_SERVICE = new MaintenanceComplaintService();
    private static final RentalAgreementService AGREEMENT_SERVICE = new RentalAgreementService();

    private static Landlord currentLandlord;
    private static boolean inputClosed;

    public static void main(String[] args) {
        boolean running = true;
        while (running && !inputClosed) {
            printBanner();
            System.out.println("  1. Landlord Login (AuthService)");
            System.out.println("  2. Landlord Connection Requests & Room Assignment");
            System.out.println("  3. Maintenance Complaints (Landlord & Tenant)");
            System.out.println("  4. Rental Agreement Records (Landlord & Tenant)");
            System.out.println("  5. Logout");
            System.out.println("  6. Exit");
            System.out.println("====================================================");

            int choice = readInt("Select an option: ");
            if (inputClosed) {
                break;
            }
            try {
                switch (choice) {
                    case 1:
                        loginLandlord();
                        break;
                    case 2:
                        connectionMenu();
                        break;
                    case 3:
                        complaintMenu();
                        break;
                    case 4:
                        agreementMenu();
                        break;
                    case 5:
                        currentLandlord = null;
                        System.out.println("Signed out.");
                        break;
                    case 6:
                        running = false;
                        System.out.println("Exiting Landlord Workflow Console.");
                        break;
                    default:
                        System.out.println("Please enter a choice from 1 to 6.");
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println("[Validation/State Error] " + e.getMessage());
            } catch (SQLException e) {
                System.out.println("[Database Error] " + e.getMessage());
                System.out.println("Hint: Ensure Aditi's schema migration (docs/sql-requirements-aditi.md) is applied.");
            }
        }
        SCANNER.close();
    }

    private static void printBanner() {
        System.out.println();
        System.out.println("====================================================");
        System.out.println("   RENTPROOF - LANDLORD WORKFLOWS CONSOLE EDITION   ");
        System.out.println("====================================================");
        if (currentLandlord == null) {
            System.out.println("Session: Not logged in");
        } else {
            System.out.println("Signed in: " + currentLandlord.getFullName()
                    + " (Landlord #" + currentLandlord.getLandlordId() + ")");
        }
        System.out.println();
    }

    private static void loginLandlord() {
        String email = requiredText("Landlord Email: ");
        String password = requiredText("Password: ");
        Landlord loggedIn = AUTH_SERVICE.login(email, password);
        if (loggedIn == null) {
            System.out.println("Login failed. Verify email and password.");
            return;
        }
        currentLandlord = loggedIn;
        System.out.println("Welcome, " + currentLandlord.getFullName() + "!");
    }

    private static Landlord requireLandlordLogin() {
        if (currentLandlord == null) {
            throw new IllegalStateException("Please log in as a Landlord first (Option 1).");
        }
        return currentLandlord;
    }

    // =========================================================================
    // A & B: CONNECTION REQUESTS & TRANSACTIONAL ROOM ASSIGNMENT
    // =========================================================================

    private static void connectionMenu() throws SQLException {
        Landlord landlord = requireLandlordLogin();
        boolean back = false;
        while (!back && !inputClosed) {
            System.out.println("\n--- CONNECTION REQUESTS & ROOM ASSIGNMENT ---");
            System.out.println("  1. View All Incoming Connection Requests");
            System.out.println("  2. View Pending Connection Requests");
            System.out.println("  3. Approve Request & Assign Vacant Room (Transaction)");
            System.out.println("  4. Reject Connection Request");
            System.out.println("  5. View Request Status Summary (HashMap)");
            System.out.println("  6. Back");

            int choice = readInt("Choose: ");
            switch (choice) {
                case 1:
                    printRequests(CONNECTION_SERVICE.getIncomingRequestsForLandlord(landlord.getLandlordId()));
                    break;
                case 2:
                    printRequests(CONNECTION_SERVICE.getRequestsByStatus(
                            landlord.getLandlordId(), ConnectionRequest.STATUS_PENDING));
                    break;
                case 3:
                    int approveId = readPositiveInt("Request ID to approve: ");
                    Date moveIn = readDate("Move-in date (YYYY-MM-DD): ");
                    Double rent = readOptionalNonNegativeMoney("Agreed monthly rent (leave blank for room default): ");
                    boolean ok = CONNECTION_SERVICE.approveConnectionRequest(
                            approveId, landlord.getLandlordId(), moveIn, rent);
                    System.out.println(ok
                            ? "Request #" + approveId + " APPROVED. Room marked Occupied and tenant activated."
                            : "Approval did not complete.");
                    break;
                case 4:
                    int rejectId = readPositiveInt("Request ID to reject: ");
                    String reason = requiredText("Rejection reason: ");
                    boolean rejected = CONNECTION_SERVICE.rejectConnectionRequest(
                            rejectId, landlord.getLandlordId(), reason);
                    System.out.println(rejected
                            ? "Request #" + rejectId + " REJECTED."
                            : "Rejection failed.");
                    break;
                case 5:
                    HashMap<String, Integer> summary =
                            CONNECTION_SERVICE.getRequestStatusSummary(landlord.getLandlordId());
                    for (Map.Entry<String, Integer> entry : summary.entrySet()) {
                        System.out.println("  " + entry.getKey() + ": " + entry.getValue());
                    }
                    break;
                case 6:
                    back = true;
                    break;
                default:
                    System.out.println("Invalid option.");
            }
        }
    }

    private static void printRequests(ArrayList<ConnectionRequest> requests) {
        if (requests.isEmpty()) {
            System.out.println("No connection requests found.");
            return;
        }
        for (int i = 0; i < requests.size(); i++) {
            ConnectionRequest r = requests.get(i);
            System.out.printf("#%d | Status: %s | Date: %s%n",
                    r.getRequestId(), r.getRequestStatus(), r.getRequestDate());
            System.out.printf("  Tenant: %s (#%d) | Phone: %s | Email: %s%n",
                    r.getTenantName(), r.getTenantId(), r.getTenantPhone(), r.getTenantEmail());
            System.out.printf("  Target: %s (#%d) -> Room %s (#%d, Status: %s, Rent: %.2f)%n",
                    r.getPropertyName(), r.getPropertyId(), r.getRoomNumber(), r.getRoomId(),
                    r.getRoomStatus(), r.getRoomMonthlyRent());
            if (r.getRemarks() != null && !r.getRemarks().isEmpty()) {
                System.out.println("  Remarks: " + r.getRemarks());
            }
        }
    }

    // =========================================================================
    // C: MAINTENANCE COMPLAINTS
    // =========================================================================

    private static void complaintMenu() throws SQLException {
        boolean back = false;
        while (!back && !inputClosed) {
            System.out.println("\n--- MAINTENANCE COMPLAINTS ---");
            System.out.println("  1. [Tenant] Submit Maintenance Complaint");
            System.out.println("  2. [Tenant] View My Complaint Statuses");
            System.out.println("  3. [Landlord] View All Complaints");
            System.out.println("  4. [Landlord] Update Complaint Status (Pending / In Progress / Resolved)");
            System.out.println("  5. [Landlord] View Complaint Summary & Category Breakdown");
            System.out.println("  6. Back");

            int choice = readInt("Choose: ");
            switch (choice) {
                case 1:
                    Tenant tenant = promptTenantById();
                    System.out.println("Categories: " + String.join(", ", MaintenanceComplaintService.ALLOWED_CATEGORIES));
                    String category = requiredText("Category: ");
                    String desc = requiredText("Description (min 5 chars): ");
                    Date subDate = readDateOrToday("Submission date (YYYY-MM-DD, Enter for today): ");
                    int cid = COMPLAINT_SERVICE.submitComplaintForTenant(
                            tenant.getTenantId(), category, desc, subDate);
                    System.out.println("Complaint submitted with ID #" + cid + " (Status: Pending).");
                    break;
                case 2:
                    Tenant tView = promptTenantById();
                    printComplaints(COMPLAINT_SERVICE.getComplaintsForTenant(tView.getTenantId()));
                    break;
                case 3:
                    Landlord lView = requireLandlordLogin();
                    printComplaints(COMPLAINT_SERVICE.getComplaintsForLandlord(lView.getLandlordId()));
                    break;
                case 4:
                    Landlord lUpdate = requireLandlordLogin();
                    int compId = readPositiveInt("Complaint ID: ");
                    System.out.println("Allowed statuses: Pending, In Progress, Resolved");
                    String newStatus = requiredText("New Status: ");
                    String notes = optionalText("Resolution notes (optional): ");
                    boolean updated = COMPLAINT_SERVICE.updateComplaintStatus(
                            compId, lUpdate.getLandlordId(), newStatus, notes);
                    System.out.println(updated
                            ? "Complaint #" + compId + " updated to " + newStatus + "."
                            : "Complaint was not updated.");
                    break;
                case 5:
                    Landlord lSum = requireLandlordLogin();
                    System.out.println("Status Summary: "
                            + COMPLAINT_SERVICE.getStatusSummary(lSum.getLandlordId()));
                    System.out.println("Category Breakdown: "
                            + COMPLAINT_SERVICE.getCategoryBreakdown(lSum.getLandlordId()));
                    break;
                case 6:
                    back = true;
                    break;
                default:
                    System.out.println("Invalid option.");
            }
        }
    }

    private static void printComplaints(ArrayList<MaintenanceComplaint> list) {
        if (list.isEmpty()) {
            System.out.println("No maintenance complaints found.");
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            MaintenanceComplaint c = list.get(i);
            System.out.printf("#%d | %s | %s | Submitted: %s%n",
                    c.getComplaintId(), c.getComplaintStatus(), c.getCategory(), c.getSubmissionDate());
            System.out.printf("  Property: %s | Room: %s | Tenant: %s%n",
                    c.getPropertyName(), c.getRoomNumber(), c.getTenantName());
            System.out.println("  Description: " + c.getDescription());
            if (c.getResolutionNotes() != null && !c.getResolutionNotes().isEmpty()) {
                System.out.println("  Resolution Notes: " + c.getResolutionNotes());
            }
        }
    }

    // =========================================================================
    // D: RENTAL AGREEMENT RECORDS
    // =========================================================================

    private static void agreementMenu() throws SQLException {
        boolean back = false;
        while (!back && !inputClosed) {
            System.out.println("\n--- RENTAL AGREEMENT RECORDS ---");
            System.out.println("  1. [Landlord] Create Rental Agreement Record");
            System.out.println("  2. [Landlord] View All Rental Agreements");
            System.out.println("  3. [Landlord] Update Agreement Status (Draft / Active / Expired / Terminated)");
            System.out.println("  4. [Tenant] View My Rental Agreements");
            System.out.println("  5. [Landlord] Agreement Status Summary");
            System.out.println("  6. Back");

            int choice = readInt("Choose: ");
            switch (choice) {
                case 1:
                    Landlord lCreate = requireLandlordLogin();
                    int tId = readPositiveInt("Tenant ID: ");
                    Date start = readDate("Start date (YYYY-MM-DD): ");
                    Date end = readDate("End date (YYYY-MM-DD): ");
                    System.out.println("Statuses: Draft, Active, Expired, Terminated");
                    String status = requiredText("Agreement status: ");
                    String terms = optionalText("Terms summary (optional): ");
                    int aid = AGREEMENT_SERVICE.createAgreementForTenant(
                            lCreate.getLandlordId(), tId, start, end, status, terms);
                    System.out.println("Rental agreement created with ID #" + aid + ".");
                    break;
                case 2:
                    Landlord lList = requireLandlordLogin();
                    printAgreements(AGREEMENT_SERVICE.getAgreementsForLandlord(lList.getLandlordId()));
                    break;
                case 3:
                    Landlord lStat = requireLandlordLogin();
                    int aId = readPositiveInt("Agreement ID: ");
                    System.out.println("Allowed: Draft, Active, Expired, Terminated");
                    String nextStatus = requiredText("New Status: ");
                    boolean res = AGREEMENT_SERVICE.updateAgreementStatus(
                            aId, lStat.getLandlordId(), nextStatus);
                    System.out.println(res
                            ? "Agreement #" + aId + " updated to " + nextStatus + "."
                            : "Agreement was not updated.");
                    break;
                case 4:
                    Tenant tLookup = promptTenantById();
                    printAgreements(AGREEMENT_SERVICE.getAgreementsForTenant(tLookup.getTenantId()));
                    break;
                case 5:
                    Landlord lAgSum = requireLandlordLogin();
                    System.out.println("Agreement Summary: "
                            + AGREEMENT_SERVICE.getAgreementStatusSummary(lAgSum.getLandlordId()));
                    break;
                case 6:
                    back = true;
                    break;
                default:
                    System.out.println("Invalid option.");
            }
        }
    }

    private static void printAgreements(ArrayList<RentalAgreement> agreements) {
        if (agreements.isEmpty()) {
            System.out.println("No rental agreement records found.");
            return;
        }
        for (int i = 0; i < agreements.size(); i++) {
            RentalAgreement a = agreements.get(i);
            System.out.printf("#%d | Status: %s | %s to %s%n",
                    a.getAgreementId(), a.getAgreementStatus(), a.getStartDate(), a.getEndDate());
            System.out.printf("  Property: %s | Room: %s | Tenant: %s | Landlord: %s%n",
                    a.getPropertyName(), a.getRoomNumber(), a.getTenantName(), a.getLandlordName());
            System.out.printf("  Monthly Rent: %.2f | Security Deposit: %.2f%n",
                    a.getMonthlyRent(), a.getSecurityDeposit());
            if (a.getTermsSummary() != null && !a.getTermsSummary().isEmpty()) {
                System.out.println("  Terms: " + a.getTermsSummary());
            }
        }
    }

    // =========================================================================
    // INPUT HELPERS
    // =========================================================================

    private static Tenant promptTenantById() {
        int tenantId = readPositiveInt("Enter Tenant ID: ");
        Tenant tenant = TENANT_DAO.getTenantById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant #" + tenantId + " not found in database.");
        }
        return tenant;
    }

    private static String readLine(String prompt) {
        if (inputClosed) {
            return null;
        }
        System.out.print(prompt);
        if (!SCANNER.hasNextLine()) {
            inputClosed = true;
            return null;
        }
        return SCANNER.nextLine();
    }

    private static int readInt(String prompt) {
        while (!inputClosed) {
            String line = readLine(prompt);
            if (line == null) {
                return -1;
            }
            try {
                return Integer.parseInt(line.trim());
            } catch (NumberFormatException e) {
                System.out.println("Enter a valid whole number.");
            }
        }
        return -1;
    }

    private static int readPositiveInt(String prompt) {
        while (!inputClosed) {
            int value = readInt(prompt);
            if (inputClosed || value > 0) return value;
            System.out.println("Enter a positive number.");
        }
        return -1;
    }

    private static Double readOptionalNonNegativeMoney(String prompt) {
        while (!inputClosed) {
            String line = readLine(prompt);
            if (line == null || line.trim().isEmpty()) {
                return null;
            }
            try {
                double val = Double.parseDouble(line.trim());
                if (val >= 0 && Double.isFinite(val)) {
                    return val;
                }
            } catch (NumberFormatException ignored) {
            }
            System.out.println("Enter a valid non-negative number or press Enter.");
        }
        return null;
    }

    private static Date readDate(String prompt) {
        while (!inputClosed) {
            String text = requiredText(prompt);
            if (inputClosed) {
                throw new IllegalArgumentException("Input ended before date was entered.");
            }
            try {
                return Date.valueOf(LocalDate.parse(text));
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date format. Expected YYYY-MM-DD.");
            }
        }
        throw new IllegalArgumentException("Input ended before date was entered.");
    }

    private static Date readDateOrToday(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null || text.trim().isEmpty()) {
                return Date.valueOf(LocalDate.now());
            }
            try {
                return Date.valueOf(LocalDate.parse(text.trim()));
            } catch (DateTimeParseException e) {
                System.out.println("Invalid date format. Expected YYYY-MM-DD.");
            }
        }
        return Date.valueOf(LocalDate.now());
    }

    private static String requiredText(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null) {
                return "";
            }
            if (!text.trim().isEmpty()) {
                return text.trim();
            }
            System.out.println("This field is required.");
        }
        return "";
    }

    private static String optionalText(String prompt) {
        String text = readLine(prompt);
        return (text == null || text.trim().isEmpty()) ? null : text.trim();
    }
}
