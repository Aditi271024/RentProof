package com.rentproof.marketplace;

import com.rentproof.agreement.RentalAgreement;
import com.rentproof.agreement.RentalAgreementService;
import com.rentproof.complaint.MaintenanceComplaint;
import com.rentproof.complaint.MaintenanceComplaintService;
import com.rentproof.connection.ConnectionRequest;
import com.rentproof.payment.Payment;
import com.rentproof.payment.PaymentService;
import com.rentproof.property.Property;
import com.rentproof.property.Room;
import com.rentproof.tenant.Tenant;
import com.rentproof.util.ConsoleUI;
import com.rentproof.util.DisplayIdFormatter;
import com.rentproof.verification.DamageReport;
import com.rentproof.verification.DepositSettlement;
import com.rentproof.verification.InspectionPhoto;
import com.rentproof.verification.RoomInspection;
import com.rentproof.verification.RoomVerificationService;
import com.rentproof.verification.TenantDispute;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

/**
 * TenantPortalConsole provides the interactive console portal (Login / Register)
 * and the authenticated Tenant Dashboard for browsing properties, connection requests,
 * rent/payment history, maintenance complaints, rental agreements, room verification,
 * disputes, deposit settlement view, and move-out requests.
 */
public class TenantPortalConsole {

    private final TenantMarketplaceService marketplaceService;
    private final PaymentService paymentService;
    private final MaintenanceComplaintService complaintService;
    private final RentalAgreementService agreementService;
    private final RoomVerificationService verificationService;
    private final Scanner scanner;
    private Tenant authenticatedTenant;
    private boolean inputClosed;

    public TenantPortalConsole(Scanner scanner) {
        this(new TenantMarketplaceService(), new PaymentService(),
                new MaintenanceComplaintService(), new RentalAgreementService(),
                new RoomVerificationService(), scanner);
    }

    public TenantPortalConsole(TenantMarketplaceService marketplaceService, Scanner scanner) {
        this(marketplaceService, new PaymentService(),
                new MaintenanceComplaintService(), new RentalAgreementService(),
                new RoomVerificationService(), scanner);
    }

    public TenantPortalConsole(TenantMarketplaceService marketplaceService,
                               PaymentService paymentService,
                               MaintenanceComplaintService complaintService,
                               RentalAgreementService agreementService,
                               RoomVerificationService verificationService,
                               Scanner scanner) {
        this.marketplaceService = marketplaceService;
        this.paymentService = paymentService;
        this.complaintService = complaintService;
        this.agreementService = agreementService;
        this.verificationService = verificationService;
        this.scanner = scanner;
    }

    /**
     * Runs the Tenant Authentication menu (Login / Register / Back to Main Menu).
     * Opens the Tenant Dashboard upon successful login and returns cleanly on Back or Logout.
     */
    public void runInteractiveLoginAndMenu() {
        while (!inputClosed) {
            ConsoleUI.printHeader("TENANT PORTAL");
            System.out.println();
            ConsoleUI.printMenuOption(1, "Login");
            ConsoleUI.printMenuOption(2, "Register");
            ConsoleUI.printMenuOption(3, "Back to Main Menu");
            ConsoleUI.printFooter();

            int choice = readInt("Enter your choice: ");
            if (choice == 3 || inputClosed) {
                return;
            }
            switch (choice) {
                case 1 -> {
                    Tenant tenant = handleTenantLogin();
                    if (tenant != null) {
                        launchForTenant(tenant.getTenantId());
                        if (authenticatedTenant == null) {
                            return;
                        }
                    }
                }
                case 2 -> handleTenantRegistration();
                default -> {
                    ConsoleUI.printError("Invalid option. Please choose 1, 2, or 3.");
                    pause();
                }
            }
        }
    }

    private Tenant handleTenantLogin() {
        try {
            ConsoleUI.printSubHeader("TENANT LOGIN");
            String email = requiredText("Registered Email: ");
            String phone = requiredText("Registered 10-digit Phone: ");
            Tenant tenant = marketplaceService.authenticateTenant(email, phone);
            if (tenant == null) {
                ConsoleUI.printError("Tenant login failed. Verify your registered email and phone number.");
                pause();
                return null;
            }
            return tenant;
        } catch (IllegalArgumentException e) {
            ConsoleUI.printError("Invalid input: " + e.getMessage());
            pause();
        } catch (SQLException e) {
            ConsoleUI.printError("Database error during tenant authentication: " + e.getMessage());
            pause();
        }
        return null;
    }

    private void handleTenantRegistration() {
        try {
            ConsoleUI.printSubHeader("TENANT REGISTRATION");
            String fullName = requiredText("Full Name (min 3 chars): ");
            String email = requiredText("Email: ");
            String phone = requiredText("Phone (10-digit mobile): ");
            String emergency = optionalText("Emergency Contact (10-digit mobile, optional): ");
            String address = optionalText("Permanent Address (optional): ");
            String idProof = optionalText("ID Proof Number (Aadhaar/PAN, optional): ");

            Tenant created = marketplaceService.registerTenant(
                    fullName, email, phone, emergency, address, idProof);
            ConsoleUI.printSuccess("Tenant account "
                    + DisplayIdFormatter.formatTenantId(created.getTenantId())
                    + " created for " + created.getFullName() + ".");
            ConsoleUI.printInfo("Select Option 1 (Login) using your registered email and 10-digit phone.");
        } catch (IllegalArgumentException e) {
            ConsoleUI.printError("Registration failed: " + e.getMessage());
        } catch (SQLException e) {
            ConsoleUI.printError("Database error during tenant registration: " + e.getMessage());
        }
        pause();
    }

