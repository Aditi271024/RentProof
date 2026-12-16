package com.rentproof;

import com.rentproof.agreement.RentalAgreement;
import com.rentproof.agreement.RentalAgreementService;
import com.rentproof.complaint.MaintenanceComplaint;
import com.rentproof.complaint.MaintenanceComplaintService;
import com.rentproof.connection.ConnectionRequest;
import com.rentproof.connection.ConnectionRequestService;
import com.rentproof.dashboard.DashboardService;
import com.rentproof.dashboard.DashboardStats;
import com.rentproof.dashboard.PaymentRecordDTO;
import com.rentproof.dashboard.PropertyOverviewDTO;
import com.rentproof.dashboard.ReminderDTO;
import com.rentproof.database.DBConnection;
import com.rentproof.database.DatabaseInitializer;
import com.rentproof.landlord.AuthService;
import com.rentproof.landlord.Landlord;
import com.rentproof.marketplace.TenantPortalConsole;
import com.rentproof.payment.Payment;
import com.rentproof.payment.PaymentService;
import com.rentproof.property.Property;
import com.rentproof.property.PropertyService;
import com.rentproof.property.Room;
import com.rentproof.reminder.Reminder;
import com.rentproof.reminder.ReminderService;
import com.rentproof.tenant.Tenant;
import com.rentproof.tenant.TenantService;
import com.rentproof.util.ConsoleUI;
import com.rentproof.util.DisplayIdFormatter;
import com.rentproof.verification.DamageReport;
import com.rentproof.verification.DepositSettlement;
import com.rentproof.verification.InspectionPhoto;
import com.rentproof.verification.RoomInspection;
import com.rentproof.verification.RoomVerificationService;
import com.rentproof.verification.TenantDispute;

import java.io.Console;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Scanner;

/**
 * RentProofConsole - Pure Console-Based Entry Point for RentProof Property Management System.
 *
 * Coordinates all core modules via Scanner-driven menus and JDBC/Service/DAO layers:
 * - Landlord Authentication & Profile (AuthService, LandlordDAO)
 * - Property & Room Management (PropertyService, PropertyDAO, RoomDAO)
 * - Tenant Management & Room Assignment (TenantService, TenantDAO)
 * - Rent & Payment Management (PaymentService, PaymentDAO)
 * - Reminder Management (ReminderService, ReminderDAO)
 * - Connection Requests & Room Assignment (ConnectionRequestService, ConnectionRequestDAO)
 * - Maintenance Complaints (MaintenanceComplaintService, MaintenanceComplaintDAO)
 * - Rental Agreements (RentalAgreementService, RentalAgreementDAO)
 * - Room Verification & Deposit Settlement (RoomVerificationService, RoomVerificationDAO)
 * - Dashboard & Portfolio Reports (DashboardService, DashboardDAO)
 */
public class RentProofConsole {

