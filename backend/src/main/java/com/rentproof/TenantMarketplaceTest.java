package com.rentproof;

import com.rentproof.connection.ConnectionRequest;
import com.rentproof.connection.ConnectionRequestDAO;
import com.rentproof.connection.ConnectionRequestService;
import com.rentproof.database.DBConnection;
import com.rentproof.marketplace.PropertyListing;
import com.rentproof.marketplace.RoomListing;
import com.rentproof.marketplace.TenantDashboardSummary;
import com.rentproof.marketplace.TenantMarketplaceDAO;
import com.rentproof.marketplace.TenantMarketplaceService;
import com.rentproof.property.Property;
import com.rentproof.property.PropertyDAO;
import com.rentproof.property.Room;
import com.rentproof.property.RoomDAO;
import com.rentproof.tenant.Tenant;
import com.rentproof.tenant.TenantDAO;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;

/**
 * TenantMarketplaceTest - Verification Suite for Shweta's Tenant Marketplace
 * and Tenant Dashboard module.
 *
 * Covers:
 * 1. Browsing properties, rooms, facilities, and HashMap city grouping/stats
 * 2. Stream API search/filtering (location, min/max rent, room type, vacancy)
 * 3. Comparator + Lambda sorting (RENT_ASC, RENT_DESC, NAME_ASC, VACANT_DESC)
 * 4. Iterator vacant-room extraction
 * 5. Connection request submission, validation, status viewing, cancellation
 * 6. Coordination with Gungun's ConnectionRequestService approval -> Tenant Dashboard
 * 7. Move-out request workflow & duplicate prevention
 * 8. Live MySQL compatibility check when database is reachable
 */