    /**
     * Launches the authenticated 12-option Tenant Dashboard for a verified tenant_id.
     */
    public void launchForTenant(int authenticatedTenantId) {
        try {
            Tenant tenant = marketplaceService.getAuthenticatedTenant(authenticatedTenantId);
            if (tenant == null) {
                ConsoleUI.printError("Authenticated tenant "
                        + DisplayIdFormatter.formatTenantId(authenticatedTenantId) + " not found.");
                return;
            }
            this.authenticatedTenant = tenant;
            ConsoleUI.printSuccess("Welcome to RentProof Tenant Dashboard, " + tenant.getFullName()
                    + " (" + DisplayIdFormatter.formatTenantId(tenant.getTenantId()) + ").");
        } catch (IllegalArgumentException | SQLException e) {
            ConsoleUI.printError("Unable to open tenant session: " + e.getMessage());
            return;
        }

        while (!inputClosed && authenticatedTenant != null) {
            printMenuHeader();
            int choice = readInt("Enter your choice: ");
            if (inputClosed) {
                return;
            }
            try {
                switch (choice) {
                    case 1 -> handleBrowseProperties();
                    case 2 -> handleSearchProperties();
                    case 3 -> handleViewPropertyDetails();
                    case 4 -> handleSendConnectionRequest();
                    case 5 -> handleMyConnectionRequests();
                    case 6 -> handleMyPropertyAndRoom();
                    case 7 -> handleMyPayments();
                    case 8 -> handleMyComplaintsMenu();
                    case 9 -> handleMyRentalAgreements();
                    case 10 -> handleMyVerificationMenu();
                    case 11 -> handleMoveOutRequest();
                    case 12 -> {
                        ConsoleUI.printSuccess("Logged out " + authenticatedTenant.getFullName() + ".");
                        authenticatedTenant = null;
                        pause();
                        return;
                    }
                    default -> ConsoleUI.printError("Choose a number from 1 to 12.");
                }
            } catch (IllegalArgumentException | DateTimeParseException e) {
                ConsoleUI.printError("Invalid input: " + e.getMessage());
            } catch (IllegalStateException e) {
                ConsoleUI.printError("Action blocked: " + e.getMessage());
            } catch (SQLException e) {
                ConsoleUI.printError("Database operation failed: " + e.getMessage());
            }
            if (authenticatedTenant != null) {
                pause();
            }
        }
    }

    private void printMenuHeader() {
        ConsoleUI.printHeader("TENANT DASHBOARD");
        System.out.println("  Welcome, " + authenticatedTenant.getFullName());
        ConsoleUI.printKeyValue("Tenant ID", DisplayIdFormatter.formatTenantId(authenticatedTenant.getTenantId()));
        ConsoleUI.printKeyValue("Email", authenticatedTenant.getEmail());
        ConsoleUI.printKeyValue("Status", authenticatedTenant.getTenantStatus());
        ConsoleUI.printThinSeparator();

        ConsoleUI.printSectionTitle("MARKETPLACE & ONBOARDING");
        ConsoleUI.printMenuOption(1, "Browse Properties");
        ConsoleUI.printMenuOption(2, "Search Properties");
        ConsoleUI.printMenuOption(3, "View Property Details");
        ConsoleUI.printMenuOption(4, "Send Connection Request");
        ConsoleUI.printMenuOption(5, "My Connection Requests");

        ConsoleUI.printSectionTitle("TENANCY & FINANCIALS");
        ConsoleUI.printMenuOption(6, "My Property & Room");
        ConsoleUI.printMenuOption(7, "My Payments & Rent History");

        ConsoleUI.printSectionTitle("SERVICES & AGREEMENTS");
        ConsoleUI.printMenuOption(8, "Maintenance Complaints");
        ConsoleUI.printMenuOption(9, "My Rental Agreements");
        ConsoleUI.printMenuOption(10, "Room Verification, Disputes & Deposit Settlement");
        ConsoleUI.printMenuOption(11, "Move-Out Request");

        ConsoleUI.printSectionTitle("ACCOUNT");
        ConsoleUI.printMenuOption(12, "Logout");
        ConsoleUI.printFooter();
    }

    // 1. Browse Properties
    private void handleBrowseProperties() throws SQLException {
        ArrayList<PropertyListing> listings = marketplaceService.browseAllProperties();
        HashMap<String, Long> stats = marketplaceService.getMarketplaceStats();
        ConsoleUI.printSubHeader("BROWSE AVAILABLE PROPERTIES");
        ConsoleUI.printInfo("Properties: " + stats.get("totalProperties")
                + " | Total Rooms: " + stats.get("totalRooms")
                + " | Vacant Rooms: " + stats.get("vacantRooms"));
        printPropertyListings(listings, "No properties are currently registered.");
    }

