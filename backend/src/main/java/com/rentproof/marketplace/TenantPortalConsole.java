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
            System.out.println("\n========================================");
            System.out.println("           TENANT PORTAL");
            System.out.println("========================================");
            System.out.println();
            System.out.println("1. Login");
            System.out.println("2. Register");
            System.out.println("3. Back to Main Menu");
            System.out.println();
            System.out.println("========================================");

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
                    System.out.println("Invalid option. Please choose 1, 2, or 3.");
                    pause();
                }
            }
        }
    }

    private Tenant handleTenantLogin() {
        try {
            System.out.println("\n--- TENANT LOGIN ---");
            String email = requiredText("Registered Email: ");
            String phone = requiredText("Registered 10-digit Phone: ");
            Tenant tenant = marketplaceService.authenticateTenant(email, phone);
            if (tenant == null) {
                System.out.println("Tenant login failed. Verify your registered email and phone number.");
                pause();
                return null;
            }
            return tenant;
        } catch (IllegalArgumentException e) {
            System.out.println("Invalid input: " + e.getMessage());
            pause();
        } catch (SQLException e) {
            System.out.println("Database error during tenant authentication: " + e.getMessage());
            pause();
        }
        return null;
    }

    private void handleTenantRegistration() {
        try {
            System.out.println("\n--- TENANT REGISTRATION ---");
            String fullName = requiredText("Full Name (min 3 chars): ");
            String email = requiredText("Email: ");
            String phone = requiredText("Phone (10-digit mobile): ");
            String emergency = optionalText("Emergency Contact (10-digit mobile, optional): ");
            String address = optionalText("Permanent Address (optional): ");
            String idProof = optionalText("ID Proof Number (Aadhaar/PAN, optional): ");

            Tenant created = marketplaceService.registerTenant(
                    fullName, email, phone, emergency, address, idProof);
            System.out.println("Registration successful! Tenant ID #" + created.getTenantId()
                    + " created for " + created.getFullName() + ".");
            System.out.println("You can now select Option 1 (Login) using your email and 10-digit phone.");
        } catch (IllegalArgumentException e) {
            System.out.println("Registration failed: " + e.getMessage());
        } catch (SQLException e) {
            System.out.println("Database error during tenant registration: " + e.getMessage());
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
                System.out.println("Authenticated tenant #" + authenticatedTenantId + " not found.");
                return;
            }
            this.authenticatedTenant = tenant;
            System.out.println("Welcome to RentProof Tenant Dashboard, " + tenant.getFullName() + "!");
        } catch (IllegalArgumentException | SQLException e) {
            System.out.println("Unable to open tenant session: " + e.getMessage());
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
                        System.out.println("Logged out " + authenticatedTenant.getFullName() + ".");
                        authenticatedTenant = null;
                        pause();
                        return;
                    }
                    default -> System.out.println("Choose a number from 1 to 12.");
                }
            } catch (IllegalArgumentException | DateTimeParseException e) {
                System.out.println("Invalid input: " + e.getMessage());
            } catch (IllegalStateException e) {
                System.out.println("Action blocked: " + e.getMessage());
            } catch (SQLException e) {
                System.out.println("Database operation failed: " + e.getMessage());
            }
            if (authenticatedTenant != null) {
                pause();
            }
        }
    }

    private void printMenuHeader() {
        System.out.println("\n========================================");
        System.out.println("           TENANT DASHBOARD");
        System.out.println("========================================");
        System.out.println("Tenant: " + authenticatedTenant.getFullName()
                + " (#" + authenticatedTenant.getTenantId() + " | "
                + authenticatedTenant.getTenantStatus() + ")");
        System.out.println("----------------------------------------");
        System.out.println("1. Browse Properties");
        System.out.println("2. Search Properties");
        System.out.println("3. View Property Details");
        System.out.println("4. Send Connection Request");
        System.out.println("5. My Connection Requests");
        System.out.println("6. My Property & Room");
        System.out.println("7. My Payments & Rent History");
        System.out.println("8. Maintenance Complaints");
        System.out.println("9. My Rental Agreements");
        System.out.println("10. Room Verification, Disputes & Deposit Settlement");
        System.out.println("11. Move-Out Request");
        System.out.println("12. Logout");
        System.out.println("========================================");
    }

    // 1. Browse Properties
    private void handleBrowseProperties() throws SQLException {
        ArrayList<PropertyListing> listings = marketplaceService.browseAllProperties();
        HashMap<String, Long> stats = marketplaceService.getMarketplaceStats();
        System.out.println("\n--- BROWSE AVAILABLE PROPERTIES ---");
        System.out.println("Properties: " + stats.get("totalProperties")
                + " | Total Rooms: " + stats.get("totalRooms")
                + " | Vacant Rooms: " + stats.get("vacantRooms"));
        printPropertyListings(listings, "No properties are currently registered.");
    }

    // 2. Search Properties
    private void handleSearchProperties() throws SQLException {
        System.out.println("\n--- SEARCH & FILTER PROPERTIES ---");
        ArrayList<String> cities = marketplaceService.getDistinctCities();
        ArrayList<String> roomTypes = marketplaceService.getDistinctRoomTypes();
        if (!cities.isEmpty()) {
            System.out.println("Available cities: " + String.join(", ", cities));
        }
        if (!roomTypes.isEmpty()) {
            System.out.println("Available room/property types: " + String.join(", ", roomTypes));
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
        int propertyId = readPositiveInt("Enter Property ID to inspect: ");
        PropertyListing listing = marketplaceService.getPropertyDetails(propertyId);
        Property p = listing.getProperty();

        System.out.println("\n========================================");
        System.out.println("Property #" + p.getPropertyId() + ": " + p.getPropertyName()
                + " (" + p.getPropertyType() + ")");
        System.out.println("========================================");
        System.out.println("Address    : " + p.getAddress() + ", " + p.getCity()
                + ", " + p.getState() + " - " + p.getPincode());
        System.out.printf(Locale.ROOT, "Base Rent  : Rs. %.2f | Vacant Rooms: %d / %d%n",
                p.getMonthlyRent(), listing.getVacantRoomCount(), listing.getRooms().size());
        System.out.println("Facilities : " + listing.getFacilitiesSummary());
        System.out.println("Landlord   : " + listing.getLandlordName()
                + " | Phone: " + listing.getLandlordPhone()
                + " | Email: " + listing.getLandlordEmail());
        System.out.println("\nRooms:");
        if (listing.getRooms().isEmpty()) {
            System.out.println("  No individual rooms registered yet.");
        } else {
            for (RoomListing r : listing.getRooms()) {
                System.out.printf(Locale.ROOT,
                        "  Room #%d | Number: %s | Type: %s | Rent: Rs. %.2f | Status: %s%n",
                        r.getRoomId(), r.getRoomNumber(), r.getRoomType(),
                        r.getEffectiveRent(), r.getRoomStatus());
            }
        }
    }

    // 4. Send Connection Request
    private void handleSendConnectionRequest() throws SQLException {
        System.out.println("\n--- SEND CONNECTION REQUEST ---");
        int propertyId = readPositiveInt("Enter Property ID: ");
        PropertyListing listing = marketplaceService.getPropertyDetails(propertyId);
        ArrayList<RoomListing> vacantRooms = marketplaceService.extractVacantRoomsWithIterator(listing);
        if (vacantRooms.isEmpty()) {
            System.out.println("No vacant rooms are available in " + listing.getPropertyName() + ".");
            return;
        }
        System.out.println("Vacant rooms in " + listing.getPropertyName() + ":");
        for (RoomListing r : vacantRooms) {
            System.out.printf(Locale.ROOT, "  Room #%d | %s (%s) | Rent: Rs. %.2f%n",
                    r.getRoomId(), r.getRoomNumber(), r.getRoomType(), r.getEffectiveRent());
        }
        int roomId = readPositiveInt("Select Vacant Room ID: ");
        Date preferredDate = readDateOrToday("Preferred move-in/request date (YYYY-MM-DD, Enter for today): ");
        String remarks = optionalText("Message / Remarks to landlord (optional): ");

        int requestId = marketplaceService.sendConnectionRequest(
                authenticatedTenant.getTenantId(), propertyId, roomId, preferredDate, remarks);
        System.out.println("Connection request #" + requestId + " submitted to landlord "
                + listing.getLandlordName() + " (Status: PENDING).");
    }

    // 5. My Connection Requests
    private void handleMyConnectionRequests() throws SQLException {
        System.out.println("\n--- MY CONNECTION REQUESTS ---");
        ArrayList<ConnectionRequest> requests =
                marketplaceService.getMyConnectionRequests(authenticatedTenant.getTenantId());
        if (requests.isEmpty()) {
            System.out.println("You have not submitted any connection requests yet.");
            return;
        }
        for (ConnectionRequest req : requests) {
            System.out.printf(Locale.ROOT,
                    "Request #%d | Status: %s | Property: %s (#%d) | Room: %s (#%d, Rent Rs. %.2f) | Date: %s%n",
                    req.getRequestId(), req.getRequestStatus(),
                    req.getPropertyName(), req.getPropertyId(),
                    req.getRoomNumber(), req.getRoomId(), req.getRoomMonthlyRent(),
                    req.getRequestDate());
            if (req.getRemarks() != null && !req.getRemarks().isEmpty()) {
                System.out.println("  Remarks: " + req.getRemarks());
            }
        }
        if (confirm("\nDo you want to cancel a PENDING request? (y/N): ")) {
            int requestId = readPositiveInt("Enter Request ID to cancel: ");
            boolean cancelled = marketplaceService.cancelPendingRequest(
                    requestId, authenticatedTenant.getTenantId());
            System.out.println(cancelled
                    ? "Connection request #" + requestId + " has been CANCELLED."
                    : "Could not cancel request #" + requestId + ".");
        }
    }

    // 6. My Property and Room (Tenant Dashboard)
    private void handleMyPropertyAndRoom() throws SQLException {
        TenantDashboardSummary summary =
                marketplaceService.getTenantDashboard(authenticatedTenant.getTenantId());
        Tenant tenant = summary.getTenant();
        this.authenticatedTenant = tenant;

        System.out.println("\n========================================");
        System.out.println("          MY TENANT DASHBOARD           ");
        System.out.println("========================================");
        System.out.println("Tenant           : " + tenant.getFullName() + " (#" + tenant.getTenantId() + ")");
        System.out.println("Rental Status    : " + tenant.getTenantStatus()
                + " | Connection: " + (summary.getConnectionStatus() != null ? summary.getConnectionStatus() : "-"));

        if (!summary.hasAssignedPropertyAndRoom()) {
            System.out.println("Assigned Property: None yet (submit a connection request and await landlord approval).");
        } else {
            Property p = summary.getAssignedProperty();
            Room r = summary.getAssignedRoom();
            System.out.println("Property         : " + p.getPropertyName() + " (#" + p.getPropertyId() + ", "
                    + p.getPropertyType() + ")");
            System.out.println("Property Address : " + p.getAddress() + ", " + p.getCity()
                    + ", " + p.getState() + " - " + p.getPincode());
            System.out.println("Assigned Room    : " + r.getRoomNumber() + " (#" + r.getRoomId()
                    + ", Room Status: " + r.getRoomStatus() + ")");
            System.out.println("Landlord         : " + summary.getLandlordName()
                    + " | Phone: " + summary.getLandlordPhone()
                    + " | Email: " + summary.getLandlordEmail());
            System.out.printf(Locale.ROOT, "Monthly Rent     : Rs. %.2f | Security Deposit: Rs. %.2f%n",
                    summary.getEffectiveMonthlyRent(), tenant.getSecurityDeposit());
            System.out.println("Move-In Date     : " + (tenant.getMoveInDate() != null ? tenant.getMoveInDate() : "-"));
            if (tenant.getMoveOutDate() != null) {
                System.out.println("Move-Out Date    : " + tenant.getMoveOutDate());
            }
        }

        if (summary.getLatestMoveOutRequest() != null) {
            ConnectionRequest mo = summary.getLatestMoveOutRequest();
            System.out.println("Move-Out Request : #" + mo.getRequestId()
                    + " | Status: " + mo.getRequestStatus()
                    + " | Target Date: " + mo.getRequestDate());
        }
    }

    // 7. My Payments & Rent History
    private void handleMyPayments() throws SQLException {
        TenantDashboardSummary summary =
                marketplaceService.getTenantDashboard(authenticatedTenant.getTenantId());
        this.authenticatedTenant = summary.getTenant();

        System.out.println("\n--- MY PAYMENTS & RENT HISTORY ---");
        if (summary.hasAssignedPropertyAndRoom()) {
            System.out.printf(Locale.ROOT, "Monthly Rent: Rs. %.2f | Security Deposit: Rs. %.2f%n",
                    summary.getEffectiveMonthlyRent(), authenticatedTenant.getSecurityDeposit());
        }

        ArrayList<Payment> payments = paymentService.getPaymentsByTenant(authenticatedTenant.getTenantId());
        if (payments.isEmpty()) {
            System.out.println("No payment records found for your account.");
            return;
        }

        double totalPaid = 0.0;
        double pendingTotal = 0.0;
        for (Payment p : payments) {
            if ("Paid".equalsIgnoreCase(p.getPaymentStatus())) {
                totalPaid += p.getAmount();
            } else {
                pendingTotal += p.getAmount();
            }
            System.out.printf(Locale.ROOT,
                    "#%d | %s | Room %s | Rs. %.2f | Date: %s | Month: %s | Mode: %s | Status: %s | Ref: %s%n",
                    p.getPaymentId(),
                    p.getPropertyName() != null ? p.getPropertyName() : "-",
                    p.getRoomNumber() != null ? p.getRoomNumber() : "-",
                    p.getAmount(),
                    p.getPaymentDate(),
                    p.getPaymentMonth(),
                    p.getPaymentMode(),
                    p.getPaymentStatus(),
                    p.getTransactionRef() != null ? p.getTransactionRef() : "-");
            if (p.getRemarks() != null && !p.getRemarks().isEmpty()) {
                System.out.println("  Remarks: " + p.getRemarks());
            }
        }
        System.out.printf(Locale.ROOT, "Summary -> Paid: Rs. %.2f | Pending/Overdue Records: Rs. %.2f%n",
                totalPaid, pendingTotal);
    }

    // 8. Maintenance Complaints
    private void handleMyComplaintsMenu() throws SQLException {
        while (!inputClosed) {
            System.out.println("\n--- MY MAINTENANCE COMPLAINTS ---");
            System.out.println("1. Submit New Complaint");
            System.out.println("2. View My Complaints");
            System.out.println("3. Back to Tenant Dashboard");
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
                    System.out.println("Maintenance complaint #" + cid + " submitted (Status: Pending).");
                }
                case 2 -> {
                    ArrayList<MaintenanceComplaint> list =
                            complaintService.getComplaintsForTenant(authenticatedTenant.getTenantId());
                    if (list.isEmpty()) {
                        System.out.println("You have not submitted any maintenance complaints yet.");
                    } else {
                        for (MaintenanceComplaint c : list) {
                            System.out.printf("#%d | %s | %s | Date: %s | Property: %s (Room %s)%n",
                                    c.getComplaintId(), c.getComplaintStatus(), c.getCategory(),
                                    c.getSubmissionDate(), c.getPropertyName(), c.getRoomNumber());
                            System.out.println("  Issue: " + c.getDescription());
                            if (c.getResolutionNotes() != null && !c.getResolutionNotes().isEmpty()) {
                                System.out.println("  Resolution: " + c.getResolutionNotes());
                            }
                        }
                    }
                }
                default -> System.out.println("Choose 1, 2, or 3.");
            }
        }
    }

    // 9. My Rental Agreements
    private void handleMyRentalAgreements() throws SQLException {
        System.out.println("\n--- MY RENTAL AGREEMENTS ---");
        ArrayList<RentalAgreement> list =
                agreementService.getAgreementsForTenant(authenticatedTenant.getTenantId());
        if (list.isEmpty()) {
            System.out.println("No rental agreement records found for your account.");
            return;
        }
        for (RentalAgreement a : list) {
            System.out.printf("#%d | Status: %s | %s to %s%n",
                    a.getAgreementId(), a.getAgreementStatus(), a.getStartDate(), a.getEndDate());
            System.out.printf(Locale.ROOT, "  Property: %s | Room: %s | Landlord: %s | Rent: Rs. %.2f | Deposit: Rs. %.2f%n",
                    a.getPropertyName(), a.getRoomNumber(), a.getLandlordName(),
                    a.getMonthlyRent(), a.getSecurityDeposit());
            if (a.getTermsSummary() != null && !a.getTermsSummary().isEmpty()) {
                System.out.println("  Terms: " + a.getTermsSummary());
            }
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
            System.out.println("\n--- ROOM VERIFICATION, DISPUTES & DEPOSIT SETTLEMENT ---");
            System.out.println("Assigned Room: " + (roomId > 0 ? "Room #" + roomId : "None assigned"));
            System.out.println("1. View Move-In Photos & Confirm Initial Condition");
            System.out.println("2. View Move-Out Photos & Damage Reports");
            System.out.println("3. Raise Damage Dispute");
            System.out.println("4. View My Disputes");
            System.out.println("5. View My Deposit Settlement");
            System.out.println("6. Back to Tenant Dashboard");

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
                        System.out.println("No move-in inspection photos recorded for Room #" + roomId + " yet.");
                    } else {
                        for (int i = 0; i < photos.size(); i++) {
                            InspectionPhoto p = photos.get(i);
                            System.out.printf("  %d. [Photo #%d] %s | Date: %s | Caption: %s | Path: %s%n",
                                    i + 1, p.getPhotoId(), p.getFileName(), p.getCapturedDate(),
                                    p.getCaption() != null ? p.getCaption() : "-", p.getStoredFilePath());
                        }
                        if (confirm("Confirm initial move-in room condition? (y/N): ")) {
                            boolean confirmed = verificationService.confirmMoveInCondition(roomId, tenantId);
                            System.out.println(confirmed
                                    ? "Move-in room condition confirmed."
                                    : "Could not confirm move-in condition for this inspection.");
                        }
                    }
                }
                case 2 -> {
                    requireAssignedRoom(roomId);
                    List<InspectionPhoto> moveOutPhotos =
                            verificationService.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_OUT);
                    System.out.println("Move-Out Photos (" + moveOutPhotos.size() + "):");
                    for (int i = 0; i < moveOutPhotos.size(); i++) {
                        InspectionPhoto p = moveOutPhotos.get(i);
                        System.out.printf("  %d. [Photo #%d] %s | Date: %s | Caption: %s | Path: %s%n",
                                i + 1, p.getPhotoId(), p.getFileName(), p.getCapturedDate(),
                                p.getCaption() != null ? p.getCaption() : "-", p.getStoredFilePath());
                    }
                    List<DamageReport> damages = getTenantRoomDamages(roomId, tenantId);
                    System.out.println("\nDamage Reports (" + damages.size() + "):");
                    if (damages.isEmpty()) {
                        System.out.println("  No damage reports recorded for you on Room #" + roomId + ".");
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
                        System.out.println("No damage reports exist for you on Room #" + roomId + " to dispute.");
                        break;
                    }
                    for (DamageReport d : damages) {
                        System.out.println("  " + d);
                    }
                    int damageId = readPositiveInt("Damage Report ID to dispute: ");
                    boolean ownsDamage = damages.stream().anyMatch(d -> d.getDamageId() == damageId);
                    if (!ownsDamage) {
                        System.out.println("Damage Report #" + damageId + " is not applicable to your tenancy.");
                        break;
                    }
                    String reason = requiredText("Dispute reason (min 5 chars): ");
                    double proposedCost = readNonNegativeMoney("Proposed fair repair cost: ");
                    String dateStr = readDateOrToday("Dispute date (YYYY-MM-DD, Enter for today): ").toString();
                    TenantDispute dispute = verificationService.raiseDispute(
                            roomId, tenantId, damageId, reason, proposedCost, dateStr);
                    System.out.println("Dispute raised: " + dispute);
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
                        System.out.println("You have no disputes recorded for Room #" + roomId + ".");
                    }
                }
                case 5 -> {
                    List<DepositSettlement> settlements =
                            verificationService.getSettlementsByTenantOrRoom(tenantId, 0);
                    if (settlements.isEmpty()) {
                        System.out.println("No deposit settlement record has been generated for your account yet.");
                    } else {
                        for (DepositSettlement s : settlements) {
                            System.out.println(verificationService.formatSettlementSummary(s));
                        }
                    }
                }
                default -> System.out.println("Choose a number from 1 to 6.");
            }
        }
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
        System.out.println("\n--- MOVE-OUT REQUEST ---");
        ArrayList<ConnectionRequest> history =
                marketplaceService.getMyMoveOutRequests(authenticatedTenant.getTenantId());
        if (!history.isEmpty()) {
            System.out.println("Existing move-out requests:");
            for (ConnectionRequest req : history) {
                System.out.printf("  Move-out Request #%d | Status: %s | Requested Date: %s | Remarks: %s%n",
                        req.getRequestId(), req.getRequestStatus(), req.getRequestDate(),
                        req.getRemarks() != null ? req.getRemarks() : "-");
            }
        } else {
            System.out.println("No move-out requests submitted yet.");
        }

        if (confirm("Submit a new move-out request? (y/N): ")) {
            Date moveOutDate = readDateOrToday("Preferred move-out date (YYYY-MM-DD, Enter for today): ");
            String reason = optionalText("Reason / Remarks (optional): ");
            int requestId = marketplaceService.submitMoveOutRequest(
                    authenticatedTenant.getTenantId(), moveOutDate, reason);
            System.out.println("Move-out request #" + requestId + " submitted (Status: "
                    + TenantMarketplaceDAO.MOVE_OUT_PENDING + ").");
        }
    }

    private void printPropertyListings(ArrayList<PropertyListing> listings, String emptyMessage) {
        if (listings.isEmpty()) {
            System.out.println(emptyMessage);
            return;
        }
        for (PropertyListing listing : listings) {
            Property p = listing.getProperty();
            System.out.printf(Locale.ROOT,
                    "#%d | %s (%s) | %s, %s | Rent: Rs. %.2f - %.2f | Vacant Rooms: %d/%d%n",
                    p.getPropertyId(), p.getPropertyName(), p.getPropertyType(),
                    p.getCity(), p.getState(),
                    listing.getMinEffectiveRent(), listing.getMaxEffectiveRent(),
                    listing.getVacantRoomCount(), listing.getRooms().size());
            System.out.println("  Address   : " + p.getAddress() + " (PIN " + p.getPincode() + ")");
            System.out.println("  Facilities: " + listing.getFacilitiesSummary());
            ArrayList<RoomListing> vacant = marketplaceService.extractVacantRoomsWithIterator(listing);
            if (!vacant.isEmpty()) {
                StringBuilder sb = new StringBuilder("  Vacant    : ");
                for (int i = 0; i < vacant.size(); i++) {
                    RoomListing r = vacant.get(i);
                    if (i > 0) sb.append(", ");
                    sb.append("#").append(r.getRoomId()).append(" ")
                      .append(r.getRoomNumber()).append(" [").append(r.getRoomType())
                      .append(", Rs.").append(String.format(Locale.ROOT, "%.0f", r.getEffectiveRent())).append("]");
                }
                System.out.println(sb);
            }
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

    private int readPositiveInt(String prompt) {
        while (!inputClosed) {
            int val = readInt(prompt);
            if (inputClosed || val > 0) return val;
            System.out.println("Enter a number greater than zero.");
        }
        return -1;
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