public class TenantMarketplaceTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println("   RENTPROOF - TENANT MARKETPLACE & DASHBOARD TEST SUITE         ");
        System.out.println("=================================================================\n");

        testBrowseSearchFilterAndSorting();
        testTenantSelfRegistrationAndLogin();
        testConnectionRequestsAndCancellation();
        testDashboardAfterApprovalAndMoveOutFlow();
        testLiveDatabaseCompatibility();

        System.out.println("\n=================================================================");
        System.out.println("   TEST SUMMARY: " + passed + " PASSED | " + failed + " FAILED");
        System.out.println("=================================================================");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
            System.out.println("  [PASS] " + name);
        } else {
            failed++;
            System.err.println("  [FAIL] " + name);
        }
    }

    // =========================================================================
    // TEST 1: BROWSE, STREAM FILTER, COMPARATOR/LAMBDA SORT, ITERATOR, HASHMAP
    // =========================================================================
    private static void testBrowseSearchFilterAndSorting() {
        System.out.println("--- 1. Browse, Stream Filter, Lambda Sorting & Iterator ---");
        InMemoryMarketplaceWorld world = new InMemoryMarketplaceWorld();
        InMemoryMarketplaceDAO dao = new InMemoryMarketplaceDAO(world);
        InMemoryConnectionRequestDAO reqDao = new InMemoryConnectionRequestDAO(world);
        TenantMarketplaceService service = new TenantMarketplaceService(
                dao, new ConnectionRequestService(reqDao));

        try {
            ArrayList<PropertyListing> all = service.browseAllProperties();
            check("Browse returns all 3 registered properties", all.size() == 3);
            check("Comparable natural sort orders Blue Ridge before Ivory Heights",
                    "Blue Ridge Residency".equals(all.get(0).getPropertyName()));

            ArrayList<String> cities = service.getDistinctCities();
            check("Stream distinct extracts 2 unique cities (Greater Noida, Noida)", cities.size() == 2);

            ArrayList<String> roomTypes = service.getDistinctRoomTypes();
            check("Stream flatMap+distinct includes Master and PG room types",
                    roomTypes.contains("Master") && roomTypes.contains("PG"));

            ArrayList<PropertyListing> noidaLowHigh = service.searchAndFilterProperties(
                    "Noida", 8000.0, 12000.0, null, true, TenantMarketplaceService.SORT_RENT_ASC);
            check("Location + Rent + Vacancy filter matches all 3 Noida/Greater Noida properties",
                    noidaLowHigh.size() == 3);
            check("RENT_ASC puts Rs.8500 property ahead of Rs.9000 property",
                    noidaLowHigh.get(0).getMinEffectiveRent() <= noidaLowHigh.get(2).getMinEffectiveRent());

            ArrayList<PropertyListing> masterVacantOnly = service.searchAndFilterProperties(
                    null, null, null, "Master", true, TenantMarketplaceService.SORT_NAME_ASC);
            check("Room type 'Master' + available-only excludes Property #2 because Master room is Occupied",
                    masterVacantOnly.isEmpty());

            ArrayList<PropertyListing> rentDesc = service.searchAndFilterProperties(
                    null, null, null, null, false, TenantMarketplaceService.SORT_RENT_DESC);
            check("RENT_DESC puts Rs.11000/9000 Ivory Heights first",
                    "Ivory Heights 3BHK Flat".equals(rentDesc.get(0).getPropertyName()));

            ArrayList<PropertyListing> masterOnly = service.searchAndFilterProperties(
                    null, null, null, "Master", false, TenantMarketplaceService.SORT_NAME_ASC);
            check("Room type filter 'Master' narrows to Ivory Heights",
                    masterOnly.size() == 1 && masterOnly.get(0).getPropertyId() == 2);

            PropertyListing details = service.getPropertyDetails(1);
            ArrayList<RoomListing> vacantViaIter = service.extractVacantRoomsWithIterator(details);
            check("Iterator extracts only 1 vacant room (103) from Property #1",
                    vacantViaIter.size() == 1 && "103".equals(vacantViaIter.get(0).getRoomNumber()));
            check("Property details includes landlord info & facilities",
                    "Aditi Sharma".equals(details.getLandlordName())
                            && details.getFacilities().contains("Wi-Fi"));

            HashMap<String, ArrayList<PropertyListing>> grouped = service.groupPropertiesByCity();
            check("HashMap groups 2 Noida properties under 'Noida'",
                    grouped.get("Noida") != null && grouped.get("Noida").size() == 2);

            HashMap<String, Long> stats = service.getMarketplaceStats();
            check("HashMap marketplace stats count 3 vacant rooms total",
                    stats.get("vacantRooms") == 3L);

            boolean negativeRentBlocked = false;
            try {
                service.searchAndFilterProperties(null, -100.0, 5000.0, null, false, null);
            } catch (IllegalArgumentException e) {
                negativeRentBlocked = true;
            }
            check("Negative minimum rent throws IllegalArgumentException", negativeRentBlocked);
        } catch (Exception e) {
            failed++;
            System.err.println("  [FAIL] Unexpected exception in Test 1: " + e.getMessage());
        }
    }

    // =========================================================================
    // TEST 1B: TENANT SELF-REGISTRATION & LOGIN
    // =========================================================================
    private static void testTenantSelfRegistrationAndLogin() {
        System.out.println("\n--- 1B. Tenant Self-Registration & Login ---");
        InMemoryMarketplaceWorld world = new InMemoryMarketplaceWorld();
        InMemoryMarketplaceDAO dao = new InMemoryMarketplaceDAO(world);
        TenantMarketplaceService service = new TenantMarketplaceService(
                dao, new ConnectionRequestService(new InMemoryConnectionRequestDAO(world)));

        try {
            Tenant registered = service.registerTenant(
                    "Neha Sharma", "Neha.Sharma@Gmail.com", "9876543211",
                    "9811122233", "Sector 18, Noida", "PAN-NEHA1234K");
            check("Tenant self-registration assigns positive tenant ID and Pending status",
                    registered.getTenantId() > 0 && "Pending".equalsIgnoreCase(registered.getTenantStatus()));

            Tenant loggedIn = service.authenticateTenant("neha.sharma@gmail.com", "9876543211");
            check("Registered tenant can log in case-insensitively with email + phone",
                    loggedIn != null && loggedIn.getTenantId() == registered.getTenantId());

            boolean dupRejected = false;
            try {
                service.registerTenant("Neha Clone", "neha.sharma@gmail.com", "9876500000", null, null, null);
            } catch (IllegalArgumentException e) {
                dupRejected = true;
            }
            check("Duplicate tenant email rejected on self-registration", dupRejected);

            boolean badPhoneRejected = false;
            try {
                service.registerTenant("Bad Phone", "badphone@gmail.com", "12345", null, null, null);
            } catch (IllegalArgumentException e) {
                badPhoneRejected = true;
            }
            check("Invalid 10-digit phone rejected on self-registration", badPhoneRejected);
        } catch (Exception e) {
            failed++;
            System.err.println("  [FAIL] Unexpected exception in Self-Registration test: " + e.getMessage());
        }
    }

    // =========================================================================
    // TEST 2: CONNECTION REQUEST SUBMISSION, VALIDATION & CANCELLATION
    // =========================================================================
    private static void testConnectionRequestsAndCancellation() {
        System.out.println("\n--- 2. Connection Request Submission & Cancellation ---");
        InMemoryMarketplaceWorld world = new InMemoryMarketplaceWorld();
        InMemoryMarketplaceDAO dao = new InMemoryMarketplaceDAO(world);
        InMemoryConnectionRequestDAO reqDao = new InMemoryConnectionRequestDAO(world);
        TenantMarketplaceService service = new TenantMarketplaceService(
                dao, new ConnectionRequestService(reqDao));

        try {
            // Tenant #10 (Pending onboarding) requests vacant Room #103 in Property #1
            int reqId = service.sendConnectionRequest(
                    10, 1, 103, Date.valueOf(LocalDate.now()), "Interested in Room 103");
            check("Submitting connection request for vacant room returns positive ID", reqId > 0);

            ArrayList<ConnectionRequest> myReqs = service.getMyConnectionRequests(10);
            check("My Connection Requests shows 1 PENDING request",
                    myReqs.size() == 1 && ConnectionRequest.STATUS_PENDING.equals(myReqs.get(0).getRequestStatus()));

            // Prevent duplicate pending request for same room
            boolean duplicateBlocked = false;
            try {
                service.sendConnectionRequest(10, 1, 103, Date.valueOf(LocalDate.now()), "Duplicate");
            } catch (IllegalStateException e) {
                duplicateBlocked = true;
            }
            check("Duplicate PENDING request for same room is blocked", duplicateBlocked);

            // Prevent requesting an occupied room (#101)
            boolean occupiedBlocked = false;
            try {
                service.sendConnectionRequest(10, 1, 101, Date.valueOf(LocalDate.now()), "Occupied room");
            } catch (IllegalStateException e) {
                occupiedBlocked = true;
            }
            check("Requesting an Occupied room is blocked", occupiedBlocked);

            // Cancel pending request
            boolean cancelled = service.cancelPendingRequest(reqId, 10);
            check("Tenant cancels own PENDING connection request", cancelled);
            check("Cancelled request status becomes CANCELLED",
                    TenantMarketplaceDAO.STATUS_CANCELLED.equals(world.requests.get(reqId).getRequestStatus()));

            // Cannot cancel an already cancelled request
            boolean secondCancelBlocked = false;
            try {
                service.cancelPendingRequest(reqId, 10);
            } catch (IllegalStateException e) {
                secondCancelBlocked = true;
            }
            check("Cancelling non-PENDING request is blocked", secondCancelBlocked);
        } catch (Exception e) {
            failed++;
            System.err.println("  [FAIL] Unexpected exception in Test 2: " + e.getMessage());
        }
    }

    // =========================================================================
    // TEST 3: TENANT DASHBOARD AFTER APPROVAL & MOVE-OUT REQUEST WORKFLOW
    // =========================================================================
    private static void testDashboardAfterApprovalAndMoveOutFlow() {
        System.out.println("\n--- 3. Tenant Dashboard & Move-Out Request Workflow ---");
        InMemoryMarketplaceWorld world = new InMemoryMarketplaceWorld();
        InMemoryMarketplaceDAO dao = new InMemoryMarketplaceDAO(world);
        InMemoryConnectionRequestDAO reqDao = new InMemoryConnectionRequestDAO(world);
        ConnectionRequestService gungunConnService = new ConnectionRequestService(
                reqDao, new StubTenantDAO(world), new StubPropertyDAO(world), new StubRoomDAO(world));
        TenantMarketplaceService service = new TenantMarketplaceService(dao, gungunConnService);

        try {
            // Before approval: dashboard shows unassigned state and move-out is blocked
            TenantDashboardSummary beforeApproval = service.getTenantDashboard(10);
            check("Unassigned tenant dashboard shows hasAssignedPropertyAndRoom == false",
                    !beforeApproval.hasAssignedPropertyAndRoom());

            boolean moveOutBeforeAssignBlocked = false;
            try {
                service.submitMoveOutRequest(10, Date.valueOf(LocalDate.now().plusDays(15)), "Early");
            } catch (IllegalStateException e) {
                moveOutBeforeAssignBlocked = true;
            }
            check("Unassigned/Pending tenant cannot submit move-out request", moveOutBeforeAssignBlocked);

            // Submit connection request and have landlord approve via Gungun's ConnectionRequestService
            int reqId = service.sendConnectionRequest(
                    10, 2, 202, Date.valueOf(LocalDate.now()), "Master guest room request");
            boolean approved = gungunConnService.approveConnectionRequest(
                    reqId, 1, Date.valueOf(LocalDate.now()), 8800.0);
            check("Landlord approves connection request via Gungun's ConnectionRequestService", approved);

            TenantDashboardSummary afterApproval = service.getTenantDashboard(10);
            check("Tenant Dashboard shows assigned property after approval",
                    afterApproval.hasAssignedPropertyAndRoom()
                            && "Ivory Heights 3BHK Flat".equals(afterApproval.getAssignedProperty().getPropertyName()));
            check("Tenant Dashboard shows assigned room and landlord details",
                    "Room-B (Guest)".equals(afterApproval.getAssignedRoom().getRoomNumber())
                            && "Aditi Sharma".equals(afterApproval.getLandlordName()));
            check("Tenant Dashboard displays agreed monthly rent Rs. 8800.0",
                    Math.abs(afterApproval.getEffectiveMonthlyRent() - 8800.0) < 0.01);

            // Submit move-out request for active tenant #10
            int moveOutId = service.submitMoveOutRequest(
                    10, Date.valueOf(LocalDate.now().plusDays(30)), "Relocating for job");
            check("Active tenant submits move-out request successfully", moveOutId > 0);

            ArrayList<ConnectionRequest> moveOuts = service.getMyMoveOutRequests(10);
            check("Move-out request list shows status MOVE_OUT_PENDING",
                    moveOuts.size() == 1
                            && TenantMarketplaceDAO.MOVE_OUT_PENDING.equals(moveOuts.get(0).getRequestStatus()));

            // Verify connection requests list still excludes move-out request
            ArrayList<ConnectionRequest> connReqsOnly = service.getMyConnectionRequests(10);
            check("My Connection Requests excludes MOVE_OUT_PENDING rows",
                    connReqsOnly.size() == 1 && connReqsOnly.get(0).getRequestId() == reqId);

            // Prevent duplicate move-out request while pending
            boolean dupMoveOutBlocked = false;
            try {
                service.submitMoveOutRequest(10, Date.valueOf(LocalDate.now().plusDays(35)), "Again");
            } catch (IllegalStateException e) {
                dupMoveOutBlocked = true;
            }
            check("Duplicate pending move-out request is blocked", dupMoveOutBlocked);

            // Tenant Dashboard surfaces latest move-out status
            TenantDashboardSummary updatedDashboard = service.getTenantDashboard(10);
            check("Tenant Dashboard exposes latest move-out request status",
                    updatedDashboard.getLatestMoveOutRequest() != null
                            && TenantMarketplaceDAO.MOVE_OUT_PENDING.equals(
                            updatedDashboard.getLatestMoveOutRequest().getRequestStatus()));
        } catch (Exception e) {
            failed++;
            System.err.println("  [FAIL] Unexpected exception in Test 3: " + e.getMessage());
        }
    }

    // =========================================================================
    // TEST 4: LIVE MYSQL SCHEMA & READ COMPATIBILITY CHECK
    // =========================================================================
    private static void testLiveDatabaseCompatibility() {
        System.out.println("\n--- 4. Live MySQL Connectivity & Schema Check ---");
        if (!DBConnection.testConnection()) {
            System.out.println("  [INFO] Live MySQL server not reachable in current environment; skipping live DB checks.");
            return;
        }
        try (Connection conn = DBConnection.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            check("DB has properties table", tableExists(meta, "properties"));
            check("DB has rooms table", tableExists(meta, "rooms"));
            check("DB has tenants table", tableExists(meta, "tenants"));
            check("DB has connection_requests table", tableExists(meta, "connection_requests"));

            TenantMarketplaceDAO liveDao = new TenantMarketplaceDAO();
            ArrayList<PropertyListing> listings = liveDao.getAllPropertyListings();
            check("Live query getAllPropertyListings() executes cleanly (" + listings.size() + " properties)",
                    listings != null);
        } catch (SQLException e) {
            failed++;
            System.err.println("  [FAIL] Live DB check error: " + e.getMessage());
        }
    }

    private static boolean tableExists(DatabaseMetaData meta, String tableName) throws SQLException {
        try (ResultSet rs = meta.getTables("rentproof", null, tableName, new String[]{"TABLE"})) {
            return rs.next();
        }
    }

    // =========================================================================
    // IN-MEMORY STUBS FOR DETERMINISTIC ISOLATED UNIT TESTING
    // =========================================================================

    private static final class InMemoryMarketplaceWorld {
        final HashMap<Integer, PropertyListing> properties = new HashMap<>();
        final HashMap<Integer, Tenant> tenants = new HashMap<>();
        final HashMap<Integer, Integer> tenantLandlords = new HashMap<>();
        final HashMap<Integer, String> tenantConnectionStatus = new HashMap<>();
        final HashMap<Integer, ConnectionRequest> requests = new HashMap<>();
        int nextRequestId = 1;

        InMemoryMarketplaceWorld() {
            Property p1 = new Property(1, 1, "Sunrise Executive PG", "PG",
                    "Plot 42, Knowledge Park III", "Greater Noida", "Uttar Pradesh", "201306",
                    6, 8500.0, "Wi-Fi, 3-time meals, power backup and 24x7 security.", null);
            PropertyListing l1 = new PropertyListing(p1, "Aditi Sharma", "aditi.landlord@rentproof.com", "9876543210");
            l1.addRoom(new RoomListing(new Room(101, 1, "101", 8500.0, "Occupied", null), "PG", null, p1.getDescription(), 8500.0));
            l1.addRoom(new RoomListing(new Room(103, 1, "103", 8500.0, "Vacant", null), "PG", null, p1.getDescription(), 8500.0));
            properties.put(1, l1);

            Property p2 = new Property(2, 1, "Ivory Heights 3BHK Flat", "Flat",
                    "Tower B, Flat 702, Golf City", "Noida", "Uttar Pradesh", "201301",
                    3, 28000.0, "Modular kitchen, car parking, Wi-Fi.", null);
            PropertyListing l2 = new PropertyListing(p2, "Aditi Sharma", "aditi.landlord@rentproof.com", "9876543210");
            l2.addRoom(new RoomListing(new Room(201, 2, "Room-A (Master)", 11000.0, "Occupied", null), "Flat", null, p2.getDescription(), 11000.0));
            l2.addRoom(new RoomListing(new Room(202, 2, "Room-B (Guest)", 9000.0, "Vacant", null), "Flat", null, p2.getDescription(), 9000.0));
            properties.put(2, l2);

            Property p3 = new Property(3, 1, "Blue Ridge Residency", "Apartment",
                    "Sector 62, Near Metro Station", "Noida", "Uttar Pradesh", "201309",
                    4, 34000.0, "Club house, swimming pool.", null);
            PropertyListing l3 = new PropertyListing(p3, "Aditi Sharma", "aditi.landlord@rentproof.com", "9876543210");
            l3.addRoom(new RoomListing(new Room(301, 3, "B-101", 8500.0, "Vacant", null), "Apartment", null, p3.getDescription(), 8500.0));
            properties.put(3, l3);

            Tenant t10 = new Tenant();
            t10.setTenantId(10);
            t10.setFullName("Karan Mehta");
            t10.setEmail("karan.mehta@gmail.com");
            t10.setPhone("9812345678");
            t10.setSecurityDeposit(18000.0);
            t10.setTenantStatus("Pending");
            tenants.put(10, t10);
            tenantConnectionStatus.put(10, "PENDING");
        }

        RoomListing findRoomListing(int roomId) {
            for (PropertyListing listing : properties.values()) {
                for (RoomListing r : listing.getRooms()) {
                    if (r.getRoomId() == roomId) return r;
                }
            }
            return null;
        }
    }

    private static final class InMemoryMarketplaceDAO extends TenantMarketplaceDAO {
        private final InMemoryMarketplaceWorld world;

        InMemoryMarketplaceDAO(InMemoryMarketplaceWorld world) {
            this.world = world;
        }

        @Override
        public Tenant findTenantByEmailAndPhone(String email, String phone) {
            for (Tenant t : world.tenants.values()) {
                if (t.getEmail().equalsIgnoreCase(email.trim()) && t.getPhone().equals(phone.trim())) {
                    return t;
                }
            }
            return null;
        }

        @Override
        public boolean tenantEmailExists(String email) {
            for (Tenant t : world.tenants.values()) {
                if (t.getEmail() != null && t.getEmail().equalsIgnoreCase(email.trim())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public int createSelfRegisteredTenant(Tenant tenant) {
            int nextId = 100;
            while (world.tenants.containsKey(nextId)) {
                nextId++;
            }
            tenant.setTenantId(nextId);
            world.tenants.put(nextId, tenant);
            world.tenantConnectionStatus.put(nextId, "PENDING");
            return nextId;
        }

        @Override
        public Tenant getTenantProfile(int tenantId) {
            return world.tenants.get(tenantId);
        }

        @Override
        public ArrayList<PropertyListing> getAllPropertyListings() {
            return new ArrayList<>(world.properties.values());
        }

        @Override
        public PropertyListing getPropertyListingById(int propertyId) {
            return world.properties.get(propertyId);
        }

        @Override
        public boolean hasPendingConnectionRequest(int tenantId, int roomId) {
            for (ConnectionRequest cr : world.requests.values()) {
                if (cr.getTenantId() == tenantId
                        && cr.getRoomId() == roomId
                        && ConnectionRequest.STATUS_PENDING.equalsIgnoreCase(cr.getRequestStatus())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean cancelPendingConnectionRequest(int requestId, int tenantId) {
            ConnectionRequest cr = world.requests.get(requestId);
            if (cr != null && cr.getTenantId() == tenantId
                    && ConnectionRequest.STATUS_PENDING.equalsIgnoreCase(cr.getRequestStatus())) {
                cr.setRequestStatus(STATUS_CANCELLED);
                cr.setProcessedAt(new Timestamp(System.currentTimeMillis()));
                return true;
            }
            return false;
        }

        @Override
        public TenantDashboardSummary getTenantDashboard(int tenantId) {
            Tenant t = world.tenants.get(tenantId);
            if (t == null) return null;
            TenantDashboardSummary summary = new TenantDashboardSummary();
            summary.setTenant(t);
            summary.setConnectionStatus(world.tenantConnectionStatus.get(tenantId));
            summary.setEffectiveMonthlyRent(t.getMonthlyRent());
            if (t.getPropertyId() > 0 && world.properties.containsKey(t.getPropertyId())) {
                PropertyListing listing = world.properties.get(t.getPropertyId());
                summary.setAssignedProperty(listing.getProperty());
                summary.setLandlordId(listing.getProperty().getLandlordId());
                summary.setLandlordName(listing.getLandlordName());
                summary.setLandlordEmail(listing.getLandlordEmail());
                summary.setLandlordPhone(listing.getLandlordPhone());
            }
            if (t.getRoomId() > 0) {
                RoomListing rl = world.findRoomListing(t.getRoomId());
                if (rl != null) summary.setAssignedRoom(rl.getRoom());
            }
            return summary;
        }

        @Override
        public boolean hasPendingMoveOutRequest(int tenantId) {
            for (ConnectionRequest cr : world.requests.values()) {
                if (cr.getTenantId() == tenantId
                        && MOVE_OUT_PENDING.equalsIgnoreCase(cr.getRequestStatus())) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public int submitMoveOutRequest(int tenantId, int landlordId, int propertyId, int roomId,
                                        Date moveOutDate, String remarks) {
            int id = world.nextRequestId++;
            ConnectionRequest cr = new ConnectionRequest(
                    id, tenantId, landlordId, propertyId, roomId, moveOutDate,
                    MOVE_OUT_PENDING, "MOVE_OUT_REQUEST: " + (remarks != null ? remarks : ""),
                    null, new Timestamp(System.currentTimeMillis()));
            PropertyListing listing = world.properties.get(propertyId);
            RoomListing room = world.findRoomListing(roomId);
            if (listing != null) cr.setPropertyName(listing.getPropertyName());
            if (room != null) {
                cr.setRoomNumber(room.getRoomNumber());
                cr.setRoomMonthlyRent(room.getEffectiveRent());
            }
            world.requests.put(id, cr);
            return id;
        }

        @Override
        public ArrayList<ConnectionRequest> getMoveOutRequestsByTenant(int tenantId) {
            ArrayList<ConnectionRequest> list = new ArrayList<>();
            for (ConnectionRequest cr : world.requests.values()) {
                if (cr.getTenantId() == tenantId && cr.getRequestStatus() != null
                        && cr.getRequestStatus().startsWith("MOVE_OUT_")) {
                    list.add(cr);
                }
            }
            return list;
        }
    }

    private static final class InMemoryConnectionRequestDAO extends ConnectionRequestDAO {
        private final InMemoryMarketplaceWorld world;

        InMemoryConnectionRequestDAO(InMemoryMarketplaceWorld world) {
            this.world = world;
        }

        @Override
        public int createRequest(ConnectionRequest request) {
            int id = world.nextRequestId++;
            request.setRequestId(id);
            request.setRequestStatus(ConnectionRequest.STATUS_PENDING);
            PropertyListing prop = world.properties.get(request.getPropertyId());
            RoomListing room = world.findRoomListing(request.getRoomId());
            if (prop != null) request.setPropertyName(prop.getPropertyName());
            if (room != null) {
                request.setRoomNumber(room.getRoomNumber());
                request.setRoomStatus(room.getRoomStatus());
                request.setRoomMonthlyRent(room.getEffectiveRent());
            }
            world.requests.put(id, request);
            return id;
        }

        @Override
        public ConnectionRequest getRequestById(int requestId) {
            return world.requests.get(requestId);
        }

        @Override
        public ArrayList<ConnectionRequest> getRequestsByTenant(int tenantId) {
            ArrayList<ConnectionRequest> list = new ArrayList<>();
            for (ConnectionRequest cr : world.requests.values()) {
                if (cr.getTenantId() == tenantId) list.add(cr);
            }
            return list;
        }

        @Override
        public boolean approveRequestAndAssignRoom(int requestId, int landlordId, Date moveInDate, Double agreedRent) {
            ConnectionRequest cr = world.requests.get(requestId);
            if (cr == null || cr.getLandlordId() != landlordId
                    || !ConnectionRequest.STATUS_PENDING.equalsIgnoreCase(cr.getRequestStatus())) {
                return false;
            }
            RoomListing room = world.findRoomListing(cr.getRoomId());
            if (room == null || !room.isVacant()) {
                return false;
            }
            room.getRoom().setRoomStatus("Occupied");
            Tenant t = world.tenants.get(cr.getTenantId());
            t.setPropertyId(cr.getPropertyId());
            t.setRoomId(cr.getRoomId());
            t.setMoveInDate(moveInDate);
            t.setMonthlyRent(agreedRent != null ? agreedRent : room.getEffectiveRent());
            t.setTenantStatus("Active");
            world.tenantLandlords.put(t.getTenantId(), landlordId);
            world.tenantConnectionStatus.put(t.getTenantId(), "ACTIVE");
            cr.setRequestStatus(ConnectionRequest.STATUS_APPROVED);
            cr.setProcessedAt(new Timestamp(System.currentTimeMillis()));
            return true;
        }
    }

    private static final class StubTenantDAO extends TenantDAO {
        private final InMemoryMarketplaceWorld world;
        StubTenantDAO(InMemoryMarketplaceWorld world) { this.world = world; }
        @Override public Tenant getTenantById(int tenantId) { return world.tenants.get(tenantId); }
    }

    private static final class StubPropertyDAO extends PropertyDAO {
        private final InMemoryMarketplaceWorld world;
        StubPropertyDAO(InMemoryMarketplaceWorld world) { this.world = world; }
        @Override public Property getPropertyById(int propertyId) {
            PropertyListing l = world.properties.get(propertyId);
            return l != null ? l.getProperty() : null;
        }
    }

    private static final class StubRoomDAO extends RoomDAO {
        private final InMemoryMarketplaceWorld world;
        StubRoomDAO(InMemoryMarketplaceWorld world) { this.world = world; }
        @Override public Room getRoomById(int roomId) {
            RoomListing r = world.findRoomListing(roomId);
            return r != null ? r.getRoom() : null;
        }
    }
}