    // 2. Search Properties
    private void handleSearchProperties() throws SQLException {
        ConsoleUI.printSubHeader("SEARCH & FILTER PROPERTIES");
        ArrayList<String> cities = marketplaceService.getDistinctCities();
        ArrayList<String> roomTypes = marketplaceService.getDistinctRoomTypes();
        if (!cities.isEmpty()) {
            ConsoleUI.printInfo("Available cities: " + String.join(", ", cities));
        }
        if (!roomTypes.isEmpty()) {
            ConsoleUI.printInfo("Available room/property types: " + String.join(", ", roomTypes));
        }

        String location = optionalText("Location/City/Address (Enter for any): ");
        Double minRent = readOptionalNonNegativeMoney("Minimum monthly rent (Enter for none): ");
        Double maxRent = readOptionalNonNegativeMoney("Maximum monthly rent (Enter for none): ");
        String roomType = optionalText("Room / Property type (Enter for any): ");
        boolean availableOnly = confirm("Show only properties with vacant rooms? (y/N): ");

        System.out.println("Sort by: 1) Rent Low-to-High  2) Rent High-to-Low  3) Name A-Z  4) Most Vacant Rooms");
        int sortChoice = readInt("Sort option [1]: ");
        String sortKey = switch (sortChoice) {
            case 2 -> TenantMarketplaceService.SORT_RENT_DESC;
            case 3 -> TenantMarketplaceService.SORT_NAME_ASC;
            case 4 -> TenantMarketplaceService.SORT_VACANT_DESC;
            default -> TenantMarketplaceService.SORT_RENT_ASC;
        };

        ArrayList<PropertyListing> results = marketplaceService.searchAndFilterProperties(
                location, minRent, maxRent, roomType, availableOnly, sortKey);
        printPropertyListings(results, "No properties match the selected search criteria.");
    }

    // 3. View Property Details
    private void handleViewPropertyDetails() throws SQLException {
        ConsoleUI.printSubHeader("VIEW PROPERTY DETAILS");
        int propertyId = readPropertyId("Property ID to inspect");
        PropertyListing listing = marketplaceService.getPropertyDetails(propertyId);
        Property p = listing.getProperty();

        ConsoleUI.printCardHeader(DisplayIdFormatter.formatPropertyId(p.getPropertyId())
                + " | " + p.getPropertyName() + " (" + p.getPropertyType() + ")");
        ConsoleUI.printCardField("Address", p.getAddress() + ", " + p.getCity()
                + ", " + p.getState() + " - " + p.getPincode());
        ConsoleUI.printCardField("Base Rent", String.format(Locale.ROOT, "Rs. %.2f", p.getMonthlyRent()));
        ConsoleUI.printCardField("Vacant Rooms", listing.getVacantRoomCount() + " / " + listing.getRooms().size());
        ConsoleUI.printCardField("Facilities", listing.getFacilitiesSummary());
        ConsoleUI.printCardField("Landlord", listing.getLandlordName()
                + " (" + DisplayIdFormatter.formatLandlordId(p.getLandlordId()) + ")");
        ConsoleUI.printCardField("Landlord Contact", listing.getLandlordPhone() + " | " + listing.getLandlordEmail());
        ConsoleUI.printCardFooter();

        ConsoleUI.printSectionTitle("ROOMS IN THIS PROPERTY");
        if (listing.getRooms().isEmpty()) {
            ConsoleUI.printInfo("No individual rooms registered yet.");
        } else {
            List<String[]> rows = new ArrayList<>();
            for (RoomListing r : listing.getRooms()) {
                rows.add(new String[]{
                        DisplayIdFormatter.formatRoomId(r.getRoomId()),
                        r.getRoomNumber(),
                        r.getRoomType(),
                        String.format(Locale.ROOT, "Rs. %.2f", r.getEffectiveRent()),
                        r.getRoomStatus()
                });
            }
            ConsoleUI.printTable(new String[]{"Room ID", "Room No.", "Type", "Rent", "Status"}, rows);
        }
    }

    // 4. Send Connection Request
    private void handleSendConnectionRequest() throws SQLException {
        ConsoleUI.printSubHeader("SEND CONNECTION REQUEST");
        int propertyId = readPropertyId("Property ID");
        PropertyListing listing = marketplaceService.getPropertyDetails(propertyId);
        ArrayList<RoomListing> vacantRooms = marketplaceService.extractVacantRoomsWithIterator(listing);
        if (vacantRooms.isEmpty()) {
            ConsoleUI.printWarning("No vacant rooms are available in " + listing.getPropertyName() + ".");
            return;
        }
        List<String[]> roomRows = new ArrayList<>();
        for (RoomListing r : vacantRooms) {
            roomRows.add(new String[]{
                    DisplayIdFormatter.formatRoomId(r.getRoomId()),
                    r.getRoomNumber(),
                    r.getRoomType(),
                    String.format(Locale.ROOT, "Rs. %.2f", r.getEffectiveRent()),
                    r.getRoomStatus()
            });
        }
        ConsoleUI.printTable(new String[]{"Room ID", "Room No.", "Type", "Rent", "Status"}, roomRows);
        int roomId = readRoomId("Select Vacant Room ID");
        Date preferredDate = readDateOrToday("Preferred move-in/request date (YYYY-MM-DD, Enter for today): ");
        String remarks = optionalText("Message / Remarks to landlord (optional): ");

        int requestId = marketplaceService.sendConnectionRequest(
                authenticatedTenant.getTenantId(), propertyId, roomId, preferredDate, remarks);
        ConsoleUI.printSuccess("Connection request " + DisplayIdFormatter.formatConnectionRequestId(requestId)
                + " submitted to landlord " + listing.getLandlordName() + " (Status: PENDING).");
    }

