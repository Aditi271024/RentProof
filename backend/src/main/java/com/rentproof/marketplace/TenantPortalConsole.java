package com.rentproof.marketplace;

import com.rentproof.connection.ConnectionRequest;
import com.rentproof.database.DatabaseInitializer;
import com.rentproof.property.Property;
import com.rentproof.property.Room;
import com.rentproof.tenant.Tenant;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Scanner;

/**
 * TenantPortalConsole provides the interactive console menu for Shweta's
 * Tenant Marketplace and Tenant Dashboard module.
 *
 * Menu structure:
 * 1. Browse Properties
 * 2. Search Properties
 * 3. View Property Details
 * 4. Send Connection Request
 * 5. My Connection Requests
 * 6. My Property and Room
 * 7. Move-out Request
 * 8. Logout
 */
public class TenantPortalConsole {

    private final TenantMarketplaceService marketplaceService;
    private final Scanner scanner;
    private Tenant authenticatedTenant;
    private boolean inputClosed;

    public TenantPortalConsole(Scanner scanner) {
        this(new TenantMarketplaceService(), scanner);
    }

    public TenantPortalConsole(TenantMarketplaceService marketplaceService, Scanner scanner) {
        this.marketplaceService = marketplaceService;
        this.scanner = scanner;
    }

    /**
     * Standalone entry point for independent testing of the Tenant Marketplace & Dashboard.
     */
    public static void main(String[] args) {
        try {
            DatabaseInitializer.initializeDatabase();
        } catch (SQLException e) {
            System.out.println("[WARNING] Database initialization notice: " + e.getMessage());
        }

        try (Scanner localScanner = new Scanner(System.in)) {
            TenantPortalConsole portal = new TenantPortalConsole(localScanner);
            portal.runInteractiveLoginAndMenu();
        }
    }

    /**
     * Prompts the tenant to authenticate via email + phone (resolving tenant_id dynamically
     * from Aditi's database schema) and opens the Tenant Portal menu.
     */
    public void runInteractiveLoginAndMenu() {
        while (!inputClosed) {
            System.out.println("\n========================================");
            System.out.println("     RENTPROOF - TENANT PORTAL LOGIN    ");
            System.out.println("========================================");
            System.out.println("  1. Sign In to Tenant Portal");
            System.out.println("  2. Back");
            System.out.println("========================================");

            int choice = readInt("Select an option: ");
            if (choice == 2 || inputClosed) {
                return;
            }
            if (choice != 1) {
                System.out.println("Choose 1 or 2.");
                continue;
            }

            try {
                String email = requiredText("Tenant Email: ");
                String phone = requiredText("Registered 10-digit Phone: ");
                Tenant tenant = marketplaceService.authenticateTenant(email, phone);
                if (tenant == null) {
                    System.out.println("Tenant login failed. Verify your registered email and phone number.");
                    pause();
                    continue;
                }
                launchForTenant(tenant.getTenantId());
                if (authenticatedTenant == null) {
                    return;
                }
            } catch (IllegalArgumentException e) {
                System.out.println("Invalid input: " + e.getMessage());
                pause();
            } catch (SQLException e) {
                System.out.println("Database error during tenant authentication: " + e.getMessage());
                pause();
            }
        }
    }

    /**
     * Launches the 8-option Tenant Menu directly for a tenant_id provided by
     * an external authentication flow (never hardcoded).
     */
    public void launchForTenant(int authenticatedTenantId) {
        try {
            Tenant tenant = marketplaceService.getAuthenticatedTenant(authenticatedTenantId);
            if (tenant == null) {
                System.out.println("Authenticated tenant #" + authenticatedTenantId + " not found.");
                return;
            }
            this.authenticatedTenant = tenant;
            System.out.println("Welcome to RentProof Tenant Portal, " + tenant.getFullName() + "!");
        } catch (IllegalArgumentException | SQLException e) {
            System.out.println("Unable to open tenant session: " + e.getMessage());
            return;
        }

        while (!inputClosed && authenticatedTenant != null) {
            printMenuHeader();
            int choice = readInt("Select an option: ");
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
                    case 7 -> handleMoveOutRequest();
                    case 8 -> {
                        System.out.println("Logged out " + authenticatedTenant.getFullName() + ".");
                        authenticatedTenant = null;
                        pause();
                        return;
                    }
                    default -> System.out.println("Choose a number from 1 to 8.");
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
        System.out.println("      TENANT MARKETPLACE & DASHBOARD    ");
        System.out.println("========================================");
        System.out.println("Tenant: " + authenticatedTenant.getFullName()
                + " (#" + authenticatedTenant.getTenantId() + " | "
                + authenticatedTenant.getTenantStatus() + ")");
        System.out.println("----------------------------------------");
        System.out.println("  1. Browse Properties");
        System.out.println("  2. Search Properties");
        System.out.println("  3. View Property Details");
        System.out.println("  4. Send Connection Request");
        System.out.println("  5. My Connection Requests");
        System.out.println("  6. My Property and Room");
        System.out.println("  7. Move-out Request");
        System.out.println("  8. Logout");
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

    // 7. Move-out Request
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
