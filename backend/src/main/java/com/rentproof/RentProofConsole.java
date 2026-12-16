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
        System.out.println();
        System.out.println("========================================");
        System.out.println("             WELCOME TO RENTPROOF");
        System.out.println("       Rental Property Management System");
        System.out.println("========================================");
        System.out.println();
        System.out.println("                MAIN MENU");
        System.out.println();
        System.out.println("        1. Landlord");
        System.out.println("        2. Tenant");
        System.out.println("        3. Exit");
        System.out.println();
        System.out.println("========================================");
        System.out.println();

        int choice = readInt("Enter your choice: ");
        switch (choice) {
            case 1 -> showLandlordPortalMenu();
            case 2 -> new TenantPortalConsole(SCANNER).runInteractiveLoginAndMenu();
            case 3 -> {
                System.out.println("Thank you for using RentProof.");
                return false;
            }
            default -> {
                if (!inputClosed) {
                    System.out.println("Invalid choice. Please enter 1, 2, or 3.");
                    pause();
                }
            }
        }
        return true;
    }

    private static void showLandlordPortalMenu() {
        while (!inputClosed && currentLandlord == null) {
            System.out.println();
            System.out.println("========================================");
            System.out.println("          LANDLORD PORTAL");
            System.out.println("========================================");
            System.out.println();
            System.out.println("1. Login");
            System.out.println("2. Register");
            System.out.println("3. Back to Main Menu");
            System.out.println();
            System.out.println("========================================");
            System.out.println();

            int choice = readInt("Enter your choice: ");
            if (choice == 3 || inputClosed) {
                return;
            }
            switch (choice) {
                case 1 -> executeOperation(RentProofConsole::loginLandlord);
                case 2 -> executeOperation(RentProofConsole::registerLandlord);
                default -> {
                    System.out.println("Invalid choice. Please enter 1, 2, or 3.");
                    pause();
                }
            }
        }
    }

    private static void showDashboardMenu() {
        System.out.println();
        System.out.println("========================================");
        System.out.println("          LANDLORD DASHBOARD");
        System.out.println("========================================");
        System.out.println("Signed in: " + currentLandlord.getFullName()
                + " (landlord #" + currentLandlord.getLandlordId() + ")");
        System.out.println("----------------------------------------");
        System.out.println();
        System.out.println("1. Property Management");
        System.out.println("2. Room Management");
        System.out.println("3. Tenant Management");
        System.out.println("4. Rent Management");
        System.out.println("5. Payment Management");
        System.out.println("6. Reminder Management");
        System.out.println("7. Connection Requests & Room Assignment");
        System.out.println("8. Maintenance Complaints");
        System.out.println("9. Rental Agreements");
        System.out.println("10. Room Verification & Deposit Settlement");
        System.out.println("11. Reports & Dashboard");
        System.out.println("12. Landlord Profile");
        System.out.println("13. Logout");
        System.out.println();
        System.out.println("========================================");
        System.out.println();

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
                System.out.println("Logged out " + currentLandlord.getFullName() + ".");
                currentLandlord = null;
                pause();
            }
            default -> {
                if (!inputClosed) {
                    System.out.println("Invalid choice. Choose a number from 1 to 13.");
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
            System.out.println("\n========================================");
            System.out.println("       " + title);
            System.out.println("========================================");
            for (int i = 0; i < labels.length; i++) {
                System.out.println("  " + (i + 1) + ". " + labels[i]);
            }
            System.out.println("  " + (labels.length + 1) + ". Back to Dashboard");

            int choice = readInt("Select an option: ");
            if (choice == labels.length + 1 || inputClosed) {
                return;
            }
            if (choice < 1 || choice > operations.length) {
                System.out.println("Invalid option.");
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
            System.out.println("Invalid input: " + e.getMessage());
        } catch (IllegalStateException e) {
            System.out.println("Operation failed: " + e.getMessage());
        } catch (SQLException e) {
            System.out.println("Database operation failed: " + e.getMessage());
        } catch (Exception e) {
            System.out.println("Unexpected error: " + e.getMessage());
        }
        pause();
    }

    // =========================================================================
    // AUTHENTICATION & LANDLORD PROFILE
    // =========================================================================

    private static void registerLandlord() throws SQLException {
        System.out.println("\n--- LANDLORD REGISTRATION ---");
        String name = requiredText("Full name: ");
        String email = requiredText("Email: ");
        String phone = requiredText("Phone (10-digit mobile): ");
        String password = readSecret("Password (min 6 chars): ");
        String confirm = readSecret("Confirm password: ");
        Landlord landlord = AUTH_SERVICE.register(name, email, phone, password, confirm);
        System.out.println("Registration successful. Landlord account #"
                + landlord.getLandlordId() + " created for " + landlord.getFullName() + ".");
        System.out.println("You can now select Option 1 (Login) to open your Landlord Dashboard.");
    }

    private static void loginLandlord() {
        System.out.println("\nLandlord Login");
        String email = requiredText("Email: ");
        String password = readSecret("Password: ");
        Landlord landlord = AUTH_SERVICE.login(email, password);
        if (landlord == null) {
            System.out.println("Login failed. Check your email and password.");
            return;
        }
        currentLandlord = landlord;
        System.out.println("Login successful. Welcome, " + landlord.getFullName() + ".");
    }

    private static void viewLandlord() {
        Landlord loggedIn = requireLogin();
        Landlord fresh = AUTH_SERVICE.getLandlordById(loggedIn.getLandlordId());
        if (fresh == null) {
            System.out.println("Landlord account no longer exists.");
            currentLandlord = null;
            return;
        }
        System.out.println("\nLandlord #" + fresh.getLandlordId());
        System.out.println("Name   : " + fresh.getFullName());
        System.out.println("Email  : " + fresh.getEmail());
        System.out.println("Phone  : " + fresh.getPhone());
        System.out.println("Created: " + fresh.getCreatedAt());
    }

    private static void updateLandlord() {
        Landlord landlord = requireLogin();
        String name = requiredText("Updated full name: ");
        String phone = requiredText("Updated phone (10-digit mobile): ");
        boolean updated = AUTH_SERVICE.updateProfile(landlord.getLandlordId(), name, phone);
        if (updated) {
            landlord.setFullName(name.trim());
            landlord.setPhone(phone.trim());
            System.out.println("Landlord profile updated.");
        } else {
            System.out.println("No landlord profile was updated.");
        }
    }

    // =========================================================================
    // PROPERTY MANAGEMENT
    // =========================================================================

    private static void addProperty() throws SQLException {
        Landlord landlord = requireLogin();
        Property property = promptProperty(0, landlord.getLandlordId());
        boolean autoCreateRooms = confirm("Auto-create " + property.getTotalRooms()
                + " initial vacant room(s)? (y/N): ");
        int propertyId = autoCreateRooms
                ? PROPERTY_SERVICE.addPropertyWithInitialRooms(property, landlord.getLandlordId())
                : PROPERTY_SERVICE.addProperty(property, landlord.getLandlordId());
        System.out.println("Property added with ID " + propertyId + ".");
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
        int propertyId = readPositiveInt("Property ID: ");
        Property existing = PROPERTY_SERVICE.getPropertyById(propertyId);
        if (existing == null || existing.getLandlordId() != landlord.getLandlordId()) {
            System.out.println("Property not found for this landlord.");
            return;
        }
        Property update = promptProperty(propertyId, landlord.getLandlordId());
        System.out.println(PROPERTY_SERVICE.updateProperty(update, landlord.getLandlordId())
                ? "Property updated."
                : "No property was updated.");
    }

    private static void deleteProperty() {
        Landlord landlord = requireLogin();
        int propertyId = readPositiveInt("Property ID to delete: ");
        if (!PROPERTY_SERVICE.checkPropertyOwnership(propertyId, landlord.getLandlordId())) {
            System.out.println("Property not found for this landlord.");
            return;
        }
        if (!confirm("Delete this property? Active tenants, payments, or occupied rooms will block deletion (y/N): ")) {
            System.out.println("Deletion cancelled.");
            return;
        }
        System.out.println(PROPERTY_SERVICE.deleteProperty(propertyId, landlord.getLandlordId())
                ? "Property deleted."
                : "Property could not be deleted. Remove dependent records first.");
    }

    private static void printPropertyList(ArrayList<Property> list, String emptyMessage) {
        if (list.isEmpty()) {
            System.out.println(emptyMessage);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            Property p = list.get(i);
            System.out.printf(Locale.ROOT, "#%d | %s (%s) | %s, %s | PIN %s | rooms %d | rent %.2f%n",
                    p.getPropertyId(), p.getPropertyName(), p.getPropertyType(),
                    p.getCity(), p.getState(), p.getPincode(),
                    p.getTotalRooms(), p.getMonthlyRent());
            System.out.println("  Address: " + p.getAddress());
        }
    }

    // =========================================================================
    // ROOM MANAGEMENT
    // =========================================================================

    private static void addRoom() throws SQLException {
        Landlord landlord = requireLogin();
        int propertyId = readPositiveInt("Property ID: ");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        String number = requiredText("Room number/label: ");
        double rent = readNonNegativeMoney("Room monthly rent (0 uses property fallback): ");
        String status = chooseRoomStatus("Room status", false);
        Room room = new Room(propertyId, number, rent, status);
        int roomId = PROPERTY_SERVICE.addRoom(room);
        System.out.println(roomId > 0 ? "Room added with ID " + roomId + "." : "Room added.");
    }

    private static void viewRooms() throws SQLException {
        showRooms(false);
    }

    private static void viewVacantRooms() throws SQLException {
        showRooms(true);
    }

    private static void viewRoomsByProperty() throws SQLException {
        Landlord landlord = requireLogin();
        int propertyId = readPositiveInt("Property ID: ");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        ArrayList<Room> rooms = PROPERTY_SERVICE.getRoomsByProperty(propertyId);
        if (rooms.isEmpty()) {
            System.out.println("No rooms found for property #" + propertyId + ".");
            return;
        }
        for (int i = 0; i < rooms.size(); i++) {
            Room r = rooms.get(i);
            System.out.printf(Locale.ROOT, "Room #%d | %s | %s | rent %.2f | %s%n",
                    r.getRoomId(), valueOrDash(r.getPropertyName()),
                    r.getRoomNumber(), r.getMonthlyRent(), r.getRoomStatus());
        }
    }

    private static void showRooms(boolean vacantOnly) throws SQLException {
        Landlord landlord = requireLogin();
        String sql = "SELECT r.room_id, r.property_id, p.property_name, r.room_number, r.monthly_rent, "
                + "COALESCE(NULLIF(r.monthly_rent, 0), p.monthly_rent) AS effective_rent, r.room_status "
                + "FROM rooms r JOIN properties p ON p.property_id = r.property_id "
                + "WHERE p.landlord_id = ? " + (vacantOnly ? "AND r.room_status = 'Vacant' " : "")
                + "ORDER BY p.property_name, r.room_number";
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, landlord.getLandlordId());
            try (ResultSet rs = statement.executeQuery()) {
                int count = 0;
                while (rs.next()) {
                    System.out.printf(Locale.ROOT,
                            "Room #%d | Property #%d %s | %s | rent %.2f | %s%n",
                            rs.getInt("room_id"), rs.getInt("property_id"), rs.getString("property_name"),
                            rs.getString("room_number"), rs.getDouble("effective_rent"),
                            rs.getString("room_status"));
                    count++;
                }
                if (count == 0) {
                    System.out.println(vacantOnly ? "No vacant rooms found." : "No rooms found.");
                }
            }
        }
    }

    private static void updateRoom() throws SQLException {
        Landlord landlord = requireLogin();
        int roomId = readPositiveInt("Room ID: ");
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
        int roomId = readPositiveInt("Room ID to delete: ");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        if (!confirm("Delete this room? Related tenants or payments will prevent deletion (y/N): ")) {
            System.out.println("Deletion cancelled.");
            return;
        }
        System.out.println(PROPERTY_SERVICE.deleteRoom(roomId)
                ? "Room deleted."
                : "Room could not be deleted (linked tenants or payments exist).");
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
        int propertyId = readPositiveInt("Property ID: ");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        int roomId = readPositiveInt("Vacant room ID: ");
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
        System.out.println("Tenant registered with ID " + tenantId + "; room marked Occupied.");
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
            System.out.println(emptyMessage);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            Tenant t = list.get(i);
            System.out.printf(Locale.ROOT, "#%d | %s | %s | %s / %s | rent %.2f | %s%n",
                    t.getTenantId(), t.getFullName(), t.getPhone(),
                    valueOrDash(t.getPropertyName()), valueOrDash(t.getRoomNumber()),
                    t.getMonthlyRent(), t.getTenantStatus());
            System.out.println("  Email: " + t.getEmail()
                    + " | Emergency: " + valueOrDash(t.getEmergencyContact())
                    + " | Address: " + valueOrDash(t.getPermanentAddress()));
            System.out.println("  Move-in: " + t.getMoveInDate()
                    + " | Move-out: " + (t.getMoveOutDate() != null ? t.getMoveOutDate() : "-")
                    + " | Deposit: " + String.format(Locale.ROOT, "%.2f", t.getSecurityDeposit()));
        }
    }

    private static void updateTenant() throws SQLException {
        Landlord landlord = requireLogin();
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            System.out.println("Tenant not found for this landlord.");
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
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            System.out.println("Tenant not found for this landlord.");
            return;
        }
        Date moveOutDate = readDate("Move-out date (YYYY-MM-DD): ");
        System.out.println(TENANT_SERVICE.handleTenantMoveOut(tenantId, moveOutDate)
                ? "Tenant marked as Moved Out; room occupancy synchronized."
                : "Could not update tenant move-out status.");
    }

    private static void deleteTenant() throws SQLException {
        Landlord landlord = requireLogin();
        int tenantId = readPositiveInt("Tenant ID to delete: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            System.out.println("Tenant not found for this landlord.");
            return;
        }
        if (!confirm("Delete tenant #" + tenantId + "? Related payments can block deletion (y/N): ")) {
            System.out.println("Deletion cancelled.");
            return;
        }
        System.out.println(TENANT_SERVICE.deleteTenant(tenantId)
                ? "Tenant deleted; room occupancy synchronized."
                : "Tenant could not be deleted (linked payment records may exist).");
    }

    private static void assignTenant() throws SQLException {
        Landlord landlord = requireLogin();
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            System.out.println("Tenant not found for this landlord.");
            return;
        }
        int propertyId = readPositiveInt("Destination property ID: ");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        int roomId = readPositiveInt("Destination room ID: ");
        boolean sameRoom = tenant.getRoomId() == roomId && tenant.getPropertyId() == propertyId;
        RoomDetails room = requireOwnedRoom(roomId, landlord.getLandlordId(), !sameRoom);
        if (room.propertyId != propertyId) {
            throw new IllegalArgumentException("The selected room does not belong to that property.");
        }
        double rent = readMoneyWithDefault("Agreed monthly rent", room.effectiveRent);
        Date moveIn = readDate("Move-in date (YYYY-MM-DD): ");
        System.out.println(TENANT_SERVICE.assignProperty(tenantId, propertyId, roomId, rent, moveIn)
                ? "Tenant assigned to property #" + propertyId + ", room #" + roomId + "."
                : "Could not assign tenant to the selected room.");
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
                int count = 0;
                while (rs.next()) {
                    BigDecimal rent = rs.getBigDecimal("rent");
                    total = total.add(rent);
                    System.out.printf(Locale.ROOT, "Tenant #%d %s | %s / %s | %.2f%n",
                            rs.getInt("tenant_id"), rs.getString("full_name"), rs.getString("property_name"),
                            rs.getString("room_number"), rent);
                    count++;
                }
                System.out.printf(Locale.ROOT, "Active tenants: %d | Monthly rent total: %.2f%n", count, total);
            }
        }
    }

    private static void viewExpectedRent() throws SQLException {
        YearMonth month = readMonth();
        System.out.printf(Locale.ROOT, "Expected rent for %s: %.2f%n",
                month.format(MONTH_FORMATTER), rentTotalForMonth(month));
    }

    private static void viewCollectedRent() throws SQLException {
        YearMonth month = readMonth();
        System.out.printf(Locale.ROOT, "Collected (Paid) rent for %s: %.2f%n",
                month.format(MONTH_FORMATTER), collectedForMonth(month));
    }

    private static void viewPendingDues() throws SQLException {
        Landlord landlord = requireLogin();
        YearMonth month = readMonth();
        String monthText = month.format(MONTH_FORMATTER);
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
                int count = 0;
                while (rs.next()) {
                    BigDecimal due = rs.getBigDecimal("expected").subtract(rs.getBigDecimal("paid"));
                    if (due.signum() > 0) {
                        System.out.printf(Locale.ROOT, "Tenant #%d %s | expected %.2f | paid %.2f | due %.2f%n",
                                rs.getInt("tenant_id"), rs.getString("full_name"),
                                rs.getBigDecimal("expected"), rs.getBigDecimal("paid"), due);
                        totalDue = totalDue.add(due);
                        count++;
                    }
                }
                System.out.printf(Locale.ROOT, "%s: %d tenant(s), total pending %.2f%n",
                        monthText, count, totalDue);
            }
        }
    }

    private static void viewOverdueRent() throws SQLException {
        Landlord landlord = requireLogin();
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
                int count = 0;
                BigDecimal total = BigDecimal.ZERO;
                while (rs.next()) {
                    System.out.printf(Locale.ROOT, "Payment #%d | Tenant #%d %s | %s | %.2f | %s%n",
                            rs.getInt("payment_id"), rs.getInt("tenant_id"), rs.getString("full_name"),
                            rs.getString("payment_month"), rs.getBigDecimal("amount"),
                            rs.getString("payment_status"));
                    total = total.add(rs.getBigDecimal("amount"));
                    count++;
                }
                System.out.printf(Locale.ROOT, "Overdue payment records: %d | amount %.2f%n", count, total);
            }
        }
    }

    private static void updateRoomRent() throws SQLException {
        Landlord landlord = requireLogin();
        int roomId = readPositiveInt("Room ID: ");
        RoomDetails room = requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        double rent = readNonNegativeMoney("New room monthly rent (0 uses property fallback): ");
        try (Connection connection = DBConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "UPDATE rooms SET monthly_rent = ? WHERE room_id = ?")) {
            statement.setDouble(1, rent);
            statement.setInt(2, room.roomId);
            System.out.println(statement.executeUpdate() == 1
                    ? "Room rent updated."
                    : "No room rent was updated.");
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
        int shown = 0;
        System.out.println("\n--- Monthly Rent Overview: " + monthText + " ---");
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
            System.out.printf(Locale.ROOT,
                    "Tenant #%d %s | %s / %s | Rent %.2f | Status: %s | Mode: %s%n",
                    ((Number) row.get("tenantId")).intValue(),
                    row.get("fullName"),
                    row.get("propertyName"),
                    row.get("roomNumber"),
                    rent,
                    status,
                    row.get("paymentMode"));
            shown++;
        }
        if (shown == 0) {
            System.out.println("No tenant rent records for this landlord.");
        } else {
            System.out.printf(Locale.ROOT,
                    "Summary (%s) -> Expected: %.2f | Collected: %.2f | Pending/Overdue: %.2f%n",
                    monthText, expected, collected, pending);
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
        System.out.println("Payment recorded with ID " + paymentId + ".");
    }

    private static Tenant promptPaymentTenant(int landlordId) throws SQLException {
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlordId);
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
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
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            System.out.println("Tenant not found for this landlord.");
            return;
        }
        ArrayList<Payment> payments = PAYMENT_SERVICE.getPaymentsByTenant(tenantId);
        printPaymentList(payments, "No payment records found for tenant #" + tenantId + ".");
    }

    private static void searchPayment() {
        Landlord landlord = requireLogin();
        String keyword = requiredText("Search by tenant, property, payment month, status, or reference: ");
        ArrayList<Payment> payments = PAYMENT_SERVICE.searchPaymentsByLandlord(landlord.getLandlordId(), keyword);
        printPaymentList(payments, "No matching payment records.");
    }

    private static void printPaymentList(ArrayList<Payment> payments, String emptyMessage) {
        if (payments.isEmpty()) {
            System.out.println(emptyMessage);
            return;
        }
        for (int i = 0; i < payments.size(); i++) {
            Payment p = payments.get(i);
            System.out.printf(Locale.ROOT,
                    "#%d | tenant #%d %s | %s / %s | %.2f | %s | %s | %s | ref %s%n",
                    p.getPaymentId(), p.getTenantId(), p.getTenantName(),
                    p.getPropertyName(), p.getRoomNumber(), p.getAmount(),
                    p.getPaymentDate(), p.getPaymentMonth(),
                    p.getPaymentStatus(), valueOrDash(p.getTransactionRef()));
        }
    }

    private static void updatePayment() throws SQLException {
        Landlord landlord = requireLogin();
        int paymentId = readPositiveInt("Payment ID: ");
        Payment payment = getOwnedPayment(paymentId, landlord.getLandlordId());
        if (payment == null) {
            System.out.println("Payment not found for this landlord.");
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
        boolean updated = PAYMENT_SERVICE.updatePayment(payment);
        System.out.println(updated ? "Payment updated." : "Payment was not updated.");
    }

    private static void updatePaymentStatus() throws SQLException {
        Landlord landlord = requireLogin();
        int paymentId = readPositiveInt("Payment ID: ");
        if (getOwnedPayment(paymentId, landlord.getLandlordId()) == null) {
            System.out.println("Payment not found for this landlord.");
            return;
        }
        String status = readChoice("New status", PaymentService.ALLOWED_STATUSES.toArray(new String[0]));
        System.out.println(PAYMENT_SERVICE.updatePaymentStatus(paymentId, status)
                ? "Payment status updated."
                : "Payment status was not updated.");
    }

    private static void deletePayment() throws SQLException {
        Landlord landlord = requireLogin();
        int paymentId = readPositiveInt("Payment ID to delete: ");
        if (getOwnedPayment(paymentId, landlord.getLandlordId()) == null) {
            System.out.println("Payment not found for this landlord.");
            return;
        }
        if (!confirm("Delete this payment record permanently? (y/N): ")) {
            System.out.println("Deletion cancelled.");
            return;
        }
        System.out.println(PAYMENT_SERVICE.deletePayment(paymentId)
                ? "Payment deleted."
                : "Payment was not deleted.");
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
        int tenantId = readOptionalPositiveInt("Tenant ID (0 for a general reminder): ");
        if (tenantId > 0 && getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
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
        System.out.println("Reminder added with ID " + reminderId + ".");
    }

    private static void viewReminders() {
        Landlord landlord = requireLogin();
        ArrayList<Reminder> list = REMINDER_SERVICE.getRemindersByLandlord(landlord.getLandlordId());
        printReminderList(list, "No reminders found.");
    }

    private static void searchReminders() {
        Landlord landlord = requireLogin();
        String keyword = requiredText("Search reminders by title, message, type, status, or tenant: ");
        ArrayList<Reminder> list = REMINDER_SERVICE.searchReminders(landlord.getLandlordId(), keyword);
        printReminderList(list, "No matching reminders.");
    }

    private static void viewUpcomingAndOverdueReminders() {
        Landlord landlord = requireLogin();
        ArrayList<Reminder> overdue = REMINDER_SERVICE.getOverdueReminders(landlord.getLandlordId());
        ArrayList<Reminder> upcoming = REMINDER_SERVICE.getUpcomingReminders(landlord.getLandlordId(), 7);
        System.out.println("\n--- Overdue Reminders ---");
        printReminderList(overdue, "No overdue reminders.");
        System.out.println("\n--- Upcoming Reminders (Next 7 Days) ---");
        printReminderList(upcoming, "No upcoming reminders in the next 7 days.");
    }

    private static void printReminderList(ArrayList<Reminder> list, String emptyMessage) {
        if (list.isEmpty()) {
            System.out.println(emptyMessage);
            return;
        }
        for (int i = 0; i < list.size(); i++) {
            Reminder r = list.get(i);
            String target = r.getTenantName() != null ? r.getTenantName() : "General";
            System.out.printf("#%d | due %s | %s | %s | tenant %s%n",
                    r.getReminderId(), r.getDueDate(), r.getReminderType(),
                    r.getReminderStatus(), target);
            System.out.println("  " + r.getTitle() + ": " + r.getMessage());
        }
    }

    private static void updateReminder() throws SQLException {
        Landlord landlord = requireLogin();
        int reminderId = readPositiveInt("Reminder ID: ");
        Reminder existing = REMINDER_SERVICE.getReminderById(reminderId);
        if (existing == null || existing.getLandlordId() != landlord.getLandlordId()) {
            System.out.println("Reminder not found for this landlord.");
            return;
        }
        int tenantId = readOptionalPositiveInt("Tenant ID (0 for a general reminder): ");
        if (tenantId > 0 && getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        existing.setTenantId(tenantId > 0 ? tenantId : null);
        existing.setTitle(requiredText("Updated title: "));
        existing.setMessage(requiredText("Updated description/message: "));
        existing.setDueDate(readDate("Updated due date (YYYY-MM-DD): "));
        existing.setReminderType(readChoice("Reminder type", REMINDER_TYPES));
        existing.setReminderStatus(readChoice("Reminder status", REMINDER_STATUSES));
        System.out.println(REMINDER_SERVICE.updateReminder(existing)
                ? "Reminder updated."
                : "Reminder was not updated.");
    }

    private static void deleteReminder() throws SQLException {
        Landlord landlord = requireLogin();
        int reminderId = readPositiveInt("Reminder ID to delete: ");
        Reminder existing = REMINDER_SERVICE.getReminderById(reminderId);
        if (existing == null || existing.getLandlordId() != landlord.getLandlordId()) {
            System.out.println("Reminder not found for this landlord.");
            return;
        }
        if (!confirm("Delete this reminder? (y/N): ")) {
            System.out.println("Deletion cancelled.");
            return;
        }
        System.out.println(REMINDER_SERVICE.deleteReminder(reminderId)
                ? "Reminder deleted."
                : "Reminder was not deleted.");
    }

    private static void toggleReminderStatus() throws SQLException {
        Landlord landlord = requireLogin();
        int reminderId = readPositiveInt("Reminder ID: ");
        Reminder existing = REMINDER_SERVICE.getReminderById(reminderId);
        if (existing == null || existing.getLandlordId() != landlord.getLandlordId()) {
            System.out.println("Reminder not found for this landlord.");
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
        System.out.println(REMINDER_SERVICE.updateStatus(reminderId, next)
                ? "Reminder status changed from " + current + " to " + next + "."
                : "Reminder status was not changed.");
    }

    // =========================================================================
    // DASHBOARD & REPORTS
    // =========================================================================

    private static void showPortfolioOverview() {
        Landlord landlord = requireLogin();
        DashboardStats stats = DASHBOARD_SERVICE.getStats(landlord.getLandlordId());
        System.out.println("\n--- Portfolio Overview ---");
        System.out.println("Total Properties : " + stats.getTotalProperties());
        System.out.println("Total Rooms      : " + stats.getTotalRooms());
        System.out.println("Occupied Rooms   : " + stats.getOccupiedRooms());
        System.out.println("Vacant Rooms     : " + stats.getVacantRooms());
        System.out.println("Total Tenants    : " + stats.getTotalTenants());
        System.out.printf(Locale.ROOT, "Rent Collected   : %.2f%n", stats.getRentCollected());
        System.out.printf(Locale.ROOT, "Pending/Overdue  : %.2f%n", stats.getPendingRent());
    }

    private static void showPropertyBreakdown() {
        Landlord landlord = requireLogin();
        ArrayList<PropertyOverviewDTO> list = DASHBOARD_SERVICE.getPropertyOverview(landlord.getLandlordId());
        if (list.isEmpty()) {
            System.out.println("No properties found.");
            return;
        }
        System.out.println("\n--- Property Occupancy Breakdown ---");
        for (int i = 0; i < list.size(); i++) {
            PropertyOverviewDTO p = list.get(i);
            System.out.printf("#%d | %s (%s) | %s | Rooms: %d (Occupied: %d, Vacant: %d)%n",
                    p.getPropertyId(), p.getPropertyName(), p.getPropertyType(), p.getLocation(),
                    p.getTotalRooms(), p.getOccupiedRooms(), p.getVacantRooms());
        }
    }

    private static void showPaymentsReport() {
        Landlord landlord = requireLogin();
        ArrayList<PaymentRecordDTO> recent = DASHBOARD_SERVICE.getRecentPayments(landlord.getLandlordId(), 5);
        ArrayList<PaymentRecordDTO> pending = DASHBOARD_SERVICE.getPendingRent(landlord.getLandlordId());
        System.out.println("\n--- Recent Payments (Top 5) ---");
        if (recent.isEmpty()) {
            System.out.println("No payment records.");
        } else {
            for (int i = 0; i < recent.size(); i++) {
                PaymentRecordDTO pr = recent.get(i);
                System.out.printf(Locale.ROOT, "#%d | %s | %s | %.2f | %s | %s | %s%n",
                        pr.getPaymentId(), pr.getTenantName(), pr.getPropertyName(),
                        pr.getAmount(), pr.getPaymentDate(), pr.getPaymentMonth(), pr.getPaymentStatus());
            }
        }
        System.out.println("\n--- Pending / Overdue Rent ---");
        if (pending.isEmpty()) {
            System.out.println("No pending or overdue rent records.");
        } else {
            for (int i = 0; i < pending.size(); i++) {
                PaymentRecordDTO pr = pending.get(i);
                System.out.printf(Locale.ROOT, "#%d | %s | %s | %.2f | %s | %s | %s%n",
                        pr.getPaymentId(), pr.getTenantName(), pr.getPropertyName(),
                        pr.getAmount(), pr.getPaymentDate(), pr.getPaymentMonth(), pr.getPaymentStatus());
            }
        }
    }

    private static void showUpcomingRemindersReport() {
        Landlord landlord = requireLogin();
        ArrayList<ReminderDTO> upcoming = DASHBOARD_SERVICE.getUpcomingReminders(landlord.getLandlordId(), 10);
        System.out.println("\n--- Upcoming Reminders ---");
        if (upcoming.isEmpty()) {
            System.out.println("No upcoming reminders.");
            return;
        }
        for (int i = 0; i < upcoming.size(); i++) {
            ReminderDTO r = upcoming.get(i);
            System.out.printf("#%d | [%s] %s | %s | Due: %s | %s%n",
                    r.getReminderId(), r.getReminderType(), r.getTitle(),
                    r.getRelatedTo(), r.getDueDate(), r.getReminderStatus());
        }
    }

    private static void showPaymentStatistics() {
        Landlord landlord = requireLogin();
        Map<String, Object> stats = PAYMENT_SERVICE.getDashboardStats(landlord.getLandlordId());
        System.out.println("\n--- Payment Statistics ---");
        System.out.printf(Locale.ROOT, "Total Rent Collected : %.2f%n",
                ((Number) stats.get("totalRentCollected")).doubleValue());
        System.out.println("Paid Payments        : " + stats.get("successfulPaymentCount"));
        System.out.println("Pending Payments     : " + stats.get("pendingPaymentCount"));
        System.out.println("Overdue Payments     : " + stats.get("overduePaymentCount"));
        System.out.printf(Locale.ROOT, "Overdue Amount       : %.2f%n",
                ((Number) stats.get("overdueAmount")).doubleValue());
    }

    private static void showReminderStatistics() {
        Landlord landlord = requireLogin();
        Map<String, Integer> stats = REMINDER_SERVICE.calculateReminderStats(landlord.getLandlordId());
        System.out.println("\n--- Reminder Statistics ---");
        System.out.println("Total Reminders     : " + stats.get("total"));
        System.out.println("Pending / Active    : " + stats.get("pending"));
        System.out.println("Upcoming (7 days)   : " + stats.get("upcoming"));
        System.out.println("Overdue             : " + stats.get("overdue"));
        System.out.println("Completed/Resolved  : " + stats.get("completed"));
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
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        int propertyId = readPositiveInt("Target Property ID: ");
        requireOwnedProperty(propertyId, landlord.getLandlordId());
        int roomId = readPositiveInt("Target Vacant Room ID: ");
        RoomDetails room = requireOwnedRoom(roomId, landlord.getLandlordId(), true);
        if (room.propertyId != propertyId) {
            throw new IllegalArgumentException("The selected room does not belong to that property.");
        }
        Date requestDate = readDateOrDefault("Request date (YYYY-MM-DD, Enter for today): ");
        String remarks = optionalText("Remarks (optional): ");
        ConnectionRequest request = new ConnectionRequest(
                tenantId, landlord.getLandlordId(), propertyId, roomId, requestDate, remarks);
        int requestId = CONNECTION_SERVICE.submitConnectionRequest(request);
        System.out.println("Connection request created with ID #" + requestId + " (Status: PENDING).");
    }

    private static void approveConnectionRequest() throws SQLException {
        Landlord landlord = requireLogin();
        int requestId = readPositiveInt("Connection Request ID to approve: ");
        Date moveIn = readDateOrDefault("Move-in date (YYYY-MM-DD, Enter for today): ");
        Double rent = readOptionalNonNegativeMoney("Agreed monthly rent (Enter for room default): ");
        boolean approved = CONNECTION_SERVICE.approveConnectionRequest(
                requestId, landlord.getLandlordId(), moveIn, rent);
        System.out.println(approved
                ? "Request #" + requestId + " APPROVED. Room marked Occupied and tenant activated."
                : "Approval did not complete.");
    }

    private static void rejectConnectionRequest() throws SQLException {
        Landlord landlord = requireLogin();
        int requestId = readPositiveInt("Connection Request ID to reject: ");
        String reason = requiredText("Rejection reason: ");
        boolean rejected = CONNECTION_SERVICE.rejectConnectionRequest(
                requestId, landlord.getLandlordId(), reason);
        System.out.println(rejected ? "Request #" + requestId + " REJECTED." : "Rejection failed.");
    }

    private static void viewConnectionRequestSummary() throws SQLException {
        Landlord landlord = requireLogin();
        HashMap<String, Integer> summary = CONNECTION_SERVICE.getRequestStatusSummary(landlord.getLandlordId());
        System.out.println("\n--- Connection Request Summary ---");
        for (Map.Entry<String, Integer> entry : summary.entrySet()) {
            System.out.println("  " + entry.getKey() + ": " + entry.getValue());
        }
    }

    private static void printConnectionRequests(ArrayList<ConnectionRequest> requests) {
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
            System.out.printf(Locale.ROOT, "  Target: %s (#%d) -> Room %s (#%d, %s, Rent %.2f)%n",
                    r.getPropertyName(), r.getPropertyId(), r.getRoomNumber(), r.getRoomId(),
                    r.getRoomStatus(), r.getRoomMonthlyRent());
            if (r.getRemarks() != null && !r.getRemarks().isEmpty()) {
                System.out.println("  Remarks: " + r.getRemarks());
            }
        }
    }

    // =========================================================================
    // MAINTENANCE COMPLAINTS
    // =========================================================================

    private static void viewLandlordComplaints() throws SQLException {
        Landlord landlord = requireLogin();
        printComplaints(COMPLAINT_SERVICE.getComplaintsForLandlord(landlord.getLandlordId()));
    }

    private static void submitMaintenanceComplaint() throws SQLException {
        Landlord landlord = requireLogin();
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        String category = readChoice("Category", MaintenanceComplaintService.ALLOWED_CATEGORIES);
        String description = requiredText("Description (min 5 chars): ");
        Date submissionDate = readDateOrDefault("Submission date (YYYY-MM-DD, Enter for today): ");
        int cid = COMPLAINT_SERVICE.submitComplaintForTenant(tenantId, category, description, submissionDate);
        System.out.println("Maintenance complaint submitted with ID #" + cid + ".");
    }

    private static void viewTenantComplaints() throws SQLException {
        Landlord landlord = requireLogin();
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        printComplaints(COMPLAINT_SERVICE.getComplaintsForTenant(tenantId));
    }

    private static void updateComplaintStatus() throws SQLException {
        Landlord landlord = requireLogin();
        int complaintId = readPositiveInt("Complaint ID: ");
        String newStatus = readChoice("Complaint status", MaintenanceComplaintService.ALLOWED_STATUSES);
        String notes = optionalText("Resolution notes (optional): ");
        boolean updated = COMPLAINT_SERVICE.updateComplaintStatus(
                complaintId, landlord.getLandlordId(), newStatus, notes);
        System.out.println(updated
                ? "Complaint #" + complaintId + " updated to " + newStatus + "."
                : "Complaint was not updated.");
    }

    private static void viewComplaintSummary() throws SQLException {
        Landlord landlord = requireLogin();
        System.out.println("\n--- Complaint Summary ---");
        System.out.println("Status Summary    : " + COMPLAINT_SERVICE.getStatusSummary(landlord.getLandlordId()));
        System.out.println("Category Breakdown: " + COMPLAINT_SERVICE.getCategoryBreakdown(landlord.getLandlordId()));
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
    // RENTAL AGREEMENTS
    // =========================================================================

    private static void createRentalAgreement() throws SQLException {
        Landlord landlord = requireLogin();
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        Date start = readDate("Start date (YYYY-MM-DD): ");
        Date end = readDate("End date (YYYY-MM-DD): ");
        String status = readChoice("Agreement status", RentalAgreementService.ALLOWED_STATUSES);
        String terms = optionalText("Terms summary (optional): ");
        int aid = AGREEMENT_SERVICE.createAgreementForTenant(
                landlord.getLandlordId(), tenantId, start, end, status, terms);
        System.out.println("Rental agreement created with ID #" + aid + ".");
    }

    private static void viewLandlordAgreements() throws SQLException {
        Landlord landlord = requireLogin();
        printAgreements(AGREEMENT_SERVICE.getAgreementsForLandlord(landlord.getLandlordId()));
    }

    private static void updateAgreementStatus() throws SQLException {
        Landlord landlord = requireLogin();
        int agreementId = readPositiveInt("Agreement ID: ");
        String nextStatus = readChoice("Agreement status", RentalAgreementService.ALLOWED_STATUSES);
        boolean updated = AGREEMENT_SERVICE.updateAgreementStatus(
                agreementId, landlord.getLandlordId(), nextStatus);
        System.out.println(updated
                ? "Agreement #" + agreementId + " updated to " + nextStatus + "."
                : "Agreement was not updated.");
    }

    private static void viewTenantAgreements() throws SQLException {
        Landlord landlord = requireLogin();
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        printAgreements(AGREEMENT_SERVICE.getAgreementsForTenant(tenantId));
    }

    private static void viewAgreementSummary() throws SQLException {
        Landlord landlord = requireLogin();
        System.out.println("\n--- Rental Agreement Summary ---");
        System.out.println(AGREEMENT_SERVICE.getAgreementStatusSummary(landlord.getLandlordId()));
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
            System.out.printf(Locale.ROOT, "  Monthly Rent: %.2f | Security Deposit: %.2f%n",
                    a.getMonthlyRent(), a.getSecurityDeposit());
            if (a.getTermsSummary() != null && !a.getTermsSummary().isEmpty()) {
                System.out.println("  Terms: " + a.getTermsSummary());
            }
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
        int roomId = readPositiveInt("Room ID: ");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        int tenantId = readOptionalPositiveInt("Tenant ID (0 if none): ");
        if (tenantId > 0 && getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        String sourcePath = requiredText("Source image file path (jpg/jpeg/png/gif/bmp/webp): ");
        String dateStr = readDateOrDefault("Inspection date (YYYY-MM-DD, Enter for today): ").toString();
        String caption = optionalText("Photo caption / area (optional): ");

        InspectionPhoto saved = VERIFICATION_SERVICE.uploadRoomPhoto(
                roomId, tenantId, landlord.getLandlordId(), inspectionType, sourcePath, dateStr, caption, false);
        System.out.println("Photo #" + saved.getPhotoId() + " stored at: " + saved.getStoredFilePath());
        System.out.println("DB Status: " + VERIFICATION_SERVICE.getLastDbStatusMessage());
        if (confirm("Delete original source file? (y/N): ")) {
            File orig = new File(sourcePath.trim().replace("\"", ""));
            boolean deleted = VERIFICATION_SERVICE.getFileManager().deleteOriginalIfConfirmed(orig, true);
            System.out.println(deleted ? "Original file deleted." : "Could not delete original file.");
        }
    }

    private static void viewMoveInPhotos() throws SQLException {
        Landlord landlord = requireLogin();
        int roomId = readPositiveInt("Room ID: ");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        List<InspectionPhoto> photos = VERIFICATION_SERVICE.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_IN);
        if (photos.isEmpty()) {
            System.out.println("No Move-In photos found for Room #" + roomId + ".");
            return;
        }
        for (int i = 0; i < photos.size(); i++) {
            InspectionPhoto p = photos.get(i);
            System.out.printf("  %d. [Photo #%d] %s | Date: %s | Caption: %s | Path: %s%n",
                    i + 1, p.getPhotoId(), p.getFileName(), p.getCapturedDate(),
                    valueOrDash(p.getCaption()), p.getStoredFilePath());
        }
        int tenantId = readOptionalPositiveInt("Tenant ID to confirm Move-In condition (0 to skip): ");
        if (tenantId > 0) {
            if (getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
                throw new IllegalArgumentException("Tenant not found for this landlord.");
            }
            boolean confirmed = VERIFICATION_SERVICE.confirmMoveInCondition(roomId, tenantId);
            System.out.println(confirmed
                    ? "Move-in condition confirmed for tenant #" + tenantId + "."
                    : "Could not confirm move-in condition (check tenant assignment).");
        }
    }

    private static void viewMoveOutPhotos() throws SQLException {
        Landlord landlord = requireLogin();
        int roomId = readPositiveInt("Room ID: ");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        List<InspectionPhoto> initial = VERIFICATION_SERVICE.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_IN);
        List<InspectionPhoto> finalPhotos = VERIFICATION_SERVICE.getPhotosByRoomAndType(roomId, RoomInspection.TYPE_MOVE_OUT);
        System.out.println("Initial (MOVE_IN) Photos (" + initial.size() + "):");
        for (int i = 0; i < initial.size(); i++) {
            InspectionPhoto p = initial.get(i);
            System.out.printf("  [I-%d] #%d | %s | %s | %s%n",
                    i + 1, p.getPhotoId(), p.getCapturedDate(), valueOrDash(p.getCaption()), p.getStoredFilePath());
        }
        System.out.println("Final (MOVE_OUT) Photos (" + finalPhotos.size() + "):");
        for (int i = 0; i < finalPhotos.size(); i++) {
            InspectionPhoto p = finalPhotos.get(i);
            System.out.printf("  [F-%d] #%d | %s | %s | %s%n",
                    i + 1, p.getPhotoId(), p.getCapturedDate(), valueOrDash(p.getCaption()), p.getStoredFilePath());
        }
    }

    private static void recordRoomDamage() throws SQLException {
        Landlord landlord = requireLogin();
        int roomId = readPositiveInt("Room ID: ");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        int tenantId = readOptionalPositiveInt("Tenant ID (0 if none): ");
        if (tenantId > 0 && getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        String desc = requiredText("Damage description (min 3 chars): ");
        String severity = readChoice("Severity", new String[]{
                DamageReport.SEVERITY_MINOR, DamageReport.SEVERITY_MODERATE, DamageReport.SEVERITY_MAJOR});
        double cost = readNonNegativeMoney("Estimated repair cost: ");
        String dateStr = readDateOrDefault("Inspection date (YYYY-MM-DD, Enter for today): ").toString();
        String details = optionalText("Additional inspection notes (optional): ");
        DamageReport report = VERIFICATION_SERVICE.recordDamageReport(
                roomId, tenantId, landlord.getLandlordId(), desc, cost, dateStr, severity, details);
        System.out.println("Damage report recorded: " + report);
        System.out.println("DB Status: " + VERIFICATION_SERVICE.getLastDbStatusMessage());
    }

    private static void viewRoomInspectionReport() throws SQLException, IOException {
        Landlord landlord = requireLogin();
        int roomId = readPositiveInt("Room ID: ");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        System.out.println(VERIFICATION_SERVICE.buildAndSaveInspectionReportText(roomId));
    }

    private static void manageRoomDisputes() throws SQLException {
        Landlord landlord = requireLogin();
        int roomId = readPositiveInt("Room ID: ");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        System.out.println("  1. View Disputes for Room");
        System.out.println("  2. Raise Dispute for Tenant");
        System.out.println("  3. Update Dispute Status");
        int action = readInt("Select action (1-3): ");
        switch (action) {
            case 1 -> {
                List<TenantDispute> list = VERIFICATION_SERVICE.getDisputesByRoom(roomId);
                if (list.isEmpty()) {
                    System.out.println("No disputes found for Room #" + roomId + ".");
                } else {
                    for (int i = 0; i < list.size(); i++) {
                        System.out.println("  " + list.get(i));
                    }
                }
            }
            case 2 -> {
                int tenantId = readPositiveInt("Tenant ID: ");
                if (getOwnedTenant(tenantId, landlord.getLandlordId()) == null) {
                    throw new IllegalArgumentException("Tenant not found for this landlord.");
                }
                List<DamageReport> damages = VERIFICATION_SERVICE.getDamageReportsByRoom(roomId);
                if (damages.isEmpty()) {
                    System.out.println("No damage reports exist for Room #" + roomId + ".");
                    return;
                }
                for (int i = 0; i < damages.size(); i++) {
                    System.out.println("  " + damages.get(i));
                }
                int damageId = readPositiveInt("Damage Report ID to dispute: ");
                String reason = requiredText("Dispute reason (min 5 chars): ");
                double proposed = readNonNegativeMoney("Proposed fair repair cost: ");
                String dateStr = readDateOrDefault("Date raised (YYYY-MM-DD, Enter for today): ").toString();
                TenantDispute dispute = VERIFICATION_SERVICE.raiseDispute(
                        roomId, tenantId, damageId, reason, proposed, dateStr);
                System.out.println("Dispute raised: " + dispute);
            }
            case 3 -> {
                List<TenantDispute> existing = VERIFICATION_SERVICE.getDisputesByRoom(roomId);
                if (existing.isEmpty()) {
                    System.out.println("No disputes found for Room #" + roomId + ".");
                    return;
                }
                for (int i = 0; i < existing.size(); i++) {
                    System.out.println("  " + existing.get(i));
                }
                int disputeId = readPositiveInt("Dispute ID: ");
                boolean owned = false;
                for (int i = 0; i < existing.size(); i++) {
                    if (existing.get(i).getDisputeId() == disputeId) {
                        owned = true;
                        break;
                    }
                }
                if (!owned) {
                    throw new IllegalArgumentException("Dispute #" + disputeId + " does not belong to Room #" + roomId + ".");
                }
                String status = readChoice("New dispute status", new String[]{
                        TenantDispute.STATUS_OPEN, TenantDispute.STATUS_UNDER_REVIEW,
                        TenantDispute.STATUS_RESOLVED, TenantDispute.STATUS_REJECTED});
                String notes = optionalText("Resolution notes (optional): ");
                boolean ok = VERIFICATION_SERVICE.updateDisputeStatus(disputeId, status, notes);
                System.out.println(ok ? "Dispute status updated." : "Dispute not found.");
            }
            default -> System.out.println("Invalid sub-option.");
        }
    }

    private static void manageDepositSettlement() throws SQLException, IOException {
        Landlord landlord = requireLogin();
        int roomId = readPositiveInt("Room ID: ");
        requireOwnedRoom(roomId, landlord.getLandlordId(), false);
        int tenantId = readPositiveInt("Tenant ID: ");
        Tenant tenant = getOwnedTenant(tenantId, landlord.getLandlordId());
        if (tenant == null) {
            throw new IllegalArgumentException("Tenant not found for this landlord.");
        }
        System.out.println("  1. Calculate & Save Deposit Settlement");
        System.out.println("  2. View Deposit Settlements");
        System.out.println("  3. Update Refund Status");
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
                System.out.println(VERIFICATION_SERVICE.formatSettlementSummary(settlement));
                System.out.println("DB Status: " + VERIFICATION_SERVICE.getLastDbStatusMessage());
            }
            case 2 -> {
                List<DepositSettlement> list = VERIFICATION_SERVICE.getSettlementsByTenantOrRoom(tenantId, roomId);
                if (list.isEmpty()) {
                    System.out.println("No deposit settlements found.");
                } else {
                    for (int i = 0; i < list.size(); i++) {
                        System.out.println(VERIFICATION_SERVICE.formatSettlementSummary(list.get(i)));
                    }
                }
            }
            case 3 -> {
                List<DepositSettlement> existing = VERIFICATION_SERVICE.getSettlementsByTenantOrRoom(tenantId, roomId);
                if (existing.isEmpty()) {
                    System.out.println("No settlement records found.");
                    return;
                }
                for (int i = 0; i < existing.size(); i++) {
                    System.out.println("  " + existing.get(i));
                }
                int settlementId = readPositiveInt("Settlement ID: ");
                boolean owned = false;
                for (int i = 0; i < existing.size(); i++) {
                    if (existing.get(i).getSettlementId() == settlementId) {
                        owned = true;
                        break;
                    }
                }
                if (!owned) {
                    throw new IllegalArgumentException("Settlement #" + settlementId + " does not belong to this room/tenant.");
                }
                String newStatus = readChoice("New refund status", new String[]{
                        DepositSettlement.REFUND_PENDING, DepositSettlement.REFUND_ON_HOLD,
                        DepositSettlement.REFUND_APPROVED, DepositSettlement.REFUND_COMPLETED});
                boolean updated = VERIFICATION_SERVICE.updateSettlementRefundStatus(settlementId, newStatus);
                System.out.println(updated ? "Refund status updated." : "Settlement not found.");
            }
            default -> System.out.println("Invalid sub-option.");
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

    private static int readOptionalPositiveInt(String prompt) {
        while (true) {
            int value = readInt(prompt);
            if (inputClosed || value >= 0) {
                return value;
            }
            System.out.println("Enter zero or a positive number.");
        }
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