    // 5. My Connection Requests
    private void handleMyConnectionRequests() throws SQLException {
        ConsoleUI.printSubHeader("MY CONNECTION REQUESTS");
        ArrayList<ConnectionRequest> requests =
                marketplaceService.getMyConnectionRequests(authenticatedTenant.getTenantId());
        if (requests.isEmpty()) {
            ConsoleUI.printInfo("You have not submitted any connection requests yet.");
            return;
        }
        for (ConnectionRequest req : requests) {
            ConsoleUI.printCardHeader(DisplayIdFormatter.formatConnectionRequestId(req.getRequestId())
                    + " | Status: " + req.getRequestStatus() + " | Date: " + req.getRequestDate());
            ConsoleUI.printCardField("Property", req.getPropertyName()
                    + " (" + DisplayIdFormatter.formatPropertyId(req.getPropertyId()) + ")");
            ConsoleUI.printCardField("Room", req.getRoomNumber()
                    + " (" + DisplayIdFormatter.formatRoomId(req.getRoomId())
                    + ", Rs. " + String.format(Locale.ROOT, "%.2f", req.getRoomMonthlyRent()) + ")");
            if (req.getRemarks() != null && !req.getRemarks().isEmpty()) {
                ConsoleUI.printCardField("Remarks", req.getRemarks());
            }
            ConsoleUI.printCardFooter();
        }
        if (confirm("\nDo you want to cancel a PENDING request? (y/N): ")) {
            int requestId = readConnectionRequestId("Request ID to cancel");
            boolean cancelled = marketplaceService.cancelPendingRequest(
                    requestId, authenticatedTenant.getTenantId());
            if (cancelled) {
                ConsoleUI.printSuccess("Connection request "
                        + DisplayIdFormatter.formatConnectionRequestId(requestId) + " has been CANCELLED.");
            } else {
                ConsoleUI.printWarning("Could not cancel request "
                        + DisplayIdFormatter.formatConnectionRequestId(requestId) + ".");
            }
        }
    }

    // 6. My Property and Room (Tenant Profile & Residency Card)
    private void handleMyPropertyAndRoom() throws SQLException {
        TenantDashboardSummary summary =
                marketplaceService.getTenantDashboard(authenticatedTenant.getTenantId());
        Tenant tenant = summary.getTenant();
        this.authenticatedTenant = tenant;

        ConsoleUI.printCardHeader("MY PROPERTY, ROOM & PROFILE SUMMARY");
        ConsoleUI.printCardField("Tenant ID", DisplayIdFormatter.formatTenantId(tenant.getTenantId()));
        ConsoleUI.printCardField("Full Name", tenant.getFullName());
        ConsoleUI.printCardField("Email / Phone", tenant.getEmail() + " | " + tenant.getPhone());
        ConsoleUI.printCardField("Rental Status", tenant.getTenantStatus()
                + " | Connection: " + (summary.getConnectionStatus() != null ? summary.getConnectionStatus() : "-"));

        if (!summary.hasAssignedPropertyAndRoom()) {
            ConsoleUI.printCardField("Assigned Property", "None yet (submit a connection request and await landlord approval).");
        } else {
            Property p = summary.getAssignedProperty();
            Room r = summary.getAssignedRoom();
            ConsoleUI.printCardField("Property", p.getPropertyName()
                    + " (" + DisplayIdFormatter.formatPropertyId(p.getPropertyId()) + ", " + p.getPropertyType() + ")");
            ConsoleUI.printCardField("Address", p.getAddress() + ", " + p.getCity()
                    + ", " + p.getState() + " - " + p.getPincode());
            ConsoleUI.printCardField("Assigned Room", r.getRoomNumber()
                    + " (" + DisplayIdFormatter.formatRoomId(r.getRoomId()) + ", Status: " + r.getRoomStatus() + ")");
            ConsoleUI.printCardField("Landlord", summary.getLandlordName()
                    + " (" + DisplayIdFormatter.formatLandlordId(summary.getLandlordId()) + ")");
            ConsoleUI.printCardField("Landlord Contact", summary.getLandlordPhone() + " | " + summary.getLandlordEmail());
            ConsoleUI.printCardField("Monthly Rent", String.format(Locale.ROOT, "Rs. %.2f", summary.getEffectiveMonthlyRent()));
            ConsoleUI.printCardField("Security Deposit", String.format(Locale.ROOT, "Rs. %.2f", tenant.getSecurityDeposit()));
            ConsoleUI.printCardField("Move-In Date", tenant.getMoveInDate() != null ? tenant.getMoveInDate().toString() : "-");
            if (tenant.getMoveOutDate() != null) {
                ConsoleUI.printCardField("Move-Out Date", tenant.getMoveOutDate().toString());
            }
        }

        if (summary.getLatestMoveOutRequest() != null) {
            ConnectionRequest mo = summary.getLatestMoveOutRequest();
            ConsoleUI.printCardField("Move-Out Request",
                    DisplayIdFormatter.formatConnectionRequestId(mo.getRequestId())
                    + " | Status: " + mo.getRequestStatus()
                    + " | Target Date: " + mo.getRequestDate());
        }
        ConsoleUI.printCardFooter();
    }