    private static final Scanner SCANNER = new Scanner(System.in);
    private static final DateTimeFormatter MONTH_FORMATTER =
            DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH);

    private static final AuthService AUTH_SERVICE = new AuthService();
    private static final PropertyService PROPERTY_SERVICE = new PropertyService();
    private static final TenantService TENANT_SERVICE = new TenantService();
    private static final PaymentService PAYMENT_SERVICE = new PaymentService();
    private static final ReminderService REMINDER_SERVICE = new ReminderService();
    private static final DashboardService DASHBOARD_SERVICE = new DashboardService();
    private static final ConnectionRequestService CONNECTION_SERVICE = new ConnectionRequestService();
    private static final MaintenanceComplaintService COMPLAINT_SERVICE = new MaintenanceComplaintService();
    private static final RentalAgreementService AGREEMENT_SERVICE = new RentalAgreementService();
    private static final RoomVerificationService VERIFICATION_SERVICE = new RoomVerificationService();

    private static final String[] REMINDER_TYPES = {
            ReminderService.TYPE_RENT_DUE,
            ReminderService.TYPE_AGREEMENT_EXPIRY,
            ReminderService.TYPE_MAINTENANCE,
            ReminderService.TYPE_GENERAL
    };
    private static final String[] REMINDER_STATUSES = {
            ReminderService.STATUS_PENDING,
            ReminderService.STATUS_SENT,
            ReminderService.STATUS_COMPLETED
    };

    private static Landlord currentLandlord;
    private static boolean inputClosed;

    @FunctionalInterface
    private interface Operation {
        void run() throws SQLException, IOException;
    }

    public static void main(String[] args) {
        initializeStorage();

        boolean running = true;
        while (running && !inputClosed) {
            if (currentLandlord == null) {
                running = showGuestMenu();
            } else {
                showDashboardMenu();
            }
        }

        SCANNER.close();
    }

    private static void initializeStorage() {
        try {
            DatabaseInitializer.initializeDatabase();
        } catch (SQLException e) {
            System.out.println("[WARNING] Could not initialize MySQL database on startup: " + e.getMessage());
            System.out.println("Check MySQL service status and backend/src/main/resources/db.properties.");
        }
    }

    private static boolean showGuestMenu() {
        ConsoleUI.printHeader("RENTPROOF RENTAL PROPERTY MANAGEMENT SYSTEM");
        ConsoleUI.printSectionTitle("MAIN MENU");
        System.out.println();
        ConsoleUI.printMenuOption(1, "Landlord Portal");
        ConsoleUI.printMenuOption(2, "Tenant Portal");
        ConsoleUI.printMenuOption(3, "Exit");
        ConsoleUI.printFooter();

        int choice = readInt("Enter your choice: ");
        switch (choice) {
            case 1 -> showLandlordPortalMenu();
            case 2 -> new TenantPortalConsole(SCANNER).runInteractiveLoginAndMenu();
            case 3 -> {
                ConsoleUI.printSuccess("Thank you for using RentProof.");
                return false;
            }
            default -> {
                if (!inputClosed) {
                    ConsoleUI.printError("Invalid choice. Please enter 1, 2, or 3.");
                    pause();
                }
            }
        }
        return true;
    }

    private static void showLandlordPortalMenu() {
        while (!inputClosed && currentLandlord == null) {
            ConsoleUI.printHeader("LANDLORD PORTAL");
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
                case 1 -> executeOperation(RentProofConsole::loginLandlord);
                case 2 -> executeOperation(RentProofConsole::registerLandlord);
                default -> {
                    ConsoleUI.printError("Invalid choice. Please enter 1, 2, or 3.");
                    pause();
                }
            }
        }
    }

    private static void showDashboardMenu() {
        ConsoleUI.printHeader("LANDLORD DASHBOARD");
        System.out.println("  Welcome, " + currentLandlord.getFullName());
        ConsoleUI.printKeyValue("Landlord ID", DisplayIdFormatter.formatLandlordId(currentLandlord.getLandlordId()));
        ConsoleUI.printKeyValue("Email", currentLandlord.getEmail());
        ConsoleUI.printThinSeparator();

        ConsoleUI.printSectionTitle("PROPERTY MANAGEMENT");
        ConsoleUI.printMenuOption(1, "Property Management");
        ConsoleUI.printMenuOption(2, "Room Management");
        ConsoleUI.printMenuOption(3, "Tenant Management");

        ConsoleUI.printSectionTitle("FINANCIAL MANAGEMENT");
        ConsoleUI.printMenuOption(4, "Rent Management");
        ConsoleUI.printMenuOption(5, "Payment Management");
        ConsoleUI.printMenuOption(6, "Reminder Management");

        ConsoleUI.printSectionTitle("TENANT SERVICES");
        ConsoleUI.printMenuOption(7, "Connection Requests & Room Assignment");
        ConsoleUI.printMenuOption(8, "Maintenance Complaints");
        ConsoleUI.printMenuOption(9, "Rental Agreements");
        ConsoleUI.printMenuOption(10, "Room Verification & Deposit Settlement");

        ConsoleUI.printSectionTitle("ACCOUNT & REPORTS");
        ConsoleUI.printMenuOption(11, "Reports & Dashboard");
        ConsoleUI.printMenuOption(12, "Landlord Profile");
        ConsoleUI.printMenuOption(13, "Logout");
        ConsoleUI.printFooter();

        int choice = readInt("Enter your choice: ");
        switch (choice) {
            case 1 -> propertyMenu();
            case 2 -> roomMenu();
            case 3 -> tenantMenu();
            case 4 -> rentMenu();
            case 5 -> paymentMenu();
            case 6 -> reminderMenu();
            case 7 -> connectionMenu();
            case 8 -> complaintMenu();
            case 9 -> agreementMenu();
            case 10 -> verificationMenu();
            case 11 -> dashboardMenu();
            case 12 -> profileMenu();
            case 13 -> {
                ConsoleUI.printSuccess("Logged out " + currentLandlord.getFullName() + ".");
                currentLandlord = null;
                pause();
            }
            default -> {
                if (!inputClosed) {
                    ConsoleUI.printError("Invalid choice. Choose a number from 1 to 13.");
                    pause();
                }
            }
        }
    }

    // =========================================================================
    // SUBMENUS
    // =========================================================================

    private static void profileMenu() {
        runMenu("LANDLORD PROFILE",
                new String[]{"View Profile", "Update Profile"},
                RentProofConsole::viewLandlord,
                RentProofConsole::updateLandlord);
    }

    private static void propertyMenu() {
        runMenu("PROPERTY MANAGEMENT",
                new String[]{"Add Property", "View All Properties", "Search Property",
                        "Update Property", "Delete Property"},
                RentProofConsole::addProperty,
                RentProofConsole::viewProperties,
                RentProofConsole::searchProperty,
                RentProofConsole::updateProperty,
                RentProofConsole::deleteProperty);
    }

    private static void roomMenu() {
        runMenu("ROOM MANAGEMENT",
                new String[]{"Add Room", "View All Rooms", "View Vacant Rooms",
                        "View Rooms by Property", "Update Room", "Delete Room"},
                RentProofConsole::addRoom,
                RentProofConsole::viewRooms,
                RentProofConsole::viewVacantRooms,
                RentProofConsole::viewRoomsByProperty,
                RentProofConsole::updateRoom,
                RentProofConsole::deleteRoom);
    }

    private static void tenantMenu() {
        runMenu("TENANT MANAGEMENT",
                new String[]{"Register Tenant", "View All Tenants", "Search Tenant",
                        "Update Tenant", "Assign Property / Room", "Mark Tenant Move-Out",
                        "Delete Tenant"},
                RentProofConsole::registerTenant,
                RentProofConsole::viewTenants,
                RentProofConsole::searchTenant,
                RentProofConsole::updateTenant,
                RentProofConsole::assignTenant,
                RentProofConsole::markTenantMoveOut,
                RentProofConsole::deleteTenant);
    }

    private static void rentMenu() {
        runMenu("RENT MANAGEMENT",
                new String[]{"View Monthly Rent Roll", "View Expected Rent", "View Collected Rent",
                        "View Pending Dues", "View Overdue Rent", "Monthly Rent Overview Report",
                        "Update Room Rent"},
                RentProofConsole::viewMonthlyRent,
                RentProofConsole::viewExpectedRent,
                RentProofConsole::viewCollectedRent,
                RentProofConsole::viewPendingDues,
                RentProofConsole::viewOverdueRent,
                RentProofConsole::viewMonthlyRentOverview,
                RentProofConsole::updateRoomRent);
    }

    private static void paymentMenu() {
        runMenu("PAYMENT MANAGEMENT",
                new String[]{"Record Payment", "View Payment History", "View Payments by Tenant",
                        "Search Payment", "Update Payment", "Update Payment Status", "Delete Payment"},
                RentProofConsole::recordPayment,
                RentProofConsole::viewPaymentHistory,
                RentProofConsole::viewPaymentsByTenant,
                RentProofConsole::searchPayment,
                RentProofConsole::updatePayment,
                RentProofConsole::updatePaymentStatus,
                RentProofConsole::deletePayment);
    }

    private static void reminderMenu() {
        runMenu("REMINDER MANAGEMENT",
                new String[]{"Add Reminder", "View All Reminders", "Search Reminders",
                        "View Upcoming & Overdue Reminders", "Update Reminder",
                        "Toggle Reminder Status", "Delete Reminder"},
                RentProofConsole::addReminder,
                RentProofConsole::viewReminders,
                RentProofConsole::searchReminders,
                RentProofConsole::viewUpcomingAndOverdueReminders,
                RentProofConsole::updateReminder,
                RentProofConsole::toggleReminderStatus,
                RentProofConsole::deleteReminder);
    }

    private static void connectionMenu() {
        runMenu("CONNECTION REQUESTS & ROOM ASSIGNMENT",
                new String[]{"View All Incoming Requests", "View Pending Requests",
                        "Submit Connection Request", "Approve Request & Assign Vacant Room",
                        "Reject Connection Request", "View Request Status Summary"},
                RentProofConsole::viewAllConnectionRequests,
                RentProofConsole::viewPendingConnectionRequests,
                RentProofConsole::submitConnectionRequest,
                RentProofConsole::approveConnectionRequest,
                RentProofConsole::rejectConnectionRequest,
                RentProofConsole::viewConnectionRequestSummary);
    }

    private static void complaintMenu() {
        runMenu("MAINTENANCE COMPLAINTS",
                new String[]{"View All Landlord Complaints", "Submit Maintenance Complaint",
                        "View Complaints by Tenant", "Update Complaint Status",
                        "View Complaint Summary & Breakdown"},
                RentProofConsole::viewLandlordComplaints,
                RentProofConsole::submitMaintenanceComplaint,
                RentProofConsole::viewTenantComplaints,
                RentProofConsole::updateComplaintStatus,
                RentProofConsole::viewComplaintSummary);
    }

    private static void agreementMenu() {
        runMenu("RENTAL AGREEMENTS",
                new String[]{"Create Rental Agreement", "View All Landlord Agreements",
                        "Update Agreement Status", "View Agreements by Tenant",
                        "View Agreement Status Summary"},
                RentProofConsole::createRentalAgreement,
                RentProofConsole::viewLandlordAgreements,
                RentProofConsole::updateAgreementStatus,
                RentProofConsole::viewTenantAgreements,
                RentProofConsole::viewAgreementSummary);
    }

    private static void verificationMenu() {
        runMenu("ROOM VERIFICATION & DEPOSIT SETTLEMENT",
                new String[]{"Upload Initial (Move-In) Photo", "View Initial Photos & Confirm Condition",
                        "Upload Final (Move-Out) Photo", "View Final / Comparison Photos",
                        "Enter Damage Report", "View & Export Inspection Report",
                        "Manage Tenant Disputes", "Security Deposit Settlement"},
                RentProofConsole::uploadMoveInPhoto,
                RentProofConsole::viewMoveInPhotos,
                RentProofConsole::uploadMoveOutPhoto,
                RentProofConsole::viewMoveOutPhotos,
                RentProofConsole::recordRoomDamage,
                RentProofConsole::viewRoomInspectionReport,
                RentProofConsole::manageRoomDisputes,
                RentProofConsole::manageDepositSettlement);
    }

    private static void dashboardMenu() {
        runMenu("DASHBOARD & REPORTS",
                new String[]{"Portfolio Overview", "Property Occupancy Breakdown",
                        "Recent Payments & Pending Rent", "Upcoming Reminders Report",
                        "Payment Statistics", "Reminder Statistics"},
                RentProofConsole::showPortfolioOverview,
                RentProofConsole::showPropertyBreakdown,
                RentProofConsole::showPaymentsReport,
                RentProofConsole::showUpcomingRemindersReport,
                RentProofConsole::showPaymentStatistics,
                RentProofConsole::showReminderStatistics);
    }

    private static void runMenu(String title, String[] labels, Operation... operations) {
        while (!inputClosed && currentLandlord != null) {
            ConsoleUI.printHeader(title);
            System.out.println();
            for (int i = 0; i < labels.length; i++) {
                ConsoleUI.printMenuOption(i + 1, labels[i]);
            }
            ConsoleUI.printMenuOption(labels.length + 1, "Back to Dashboard");
            ConsoleUI.printFooter();

            int choice = readInt("Enter your choice: ");
            if (choice == labels.length + 1 || inputClosed) {
                return;
            }
            if (choice < 1 || choice > operations.length) {
                ConsoleUI.printError("Invalid option. Choose a number from 1 to " + (labels.length + 1) + ".");
                pause();
                continue;
            }
            executeOperation(operations[choice - 1]);
        }
    }

    private static void executeOperation(Operation operation) {
        try {
            operation.run();
        } catch (IllegalArgumentException | DateTimeParseException e) {
            ConsoleUI.printError("Invalid input: " + e.getMessage());
        } catch (IllegalStateException e) {
            ConsoleUI.printError("Operation failed: " + e.getMessage());
        } catch (SQLException e) {
            ConsoleUI.printError("Database operation failed: " + e.getMessage());
        } catch (Exception e) {
            ConsoleUI.printError("Unexpected error: " + e.getMessage());
        }
        pause();
    }

    // =========================================================================
    // AUTHENTICATION & LANDLORD PROFILE
    // =========================================================================

    private static void registerLandlord() throws SQLException {
        ConsoleUI.printSubHeader("LANDLORD REGISTRATION");
        String name = requiredText("Full name: ");
        String email = requiredText("Email: ");
        String phone = requiredText("Phone (10-digit mobile): ");
        String password = readSecret("Password (min 6 chars): ");
        String confirm = readSecret("Confirm password: ");
        Landlord landlord = AUTH_SERVICE.register(name, email, phone, password, confirm);
        ConsoleUI.printSuccess("Landlord account "
                + DisplayIdFormatter.formatLandlordId(landlord.getLandlordId())
                + " created for " + landlord.getFullName() + ".");
        ConsoleUI.printInfo("Select Option 1 (Login) from Landlord Portal to open your Dashboard.");
    }

    private static void loginLandlord() {
        ConsoleUI.printSubHeader("LANDLORD LOGIN");
        String email = requiredText("Email: ");
        String password = readSecret("Password: ");
        Landlord landlord = AUTH_SERVICE.login(email, password);
        if (landlord == null) {
            ConsoleUI.printError("Login failed. Check your email and password.");
            return;
        }
        currentLandlord = landlord;
        ConsoleUI.printSuccess("Login successful. Welcome, " + landlord.getFullName()
                + " (" + DisplayIdFormatter.formatLandlordId(landlord.getLandlordId()) + ").");
    }

    private static void viewLandlord() {
        Landlord loggedIn = requireLogin();
        Landlord fresh = AUTH_SERVICE.getLandlordById(loggedIn.getLandlordId());
        if (fresh == null) {
            ConsoleUI.printError("Landlord account no longer exists.");
            currentLandlord = null;
            return;
        }
        ConsoleUI.printCardHeader("LANDLORD PROFILE DETAILS");
        ConsoleUI.printCardField("Landlord ID", DisplayIdFormatter.formatLandlordId(fresh.getLandlordId()));
        ConsoleUI.printCardField("Full Name", fresh.getFullName());
        ConsoleUI.printCardField("Email", fresh.getEmail());
        ConsoleUI.printCardField("Phone", fresh.getPhone());
        ConsoleUI.printCardField("Member Since", String.valueOf(fresh.getCreatedAt()));
        ConsoleUI.printCardFooter();
    }

    private static void updateLandlord() {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE LANDLORD PROFILE");
        String name = requiredText("Updated full name: ");
        String phone = requiredText("Updated phone (10-digit mobile): ");
        boolean updated = AUTH_SERVICE.updateProfile(landlord.getLandlordId(), name, phone);
        if (updated) {
            landlord.setFullName(name.trim());
            landlord.setPhone(phone.trim());
            ConsoleUI.printSuccess("Landlord profile updated.");
        } else {
            ConsoleUI.printWarning("No landlord profile was updated.");
        }
    }

    // =========================================================================
    // PROPERTY MANAGEMENT
    // =========================================================================

    private static void addProperty() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ADD NEW PROPERTY");
        Property property = promptProperty(0, landlord.getLandlordId());
        boolean autoCreateRooms = confirm("Auto-create " + property.getTotalRooms()
                + " initial vacant room(s)? (y/N): ");
        int propertyId = autoCreateRooms
                ? PROPERTY_SERVICE.addPropertyWithInitialRooms(property, landlord.getLandlordId())
                : PROPERTY_SERVICE.addProperty(property, landlord.getLandlordId());
        ConsoleUI.printSuccess("Property added with ID " + DisplayIdFormatter.formatPropertyId(propertyId) + ".");
    }

    private static Property promptProperty(int propertyId, int landlordId) {
        Property property = new Property();
        property.setPropertyId(propertyId);
        property.setLandlordId(landlordId);
        property.setPropertyName(requiredText("Property name: "));
        property.setPropertyType(requiredText("Property type (PG, Flat, Apartment, House): "));
        property.setAddress(requiredText("Street address: "));
        property.setCity(requiredText("City: "));
        property.setState(requiredText("State: "));
        property.setPincode(requiredText("PIN code (6 digits): "));
        property.setTotalRooms(readPositiveInt("Declared room count: "));
        property.setMonthlyRent(readNonNegativeMoney("Default monthly rent: "));
        property.setDescription(optionalText("Description (optional): "));
        String error = PROPERTY_SERVICE.validateProperty(property);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        return property;
    }

    private static void viewProperties() {
        Landlord landlord = requireLogin();
        ArrayList<Property> list = PROPERTY_SERVICE.getPropertiesByLandlord(landlord.getLandlordId());
        printPropertyList(list, "No properties found.");
    }

    private static void searchProperty() {
        Landlord landlord = requireLogin();
        String keyword = requiredText("Search by property name, type, address, or city: ");
        ArrayList<Property> list = PROPERTY_SERVICE.searchPropertiesByLandlord(landlord.getLandlordId(), keyword);
        printPropertyList(list, "No matching properties.");
    }

    private static void updateProperty() {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE PROPERTY");
        int propertyId = readPropertyId("Property ID");
        Property existing = PROPERTY_SERVICE.getPropertyById(propertyId);
        if (existing == null || existing.getLandlordId() != landlord.getLandlordId()) {
            ConsoleUI.printError("Property " + DisplayIdFormatter.formatPropertyId(propertyId) + " not found for this landlord.");
            return;
        }
        Property update = promptProperty(propertyId, landlord.getLandlordId());
        if (PROPERTY_SERVICE.updateProperty(update, landlord.getLandlordId())) {
            ConsoleUI.printSuccess("Property " + DisplayIdFormatter.formatPropertyId(propertyId) + " updated.");
        } else {
            ConsoleUI.printWarning("No property was updated.");
        }
    }

    private static void deleteProperty() {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("DELETE PROPERTY");
        int propertyId = readPropertyId("Property ID to delete");
        if (!PROPERTY_SERVICE.checkPropertyOwnership(propertyId, landlord.getLandlordId())) {
            ConsoleUI.printError("Property " + DisplayIdFormatter.formatPropertyId(propertyId) + " not found for this landlord.");
            return;
        }
        if (!confirm("Delete property " + DisplayIdFormatter.formatPropertyId(propertyId)
                + "? Active tenants, payments, or occupied rooms will block deletion (y/N): ")) {
            ConsoleUI.printInfo("Deletion cancelled.");
            return;
        }
        if (PROPERTY_SERVICE.deleteProperty(propertyId, landlord.getLandlordId())) {
            ConsoleUI.printSuccess("Property " + DisplayIdFormatter.formatPropertyId(propertyId) + " deleted.");
        } else {
            ConsoleUI.printError("Property could not be deleted. Remove dependent records first.");
        }
    }

    private static void printPropertyList(ArrayList<Property> list, String emptyMessage) {
        if (list.isEmpty()) {
            ConsoleUI.printInfo(emptyMessage);
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Property p = list.get(i);
            rows.add(new String[]{
                    DisplayIdFormatter.formatPropertyId(p.getPropertyId()),
                    p.getPropertyName(),
                    p.getPropertyType(),
                    p.getCity() + ", " + p.getState() + " (" + p.getPincode() + ")",
                    String.valueOf(p.getTotalRooms()),
                    String.format(Locale.ROOT, "Rs. %.2f", p.getMonthlyRent()),
                    p.getAddress()
            });
        }
        ConsoleUI.printTable(
                new String[]{"Property ID", "Property Name", "Type", "Location", "Rooms", "Default Rent", "Address"},
                rows);
    }

    // =========================================================================
    // ROOM MANAGEMENT
    // =========================================================================

    private static void addRoom() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ADD ROOM");
        int propertyId = readPropertyId("Property ID");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        String number = requiredText("Room number/label: ");
        double rent = readNonNegativeMoney("Room monthly rent (0 uses property fallback): ");
        String status = chooseRoomStatus("Room status", false);
        Room room = new Room(propertyId, number, rent, status);
        int roomId = PROPERTY_SERVICE.addRoom(room);
        ConsoleUI.printSuccess(roomId > 0
                ? "Room added with ID " + DisplayIdFormatter.formatRoomId(roomId) + "."
                : "Room added.");
    }

    private static void viewRooms() throws SQLException {
        showRooms(false);
    }

    private static void viewVacantRooms() throws SQLException {
        showRooms(true);
    }

    private static void viewRoomsByProperty() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ROOMS BY PROPERTY");
        int propertyId = readPropertyId("Property ID");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        ArrayList<Room> rooms = PROPERTY_SERVICE.getRoomsByProperty(propertyId);
        if (rooms.isEmpty()) {
            ConsoleUI.printInfo("No rooms found for property " + DisplayIdFormatter.formatPropertyId(propertyId) + ".");
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < rooms.size(); i++) {
            Room r = rooms.get(i);
            rows.add(new String[]{
                    DisplayIdFormatter.formatRoomId(r.getRoomId()),
                    valueOrDash(r.getPropertyName()),
                    r.getRoomNumber(),
                    String.format(Locale.ROOT, "Rs. %.2f", r.getMonthlyRent()),
                    r.getRoomStatus()
            });
        }
        ConsoleUI.printTable(new String[]{"Room ID", "Property", "Room No.", "Monthly Rent", "Status"}, rows);
    }

    private static void showRooms(boolean vacantOnly) throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader(vacantOnly ? "VACANT ROOMS" : "ALL ROOMS");
        String sql = "SELECT r.room_id, r.property_id, p.property_name, r.room_number, r.monthly_rent, "
                + "COALESCE(NULLIF(r.monthly_rent, 0), p.monthly_rent) AS effective_rent, r.room_status "
                + "FROM rooms r JOIN properties p ON p.property_id = r.property_id "
                + "WHERE p.landlord_id = ? " + (vacantOnly ? "AND r.room_status = 'Vacant' " : "")
                + "ORDER BY p.property_name, r.room_number";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, landlord.getLandlordId());
            try (ResultSet rs = statement.executeQuery()) {
                List<String[]> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(new String[]{
                            DisplayIdFormatter.formatRoomId(rs.getInt("room_id")),
                            DisplayIdFormatter.formatPropertyId(rs.getInt("property_id")) + " " + rs.getString("property_name"),
                            rs.getString("room_number"),
                            String.format(Locale.ROOT, "Rs. %.2f", rs.getDouble("effective_rent")),
                            rs.getString("room_status")
                    });
                }
                if (rows.isEmpty()) {
                    ConsoleUI.printInfo(vacantOnly ? "No vacant rooms found." : "No rooms found.");
                } else {
                    ConsoleUI.printTable(new String[]{"Room ID", "Property", "Room No.", "Effective Rent", "Status"}, rows);
                }
            }
        }
    }

    private static void updateRoom() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE ROOM");
        int roomId = readRoomId("Room ID");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        String number = requiredText("Updated room number/label: ");
        double rent = readNonNegativeMoney("Updated monthly rent (0 uses property fallback): ");
        String status = chooseRoomStatus("Status", true);
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                String ownershipSql = "SELECT r.room_id FROM rooms r JOIN properties p "
                        + "ON p.property_id = r.property_id WHERE r.room_id = ? AND p.landlord_id = ? FOR UPDATE";
                try (PreparedStatement statement = connection.prepareStatement(ownershipSql)) {
                    statement.setInt(1, roomId);
                    statement.setInt(2, landlord.getLandlordId());
                    try (ResultSet rs = statement.executeQuery()) {
                        if (!rs.next()) {
                            throw new IllegalArgumentException("Room not found for this landlord.");
                        }
                    }
                }
                boolean occupied = false;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT tenant_id FROM tenants WHERE room_id = ? AND tenant_status IN ('Active', 'Pending') FOR UPDATE")) {
                    statement.setInt(1, roomId);
                    try (ResultSet rs = statement.executeQuery()) {
                        occupied = rs.next();
                    }
                }
                if (occupied != "Occupied".equals(status)) {
                    throw new IllegalArgumentException(occupied
                            ? "An active/pending tenant is assigned to this room; keep it Occupied or move the tenant first."
                            : "A room can be marked Occupied only when an active/pending tenant is assigned.");
                }
                String sql = "UPDATE rooms SET room_number = ?, monthly_rent = ?, room_status = ? WHERE room_id = ?";
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    statement.setString(1, number.trim());
                    statement.setDouble(2, rent);
                    statement.setString(3, status);
                    statement.setInt(4, roomId);
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("Room was not updated.");
                    }
                }
                connection.commit();
                System.out.println("Room updated.");
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private static void deleteRoom() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("DELETE ROOM");
        int roomId = readRoomId("Room ID to delete");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        if (!confirm("Delete room " + DisplayIdFormatter.formatRoomId(roomId)
                + "? Related tenants or payments will prevent deletion (y/N): ")) {
            ConsoleUI.printInfo("Deletion cancelled.");
            return;
        }
        if (PROPERTY_SERVICE.deleteRoom(roomId)) {
            ConsoleUI.printSuccess("Room " + DisplayIdFormatter.formatRoomId(roomId) + " deleted.");
        } else {
            ConsoleUI.printError("Room could not be deleted (linked tenants or payments exist).");
        }
    }

    private static String chooseRoomStatus(String prompt, boolean allowOccupied) {
        String allowed = allowOccupied ? "Vacant, Occupied, Maintenance" : "Vacant, Maintenance";
        while (true) {
            String value = requiredText(prompt + " [" + allowed + "]: ");
            if (inputClosed) {
                throw new IllegalArgumentException("Input ended before a status was chosen.");
            }
            for (String candidate : new String[]{"Vacant", "Occupied", "Maintenance"}) {
                if (candidate.equalsIgnoreCase(value)) {
                    if (!allowOccupied && "Occupied".equals(candidate)) {
                        break;
                    }
                    return candidate;
                }
            }
            System.out.println("Choose one of: " + allowed + ".");
        }
    }

    // =========================================================================
    // TENANT MANAGEMENT
    // =========================================================================

    private static void registerTenant() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("REGISTER TENANT");
        int propertyId = readPropertyId("Property ID");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        int roomId = readRoomId("Vacant Room ID");
        RoomDetails room = requireOwnedRoom(roomId, landlord.getLandlordId(), true);
        if (room.propertyId != propertyId) {
            throw new IllegalArgumentException("The selected room does not belong to the selected property.");
        }

        Date moveIn = readDate("Move-in date (YYYY-MM-DD): ");
        Tenant tenant = promptTenant(propertyId, roomId, moveIn, "Active", room.effectiveRent);
        String error = TENANT_SERVICE.validateTenant(tenant);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        ensureTenantEmailAvailable(tenant.getEmail(), 0);
        int tenantId = TENANT_SERVICE.registerTenant(tenant);
        ConsoleUI.printSuccess("Tenant registered as " + DisplayIdFormatter.formatTenantId(tenantId)
                + "; room " + DisplayIdFormatter.formatRoomId(roomId) + " marked Occupied.");
    }

    private static Tenant promptTenant(int propertyId, int roomId, Date moveInDate,
            String status, double suggestedRent) {
        Tenant tenant = new Tenant();
        tenant.setPropertyId(propertyId);
        tenant.setRoomId(roomId);
        tenant.setFullName(requiredText("Full name: "));
        tenant.setEmail(requiredText("Email: "));
        tenant.setPhone(requiredText("Phone (10-digit mobile): "));
        tenant.setEmergencyContact(optionalText("Emergency contact (optional): "));
        tenant.setPermanentAddress(optionalText("Permanent address (optional): "));
        tenant.setIdProofNumber(optionalText("ID proof number (optional): "));
        tenant.setMoveInDate(moveInDate);
        tenant.setMonthlyRent(readMoneyWithDefault("Agreed monthly rent", suggestedRent));
        tenant.setSecurityDeposit(readNonNegativeMoney("Security deposit: "));
        tenant.setTenantStatus(status);
        return tenant;
    }

    private static void viewTenants() {
        Landlord landlord = requireLogin();
        ArrayList<Tenant> list = TENANT_SERVICE.getTenantsByLandlord(landlord.getLandlordId());
        printTenantList(list, "No tenants found.");
    }

    private static void searchTenant() {
        Landlord landlord = requireLogin();
        String query = requiredText("Search by tenant name, phone, or email: ");
        ArrayList<Tenant> list = TENANT_SERVICE.searchTenantsByLandlord(landlord.getLandlordId(), query);
        printTenantList(list, "No matching tenants.");
    }

    private static void printTenantList(ArrayList<Tenant> list, String emptyMessage) {
        if (list.isEmpty()) {
            ConsoleUI.printInfo(emptyMessage);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            Tenant t = list.get(i);
            ConsoleUI.printCardHeader(DisplayIdFormatter.formatTenantId(t.getTenantId())
                    + " | " + t.getFullName() + " [" + t.getTenantStatus() + "]");
            ConsoleUI.printCardField("Phone", t.getPhone());
            ConsoleUI.printCardField("Email", t.getEmail());
            ConsoleUI.printCardField("Property / Room", valueOrDash(t.getPropertyName())
                    + " (" + DisplayIdFormatter.formatPropertyId(t.getPropertyId()) + ")"
                    + " / Room " + valueOrDash(t.getRoomNumber())
                    + " (" + DisplayIdFormatter.formatRoomId(t.getRoomId()) + ")");
            ConsoleUI.printCardField("Monthly Rent", String.format(Locale.ROOT, "Rs. %.2f", t.getMonthlyRent()));
            ConsoleUI.printCardField("Security Deposit", String.format(Locale.ROOT, "Rs. %.2f", t.getSecurityDeposit()));
            ConsoleUI.printCardField("Move-In / Out",
                    (t.getMoveInDate() != null ? t.getMoveInDate().toString() : "-")
                    + "  to  " + (t.getMoveOutDate() != null ? t.getMoveOutDate().toString() : "-"));
            ConsoleUI.printCardField("Emergency Contact", valueOrDash(t.getEmergencyContact()));
            ConsoleUI.printCardField("Permanent Address", valueOrDash(t.getPermanentAddress()));
            ConsoleUI.printCardField("ID Proof", valueOrDash(t.getIdProofNumber()));
            ConsoleUI.printCardFooter();
        }
    }

    private static void updateTenant() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE TENANT");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            ConsoleUI.printError("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
            return;
        }
        tenant.setFullName(requiredText("Updated full name: "));
        tenant.setEmail(requiredText("Updated email: "));
        tenant.setPhone(requiredText("Updated phone: "));
        tenant.setEmergencyContact(optionalText("Updated emergency contact (optional): "));
        tenant.setPermanentAddress(optionalText("Updated permanent address (optional): "));
        tenant.setIdProofNumber(optionalText("Updated ID proof number (optional): "));
        tenant.setMonthlyRent(readMoneyWithDefault("Updated monthly rent", tenant.getMonthlyRent()));
        tenant.setSecurityDeposit(readMoneyWithDefault("Updated security deposit", tenant.getSecurityDeposit()));
        String status = readChoice("Tenant status", new String[]{"Active", "Pending", "Moved Out"});
        tenant.setTenantStatus(status);
        tenant.setMoveOutDate("Moved Out".equalsIgnoreCase(status) ? Date.valueOf(LocalDate.now()) : null);
        String error = TENANT_SERVICE.validateUpdate(tenant);
        if (error != null) {
            throw new IllegalArgumentException(error);
        }
        ensureTenantEmailAvailable(tenant.getEmail(), tenantId);
        updateTenantTransaction(tenant);
    }

    private static void updateTenantTransaction(Tenant tenant) throws SQLException {
        String updateSql = "UPDATE tenants SET full_name = ?, email = ?, phone = ?, emergency_contact = ?, "
                + "permanent_address = ?, id_proof_number = ?, monthly_rent = ?, security_deposit = ?, "
                + "tenant_status = ?, move_out_date = ? WHERE tenant_id = ?";
        try (Connection connection = DBConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                assertTenantOwned(connection, tenant.getTenantId(), currentLandlord.getLandlordId());
                if ("Active".equalsIgnoreCase(tenant.getTenantStatus())
                        || "Pending".equalsIgnoreCase(tenant.getTenantStatus())) {
                    assertRoomVacantOrAssignedToTenant(connection, tenant.getRoomId(), tenant.getPropertyId(),
                            tenant.getTenantId());
                }
                try (PreparedStatement statement = connection.prepareStatement(updateSql)) {
                    statement.setString(1, tenant.getFullName().trim());
                    statement.setString(2, tenant.getEmail().trim().toLowerCase(Locale.ROOT));
                    statement.setString(3, tenant.getPhone().trim());
                    statement.setString(4, nullableTrim(tenant.getEmergencyContact()));
                    statement.setString(5, nullableTrim(tenant.getPermanentAddress()));
                    statement.setString(6, nullableTrim(tenant.getIdProofNumber()));
                    statement.setDouble(7, tenant.getMonthlyRent());
                    statement.setDouble(8, tenant.getSecurityDeposit());
                    statement.setString(9, tenant.getTenantStatus());
                    statement.setDate(10, tenant.getMoveOutDate());
                    statement.setInt(11, tenant.getTenantId());
                    if (statement.executeUpdate() != 1) {
                        throw new SQLException("Tenant was not updated.");
                    }
                }
                synchronizeRoomStatus(connection, tenant.getRoomId());
                connection.commit();
                System.out.println("Tenant profile updated; room occupancy synchronized.");
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private static void markTenantMoveOut() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("MARK TENANT MOVE-OUT");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            ConsoleUI.printError("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
            return;
        }
        Date moveOutDate = readDate("Move-out date (YYYY-MM-DD): ");
        if (TENANT_SERVICE.handleTenantMoveOut(tenantId, moveOutDate)) {
            ConsoleUI.printSuccess("Tenant " + DisplayIdFormatter.formatTenantId(tenantId)
                    + " marked as Moved Out; room occupancy synchronized.");
        } else {
            ConsoleUI.printError("Could not update tenant move-out status.");
        }
    }

    private static void deleteTenant() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("DELETE TENANT");
        int tenantId = readTenantId("Tenant ID to delete");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            ConsoleUI.printError("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
            return;
        }
        if (!confirm("Delete tenant " + DisplayIdFormatter.formatTenantId(tenantId)
                + "? Related payments can block deletion (y/N): ")) {
            ConsoleUI.printInfo("Deletion cancelled.");
            return;
        }
        if (TENANT_SERVICE.deleteTenant(tenantId)) {
            ConsoleUI.printSuccess("Tenant " + DisplayIdFormatter.formatTenantId(tenantId)
                    + " deleted; room occupancy synchronized.");
        } else {
            ConsoleUI.printError("Tenant could not be deleted (linked payment records may exist).");
        }
    }

    private static void assignTenant() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ASSIGN PROPERTY / ROOM TO TENANT");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            ConsoleUI.printError("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
            return;
        }
        int propertyId = readPropertyId("Destination Property ID");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        int roomId = readRoomId("Destination Room ID");
        boolean sameRoom = tenant.getRoomId() == roomId && tenant.getPropertyId() == propertyId;
        RoomDetails room = requireOwnedRoom(roomId, landlord.getLandlordId(), !sameRoom);
        if (room.propertyId != propertyId) {
            throw new IllegalArgumentException("The selected room does not belong to that property.");
        }
        double rent = readMoneyWithDefault("Agreed monthly rent", room.effectiveRent);
        Date moveIn = readDate("Move-in date (YYYY-MM-DD): ");
        if (TENANT_SERVICE.assignProperty(tenantId, propertyId, roomId, rent, moveIn)) {
            ConsoleUI.printSuccess("Tenant " + DisplayIdFormatter.formatTenantId(tenantId)
                    + " assigned to " + DisplayIdFormatter.formatPropertyId(propertyId)
                    + ", " + DisplayIdFormatter.formatRoomId(roomId) + ".");
        } else {
            ConsoleUI.printError("Could not assign tenant to the selected room.");
        }
    }

    private static Tenant getOwnedTenant(int tenantId, int landlordId) throws SQLException {
        String sql = "SELECT t.tenant_id, t.property_id, p.property_name, t.room_id, r.room_number, "
                + "t.full_name, t.email, t.phone, t.emergency_contact, t.permanent_address, "
                + "t.id_proof_number, t.move_in_date, t.move_out_date, t.monthly_rent, "
                + "t.security_deposit, t.tenant_status "
                + "FROM tenants t LEFT JOIN properties p ON p.property_id = t.property_id "
                + "LEFT JOIN rooms r ON r.room_id = t.room_id "
                + "WHERE t.tenant_id = ? AND (p.landlord_id = ? OR t.landlord_id = ?)";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, tenantId);
            statement.setInt(2, landlordId);
            statement.setInt(3, landlordId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Tenant tenant = new Tenant();
                tenant.setTenantId(rs.getInt("tenant_id"));
                tenant.setPropertyId(rs.getInt("property_id"));
                tenant.setPropertyName(rs.getString("property_name"));
                tenant.setRoomId(rs.getInt("room_id"));
                tenant.setRoomNumber(rs.getString("room_number"));
                tenant.setFullName(rs.getString("full_name"));
                tenant.setEmail(rs.getString("email"));
                tenant.setPhone(rs.getString("phone"));
                tenant.setEmergencyContact(rs.getString("emergency_contact"));
                tenant.setPermanentAddress(rs.getString("permanent_address"));
                tenant.setIdProofNumber(rs.getString("id_proof_number"));
                tenant.setMoveInDate(rs.getDate("move_in_date"));
                tenant.setMoveOutDate(rs.getDate("move_out_date"));
                tenant.setMonthlyRent(rs.getDouble("monthly_rent"));
                tenant.setSecurityDeposit(rs.getDouble("security_deposit"));
                tenant.setTenantStatus(rs.getString("tenant_status"));
                return tenant;
            }
        }
    }

    private static void ensureTenantEmailAvailable(String email, int exceptTenantId) throws SQLException {
        String sql = "SELECT tenant_id FROM tenants WHERE LOWER(email) = LOWER(?) AND tenant_id <> ?";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, email.trim());
            statement.setInt(2, exceptTenantId);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalArgumentException("Another tenant already uses that email address.");
                }
            }
        }
    }

    private static void assertTenantOwned(Connection connection, int tenantId, int landlordId)
            throws SQLException {
        String sql = "SELECT t.room_id FROM tenants t JOIN properties p ON p.property_id = t.property_id "
                + "WHERE t.tenant_id = ? AND p.landlord_id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, tenantId);
            statement.setInt(2, landlordId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Tenant not found for this landlord.");
                }
            }
        }
    }

    private static void assertRoomVacantOrAssignedToTenant(Connection connection, int roomId,
            int propertyId, int tenantId) throws SQLException {
        String sql = "SELECT room_status FROM rooms WHERE room_id = ? AND property_id = ? FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, roomId);
            statement.setInt(2, propertyId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Room does not belong to the selected property.");
                }
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT tenant_id FROM tenants WHERE room_id = ? AND tenant_status IN ('Active', 'Pending') "
                        + "AND tenant_id <> ? FOR UPDATE")) {
            statement.setInt(1, roomId);
            statement.setInt(2, tenantId);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    throw new IllegalArgumentException("Another active/pending tenant is already assigned to this room.");
                }
            }
        }
    }

    private static void synchronizeRoomStatus(Connection connection, int roomId) throws SQLException {
        if (roomId <= 0) {
            return;
        }
        String sql = "UPDATE rooms SET room_status = CASE WHEN EXISTS "
                + "(SELECT 1 FROM tenants WHERE room_id = ? AND tenant_status IN ('Active', 'Pending')) "
                + "THEN 'Occupied' ELSE 'Vacant' END WHERE room_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, roomId);
            statement.setInt(2, roomId);
            statement.executeUpdate();
        }
    }

    // =========================================================================
    // RENT MANAGEMENT
    // =========================================================================

    private static void viewMonthlyRent() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("MONTHLY RENT ROLL");
        String sql = "SELECT t.tenant_id, t.full_name, p.property_name, r.room_number, "
                + "COALESCE(NULLIF(t.monthly_rent, 0), NULLIF(r.monthly_rent, 0), p.monthly_rent) AS rent "
                + "FROM tenants t JOIN properties p ON p.property_id = t.property_id "
                + "JOIN rooms r ON r.room_id = t.room_id "
                + "WHERE p.landlord_id = ? AND t.tenant_status = 'Active' ORDER BY t.full_name";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, landlord.getLandlordId());
            try (ResultSet rs = statement.executeQuery()) {
                BigDecimal total = BigDecimal.ZERO;
                List<String[]> rows = new ArrayList<>();
                while (rs.next()) {
                    BigDecimal rent = rs.getBigDecimal("rent");
                    total = total.add(rent);
                    rows.add(new String[]{
                            DisplayIdFormatter.formatTenantId(rs.getInt("tenant_id")),
                            rs.getString("full_name"),
                            rs.getString("property_name"),
                            rs.getString("room_number"),
                            String.format(Locale.ROOT, "Rs. %.2f", rent)
                    });
                }
                if (rows.isEmpty()) {
                    ConsoleUI.printInfo("No active tenants found.");
                } else {
                    ConsoleUI.printTable(new String[]{"Tenant ID", "Tenant Name", "Property", "Room", "Monthly Rent"}, rows);
                    ConsoleUI.printInfo("Active tenants: " + rows.size()
                            + " | Total Monthly Rent: Rs. " + String.format(Locale.ROOT, "%.2f", total));
                }
            }
        }
    }

    private static void viewExpectedRent() throws SQLException {
        YearMonth month = readMonth();
        ConsoleUI.printCardHeader("EXPECTED RENT SUMMARY");
        ConsoleUI.printCardField("Billing Month", month.format(MONTH_FORMATTER));
        ConsoleUI.printCardField("Expected Rent", String.format(Locale.ROOT, "Rs. %.2f", rentTotalForMonth(month)));
        ConsoleUI.printCardFooter();
    }

    private static void viewCollectedRent() throws SQLException {
        YearMonth month = readMonth();
        ConsoleUI.printCardHeader("COLLECTED RENT SUMMARY");
        ConsoleUI.printCardField("Billing Month", month.format(MONTH_FORMATTER));
        ConsoleUI.printCardField("Collected (Paid)", String.format(Locale.ROOT, "Rs. %.2f", collectedForMonth(month)));
        ConsoleUI.printCardFooter();
    }

    private static void viewPendingDues() throws SQLException {
        Landlord landlord = requireLogin();
        YearMonth month = readMonth();
        String monthText = month.format(MONTH_FORMATTER);
        ConsoleUI.printSubHeader("PENDING RENT DUES (" + monthText + ")");
        String sql = "SELECT t.tenant_id, t.full_name, "
                + "COALESCE(NULLIF(t.monthly_rent, 0), NULLIF(r.monthly_rent, 0), p.monthly_rent) AS expected, "
                + "COALESCE(SUM(CASE WHEN pay.payment_status = 'Paid' THEN pay.amount ELSE 0 END), 0) AS paid "
                + "FROM tenants t JOIN properties p ON p.property_id = t.property_id "
                + "JOIN rooms r ON r.room_id = t.room_id "
                + "LEFT JOIN payments pay ON pay.tenant_id = t.tenant_id AND pay.property_id = t.property_id "
                + "AND pay.payment_month = ? "
                + "WHERE p.landlord_id = ? AND t.tenant_status IN ('Active', 'Moved Out') "
                + "AND t.move_in_date <= ? AND (t.move_out_date IS NULL OR t.move_out_date >= ?) "
                + "GROUP BY t.tenant_id, t.full_name, t.monthly_rent, r.monthly_rent, p.monthly_rent "
                + "ORDER BY t.full_name";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, monthText);
            statement.setInt(2, landlord.getLandlordId());
            statement.setDate(3, Date.valueOf(month.atEndOfMonth()));
            statement.setDate(4, Date.valueOf(month.atDay(1)));
            try (ResultSet rs = statement.executeQuery()) {
                BigDecimal totalDue = BigDecimal.ZERO;
                List<String[]> rows = new ArrayList<>();
                while (rs.next()) {
                    BigDecimal expectedAmt = rs.getBigDecimal("expected");
                    BigDecimal paidAmt = rs.getBigDecimal("paid");
                    BigDecimal due = expectedAmt.subtract(paidAmt);
                    if (due.signum() > 0) {
                        rows.add(new String[]{
                                DisplayIdFormatter.formatTenantId(rs.getInt("tenant_id")),
                                rs.getString("full_name"),
                                String.format(Locale.ROOT, "Rs. %.2f", expectedAmt),
                                String.format(Locale.ROOT, "Rs. %.2f", paidAmt),
                                String.format(Locale.ROOT, "Rs. %.2f", due)
                        });
                        totalDue = totalDue.add(due);
                    }
                }
                if (rows.isEmpty()) {
                    ConsoleUI.printInfo("No pending dues for " + monthText + ".");
                } else {
                    ConsoleUI.printTable(new String[]{"Tenant ID", "Tenant Name", "Expected", "Paid", "Due"}, rows);
                    ConsoleUI.printInfo(monthText + ": " + rows.size()
                            + " tenant(s) | Total Pending: Rs. " + String.format(Locale.ROOT, "%.2f", totalDue));
                }
            }
        }
    }

    private static void viewOverdueRent() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("OVERDUE RENT PAYMENTS");
        String sql = "SELECT pay.payment_id, pay.tenant_id, t.full_name, pay.amount, pay.payment_month, "
                + "pay.payment_status FROM payments pay "
                + "JOIN tenants t ON t.tenant_id = pay.tenant_id "
                + "JOIN properties p ON p.property_id = pay.property_id "
                + "WHERE p.landlord_id = ? AND (pay.payment_status = 'Overdue' OR "
                + "(pay.payment_status = 'Pending' AND STR_TO_DATE(pay.payment_month, '%M %Y') "
                + "< STR_TO_DATE(DATE_FORMAT(CURRENT_DATE, '%M %Y'), '%M %Y'))) "
                + "ORDER BY pay.payment_month, t.full_name";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, landlord.getLandlordId());
            try (ResultSet rs = statement.executeQuery()) {
                BigDecimal total = BigDecimal.ZERO;
                List<String[]> rows = new ArrayList<>();
                while (rs.next()) {
                    BigDecimal amt = rs.getBigDecimal("amount");
                    rows.add(new String[]{
                            DisplayIdFormatter.formatPaymentId(rs.getInt("payment_id")),
                            DisplayIdFormatter.formatTenantId(rs.getInt("tenant_id")),
                            rs.getString("full_name"),
                            rs.getString("payment_month"),
                            String.format(Locale.ROOT, "Rs. %.2f", amt),
                            rs.getString("payment_status")
                    });
                    total = total.add(amt);
                }
                if (rows.isEmpty()) {
                    ConsoleUI.printInfo("No overdue payment records found.");
                } else {
                    ConsoleUI.printTable(new String[]{"Payment ID", "Tenant ID", "Tenant Name", "Month", "Amount", "Status"}, rows);
                    ConsoleUI.printInfo("Overdue payment records: " + rows.size()
                            + " | Total Amount: Rs. " + String.format(Locale.ROOT, "%.2f", total));
                }
            }
        }
    }

    private static void updateRoomRent() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE ROOM RENT");
        int roomId = readRoomId("Room ID");
        RoomDetails room = requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        double rent = readNonNegativeMoney("New room monthly rent (0 uses property fallback): ");
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "UPDATE rooms SET monthly_rent = ? WHERE room_id = ?")) {
            statement.setDouble(1, rent);
            statement.setInt(2, room.roomId);
            if (statement.executeUpdate() == 1) {
                ConsoleUI.printSuccess("Room rent updated for " + DisplayIdFormatter.formatRoomId(roomId) + ".");
            } else {
                ConsoleUI.printWarning("No room rent was updated.");
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void viewMonthlyRentOverview() {
        Landlord landlord = requireLogin();
        String monthText = readMonth().format(MONTH_FORMATTER);
        Map<String, Object> report = PAYMENT_SERVICE.getRentOverviewReport(monthText);
        ArrayList<Map<String, Object>> allRows = (ArrayList<Map<String, Object>>) report.get("tenants");
        ArrayList<Property> ownedProps = PROPERTY_SERVICE.getPropertiesByLandlord(landlord.getLandlordId());
        java.util.HashSet<Integer> ownedPropIds = new java.util.HashSet<>();
        for (int i = 0; i < ownedProps.size(); i++) {
            ownedPropIds.add(ownedProps.get(i).getPropertyId());
        }

        double expected = 0.0;
        double collected = 0.0;
        double pending = 0.0;
        List<String[]> tableRows = new ArrayList<>();
        ConsoleUI.printSubHeader("MONTHLY RENT OVERVIEW (" + monthText + ")");
        for (int i = 0; i < allRows.size(); i++) {
            Map<String, Object> row = allRows.get(i);
            int propId = ((Number) row.get("propertyId")).intValue();
            if (!ownedPropIds.contains(propId)) {
                continue;
            }
            double rent = ((Number) row.get("monthlyRent")).doubleValue();
            String status = String.valueOf(row.get("paymentStatus"));
            expected += rent;
            if ("Paid".equalsIgnoreCase(status)) {
                collected += rent;
            } else {
                pending += rent;
            }
            tableRows.add(new String[]{
                    DisplayIdFormatter.formatTenantId(((Number) row.get("tenantId")).intValue()),
                    String.valueOf(row.get("fullName")),
                    row.get("propertyName") + " / " + row.get("roomNumber"),
                    String.format(Locale.ROOT, "Rs. %.2f", rent),
                    status,
                    valueOrDash(String.valueOf(row.get("paymentMode")))
            });
        }
        if (tableRows.isEmpty()) {
            ConsoleUI.printInfo("No tenant rent records for this landlord.");
        } else {
            ConsoleUI.printTable(
                    new String[]{"Tenant ID", "Tenant Name", "Property / Room", "Rent", "Status", "Mode"},
                    tableRows);
            ConsoleUI.printInfo(String.format(Locale.ROOT,
                    "Summary (%s) -> Expected: Rs. %.2f | Collected: Rs. %.2f | Pending/Overdue: Rs. %.2f",
                    monthText, expected, collected, pending));
        }
    }

    private static BigDecimal rentTotalForMonth(YearMonth month) throws SQLException {
        Landlord landlord = requireLogin();
        String sql = "SELECT COALESCE(SUM(COALESCE(NULLIF(t.monthly_rent, 0), "
                + "NULLIF(r.monthly_rent, 0), p.monthly_rent)), 0) AS expected "
                + "FROM tenants t JOIN properties p ON p.property_id = t.property_id "
                + "JOIN rooms r ON r.room_id = t.room_id "
                + "WHERE p.landlord_id = ? AND t.tenant_status IN ('Active', 'Moved Out') "
                + "AND t.move_in_date <= ? AND (t.move_out_date IS NULL OR t.move_out_date >= ?)";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, landlord.getLandlordId());
            statement.setDate(2, Date.valueOf(month.atEndOfMonth()));
            statement.setDate(3, Date.valueOf(month.atDay(1)));
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getBigDecimal("expected");
            }
        }
    }

    private static BigDecimal collectedForMonth(YearMonth month) throws SQLException {
        Landlord landlord = requireLogin();
        String monthText = month.format(MONTH_FORMATTER);
        String sql = "SELECT COALESCE(SUM(pay.amount), 0) AS collected FROM payments pay "
                + "JOIN properties p ON p.property_id = pay.property_id "
                + "WHERE p.landlord_id = ? AND pay.payment_month = ? AND pay.payment_status = 'Paid'";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, landlord.getLandlordId());
            statement.setString(2, monthText);
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getBigDecimal("collected");
            }
        }
    }

    // =========================================================================
    // PAYMENT MANAGEMENT
    // =========================================================================

    private static void recordPayment() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("RECORD PAYMENT");
        Tenant tenant = promptPaymentTenant(landlord.getLandlordId());
        double amount = readPositiveMoney("Payment amount (suggested " + tenant.getMonthlyRent() + "): ");
        String date = readDate("Payment date (YYYY-MM-DD): ").toString();
        String month = readMonth().format(MONTH_FORMATTER);
        String mode = readChoice("Payment method", PaymentService.ALLOWED_MODES.toArray(new String[0]));
        String status = readChoice("Payment status", PaymentService.ALLOWED_STATUSES.toArray(new String[0]));
        String reference = optionalText("Transaction reference (required for Paid UPI/Bank Transfer): ");
        String remarks = optionalText("Remarks (optional): ");
        Payment payment = new Payment(tenant.getTenantId(), tenant.getPropertyId(), tenant.getRoomId(),
                amount, date, month, mode, reference, status, remarks);
        int paymentId = PAYMENT_SERVICE.recordPayment(payment);
        ConsoleUI.printSuccess("Payment recorded with ID " + DisplayIdFormatter.formatPaymentId(paymentId) + ".");
    }

    private static Tenant promptPaymentTenant(int landlordId) throws SQLException {
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlordId);
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        if ("Moved Out".equalsIgnoreCase(tenant.getTenantStatus())) {
            throw new IllegalArgumentException("A moved-out tenant cannot be selected for a new rent payment.");
        }
        tenant.setMonthlyRent(getEffectiveRent(tenantId, landlordId));
        return tenant;
    }

    private static double getEffectiveRent(int tenantId, int landlordId) throws SQLException {
        String sql = "SELECT COALESCE(NULLIF(t.monthly_rent, 0), NULLIF(r.monthly_rent, 0), "
                + "p.monthly_rent) AS effective_rent FROM tenants t "
                + "JOIN properties p ON p.property_id = t.property_id "
                + "JOIN rooms r ON r.room_id = t.room_id "
                + "WHERE t.tenant_id = ? AND p.landlord_id = ?";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, tenantId);
            statement.setInt(2, landlordId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Tenant assignment is no longer available.");
                }
                return rs.getDouble("effective_rent");
            }
        }
    }

    private static void viewPaymentHistory() {
        Landlord landlord = requireLogin();
        ArrayList<Payment> payments = PAYMENT_SERVICE.getPaymentsByLandlord(landlord.getLandlordId());
        printPaymentList(payments, "No payment records found.");
    }

    private static void viewPaymentsByTenant() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("PAYMENTS BY TENANT");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            ConsoleUI.printError("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
            return;
        }
        ArrayList<Payment> payments = PAYMENT_SERVICE.getPaymentsByTenant(tenantId);
        printPaymentList(payments, "No payment records found for tenant "
                + DisplayIdFormatter.formatTenantId(tenantId) + ".");
    }

    private static void searchPayment() {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("SEARCH PAYMENTS");
        String keyword = requiredText("Search by tenant, property, payment month, status, or reference: ");
        ArrayList<Payment> payments = PAYMENT_SERVICE.searchPaymentsByLandlord(landlord.getLandlordId(), keyword);
        printPaymentList(payments, "No matching payment records.");
    }

    private static void printPaymentList(ArrayList<Payment> payments, String emptyMessage) {
        if (payments.isEmpty()) {
            ConsoleUI.printInfo(emptyMessage);
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < payments.size(); i++) {
            Payment p = payments.get(i);
            rows.add(new String[]{
                    DisplayIdFormatter.formatPaymentId(p.getPaymentId()),
                    DisplayIdFormatter.formatTenantId(p.getTenantId()) + " " + p.getTenantName(),
                    valueOrDash(p.getPropertyName()) + " / " + valueOrDash(p.getRoomNumber()),
                    String.format(Locale.ROOT, "Rs. %.2f", p.getAmount()),
                    p.getPaymentDate(),
                    p.getPaymentMonth(),
                    p.getPaymentMode(),
                    p.getPaymentStatus(),
                    valueOrDash(p.getTransactionRef())
            });
        }
        ConsoleUI.printTable(
                new String[]{"Payment ID", "Tenant", "Property / Room", "Amount", "Date", "Month", "Mode", "Status", "Ref"},
                rows);
    }

    private static void updatePayment() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE PAYMENT");
        int paymentId = readPaymentId("Payment ID");
        Payment payment = getOwnedPayment(paymentId, landlord.getLandlordId());
        if (payment == null) {
            ConsoleUI.printError("Payment " + DisplayIdFormatter.formatPaymentId(paymentId) + " not found for this landlord.");
            return;
        }
        Tenant tenant = promptPaymentTenant(landlord.getLandlordId());
        payment.setTenantId(tenant.getTenantId());
        payment.setPropertyId(tenant.getPropertyId());
        payment.setRoomId(tenant.getRoomId());
        payment.setAmount(readPositiveMoney("Updated amount: "));
        payment.setPaymentDate(readDate("Payment date (YYYY-MM-DD): ").toString());
        payment.setPaymentMonth(readMonth().format(MONTH_FORMATTER));
        payment.setPaymentMode(readChoice("Payment method", PaymentService.ALLOWED_MODES.toArray(new String[0])));
        payment.setPaymentStatus(readChoice("Payment status", PaymentService.ALLOWED_STATUSES.toArray(new String[0])));
        payment.setTransactionRef(optionalText("Transaction reference: "));
        payment.setRemarks(optionalText("Remarks (optional): "));
        if (PAYMENT_SERVICE.updatePayment(payment)) {
            ConsoleUI.printSuccess("Payment " + DisplayIdFormatter.formatPaymentId(paymentId) + " updated.");
        } else {
            ConsoleUI.printWarning("Payment was not updated.");
        }
    }

    private static void updatePaymentStatus() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE PAYMENT STATUS");
        int paymentId = readPaymentId("Payment ID");
        if (getOwnedPayment(paymentId, landlord.getLandlordId()) == null) {
            ConsoleUI.printError("Payment " + DisplayIdFormatter.formatPaymentId(paymentId) + " not found for this landlord.");
            return;
        }
        String status = readChoice("New status", PaymentService.ALLOWED_STATUSES.toArray(new String[0]));
        if (PAYMENT_SERVICE.updatePaymentStatus(paymentId, status)) {
            ConsoleUI.printSuccess("Payment " + DisplayIdFormatter.formatPaymentId(paymentId) + " status updated to " + status + ".");
        } else {
            ConsoleUI.printWarning("Payment status was not updated.");
        }
    }

    private static void deletePayment() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("DELETE PAYMENT");
        int paymentId = readPaymentId("Payment ID to delete");
        if (getOwnedPayment(paymentId, landlord.getLandlordId()) == null) {
            ConsoleUI.printError("Payment " + DisplayIdFormatter.formatPaymentId(paymentId) + " not found for this landlord.");
            return;
        }
        if (!confirm("Delete payment " + DisplayIdFormatter.formatPaymentId(paymentId) + " permanently? (y/N): ")) {
            ConsoleUI.printInfo("Deletion cancelled.");
            return;
        }
        if (PAYMENT_SERVICE.deletePayment(paymentId)) {
            ConsoleUI.printSuccess("Payment " + DisplayIdFormatter.formatPaymentId(paymentId) + " deleted.");
        } else {
            ConsoleUI.printWarning("Payment was not deleted.");
        }
    }

    private static Payment getOwnedPayment(int paymentId, int landlordId) throws SQLException {
        String sql = "SELECT p.payment_id, p.tenant_id, t.full_name, p.property_id, pr.property_name, "
                + "p.room_id, r.room_number, p.amount, p.payment_date, p.payment_month, p.payment_mode, "
                + "p.transaction_ref, p.payment_status, p.remarks "
                + "FROM payments p JOIN tenants t ON t.tenant_id = p.tenant_id "
                + "JOIN properties pr ON pr.property_id = p.property_id "
                + "JOIN rooms r ON r.room_id = p.room_id "
                + "WHERE p.payment_id = ? AND pr.landlord_id = ?";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, paymentId);
            statement.setInt(2, landlordId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Payment payment = new Payment(paymentId, rs.getInt("tenant_id"), rs.getInt("property_id"),
                        rs.getInt("room_id"), rs.getDouble("amount"), rs.getDate("payment_date").toString(),
                        rs.getString("payment_month"), rs.getString("payment_mode"),
                        rs.getString("transaction_ref"), rs.getString("payment_status"),
                        rs.getString("remarks"), null);
                payment.setTenantName(rs.getString("full_name"));
                payment.setPropertyName(rs.getString("property_name"));
                payment.setRoomNumber(rs.getString("room_number"));
                return payment;
            }
        }
    }

    // =========================================================================
    // REMINDER MANAGEMENT
    // =========================================================================

    private static void addReminder() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ADD REMINDER");
        int tenantId = readOptionalTenantId("Tenant ID");
        if (tenantId > 0 && getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        String title = requiredText("Title: ");
        String message = requiredText("Description/message: ");
        Date dueDate = readDate("Due date (YYYY-MM-DD): ");
        String type = readChoice("Reminder type", REMINDER_TYPES);
        Reminder reminder = new Reminder(
                landlord.getLandlordId(),
                tenantId > 0 ? tenantId : null,
                title,
                message,
                dueDate,
                type,
                ReminderService.STATUS_PENDING
        );
        int reminderId = REMINDER_SERVICE.createReminder(reminder);
        ConsoleUI.printSuccess("Reminder added with ID " + DisplayIdFormatter.formatReminderId(reminderId) + ".");
    }

    private static void viewReminders() {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ALL REMINDERS");
        ArrayList<Reminder> list = REMINDER_SERVICE.getRemindersByLandlord(landlord.getLandlordId());
        printReminderList(list, "No reminders found.");
    }

    private static void searchReminders() {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("SEARCH REMINDERS");
        String keyword = requiredText("Search reminders by title, message, type, status, or tenant: ");
        ArrayList<Reminder> list = REMINDER_SERVICE.searchReminders(landlord.getLandlordId(), keyword);
        printReminderList(list, "No matching reminders.");
    }

    private static void viewUpcomingAndOverdueReminders() {
        Landlord landlord = requireLogin();
        ArrayList<Reminder> overdue = REMINDER_SERVICE.getOverdueReminders(landlord.getLandlordId());
        ArrayList<Reminder> upcoming = REMINDER_SERVICE.getUpcomingReminders(landlord.getLandlordId(), 7);
        ConsoleUI.printSubHeader("OVERDUE REMINDERS");
        printReminderList(overdue, "No overdue reminders.");
        ConsoleUI.printSubHeader("UPCOMING REMINDERS (NEXT 7 DAYS)");
        printReminderList(upcoming, "No upcoming reminders in the next 7 days.");
    }

    private static void printReminderList(ArrayList<Reminder> list, String emptyMessage) {
        if (list.isEmpty()) {
            ConsoleUI.printInfo(emptyMessage);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            Reminder r = list.get(i);
            String target = (r.getTenantId() != null && r.getTenantId() > 0)
                    ? DisplayIdFormatter.formatTenantId(r.getTenantId()) + " (" + valueOrDash(r.getTenantName()) + ")"
                    : "General";
            ConsoleUI.printCardHeader(DisplayIdFormatter.formatReminderId(r.getReminderId())
                    + " | " + r.getTitle() + " [" + r.getReminderStatus() + "]");
            ConsoleUI.printCardField("Due Date", String.valueOf(r.getDueDate()));
            ConsoleUI.printCardField("Type", r.getReminderType());
            ConsoleUI.printCardField("Target Tenant", target);
            ConsoleUI.printCardField("Message", r.getMessage());
            ConsoleUI.printCardFooter();
        }
    }

    private static void updateReminder() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE REMINDER");
        int reminderId = readReminderId("Reminder ID");
        Reminder existing = REMINDER_SERVICE.getReminderById(reminderId);
        if (existing == null || existing.getLandlordId() != landlord.getLandlordId()) {
            ConsoleUI.printError("Reminder " + DisplayIdFormatter.formatReminderId(reminderId) + " not found for this landlord.");
            return;
        }
        int tenantId = readOptionalTenantId("Tenant ID");
        if (tenantId > 0 && getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        existing.setTenantId(tenantId > 0 ? tenantId : null);
        existing.setTitle(requiredText("Updated title: "));
        existing.setMessage(requiredText("Updated description/message: "));
        existing.setDueDate(readDate("Updated due date (YYYY-MM-DD): "));
        existing.setReminderType(readChoice("Reminder type", REMINDER_TYPES));
        existing.setReminderStatus(readChoice("Reminder status", REMINDER_STATUSES));
        if (REMINDER_SERVICE.updateReminder(existing)) {
            ConsoleUI.printSuccess("Reminder " + DisplayIdFormatter.formatReminderId(reminderId) + " updated.");
        } else {
            ConsoleUI.printWarning("Reminder was not updated.");
        }
    }

    private static void deleteReminder() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("DELETE REMINDER");
        int reminderId = readReminderId("Reminder ID to delete");
        Reminder existing = REMINDER_SERVICE.getReminderById(reminderId);
        if (existing == null || existing.getLandlordId() != landlord.getLandlordId()) {
            ConsoleUI.printError("Reminder " + DisplayIdFormatter.formatReminderId(reminderId) + " not found for this landlord.");
            return;
        }
        if (!confirm("Delete reminder " + DisplayIdFormatter.formatReminderId(reminderId) + "? (y/N): ")) {
            ConsoleUI.printInfo("Deletion cancelled.");
            return;
        }
        if (REMINDER_SERVICE.deleteReminder(reminderId)) {
            ConsoleUI.printSuccess("Reminder " + DisplayIdFormatter.formatReminderId(reminderId) + " deleted.");
        } else {
            ConsoleUI.printWarning("Reminder was not deleted.");
        }
    }

    private static void toggleReminderStatus() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("TOGGLE REMINDER STATUS");
        int reminderId = readReminderId("Reminder ID");
        Reminder existing = REMINDER_SERVICE.getReminderById(reminderId);
        if (existing == null || existing.getLandlordId() != landlord.getLandlordId()) {
            ConsoleUI.printError("Reminder " + DisplayIdFormatter.formatReminderId(reminderId) + " not found for this landlord.");
            return;
        }
        String current = existing.getReminderStatus();
        String next;
        if (ReminderService.STATUS_PENDING.equalsIgnoreCase(current)) {
            next = ReminderService.STATUS_SENT;
        } else if (ReminderService.STATUS_SENT.equalsIgnoreCase(current)) {
            next = ReminderService.STATUS_COMPLETED;
        } else {
            next = ReminderService.STATUS_PENDING;
        }
        if (REMINDER_SERVICE.updateStatus(reminderId, next)) {
            ConsoleUI.printSuccess("Reminder " + DisplayIdFormatter.formatReminderId(reminderId)
                    + " status changed from " + current + " to " + next + ".");
        } else {
            ConsoleUI.printWarning("Reminder status was not changed.");
        }
    }

    // =========================================================================
    // DASHBOARD & REPORTS
    // =========================================================================

    private static void showPortfolioOverview() {
        Landlord landlord = requireLogin();
        DashboardStats stats = DASHBOARD_SERVICE.getStats(landlord.getLandlordId());
        ConsoleUI.printCardHeader("PORTFOLIO OVERVIEW (" + DisplayIdFormatter.formatLandlordId(landlord.getLandlordId()) + ")");
        ConsoleUI.printCardField("Total Properties", String.valueOf(stats.getTotalProperties()));
        ConsoleUI.printCardField("Total Rooms", String.valueOf(stats.getTotalRooms()));
        ConsoleUI.printCardField("Occupied Rooms", String.valueOf(stats.getOccupiedRooms()));
        ConsoleUI.printCardField("Vacant Rooms", String.valueOf(stats.getVacantRooms()));
        ConsoleUI.printCardField("Total Tenants", String.valueOf(stats.getTotalTenants()));
        ConsoleUI.printCardField("Rent Collected", String.format(Locale.ROOT, "Rs. %.2f", stats.getRentCollected()));
        ConsoleUI.printCardField("Pending/Overdue", String.format(Locale.ROOT, "Rs. %.2f", stats.getPendingRent()));
        ConsoleUI.printCardFooter();
    }

    private static void showPropertyBreakdown() {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("PROPERTY OCCUPANCY BREAKDOWN");
        ArrayList<PropertyOverviewDTO> list = DASHBOARD_SERVICE.getPropertyOverview(landlord.getLandlordId());
        if (list.isEmpty()) {
            ConsoleUI.printInfo("No properties found.");
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            PropertyOverviewDTO p = list.get(i);
            rows.add(new String[]{
                    DisplayIdFormatter.formatPropertyId(p.getPropertyId()),
                    p.getPropertyName(),
                    p.getPropertyType(),
                    p.getLocation(),
                    String.valueOf(p.getTotalRooms()),
                    String.valueOf(p.getOccupiedRooms()),
                    String.valueOf(p.getVacantRooms())
            });
        }
        ConsoleUI.printTable(
                new String[]{"Property ID", "Property Name", "Type", "Location", "Total", "Occupied", "Vacant"},
                rows);
    }

    private static void showPaymentsReport() {
        Landlord landlord = requireLogin();
        ArrayList<PaymentRecordDTO> recent = DASHBOARD_SERVICE.getRecentPayments(landlord.getLandlordId(), 5);
        ArrayList<PaymentRecordDTO> pending = DASHBOARD_SERVICE.getPendingRent(landlord.getLandlordId());
        ConsoleUI.printSubHeader("RECENT PAYMENTS (TOP 5)");
        if (recent.isEmpty()) {
            ConsoleUI.printInfo("No payment records.");
        } else {
            List<String[]> recentRows = new ArrayList<>();
            for (int i = 0; i < recent.size(); i++) {
                PaymentRecordDTO pr = recent.get(i);
                recentRows.add(new String[]{
                        DisplayIdFormatter.formatPaymentId(pr.getPaymentId()),
                        pr.getTenantName(),
                        pr.getPropertyName(),
                        String.format(Locale.ROOT, "Rs. %.2f", pr.getAmount()),
                        String.valueOf(pr.getPaymentDate()),
                        pr.getPaymentMonth(),
                        pr.getPaymentStatus()
                });
            }
            ConsoleUI.printTable(
                    new String[]{"Payment ID", "Tenant", "Property", "Amount", "Date", "Month", "Status"},
                    recentRows);
        }
        ConsoleUI.printSubHeader("PENDING / OVERDUE RENT");
        if (pending.isEmpty()) {
            ConsoleUI.printInfo("No pending or overdue rent records.");
        } else {
            List<String[]> pendingRows = new ArrayList<>();
            for (int i = 0; i < pending.size(); i++) {
                PaymentRecordDTO pr = pending.get(i);
                pendingRows.add(new String[]{
                        DisplayIdFormatter.formatPaymentId(pr.getPaymentId()),
                        pr.getTenantName(),
                        pr.getPropertyName(),
                        String.format(Locale.ROOT, "Rs. %.2f", pr.getAmount()),
                        String.valueOf(pr.getPaymentDate()),
                        pr.getPaymentMonth(),
                        pr.getPaymentStatus()
                });
            }
            ConsoleUI.printTable(
                    new String[]{"Payment ID", "Tenant", "Property", "Amount", "Date", "Month", "Status"},
                    pendingRows);
        }
    }

    private static void showUpcomingRemindersReport() {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPCOMING REMINDERS REPORT");
        ArrayList<ReminderDTO> upcoming = DASHBOARD_SERVICE.getUpcomingReminders(landlord.getLandlordId(), 10);
        if (upcoming.isEmpty()) {
            ConsoleUI.printInfo("No upcoming reminders.");
            return;
        }
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < upcoming.size(); i++) {
            ReminderDTO r = upcoming.get(i);
            rows.add(new String[]{
                    DisplayIdFormatter.formatReminderId(r.getReminderId()),
                    r.getReminderType(),
                    r.getTitle(),
                    r.getRelatedTo(),
                    String.valueOf(r.getDueDate()),
                    r.getReminderStatus()
            });
        }
        ConsoleUI.printTable(new String[]{"Reminder ID", "Type", "Title", "Related To", "Due Date", "Status"}, rows);
    }

    private static void showPaymentStatistics() {
        Landlord landlord = requireLogin();
        Map<String, Object> stats = PAYMENT_SERVICE.getDashboardStats(landlord.getLandlordId());
        ConsoleUI.printCardHeader("PAYMENT STATISTICS");
        ConsoleUI.printCardField("Rent Collected", String.format(Locale.ROOT, "Rs. %.2f",
                ((Number) stats.get("totalRentCollected")).doubleValue()));
        ConsoleUI.printCardField("Paid Payments", String.valueOf(stats.get("successfulPaymentCount")));
        ConsoleUI.printCardField("Pending Payments", String.valueOf(stats.get("pendingPaymentCount")));
        ConsoleUI.printCardField("Overdue Payments", String.valueOf(stats.get("overduePaymentCount")));
        ConsoleUI.printCardField("Overdue Amount", String.format(Locale.ROOT, "Rs. %.2f",
                ((Number) stats.get("overdueAmount")).doubleValue()));
        ConsoleUI.printCardFooter();
    }

    private static void showReminderStatistics() {
        Landlord landlord = requireLogin();
        Map<String, Integer> stats = REMINDER_SERVICE.calculateReminderStats(landlord.getLandlordId());
        ConsoleUI.printCardHeader("REMINDER STATISTICS");
        ConsoleUI.printCardField("Total Reminders", String.valueOf(stats.get("total")));
        ConsoleUI.printCardField("Pending / Active", String.valueOf(stats.get("pending")));
        ConsoleUI.printCardField("Upcoming (7 Days)", String.valueOf(stats.get("upcoming")));
        ConsoleUI.printCardField("Overdue", String.valueOf(stats.get("overdue")));
        ConsoleUI.printCardField("Completed/Resolved", String.valueOf(stats.get("completed")));
        ConsoleUI.printCardFooter();
    }

    // =========================================================================
    // CONNECTION REQUESTS & ROOM ASSIGNMENT
    // =========================================================================

    private static void viewAllConnectionRequests() throws SQLException {
        Landlord landlord = requireLogin();
        printConnectionRequests(CONNECTION_SERVICE.getIncomingRequestsForLandlord(landlord.getLandlordId()));
    }

    private static void viewPendingConnectionRequests() throws SQLException {
        Landlord landlord = requireLogin();
        printConnectionRequests(CONNECTION_SERVICE.getRequestsByStatus(
                landlord.getLandlordId(), ConnectionRequest.STATUS_PENDING));
    }

    private static void submitConnectionRequest() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("SUBMIT CONNECTION REQUEST");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        int propertyId = readPropertyId("Target Property ID");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        int roomId = readRoomId("Target Vacant Room ID");
        RoomDetails room = requireOwnedRoom(roomId, landlord.getLandlordId(), true);
        if (room.propertyId != propertyId) {
            throw new IllegalArgumentException("The selected room does not belong to that property.");
        }
        Date requestDate = readDateOrDefault("Request date (YYYY-MM-DD, Enter for today): ");
        String remarks = optionalText("Remarks (optional): ");
        ConnectionRequest request = new ConnectionRequest(
                tenantId, landlord.getLandlordId(), propertyId, roomId, requestDate, remarks);
        int requestId = CONNECTION_SERVICE.submitConnectionRequest(request);
        ConsoleUI.printSuccess("Connection request created as "
                + DisplayIdFormatter.formatConnectionRequestId(requestId) + " (Status: PENDING).");
    }

    private static void approveConnectionRequest() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("APPROVE CONNECTION REQUEST");
        int requestId = readConnectionRequestId("Connection Request ID to approve");
        Date moveIn = readDateOrDefault("Move-in date (YYYY-MM-DD, Enter for today): ");
        Double rent = readOptionalNonNegativeMoney("Agreed monthly rent (Enter for room default): ");
        boolean approved = CONNECTION_SERVICE.approveConnectionRequest(
                requestId, landlord.getLandlordId(), moveIn, rent);
        if (approved) {
            ConsoleUI.printSuccess("Request " + DisplayIdFormatter.formatConnectionRequestId(requestId)
                    + " APPROVED. Room marked Occupied and tenant activated.");
        } else {
            ConsoleUI.printWarning("Approval did not complete.");
        }
    }

    private static void rejectConnectionRequest() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("REJECT CONNECTION REQUEST");
        int requestId = readConnectionRequestId("Connection Request ID to reject");
        String reason = requiredText("Rejection reason: ");
        boolean rejected = CONNECTION_SERVICE.rejectConnectionRequest(
                requestId, landlord.getLandlordId(), reason);
        if (rejected) {
            ConsoleUI.printSuccess("Request " + DisplayIdFormatter.formatConnectionRequestId(requestId) + " REJECTED.");
        } else {
            ConsoleUI.printWarning("Rejection failed.");
        }
    }

    private static void viewConnectionRequestSummary() throws SQLException {
        Landlord landlord = requireLogin();
        HashMap<String, Integer> summary = CONNECTION_SERVICE.getRequestStatusSummary(landlord.getLandlordId());
        ConsoleUI.printCardHeader("CONNECTION REQUEST SUMMARY");
        for (Map.Entry<String, Integer> entry : summary.entrySet()) {
            ConsoleUI.printCardField(entry.getKey(), String.valueOf(entry.getValue()));
        }
        ConsoleUI.printCardFooter();
    }

    private static void printConnectionRequests(ArrayList<ConnectionRequest> requests) {
        if (requests.isEmpty()) {
            ConsoleUI.printInfo("No connection requests found.");
            return;
        }
        for (int i = 0; i < requests.size(); i++) {
            ConnectionRequest r = requests.get(i);
            ConsoleUI.printCardHeader(DisplayIdFormatter.formatConnectionRequestId(r.getRequestId())
                    + " | Status: " + r.getRequestStatus() + " | Date: " + r.getRequestDate());
            ConsoleUI.printCardField("Tenant", DisplayIdFormatter.formatTenantId(r.getTenantId())
                    + " - " + valueOrDash(r.getTenantName()));
            ConsoleUI.printCardField("Contact", valueOrDash(r.getTenantPhone()) + " | " + valueOrDash(r.getTenantEmail()));
            ConsoleUI.printCardField("Property", DisplayIdFormatter.formatPropertyId(r.getPropertyId())
                    + " - " + valueOrDash(r.getPropertyName()));
            ConsoleUI.printCardField("Target Room", DisplayIdFormatter.formatRoomId(r.getRoomId())
                    + " (" + valueOrDash(r.getRoomNumber()) + ", " + valueOrDash(r.getRoomStatus())
                    + ", Rs. " + String.format(Locale.ROOT, "%.2f", r.getRoomMonthlyRent()) + ")");
            if (r.getRemarks() != null && !r.getRemarks().isEmpty()) {
                ConsoleUI.printCardField("Remarks", r.getRemarks());
            }
            ConsoleUI.printCardFooter();
        }
    }

    // =========================================================================
    // MAINTENANCE COMPLAINTS
    // =========================================================================

    private static void viewLandlordComplaints() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ALL MAINTENANCE COMPLAINTS");
        printComplaints(COMPLAINT_SERVICE.getComplaintsForLandlord(landlord.getLandlordId()));
    }

    private static void submitMaintenanceComplaint() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("SUBMIT MAINTENANCE COMPLAINT");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        String category = readChoice("Category", MaintenanceComplaintService.ALLOWED_CATEGORIES);
        String description = requiredText("Description (min 5 chars): ");
        Date submissionDate = readDateOrDefault("Submission date (YYYY-MM-DD, Enter for today): ");
        int cid = COMPLAINT_SERVICE.submitComplaintForTenant(tenantId, category, description, submissionDate);
        ConsoleUI.printSuccess("Maintenance complaint submitted as "
                + DisplayIdFormatter.formatComplaintId(cid) + ".");
    }

    private static void viewTenantComplaints() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("COMPLAINTS BY TENANT");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        printComplaints(COMPLAINT_SERVICE.getComplaintsForTenant(tenantId));
    }

    private static void updateComplaintStatus() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE COMPLAINT STATUS");
        int complaintId = readComplaintId("Complaint ID");
        String newStatus = readChoice("Complaint status", MaintenanceComplaintService.ALLOWED_STATUSES);
        String notes = optionalText("Resolution notes (optional): ");
        boolean updated = COMPLAINT_SERVICE.updateComplaintStatus(
                complaintId, landlord.getLandlordId(), newStatus, notes);
        if (updated) {
            ConsoleUI.printSuccess("Complaint " + DisplayIdFormatter.formatComplaintId(complaintId)
                    + " updated to " + newStatus + ".");
        } else {
            ConsoleUI.printWarning("Complaint was not updated.");
        }
    }

    private static void viewComplaintSummary() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printCardHeader("MAINTENANCE COMPLAINT SUMMARY");
        ConsoleUI.printCardField("Status Summary", String.valueOf(COMPLAINT_SERVICE.getStatusSummary(landlord.getLandlordId())));
        ConsoleUI.printCardField("Category Breakdown", String.valueOf(COMPLAINT_SERVICE.getCategoryBreakdown(landlord.getLandlordId())));
        ConsoleUI.printCardFooter();
    }

    private static void printComplaints(ArrayList<MaintenanceComplaint> list) {
        if (list.isEmpty()) {
            ConsoleUI.printInfo("No maintenance complaints found.");
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            MaintenanceComplaint c = list.get(i);
            ConsoleUI.printCardHeader(DisplayIdFormatter.formatComplaintId(c.getComplaintId())
                    + " | " + c.getCategory() + " [" + c.getComplaintStatus() + "]");
            ConsoleUI.printCardField("Submitted Date", String.valueOf(c.getSubmissionDate()));
            ConsoleUI.printCardField("Tenant", DisplayIdFormatter.formatTenantId(c.getTenantId())
                    + " - " + valueOrDash(c.getTenantName()));
            ConsoleUI.printCardField("Property / Room", valueOrDash(c.getPropertyName())
                    + " (" + DisplayIdFormatter.formatPropertyId(c.getPropertyId()) + ")"
                    + " / Room " + valueOrDash(c.getRoomNumber())
                    + " (" + DisplayIdFormatter.formatRoomId(c.getRoomId()) + ")");
            ConsoleUI.printCardField("Description", c.getDescription());
            if (c.getResolutionNotes() != null && !c.getResolutionNotes().isEmpty()) {
                ConsoleUI.printCardField("Resolution Notes", c.getResolutionNotes());
            }
            ConsoleUI.printCardFooter();
        }
    }

    // =========================================================================
    // RENTAL AGREEMENTS
    // =========================================================================

    private static void createRentalAgreement() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("CREATE RENTAL AGREEMENT");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        Date start = readDate("Start date (YYYY-MM-DD): ");
        Date end = readDate("End date (YYYY-MM-DD): ");
        String status = readChoice("Agreement status", RentalAgreementService.ALLOWED_STATUSES);
        String terms = optionalText("Terms summary (optional): ");
        int aid = AGREEMENT_SERVICE.createAgreementForTenant(
                landlord.getLandlordId(), tenantId, start, end, status, terms);
        ConsoleUI.printSuccess("Rental agreement created as " + DisplayIdFormatter.formatAgreementId(aid) + ".");
    }

    private static void viewLandlordAgreements() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ALL RENTAL AGREEMENTS");
        printAgreements(AGREEMENT_SERVICE.getAgreementsForLandlord(landlord.getLandlordId()));
    }

    private static void updateAgreementStatus() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPDATE AGREEMENT STATUS");
        int agreementId = readAgreementId("Agreement ID");
        String nextStatus = readChoice("Agreement status", RentalAgreementService.ALLOWED_STATUSES);
        boolean updated = AGREEMENT_SERVICE.updateAgreementStatus(
                agreementId, landlord.getLandlordId(), nextStatus);
        if (updated) {
            ConsoleUI.printSuccess("Agreement " + DisplayIdFormatter.formatAgreementId(agreementId)
                    + " updated to " + nextStatus + ".");
        } else {
            ConsoleUI.printWarning("Agreement was not updated.");
        }
    }

    private static void viewTenantAgreements() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("AGREEMENTS BY TENANT");
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        printAgreements(AGREEMENT_SERVICE.getAgreementsForTenant(tenantId));
    }

    private static void viewAgreementSummary() throws SQLException {
        Landlord landlord = requireLogin();
        HashMap<String, Integer> summary = AGREEMENT_SERVICE.getAgreementStatusSummary(landlord.getLandlordId());
        ConsoleUI.printCardHeader("RENTAL AGREEMENT SUMMARY");
        for (Map.Entry<String, Integer> entry : summary.entrySet()) {
            ConsoleUI.printCardField(entry.getKey(), String.valueOf(entry.getValue()));
        }
        ConsoleUI.printCardFooter();
    }

    private static void printAgreements(ArrayList<RentalAgreement> agreements) {
        if (agreements.isEmpty()) {
            ConsoleUI.printInfo("No rental agreement records found.");
            return;
        }
        for (int i = 0; i < agreements.size(); i++) {
            RentalAgreement a = agreements.get(i);
            ConsoleUI.printCardHeader(DisplayIdFormatter.formatAgreementId(a.getAgreementId())
                    + " | Status: " + a.getAgreementStatus() + " | Term: " + a.getStartDate() + " to " + a.getEndDate());
            ConsoleUI.printCardField("Tenant", DisplayIdFormatter.formatTenantId(a.getTenantId())
                    + " - " + valueOrDash(a.getTenantName()));
            ConsoleUI.printCardField("Landlord", DisplayIdFormatter.formatLandlordId(a.getLandlordId())
                    + " - " + valueOrDash(a.getLandlordName()));
            ConsoleUI.printCardField("Property / Room", valueOrDash(a.getPropertyName())
                    + " (" + DisplayIdFormatter.formatPropertyId(a.getPropertyId()) + ")"
                    + " / Room " + valueOrDash(a.getRoomNumber())
                    + " (" + DisplayIdFormatter.formatRoomId(a.getRoomId()) + ")");
            ConsoleUI.printCardField("Monthly Rent", String.format(Locale.ROOT, "Rs. %.2f", a.getMonthlyRent()));
            ConsoleUI.printCardField("Security Deposit", String.format(Locale.ROOT, "Rs. %.2f", a.getSecurityDeposit()));
            if (a.getTermsSummary() != null && !a.getTermsSummary().isEmpty()) {
                ConsoleUI.printCardField("Terms Summary", a.getTermsSummary());
            }
            ConsoleUI.printCardFooter();
        }
    }

    // =========================================================================
    // ROOM VERIFICATION & DEPOSIT SETTLEMENT
    // =========================================================================

    private static void uploadMoveInPhoto() throws SQLException, IOException {
        uploadVerificationPhoto(RoomInspection.TYPE_MOVE_IN);
    }

    private static void uploadMoveOutPhoto() throws SQLException, IOException {
        uploadVerificationPhoto(RoomInspection.TYPE_MOVE_OUT);
    }

    private static void uploadVerificationPhoto(String inspectionType) throws SQLException, IOException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("UPLOAD " + inspectionType + " PHOTO");
        int roomId = readRoomId("Room ID");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        int tenantId = readOptionalTenantId("Tenant ID");
        if (tenantId > 0 && getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        String sourcePath = requiredText("Source image file path (jpg/jpeg/png/gif/bmp/webp): ");
        String dateStr = readDateOrDefault("Inspection date (YYYY-MM-DD, Enter for today): ").toString();
        String caption = optionalText("Photo caption / area (optional): ");

        InspectionPhoto saved = VERIFICATION_SERVICE.uploadRoomPhoto(
                roomId, tenantId, landlord.getLandlordId(), inspectionType, sourcePath, dateStr, caption, false);
        ConsoleUI.printSuccess("Photo " + DisplayIdFormatter.formatPhotoId(saved.getPhotoId())
                + " (" + DisplayIdFormatter.formatInspectionId(saved.getInspectionId()) + ") stored at: "
                + saved.getStoredFilePath());
        ConsoleUI.printInfo("DB Status: " + VERIFICATION_SERVICE.getLastDbStatusMessage());
        if (confirm("Delete original source file? (y/N): ")) {
            File orig = new File(sourcePath.trim().replace("\"", ""));
            boolean deleted = VERIFICATION_SERVICE.getFileManager().deleteOriginalIfConfirmed(orig, true);
            if (deleted) {
                ConsoleUI.printSuccess("Original file deleted.");
            } else {
                ConsoleUI.printWarning("Could not delete original file.");
            }
        }
    }

    private static void viewMoveInPhotos() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("VIEW MOVE-IN PHOTOS & CONFIRM CONDITION");
        int roomId = readRoomId("Room ID");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        List<InspectionPhoto> photos = VERIFICATION_SERVICE.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_IN);
        if (photos.isEmpty()) {
            ConsoleUI.printInfo("No Move-In photos found for Room " + DisplayIdFormatter.formatRoomId(roomId) + ".");
            return;
        }
        printPhotoTable(photos);
        int tenantId = readOptionalTenantId("Tenant ID to confirm Move-In condition");
        if (tenantId > 0) {
            if (getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
                throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
            }
            boolean confirmed = VERIFICATION_SERVICE.confirmMoveInCondition(roomId, tenantId);
            if (confirmed) {
                ConsoleUI.printSuccess("Move-in condition confirmed for Tenant "
                        + DisplayIdFormatter.formatTenantId(tenantId)
                        + " on Room " + DisplayIdFormatter.formatRoomId(roomId) + ".");
            } else {
                ConsoleUI.printWarning("Could not confirm move-in condition (check tenant assignment).");
            }
        }
    }

    private static void viewMoveOutPhotos() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("MOVE-IN VS MOVE-OUT COMPARISON PHOTOS");
        int roomId = readRoomId("Room ID");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        List<InspectionPhoto> initial = VERIFICATION_SERVICE.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_IN);
        List<InspectionPhoto> finalPhotos = VERIFICATION_SERVICE.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_OUT);
        ConsoleUI.printSectionTitle("INITIAL (MOVE_IN) PHOTOS (" + initial.size() + ")");
        if (initial.isEmpty()) {
            ConsoleUI.printInfo("No Move-In photos recorded.");
        } else {
            printPhotoTable(initial);
        }
        ConsoleUI.printSectionTitle("FINAL (MOVE_OUT) PHOTOS (" + finalPhotos.size() + ")");
        if (finalPhotos.isEmpty()) {
            ConsoleUI.printInfo("No Move-Out photos recorded.");
        } else {
            printPhotoTable(finalPhotos);
        }
    }

    private static void printPhotoTable(List<InspectionPhoto> photos) {
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < photos.size(); i++) {
            InspectionPhoto p = photos.get(i);
            rows.add(new String[]{
                    DisplayIdFormatter.formatPhotoId(p.getPhotoId()),
                    DisplayIdFormatter.formatInspectionId(p.getInspectionId()),
                    String.valueOf(p.getCapturedDate()),
                    valueOrDash(p.getCaption()),
                    p.getStoredFilePath()
            });
        }
        ConsoleUI.printTable(new String[]{"Photo ID", "Inspection", "Captured", "Caption", "Stored Path"}, rows);
    }

    private static void recordRoomDamage() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("RECORD DAMAGE REPORT");
        int roomId = readRoomId("Room ID");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        int tenantId = readOptionalTenantId("Tenant ID");
        if (tenantId > 0 && getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        String desc = requiredText("Damage description (min 3 chars): ");
        String severity = readChoice("Severity", new String[]{
                DamageReport.SEVERITY_MINOR, DamageReport.SEVERITY_MODERATE, DamageReport.SEVERITY_MAJOR});
        double cost = readNonNegativeMoney("Estimated repair cost: ");
        String dateStr = readDateOrDefault("Inspection date (YYYY-MM-DD, Enter for today): ").toString();
        String details = optionalText("Additional inspection notes (optional): ");
        DamageReport report = VERIFICATION_SERVICE.recordDamageReport(
                roomId, tenantId, landlord.getLandlordId(), desc, cost, dateStr, severity, details);
        ConsoleUI.printSuccess("Damage report recorded: " + report);
        ConsoleUI.printInfo("DB Status: " + VERIFICATION_SERVICE.getLastDbStatusMessage());
    }

    private static void viewRoomInspectionReport() throws SQLException, IOException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("ROOM INSPECTION REPORT");
        int roomId = readRoomId("Room ID");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        System.out.println();
        System.out.println(VERIFICATION_SERVICE.buildAndSaveInspectionReportText(roomId));
    }

    private static void manageRoomDisputes() throws SQLException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("MANAGE TENANT DISPUTES");
        int roomId = readRoomId("Room ID");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        ConsoleUI.printMenuOption(1, "View Disputes for Room");
        ConsoleUI.printMenuOption(2, "Raise Dispute for Tenant");
        ConsoleUI.printMenuOption(3, "Update Dispute Status");
        ConsoleUI.printThinSeparator();
        int action = readInt("Select action (1-3): ");
        switch (action) {
            case 1 -> {
                List<TenantDispute> list = VERIFICATION_SERVICE.getDisputesByRoom(roomId);
                if (list.isEmpty()) {
                    ConsoleUI.printInfo("No disputes found for Room " + DisplayIdFormatter.formatRoomId(roomId) + ".");
                } else {
                    for (int i = 0; i < list.size(); i++) {
                        System.out.println("  " + list.get(i));
                    }
                }
            }
            case 2 -> {
                int tenantId = readTenantId("Tenant ID");
                if (getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
                    throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
                }
                List<DamageReport> damages = VERIFICATION_SERVICE.getDamageReportsByRoom(roomId);
                if (damages.isEmpty()) {
                    ConsoleUI.printInfo("No damage reports exist for Room " + DisplayIdFormatter.formatRoomId(roomId) + ".");
                    return;
                }
                for (int i = 0; i < damages.size(); i++) {
                    System.out.println("  " + damages.get(i));
                }
                int damageId = readDamageReportId("Damage Report ID to dispute");
                String reason = requiredText("Dispute reason (min 5 chars): ");
                double proposed = readNonNegativeMoney("Proposed fair repair cost: ");
                String dateStr = readDateOrDefault("Date raised (YYYY-MM-DD, Enter for today): ").toString();
                TenantDispute dispute = VERIFICATION_SERVICE.raiseDispute(
                        roomId, tenantId, damageId, reason, proposed, dateStr);
                ConsoleUI.printSuccess("Dispute raised: " + dispute);
            }
            case 3 -> {
                List<TenantDispute> existing = VERIFICATION_SERVICE.getDisputesByRoom(roomId);
                if (existing.isEmpty()) {
                    ConsoleUI.printInfo("No disputes found for Room " + DisplayIdFormatter.formatRoomId(roomId) + ".");
                    return;
                }
                for (int i = 0; i < existing.size(); i++) {
                    System.out.println("  " + existing.get(i));
                }
                int disputeId = readDisputeId("Dispute ID");
                boolean owned = false;
                for (int i = 0; i < existing.size(); i++) {
                    if (existing.get(i).getDisputeId() == disputeId) {
                        owned = true;
                        break;
                    }
                }
                if (!owned) {
                    throw new IllegalArgumentException("Dispute " + DisplayIdFormatter.formatDisputeId(disputeId)
                            + " does not belong to Room " + DisplayIdFormatter.formatRoomId(roomId) + ".");
                }
                String status = readChoice("New dispute status", new String[]{
                        TenantDispute.STATUS_OPEN, TenantDispute.STATUS_UNDER_REVIEW,
                        TenantDispute.STATUS_RESOLVED, TenantDispute.STATUS_REJECTED});
                String notes = optionalText("Resolution notes (optional): ");
                boolean ok = VERIFICATION_SERVICE.updateDisputeStatus(disputeId, status, notes);
                if (ok) {
                    ConsoleUI.printSuccess("Dispute " + DisplayIdFormatter.formatDisputeId(disputeId) + " status updated.");
                } else {
                    ConsoleUI.printWarning("Dispute not found.");
                }
            }
            default -> ConsoleUI.printError("Invalid sub-option.");
        }
    }

    private static void manageDepositSettlement() throws SQLException, IOException {
        Landlord landlord = requireLogin();
        ConsoleUI.printSubHeader("SECURITY DEPOSIT SETTLEMENT");
        int roomId = readRoomId("Room ID");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        int tenantId = readTenantId("Tenant ID");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant " + DisplayIdFormatter.formatTenantId(tenantId) + " not found for this landlord.");
        }
        ConsoleUI.printMenuOption(1, "Calculate & Save Deposit Settlement");
        ConsoleUI.printMenuOption(2, "View Deposit Settlements");
        ConsoleUI.printMenuOption(3, "Update Refund Status");
        ConsoleUI.printThinSeparator();
        int action = readInt("Select action (1-3): ");
        switch (action) {
            case 1 -> {
                Double depositOverride = readOptionalNonNegativeMoney(
                        "Security deposit override (Enter to load from tenant record ["
                                + String.format(Locale.ROOT, "%.2f", tenant.getSecurityDeposit()) + "]): ");
                double extraDed = readNonNegativeMoney("Additional deductions (0 if none): ");
                String reason = extraDed > 0 ? requiredText("Reason for additional deduction: ") : "";
                String status = readChoice("Refund status", new String[]{
                        DepositSettlement.REFUND_PENDING, DepositSettlement.REFUND_ON_HOLD,
                        DepositSettlement.REFUND_APPROVED, DepositSettlement.REFUND_COMPLETED});
                String dateStr = readDateOrDefault("Settlement date (YYYY-MM-DD, Enter for today): ").toString();
                DepositSettlement settlement = VERIFICATION_SERVICE.calculateAndSaveDepositSettlement(
                        tenantId, roomId, depositOverride, extraDed, reason, status, dateStr);
                System.out.println();
                System.out.println(VERIFICATION_SERVICE.formatSettlementSummary(settlement));
                ConsoleUI.printInfo("DB Status: " + VERIFICATION_SERVICE.getLastDbStatusMessage());
            }
            case 2 -> {
                List<DepositSettlement> list = VERIFICATION_SERVICE.getSettlementsByTenantOrRoom(tenantId, roomId);
                if (list.isEmpty()) {
                    ConsoleUI.printInfo("No deposit settlements found.");
                } else {
                    for (int i = 0; i < list.size(); i++) {
                        System.out.println();
                        System.out.println(VERIFICATION_SERVICE.formatSettlementSummary(list.get(i)));
                    }
                }
            }
            case 3 -> {
                List<DepositSettlement> existing = VERIFICATION_SERVICE.getSettlementsByTenantOrRoom(tenantId, roomId);
                if (existing.isEmpty()) {
                    ConsoleUI.printInfo("No settlement records found.");
                    return;
                }
                for (int i = 0; i < existing.size(); i++) {
                    System.out.println("  " + existing.get(i));
                }
                int settlementId = readDepositSettlementId("Settlement ID");
                boolean owned = false;
                for (int i = 0; i < existing.size(); i++) {
                    if (existing.get(i).getSettlementId() == settlementId) {
                        owned = true;
                        break;
                    }
                }
                if (!owned) {
                    throw new IllegalArgumentException("Settlement "
                            + DisplayIdFormatter.formatDepositSettlementId(settlementId)
                            + " does not belong to this room/tenant.");
                }
                String newStatus = readChoice("New refund status", new String[]{
                        DepositSettlement.REFUND_PENDING, DepositSettlement.REFUND_ON_HOLD,
                        DepositSettlement.REFUND_APPROVED, DepositSettlement.REFUND_COMPLETED});
                boolean updated = VERIFICATION_SERVICE.updateSettlementRefundStatus(settlementId, newStatus);
                if (updated) {
                    ConsoleUI.printSuccess("Refund status updated for "
                            + DisplayIdFormatter.formatDepositSettlementId(settlementId) + ".");
                } else {
                    ConsoleUI.printWarning("Settlement not found.");
                }
            }
            default -> ConsoleUI.printError("Invalid sub-option.");
        }
    }

    // =========================================================================
    // OWNERSHIP & INPUT HELPERS
    // =========================================================================

    private static void requireOwnedProperty(int propertyId, int landlordId) {
        if (!PROPERTY_SERVICE.checkPropertyOwnership(propertyId, landlordId)) {
            throw new IllegalArgumentException("Property not found for this landlord.");
        }
    }

    private static RoomDetails requireOwnedRoom(int roomId, int landlordId, boolean mustBeVacant)
            throws SQLException {
        String sql = "SELECT r.room_id, r.property_id, r.room_number, r.monthly_rent, r.room_status, "
                + "COALESCE(NULLIF(r.monthly_rent, 0), p.monthly_rent) AS effective_rent "
                + "FROM rooms r JOIN properties p ON p.property_id = r.property_id "
                + "WHERE r.room_id = ? AND p.landlord_id = ?";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, roomId);
            statement.setInt(2, landlordId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    throw new IllegalArgumentException("Room not found for this landlord.");
                }
                RoomDetails room = new RoomDetails(rs.getInt("room_id"), rs.getInt("property_id"),
                        rs.getDouble("effective_rent"), rs.getString("room_status"));
                if (mustBeVacant && !"Vacant".equalsIgnoreCase(room.status)) {
                    throw new IllegalArgumentException("Room is not vacant.");
                }
                return room;
            }
        }
    }

    private static final class RoomDetails {
        private final int roomId;
        private final int propertyId;
        private final double effectiveRent;
        private final String status;

        private RoomDetails(int roomId, int propertyId, double effectiveRent, String status) {
            this.roomId = roomId;
            this.propertyId = propertyId;
            this.effectiveRent = effectiveRent;
            this.status = status;
        }
    }

    private static Landlord requireLogin() {
        if (currentLandlord == null) {
            throw new IllegalArgumentException("Please register or log in first.");
        }
        return currentLandlord;
    }

    private static int readInt(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null) {
                return -1;
            }
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException e) {
                System.out.println("Enter a valid whole number.");
            }
        }
        return -1;
    }

    private static int readPositiveInt(String prompt) {
        while (true) {
            int value = readInt(prompt);
            if (inputClosed || value > 0) {
                return value;
            }
            System.out.println("Enter a number greater than zero.");
        }
    }

    private static int readFormattedId(String label, String prefix) {
        while (!inputClosed) {
            String text = readLine(label + " (e.g. " + prefix + "-001 or numeric): ");
            if (text == null) {
                return -1;
            }
            try {
                return DisplayIdFormatter.parsePositiveId(text, prefix);
            } catch (IllegalArgumentException e) {
                ConsoleUI.printError(e.getMessage());
            }
        }
        return -1;
    }

    private static int readOptionalFormattedId(String label, String prefix) {
        while (!inputClosed) {
            String text = readLine(label + " (e.g. " + prefix + "-001, 0 to skip): ");
            if (text == null) {
                return 0;
            }
            try {
                return DisplayIdFormatter.parseOptionalId(text, prefix);
            } catch (IllegalArgumentException e) {
                ConsoleUI.printError(e.getMessage());
            }
        }
        return 0;
    }

    private static int readPropertyId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_PROPERTY);
    }

    private static int readRoomId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_ROOM);
    }

    private static int readTenantId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_TENANT);
    }

    private static int readOptionalTenantId(String label) {
        return readOptionalFormattedId(label, DisplayIdFormatter.PREFIX_TENANT);
    }

    private static int readPaymentId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_PAYMENT);
    }

    private static int readReminderId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_REMINDER);
    }

    private static int readConnectionRequestId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_CONNECTION_REQUEST);
    }

    private static int readComplaintId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_COMPLAINT);
    }

    private static int readAgreementId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_AGREEMENT);
    }

    private static int readDamageReportId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_DAMAGE_REPORT);
    }

    private static int readDisputeId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_DISPUTE);
    }

    private static int readDepositSettlementId(String label) {
        return readFormattedId(label, DisplayIdFormatter.PREFIX_DEPOSIT_SETTLEMENT);
    }

    private static double readPositiveMoney(String prompt) {
        return readMoney(prompt, true);
    }

    private static double readNonNegativeMoney(String prompt) {
        return readMoney(prompt, false);
    }

    private static double readMoneyWithDefault(String prompt, double defaultValue) {
        while (true) {
            String text = readLine(prompt + " ["
                    + BigDecimal.valueOf(defaultValue).setScale(2, RoundingMode.HALF_UP) + "]: ");
            if (text == null || text.trim().isEmpty()) {
                return defaultValue;
            }
            try {
                return parseMoney(text, false);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private static double readMoney(String prompt, boolean positive) {
        while (true) {
            String text = readLine(prompt);
            if (text == null) {
                return 0;
            }
            try {
                return parseMoney(text, positive);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private static double parseMoney(String text, boolean positive) {
        try {
            BigDecimal amount = new BigDecimal(text.trim()).setScale(2, RoundingMode.UNNECESSARY);
            if (amount.signum() < 0 || (positive && amount.signum() == 0)
                    || amount.compareTo(new BigDecimal("99999999.99")) > 0) {
                throw new IllegalArgumentException(positive
                        ? "Enter an amount above zero, up to 99999999.99."
                        : "Enter an amount from zero to 99999999.99.");
            }
            return amount.doubleValue();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("Enter a valid amount with at most two decimal places.");
        }
    }

    private static Date readDate(String prompt) {
        while (true) {
            String text = requiredText(prompt);
            if (inputClosed) {
                throw new IllegalArgumentException("Input ended before a date was entered.");
            }
            try {
                return Date.valueOf(LocalDate.parse(text.trim()));
            } catch (DateTimeParseException | IllegalArgumentException e) {
                System.out.println("Enter a real calendar date in YYYY-MM-DD format.");
            }
        }
    }

    private static Date readDateOrDefault(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null || text.trim().isEmpty()) {
                return Date.valueOf(LocalDate.now());
            }
            try {
                return Date.valueOf(LocalDate.parse(text.trim()));
            } catch (DateTimeParseException | IllegalArgumentException e) {
                System.out.println("Enter a real calendar date in YYYY-MM-DD format.");
            }
        }
        return Date.valueOf(LocalDate.now());
    }

    private static Double readOptionalNonNegativeMoney(String prompt) {
        while (!inputClosed) {
            String text = readLine(prompt);
            if (text == null || text.trim().isEmpty()) {
                return null;
            }
            try {
                return parseMoney(text, false);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage());
            }
        }
        return null;
    }

    private static YearMonth readMonth() {
        String current = YearMonth.now().format(MONTH_FORMATTER);
        while (true) {
            String text = readLine("Payment month (e.g. November 2026) [" + current + "]: ");
            if (text == null || text.trim().isEmpty()) {
                return YearMonth.now();
            }
            try {
                return YearMonth.parse(text.trim(), MONTH_FORMATTER);
            } catch (DateTimeParseException e) {
                System.out.println("Enter the month as 'MMMM yyyy', for example November 2026.");
            }
        }
    }

    private static String readChoice(String label, String[] choices) {
        while (true) {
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
    }

    private static String requiredText(String prompt) {
        while (!inputClosed) {
            String value = readLine(prompt);
            if (value == null) {
                return "";
            }
            if (!value.trim().isEmpty()) {
                return value.trim();
            }
            System.out.println("This field is required.");
        }
        return "";
    }

    private static String optionalText(String prompt) {
        String value = readLine(prompt);
        return value == null || value.trim().isEmpty() ? null : value.trim();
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

    private static String readSecret(String prompt) {
        Console console = System.console();
        if (console == null) {
            return requiredText(prompt);
        }
        while (!inputClosed) {
            char[] value = console.readPassword("%s", prompt);
            if (value == null) {
                inputClosed = true;
                return "";
            }
            try {
                String password = new String(value);
                if (!password.isEmpty()) {
                    return password;
                }
                System.out.println("This field is required.");
            } finally {
                Arrays.fill(value, '\0');
            }
        }
        return "";
    }

    private static boolean confirm(String prompt) {
        String answer = readLine(prompt);
        return answer != null && ("y".equalsIgnoreCase(answer.trim()) || "yes".equalsIgnoreCase(answer.trim()));
    }

    private static String nullableTrim(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static String valueOrDash(String value) {
        return value == null || value.trim().isEmpty() ? "-" : value;
    }

    private static void pause() {
        if (!inputClosed) {
            readLine("Press Enter to continue...");
        }
    }
}