    // 7. My Payments & Rent History
    private void handleMyPayments() throws SQLException {
        TenantDashboardSummary summary =
                marketplaceService.getTenantDashboard(authenticatedTenant.getTenantId());
        this.authenticatedTenant = summary.getTenant();

        ConsoleUI.printSubHeader("MY PAYMENTS & RENT HISTORY");
        if (summary.hasAssignedPropertyAndRoom()) {
            ConsoleUI.printInfo(String.format(Locale.ROOT, "Monthly Rent: Rs. %.2f | Security Deposit: Rs. %.2f",
                    summary.getEffectiveMonthlyRent(), authenticatedTenant.getSecurityDeposit()));
        }

        ArrayList<Payment> payments = paymentService.getPaymentsByTenant(authenticatedTenant.getTenantId());
        if (payments.isEmpty()) {
            ConsoleUI.printInfo("No payment records found for your account.");
            return;
        }

        double totalPaid = 0.0;
        double pendingTotal = 0.0;
        List<String[]> rows = new ArrayList<>();
        for (Payment p : payments) {
            if ("Paid".equalsIgnoreCase(p.getPaymentStatus())) {
                totalPaid += p.getAmount();
            } else {
                pendingTotal += p.getAmount();
            }
            rows.add(new String[]{
                    DisplayIdFormatter.formatPaymentId(p.getPaymentId()),
                    (p.getPropertyName() != null ? p.getPropertyName() : "-")
                            + " / " + (p.getRoomNumber() != null ? p.getRoomNumber() : "-"),
                    String.format(Locale.ROOT, "Rs. %.2f", p.getAmount()),
                    String.valueOf(p.getPaymentDate()),
                    p.getPaymentMonth(),
                    p.getPaymentMode(),
                    p.getPaymentStatus(),
                    p.getTransactionRef() != null ? p.getTransactionRef() : "-"
            });
        }
        ConsoleUI.printTable(
                new String[]{"Payment ID", "Property / Room", "Amount", "Date", "Month", "Mode", "Status", "Ref"},
                rows);
        ConsoleUI.printInfo(String.format(Locale.ROOT, "Summary -> Paid: Rs. %.2f | Pending/Overdue: Rs. %.2f",
                totalPaid, pendingTotal));
    }

    // 8. Maintenance Complaints
    private void handleMyComplaintsMenu() throws SQLException {
        while (!inputClosed) {
            ConsoleUI.printSubHeader("MY MAINTENANCE COMPLAINTS");
            ConsoleUI.printMenuOption(1, "Submit New Complaint");
            ConsoleUI.printMenuOption(2, "View My Complaints");
            ConsoleUI.printMenuOption(3, "Back to Tenant Dashboard");
            ConsoleUI.printFooter();

            int sub = readInt("Enter your choice: ");
            if (sub == 3 || inputClosed) {
                return;
            }
            switch (sub) {
                case 1 -> {
                    String category = readChoice("Complaint Category", MaintenanceComplaintService.ALLOWED_CATEGORIES);
                    String description = requiredText("Describe the issue (min 5 chars): ");
                    Date submissionDate = readDateOrToday("Submission date (YYYY-MM-DD, Enter for today): ");
                    int cid = complaintService.submitComplaintForTenant(
                            authenticatedTenant.getTenantId(), category, description, submissionDate);
                    ConsoleUI.printSuccess("Maintenance complaint submitted as "
                            + DisplayIdFormatter.formatComplaintId(cid) + " (Status: Pending).");
                }
                case 2 -> {
                    ArrayList<MaintenanceComplaint> list =
                            complaintService.getComplaintsForTenant(authenticatedTenant.getTenantId());
                    if (list.isEmpty()) {
                        ConsoleUI.printInfo("You have not submitted any maintenance complaints yet.");
                    } else {
                        for (MaintenanceComplaint c : list) {
                            ConsoleUI.printCardHeader(DisplayIdFormatter.formatComplaintId(c.getComplaintId())
                                    + " | " + c.getCategory() + " [" + c.getComplaintStatus() + "]");
                            ConsoleUI.printCardField("Submitted Date", String.valueOf(c.getSubmissionDate()));
                            ConsoleUI.printCardField("Property / Room", c.getPropertyName()
                                    + " (" + DisplayIdFormatter.formatPropertyId(c.getPropertyId()) + ")"
                                    + " / Room " + c.getRoomNumber()
                                    + " (" + DisplayIdFormatter.formatRoomId(c.getRoomId()) + ")");
                            ConsoleUI.printCardField("Issue", c.getDescription());
                            if (c.getResolutionNotes() != null && !c.getResolutionNotes().isEmpty()) {
                                ConsoleUI.printCardField("Resolution", c.getResolutionNotes());
                            }
                            ConsoleUI.printCardFooter();
                        }
                    }
                }
                default -> ConsoleUI.printError("Choose 1, 2, or 3.");
            }
        }
    }

    // 9. My Rental Agreements
    private void handleMyRentalAgreements() throws SQLException {
        ConsoleUI.printSubHeader("MY RENTAL AGREEMENTS");
        ArrayList<RentalAgreement> list =
                agreementService.getAgreementsForTenant(authenticatedTenant.getTenantId());
        if (list.isEmpty()) {
            ConsoleUI.printInfo("No rental agreement records found for your account.");
            return;
        }
        for (RentalAgreement a : list) {
            ConsoleUI.printCardHeader(DisplayIdFormatter.formatAgreementId(a.getAgreementId())
                    + " | Status: " + a.getAgreementStatus() + " | Term: " + a.getStartDate() + " to " + a.getEndDate());
            ConsoleUI.printCardField("Property / Room", a.getPropertyName()
                    + " (" + DisplayIdFormatter.formatPropertyId(a.getPropertyId()) + ")"
                    + " / Room " + a.getRoomNumber()
                    + " (" + DisplayIdFormatter.formatRoomId(a.getRoomId()) + ")");
            ConsoleUI.printCardField("Landlord", a.getLandlordName()
                    + " (" + DisplayIdFormatter.formatLandlordId(a.getLandlordId()) + ")");
            ConsoleUI.printCardField("Monthly Rent", String.format(Locale.ROOT, "Rs. %.2f", a.getMonthlyRent()));
            ConsoleUI.printCardField("Security Deposit", String.format(Locale.ROOT, "Rs. %.2f", a.getSecurityDeposit()));
            if (a.getTermsSummary() != null && !a.getTermsSummary().isEmpty()) {
                ConsoleUI.printCardField("Terms", a.getTermsSummary());
            }
            ConsoleUI.printCardFooter();
        }
    }

    // 10. Room Verification, Disputes & Deposit Settlement
    private void handleMyVerificationMenu() throws SQLException {
        Tenant fresh = marketplaceService.getAuthenticatedTenant(authenticatedTenant.getTenantId());
        if (fresh != null) {
            this.authenticatedTenant = fresh;
        }
        int tenantId = authenticatedTenant.getTenantId();
        int roomId = authenticatedTenant.getRoomId();

        while (!inputClosed) {
            ConsoleUI.printSubHeader("ROOM VERIFICATION, DISPUTES & DEPOSIT SETTLEMENT");
            ConsoleUI.printInfo("Assigned Room: "
                    + (roomId > 0 ? DisplayIdFormatter.formatRoomId(roomId) : "None assigned"));
            ConsoleUI.printThinSeparator();
            ConsoleUI.printMenuOption(1, "View Move-In Photos & Confirm Initial Condition");
            ConsoleUI.printMenuOption(2, "View Move-Out Photos & Damage Reports");
            ConsoleUI.printMenuOption(3, "Raise Damage Dispute");
            ConsoleUI.printMenuOption(4, "View My Disputes");
            ConsoleUI.printMenuOption(5, "View My Deposit Settlement");
            ConsoleUI.printMenuOption(6, "Back to Tenant Dashboard");
            ConsoleUI.printFooter();

            int sub = readInt("Enter your choice: ");
            if (sub == 6 || inputClosed) {
                return;
            }
            switch (sub) {
                case 1 -> {
                    requireAssignedRoom(roomId);
                    List<InspectionPhoto> photos =
                            verificationService.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_IN);
                    if (photos.isEmpty()) {
                        ConsoleUI.printInfo("No move-in inspection photos recorded for Room "
                                + DisplayIdFormatter.formatRoomId(roomId) + " yet.");
                    } else {
                        printVerificationPhotosTable(photos);
                        if (confirm("Confirm initial move-in room condition? (y/N): ")) {
                            boolean confirmed = verificationService.confirmMoveInCondition(roomId, tenantId);
                            if (confirmed) {
                                ConsoleUI.printSuccess("Move-in room condition confirmed for "
                                        + DisplayIdFormatter.formatRoomId(roomId) + ".");
                            } else {
                                ConsoleUI.printWarning("Could not confirm move-in condition for this inspection.");
                            }
                        }
                    }
                }
                case 2 -> {
                    requireAssignedRoom(roomId);
                    List<InspectionPhoto> moveOutPhotos =
                            verificationService.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_OUT);
                    ConsoleUI.printSectionTitle("MOVE-OUT PHOTOS (" + moveOutPhotos.size() + ")");
                    if (moveOutPhotos.isEmpty()) {
                        ConsoleUI.printInfo("No move-out inspection photos recorded.");
                    } else {
                        printVerificationPhotosTable(moveOutPhotos);
                    }
                    List<DamageReport> damages = getTenantRoomDamages(roomId, tenantId);
                    ConsoleUI.printSectionTitle("DAMAGE REPORTS (" + damages.size() + ")");
                    if (damages.isEmpty()) {
                        ConsoleUI.printInfo("No damage reports recorded for you on Room "
                                + DisplayIdFormatter.formatRoomId(roomId) + ".");
                    } else {
                        for (DamageReport d : damages) {
                            System.out.println("  " + d);
                        }
                    }
                }
                case 3 -> {
                    requireAssignedRoom(roomId);
                    List<DamageReport> damages = getTenantRoomDamages(roomId, tenantId);
                    if (damages.isEmpty()) {
                        ConsoleUI.printInfo("No damage reports exist for you on Room "
                                + DisplayIdFormatter.formatRoomId(roomId) + " to dispute.");
                        break;
                    }
                    for (DamageReport d : damages) {
                        System.out.println("  " + d);
                    }
                    int damageId = readDamageReportId("Damage Report ID to dispute");
                    boolean ownsDamage = damages.stream().anyMatch(d -> d.getDamageId() == damageId);
                    if (!ownsDamage) {
                        ConsoleUI.printError("Damage Report "
                                + DisplayIdFormatter.formatDamageReportId(damageId)
                                + " is not applicable to your tenancy.");
                        break;
                    }
                    String reason = requiredText("Dispute reason (min 5 chars): ");
                    double proposedCost = readNonNegativeMoney("Proposed fair repair cost: ");
                    String dateStr = readDateOrToday("Dispute date (YYYY-MM-DD, Enter for today): ").toString();
                    TenantDispute dispute = verificationService.raiseDispute(
                            roomId, tenantId, damageId, reason, proposedCost, dateStr);
                    ConsoleUI.printSuccess("Dispute raised: " + dispute);
                }
                case 4 -> {
                    requireAssignedRoom(roomId);
                    List<TenantDispute> disputes = verificationService.getDisputesByRoom(roomId);
                    int shown = 0;
                    for (TenantDispute td : disputes) {
                        if (td.getTenantId() == tenantId) {
                            System.out.println("  " + td);
                            shown++;
                        }
                    }
                    if (shown == 0) {
                        ConsoleUI.printInfo("You have no disputes recorded for Room "
                                + DisplayIdFormatter.formatRoomId(roomId) + ".");
                    }
                }
                case 5 -> {
                    List<DepositSettlement> settlements =
                            verificationService.getSettlementsByTenantOrRoom(tenantId, 0);
                    if (settlements.isEmpty()) {
                        ConsoleUI.printInfo("No deposit settlement record has been generated for your account yet.");
                    } else {
                        for (DepositSettlement s : settlements) {
                            System.out.println();
                            System.out.println(verificationService.formatSettlementSummary(s));
                        }
                    }
                }
                default -> ConsoleUI.printError("Choose a number from 1 to 6.");
            }
        }
    }

    private void printVerificationPhotosTable(List<InspectionPhoto> photos) {
        List<String[]> rows = new ArrayList<>();
        for (InspectionPhoto p : photos) {
            rows.add(new String[]{
                    DisplayIdFormatter.formatPhotoId(p.getPhotoId()),
                    DisplayIdFormatter.formatInspectionId(p.getInspectionId()),
                    String.valueOf(p.getCapturedDate()),
                    p.getCaption() != null ? p.getCaption() : "-",
                    p.getStoredFilePath()
            });
        }
        ConsoleUI.printTable(new String[]{"Photo ID", "Inspection", "Date", "Caption", "Stored Path"}, rows);
    }

    private void requireAssignedRoom(int roomId) {
        if (roomId <= 0) {
            throw new IllegalStateException("You must have an assigned room to use this verification option.");
        }
    }

    private List<DamageReport> getTenantRoomDamages(int roomId, int tenantId) {
        List<DamageReport> all = verificationService.getDamageReportsByRoom(roomId);
        List<DamageReport> filtered = new ArrayList<>();
        for (DamageReport d : all) {
            if (d.getTenantId() == 0 || d.getTenantId() == tenantId) {
                filtered.add(d);
            }
        }
        return filtered;
    }

    // 11. Move-out Request
    private void handleMoveOutRequest() throws SQLException {
        ConsoleUI.printSubHeader("MOVE-OUT REQUEST");
        ArrayList<ConnectionRequest> history =
                marketplaceService.getMyMoveOutRequests(authenticatedTenant.getTenantId());
        if (!history.isEmpty()) {
            ConsoleUI.printSectionTitle("EXISTING MOVE-OUT REQUESTS");
            for (ConnectionRequest req : history) {
                ConsoleUI.printCardHeader(DisplayIdFormatter.formatConnectionRequestId(req.getRequestId())
                        + " | Status: " + req.getRequestStatus());
                ConsoleUI.printCardField("Requested Date", String.valueOf(req.getRequestDate()));
                ConsoleUI.printCardField("Remarks", req.getRemarks() != null ? req.getRemarks() : "-");
                ConsoleUI.printCardFooter();
            }
        } else {
            ConsoleUI.printInfo("No move-out requests submitted yet.");
        }

        if (confirm("Submit a new move-out request? (y/N): ")) {
            Date moveOutDate = readDateOrToday("Preferred move-out date (YYYY-MM-DD, Enter for today): ");
            String reason = optionalText("Reason / Remarks (optional): ");
            int requestId = marketplaceService.submitMoveOutRequest(
                    authenticatedTenant.getTenantId(), moveOutDate, reason);
            ConsoleUI.printSuccess("Move-out request "
                    + DisplayIdFormatter.formatConnectionRequestId(requestId)
                    + " submitted (Status: " + TenantMarketplaceDAO.MOVE_OUT_PENDING + ").");
        }
    }

    private void printPropertyListings(ArrayList<PropertyListing> listings, String emptyMessage) {
        if (listings.isEmpty()) {
            ConsoleUI.printInfo(emptyMessage);
            return;
        }
        for (PropertyListing listing : listings) {
            Property p = listing.getProperty();
            ConsoleUI.printCardHeader(DisplayIdFormatter.formatPropertyId(p.getPropertyId())
                    + " | " + p.getPropertyName() + " (" + p.getPropertyType() + ")");
            ConsoleUI.printCardField("City / State", p.getCity() + ", " + p.getState() + " (PIN " + p.getPincode() + ")");
            ConsoleUI.printCardField("Address", p.getAddress());
            ConsoleUI.printCardField("Rent Range", String.format(Locale.ROOT, "Rs. %.2f - Rs. %.2f",
                    listing.getMinEffectiveRent(), listing.getMaxEffectiveRent()));
            ConsoleUI.printCardField("Vacant Rooms", listing.getVacantRoomCount() + " / " + listing.getRooms().size());
            ConsoleUI.printCardField("Facilities", listing.getFacilitiesSummary());
            ArrayList<RoomListing> vacant = marketplaceService.extractVacantRoomsWithIterator(listing);
            if (!vacant.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < vacant.size(); i++) {
                    RoomListing r = vacant.get(i);
                    if (i > 0) sb.append(", ");
                    sb.append(DisplayIdFormatter.formatRoomId(r.getRoomId())).append(" ")
                      .append(r.getRoomNumber()).append(" [").append(r.getRoomType())
                      .append(", Rs.").append(String.format(Locale.ROOT, "%.0f", r.getEffectiveRent())).append("]");
                }
                ConsoleUI.printCardField("Vacant List", sb.toString());
            }
            ConsoleUI.printCardFooter();
        }
    }

    private String readLine(String prompt) {
        if (inputClosed) return null;
        System.out.print(prompt);
        if (!scanner.hasNextLine()) {
            inputClosed = true;
            return null;
        }
        return scanner.nextLine();
    }

    private int readInt(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null) return -1;
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException e) {
                System.out.println("Enter a valid whole number.");
            }
        }
        return -1;
    }

    private int readFormattedId(String label, String prefix) {
        while (!inputClosed) {
            String text = readLine(label + " (e.g. " + prefix + "-001 or numeric): ");
            if (text == null) return -1;
            try {
                return DisplayIdFormatter.parsePositiveId(text, prefix);
            } catch (IllegalArgumentException e) {
                ConsoleUI.printError(e.getMessage());
            }
        }
        return -1;
    }

    private int readPropertyId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_PROPERTY);
    }

    private int readRoomId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_ROOM);
    }

    private int readConnectionRequestId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_CONNECTION_REQUEST);
    }

    private int readDamageReportId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_DAMAGE_REPORT);
    }

    private Double readOptionalNonNegativeMoney(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null || text.trim().isEmpty()) return null;
            try {
                double val = Double.parseDouble(text.trim());
                if (Double.isFinite(val) && val >= 0) return val;
            } catch (NumberFormatException ignored) {
            }
            System.out.println("Enter a valid non-negative amount or press Enter to skip.");
        }
        return null;
    }

    private double readNonNegativeMoney(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null) return 0.0;
            try {
                double val = Double.parseDouble(text.trim());
                if (Double.isFinite(val) && val >= 0 && val <= 99999999.99) return val;
            } catch (NumberFormatException ignored) {
            }
            System.out.println("Enter a valid non-negative amount up to 99999999.99.");
        }
        return 0.0;
    }

    private String readChoice(String label, String[] choices) {
        while (!inputClosed) {
            System.out.println(label + ": " + String.join(", ", choices));
            String value = requiredText("Choose a value: ");
            if (inputClosed) {
                throw new IllegalArgumentException("Input ended before a selection was made.");
            }
            for (String choice : choices) {
                if (choice.equalsIgnoreCase(value.trim())) {
                    return choice;
                }
            }
            System.out.println("Select one of the listed values.");
        }
        throw new IllegalArgumentException("Input ended before a selection was made.");
    }

    private Date readDateOrToday(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null || text.trim().isEmpty()) {
                return Date.valueOf(LocalDate.now());
            }
            try {
                return Date.valueOf(LocalDate.parse(text.trim()));
            } catch (DateTimeParseException e) {
                System.out.println("Enter a real date in YYYY-MM-DD format.");
            }
        }
        return Date.valueOf(LocalDate.now());
    }

    private String requiredText(String prompt) {
        while (!inputClosed) {
            String val = readLine(prompt);
            if (val == null) return "";
            if (!val.trim().isEmpty()) return val.trim();
            System.out.println("This field is required.");
        }
        return "";
    }

    private String optionalText(String prompt) {
        String val = readLine(prompt);
        return (val == null || val.trim().isEmpty()) ? null : val.trim();
    }

    private boolean confirm(String prompt) {
        String ans = readLine(prompt);
        return ans != null && ("y".equalsIgnoreCase(ans.trim()) || "yes".equalsIgnoreCase(ans.trim()));
    }

    private void pause() {
        if (!inputClosed) {
            readLine("Press Enter to continue...");
        }
    }
}
