package com.rentproof;

import com.rentproof.agreement.RentalAgreement;
import com.rentproof.agreement.RentalAgreementDAO;
import com.rentproof.agreement.RentalAgreementService;
import com.rentproof.complaint.MaintenanceComplaint;
import com.rentproof.complaint.MaintenanceComplaintDAO;
import com.rentproof.complaint.MaintenanceComplaintService;
import com.rentproof.connection.ConnectionRequest;
import com.rentproof.connection.ConnectionRequestDAO;
import com.rentproof.connection.ConnectionRequestService;
import com.rentproof.database.DBConnection;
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
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * LandlordWorkflowTest - Independent Verification & Testing Suite
 * for Gungun's assigned modules:
 * 1. Landlord Connection Requests & Approval/Rejection
 * 2. Transaction-Based Room Assignment + Concurrent Double-Booking Prevention
 * 3. Maintenance Complaints Lifecycle
 * 4. Rental Agreement Records Lifecycle
 *
 * Uses isolated in-memory DAO subclasses for deterministic behavioral,
 * transaction-rollback, and multi-threaded concurrency tests (safe while awaiting
 * Aditi's schema migration), plus live DBConnection compatibility checks.
 */
public class LandlordWorkflowTest {

    private static int passedCount = 0;
    private static int failedCount = 0;

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println("   RENTPROOF - INDEPENDENT WORKFLOW TEST SUITE (GUNGUN)          ");
        System.out.println("=================================================================\n");

        testConnectionRequestAndRoomAssignment();
        testOccupiedRoomRejectionAndRollback();
        testConcurrentDoubleBookingPrevention();
        testMaintenanceComplaintsWorkflow();
        testRentalAgreementsWorkflow();
        testLiveDatabaseCompatibility();

        System.out.println("\n=================================================================");
        System.out.println("   TEST SUMMARY: " + passedCount + " PASSED | " + failedCount + " FAILED");
        System.out.println("=================================================================");
        if (failedCount > 0) {
            System.exit(1);
        }
    }

    private static void check(String testName, boolean condition) {
        if (condition) {
            passedCount++;
            System.out.println("  [PASS] " + testName);
        } else {
            failedCount++;
            System.err.println("  [FAIL] " + testName);
        }
    }

    // =========================================================================
    // TEST 1: CONNECTION REQUEST SUBMISSION, APPROVAL, REJECTION & HASHMAP
    // =========================================================================
    private static void testConnectionRequestAndRoomAssignment() {
        System.out.println("--- 1. Connection Request & Room Assignment Workflow ---");
        InMemoryWorld world = new InMemoryWorld();
        InMemoryConnectionRequestDAO reqDAO = new InMemoryConnectionRequestDAO(world);
        ConnectionRequestService service = new ConnectionRequestService(reqDAO);

        try {
            // Submit two requests for two different vacant rooms (103 and 201)
            ConnectionRequest r1 = new ConnectionRequest(
                    10, 1, 1, 103, Date.valueOf(LocalDate.now()), "Need quiet corner room");
            int id1 = service.submitConnectionRequest(r1, false);
            check("Create connection request #1 returns positive ID", id1 > 0);

            ConnectionRequest r2 = new ConnectionRequest(
                    11, 1, 1, 201, Date.valueOf(LocalDate.now().minusDays(1)), "Second floor preferred");
            int id2 = service.submitConnectionRequest(r2, false);
            check("Create connection request #2 returns positive ID", id2 > 0);

            // Approve request #1
            boolean approved = service.approveConnectionRequest(
                    id1, 1, Date.valueOf(LocalDate.now()), 9000.0);
            check("Approve request #1 succeeds", approved);
            check("Request #1 status updated to APPROVED",
                    ConnectionRequest.STATUS_APPROVED.equals(world.requests.get(id1).getRequestStatus()));
            check("Room 103 status updated to Occupied",
                    "Occupied".equals(world.roomStatuses.get(103)));
            check("Tenant #10 property_id updated", world.tenantProperty.get(10) == 1);
            check("Tenant #10 room_id updated", world.tenantRoom.get(10) == 103);
            check("Tenant #10 landlord_id updated", world.tenantLandlord.get(10) == 1);
            check("Tenant #10 connection_status updated to ACTIVE",
                    "ACTIVE".equals(world.tenantConnectionStatus.get(10)));

            // Reject request #2
            boolean rejected = service.rejectConnectionRequest(id2, 1, "Room reserved for maintenance");
            check("Reject request #2 succeeds", rejected);
            check("Request #2 status updated to REJECTED",
                    ConnectionRequest.STATUS_REJECTED.equals(world.requests.get(id2).getRequestStatus()));
            check("Room 201 remains Vacant after rejection",
                    "Vacant".equals(world.roomStatuses.get(201)));

            // Rejecting an already approved request must throw IllegalStateException
            boolean doubleRejectBlocked = false;
            try {
                service.rejectConnectionRequest(id1, 1, "Too late");
            } catch (IllegalStateException ex) {
                doubleRejectBlocked = true;
            }
            check("Rejecting an already APPROVED request is blocked", doubleRejectBlocked);

            // HashMap summary & Comparator sorting
            HashMap<String, Integer> summary = service.getRequestStatusSummary(1);
            check("HashMap summary counts APPROVED=1", summary.get(ConnectionRequest.STATUS_APPROVED) == 1);
            check("HashMap summary counts REJECTED=1", summary.get(ConnectionRequest.STATUS_REJECTED) == 1);
            check("HashMap summary counts TOTAL=2", summary.get("TOTAL") == 2);

        } catch (Exception e) {
            check("Unexpected exception in Test 1: " + e.getMessage(), false);
        }
    }

    // =========================================================================
    // TEST 2: OCCUPIED ROOM PREVENTION & ATOMIC ROLLBACK
    // =========================================================================
    private static void testOccupiedRoomRejectionAndRollback() {
        System.out.println("\n--- 2. Occupied Room Rejection & Rollback Safety ---");
        InMemoryWorld world = new InMemoryWorld();
        InMemoryConnectionRequestDAO reqDAO = new InMemoryConnectionRequestDAO(world);
        ConnectionRequestService service = new ConnectionRequestService(reqDAO);

        try {
            // Room 101 is pre-seeded as Occupied
            ConnectionRequest occupiedReq = new ConnectionRequest(
                    12, 1, 1, 101, Date.valueOf(LocalDate.now()), "Requesting already occupied room");
            int reqId = service.submitConnectionRequest(occupiedReq, false);

            boolean failedAsExpected = false;
            try {
                service.approveConnectionRequest(reqId, 1, Date.valueOf(LocalDate.now()), 8500.0);
            } catch (IllegalStateException ex) {
                failedAsExpected = true;
            }

            check("Approving request for Occupied room #101 is prevented", failedAsExpected);
            check("Rollback preserved request status as PENDING",
                    ConnectionRequest.STATUS_PENDING.equals(world.requests.get(reqId).getRequestStatus()));
            check("Tenant #12 connection_status was NOT changed to ACTIVE",
                    !"ACTIVE".equals(world.tenantConnectionStatus.get(12)));
        } catch (Exception e) {
            check("Unexpected exception in Test 2: " + e.getMessage(), false);
        }
    }

    // =========================================================================
    // TEST 3: CONCURRENT DOUBLE-BOOKING PREVENTION (THREADS + REENTRANT LOCK)
    // =========================================================================
    private static void testConcurrentDoubleBookingPrevention() {
        System.out.println("\n--- 3. Concurrent Request Safety & Double-Booking Prevention ---");
        InMemoryWorld world = new InMemoryWorld();
        InMemoryConnectionRequestDAO reqDAO = new InMemoryConnectionRequestDAO(world);
        ConnectionRequestService service = new ConnectionRequestService(reqDAO);

        try {
            // Two different tenants concurrently target the SAME vacant room (201)
            final int rA = service.submitConnectionRequest(
                    new ConnectionRequest(10, 1, 1, 201, Date.valueOf(LocalDate.now()), "Thread A"), false);
            final int rB = service.submitConnectionRequest(
                    new ConnectionRequest(11, 1, 1, 201, Date.valueOf(LocalDate.now()), "Thread B"), false);

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger successCount = new AtomicInteger(0);
            AtomicInteger blockedCount = new AtomicInteger(0);

            Runnable taskA = () -> {
                ready.countDown();
                try {
                    start.await();
                    if (service.approveConnectionRequest(rA, 1, Date.valueOf(LocalDate.now()), 9000.0)) {
                        successCount.incrementAndGet();
                    }
                } catch (IllegalStateException ex) {
                    blockedCount.incrementAndGet();
                } catch (Exception ignored) {
                }
            };

            Runnable taskB = () -> {
                ready.countDown();
                try {
                    start.await();
                    if (service.approveConnectionRequest(rB, 1, Date.valueOf(LocalDate.now()), 9000.0)) {
                        successCount.incrementAndGet();
                    }
                } catch (IllegalStateException ex) {
                    blockedCount.incrementAndGet();
                } catch (Exception ignored) {
                }
            };

            Thread t1 = new Thread(taskA);
            Thread t2 = new Thread(taskB);
            t1.start();
            t2.start();
            ready.await();
            start.countDown();
            t1.join();
            t2.join();

            check("Exactly 1 concurrent approval succeeds for room #201", successCount.get() == 1);
            check("Exactly 1 concurrent approval is blocked (no double booking)", blockedCount.get() == 1);
            check("Room #201 is Occupied by only one tenant", "Occupied".equals(world.roomStatuses.get(201)));
        } catch (Exception e) {
            check("Unexpected exception in Test 3: " + e.getMessage(), false);
        }
    }

    // =========================================================================
    // TEST 4: MAINTENANCE COMPLAINTS LIFECYCLE
    // =========================================================================
    private static void testMaintenanceComplaintsWorkflow() {
        System.out.println("\n--- 4. Maintenance Complaints Workflow ---");
        InMemoryComplaintDAO dao = new InMemoryComplaintDAO();
        MaintenanceComplaintService service = new MaintenanceComplaintService(dao);

        try {
            // Validation test: short description
            boolean rejectedShort = false;
            try {
                service.submitComplaint(new MaintenanceComplaint(
                        1, 1, 1, 101, "Plumbing", "Leak", Date.valueOf(LocalDate.now())));
            } catch (IllegalArgumentException ex) {
                rejectedShort = true;
            }
            check("Reject complaint with description shorter than 5 chars", rejectedShort);

            // Submit valid complaints
            int c1 = service.submitComplaint(new MaintenanceComplaint(
                    1, 1, 1, 101, "Plumbing", "Bathroom tap leaking continuously",
                    Date.valueOf(LocalDate.now().minusDays(2))));
            int c2 = service.submitComplaint(new MaintenanceComplaint(
                    2, 1, 1, 102, "Electrical", "Ceiling fan regulator sparking",
                    Date.valueOf(LocalDate.now())));
            check("Submit complaint #1 (Pending)", c1 > 0);
            check("Submit complaint #2 (Pending)", c2 > 0);

            // Landlord progresses c1: Pending -> In Progress -> Resolved
            check("Landlord updates complaint #1 to In Progress",
                    service.updateComplaintStatus(c1, 1, MaintenanceComplaint.STATUS_IN_PROGRESS,
                            "Plumber assigned for evening visit"));
            check("Landlord updates complaint #1 to Resolved",
                    service.updateComplaintStatus(c1, 1, MaintenanceComplaint.STATUS_RESOLVED,
                            "Replaced washer and tested tap"));

            // Tenant checks complaint statuses
            ArrayList<MaintenanceComplaint> tenant1Complaints = service.getComplaintsForTenant(1);
            check("Tenant #1 views complaint status == Resolved",
                    tenant1Complaints.size() == 1
                            && MaintenanceComplaint.STATUS_RESOLVED.equals(tenant1Complaints.get(0).getComplaintStatus()));

            // Landlord views Comparator-sorted list (Pending before Resolved)
            ArrayList<MaintenanceComplaint> landlordList = service.getComplaintsForLandlord(1);
            check("Comparator puts Pending complaint ahead of Resolved",
                    landlordList.size() == 2
                            && landlordList.get(0).getComplaintId() == c2);

            // HashMap summary & category breakdown
            HashMap<String, Integer> statusMap = service.getStatusSummary(1);
            HashMap<String, Integer> catMap = service.getCategoryBreakdown(1);
            check("HashMap complaint status summary Pending=1, Resolved=1",
                    statusMap.get("Pending") == 1 && statusMap.get("Resolved") == 1);
            check("HashMap category breakdown Plumbing=1, Electrical=1",
                    catMap.get("Plumbing") == 1 && catMap.get("Electrical") == 1);
        } catch (Exception e) {
            check("Unexpected exception in Test 4: " + e.getMessage(), false);
        }
    }

    // =========================================================================
    // TEST 5: RENTAL AGREEMENTS LIFECYCLE
    // =========================================================================
    private static void testRentalAgreementsWorkflow() {
        System.out.println("\n--- 5. Rental Agreement Records Workflow ---");
        InMemoryAgreementDAO dao = new InMemoryAgreementDAO();
        RentalAgreementService service = new RentalAgreementService(dao);

        try {
            Date start = Date.valueOf("2026-12-01");
            Date badEnd = Date.valueOf("2026-11-01");
            Date end = Date.valueOf("2027-11-30");

            // Invalid date order rejected
            boolean badDateRejected = false;
            try {
                service.createAgreement(new RentalAgreement(
                        1, 1, 1, 101, start, badEnd, 8500.0, 17000.0,
                        RentalAgreement.STATUS_ACTIVE, "12-month standard lease"));
            } catch (IllegalArgumentException ex) {
                badDateRejected = true;
            }
            check("Reject agreement when endDate <= startDate", badDateRejected);

            // Valid active agreement created
            int a1 = service.createAgreement(new RentalAgreement(
                    1, 1, 1, 101, start, end, 8500.0, 17000.0,
                    RentalAgreement.STATUS_ACTIVE, "11-month residential lease, 1 month notice"));
            check("Create active rental agreement #1", a1 > 0);

            // Overlapping active agreement for same room rejected
            boolean overlapBlocked = false;
            try {
                service.createAgreement(new RentalAgreement(
                        2, 1, 1, 101, Date.valueOf("2027-01-01"), Date.valueOf("2027-12-31"),
                        8500.0, 17000.0, RentalAgreement.STATUS_ACTIVE, "Duplicate lease"));
            } catch (IllegalStateException ex) {
                overlapBlocked = true;
            }
            check("Prevent overlapping Active rental agreement on same room", overlapBlocked);

            // Landlord & Tenant views
            ArrayList<RentalAgreement> landlordView = service.getAgreementsForLandlord(1);
            ArrayList<RentalAgreement> tenantView = service.getAgreementsForTenant(1);
            check("Landlord views agreement record", landlordView.size() == 1);
            check("Tenant views agreement record", tenantView.size() == 1);

            // Status update
            check("Update agreement status to Terminated",
                    service.updateAgreementStatus(a1, 1, RentalAgreement.STATUS_TERMINATED));
            check("Agreement status persisted as Terminated",
                    RentalAgreement.STATUS_TERMINATED.equals(service.getAgreementById(a1).getAgreementStatus()));
        } catch (Exception e) {
            check("Unexpected exception in Test 5: " + e.getMessage(), false);
        }
    }

    // =========================================================================
    // TEST 6: LIVE MYSQL COMPATIBILITY CHECK (NO SCHEMA MODIFICATION)
    // =========================================================================
    private static void testLiveDatabaseCompatibility() {
        System.out.println("\n--- 6. Live MySQL Connectivity & Schema Inspection ---");
        if (!DBConnection.testConnection()) {
            System.out.println("  [INFO] Live MySQL server not reachable in current env; skipping live JDBC checks.");
            return;
        }
        try (Connection conn = DBConnection.getConnection()) {
            check("DBConnection.getConnection() succeeded", conn != null && !conn.isClosed());

            PropertyDAO propDAO = new PropertyDAO();
            RoomDAO roomDAO = new RoomDAO();
            TenantDAO tenantDAO = new TenantDAO();
            ArrayList<Property> props = propDAO.getAllProperties();
            ArrayList<Room> rooms = roomDAO.getAllRooms();
            ArrayList<Tenant> tenants = tenantDAO.getAllTenants();
            check("Existing shared DAOs read live records (props=" + props.size()
                    + ", rooms=" + rooms.size() + ", tenants=" + tenants.size() + ")",
                    props != null && rooms != null && tenants != null);

            DatabaseMetaData meta = conn.getMetaData();
            System.out.println("  [INFO] Pending Aditi schema status:");
            printTablePresence(meta, "connection_requests");
            printTablePresence(meta, "maintenance_complaints");
            printTablePresence(meta, "rental_agreements");
        } catch (Exception e) {
            check("Live DB check exception: " + e.getMessage(), false);
        }
    }

    private static void printTablePresence(DatabaseMetaData meta, String table) throws SQLException {
        try (ResultSet rs = meta.getTables("rentproof", null, table, null)) {
            System.out.println("    - Table '" + table + "': "
                    + (rs.next() ? "PRESENT" : "PENDING (awaiting Aditi's migration)"));
        }
    }

    // =========================================================================
    // IN-MEMORY TEST DOUBLES FOR TRANSACTIONAL & CONCURRENCY SIMULATION
    // =========================================================================

    private static class InMemoryWorld {
        final HashMap<Integer, String> roomStatuses = new HashMap<>();
        final HashMap<Integer, Integer> roomOwners = new HashMap<>();
        final HashMap<Integer, Integer> tenantProperty = new HashMap<>();
        final HashMap<Integer, Integer> tenantRoom = new HashMap<>();
        final HashMap<Integer, Integer> tenantLandlord = new HashMap<>();
        final HashMap<Integer, String> tenantConnectionStatus = new HashMap<>();
        final HashMap<Integer, ConnectionRequest> requests = new HashMap<>();
        int nextReqId = 1;

        InMemoryWorld() {
            roomStatuses.put(101, "Occupied");
            roomOwners.put(101, 1);
            roomStatuses.put(103, "Vacant");
            roomOwners.put(103, 1);
            roomStatuses.put(201, "Vacant");
            roomOwners.put(201, 1);
        }
    }

    private static class InMemoryConnectionRequestDAO extends ConnectionRequestDAO {
        private final InMemoryWorld world;

        InMemoryConnectionRequestDAO(InMemoryWorld world) {
            this.world = world;
        }

        @Override
        public synchronized int createRequest(ConnectionRequest request) {
            int id = world.nextReqId++;
            request.setRequestId(id);
            request.setRequestStatus(ConnectionRequest.STATUS_PENDING);
            world.requests.put(id, request);
            return id;
        }

        @Override
        public synchronized ConnectionRequest getRequestById(int requestId) {
            return world.requests.get(requestId);
        }

        @Override
        public synchronized ArrayList<ConnectionRequest> getRequestsByLandlord(int landlordId) {
            ArrayList<ConnectionRequest> list = new ArrayList<>();
            for (ConnectionRequest r : world.requests.values()) {
                if (r.getLandlordId() == landlordId) list.add(r);
            }
            return list;
        }

        @Override
        public synchronized boolean rejectRequest(int requestId, int landlordId, String reason) {
            ConnectionRequest req = world.requests.get(requestId);
            if (req == null || req.getLandlordId() != landlordId
                    || !ConnectionRequest.STATUS_PENDING.equals(req.getRequestStatus())) {
                return false;
            }
            req.setRequestStatus(ConnectionRequest.STATUS_REJECTED);
            req.setRemarks(reason);
            return true;
        }

        @Override
        public boolean approveRequestAndAssignRoom(int requestId, int landlordId, Date moveInDate,
                                                   Double agreedRent) {
            ConnectionRequest lookup = getRequestById(requestId);
            if (lookup == null) {
                throw new IllegalArgumentException("Request not found");
            }
            ReentrantLock lock = getRoomLock(lookup.getRoomId());
            lock.lock();
            try {
                // Simulate transaction snapshot and atomic commit/rollback
                ConnectionRequest req = world.requests.get(requestId);
                if (!ConnectionRequest.STATUS_PENDING.equals(req.getRequestStatus())) {
                    throw new IllegalStateException("Request already processed");
                }
                String roomStatus = world.roomStatuses.get(req.getRoomId());
                if (!"Vacant".equalsIgnoreCase(roomStatus)) {
                    throw new IllegalStateException("Room is not vacant (" + roomStatus + ")");
                }
                // Mutate only after all preconditions pass (atomic commit)
                world.roomStatuses.put(req.getRoomId(), "Occupied");
                world.tenantProperty.put(req.getTenantId(), req.getPropertyId());
                world.tenantRoom.put(req.getTenantId(), req.getRoomId());
                world.tenantLandlord.put(req.getTenantId(), landlordId);
                world.tenantConnectionStatus.put(req.getTenantId(), "ACTIVE");
                req.setRequestStatus(ConnectionRequest.STATUS_APPROVED);
                return true;
            } finally {
                lock.unlock();
            }
        }
    }

    private static class InMemoryComplaintDAO extends MaintenanceComplaintDAO {
        private final HashMap<Integer, MaintenanceComplaint> store = new HashMap<>();
        private int nextId = 1;

        @Override
        public int submitComplaint(MaintenanceComplaint complaint) {
            int id = nextId++;
            complaint.setComplaintId(id);
            store.put(id, complaint);
            return id;
        }

        @Override
        public MaintenanceComplaint getComplaintById(int complaintId) {
            return store.get(complaintId);
        }

        @Override
        public ArrayList<MaintenanceComplaint> getComplaintsByLandlord(int landlordId) {
            ArrayList<MaintenanceComplaint> list = new ArrayList<>();
            for (MaintenanceComplaint c : store.values()) {
                if (c.getLandlordId() == landlordId) list.add(c);
            }
            return list;
        }

        @Override
        public ArrayList<MaintenanceComplaint> getComplaintsByTenant(int tenantId) {
            ArrayList<MaintenanceComplaint> list = new ArrayList<>();
            for (MaintenanceComplaint c : store.values()) {
                if (c.getTenantId() == tenantId) list.add(c);
            }
            return list;
        }

        @Override
        public boolean updateComplaintStatus(int complaintId, int landlordId, String newStatus,
                                             String resolutionNotes) {
            MaintenanceComplaint c = store.get(complaintId);
            if (c == null || c.getLandlordId() != landlordId) return false;
            c.setComplaintStatus(newStatus);
            c.setResolutionNotes(resolutionNotes);
            return true;
        }
    }

    private static class InMemoryAgreementDAO extends RentalAgreementDAO {
        private final HashMap<Integer, RentalAgreement> store = new HashMap<>();
        private int nextId = 1;

        @Override
        public int createAgreement(RentalAgreement agreement) {
            int id = nextId++;
            agreement.setAgreementId(id);
            store.put(id, agreement);
            return id;
        }

        @Override
        public RentalAgreement getAgreementById(int agreementId) {
            return store.get(agreementId);
        }

        @Override
        public ArrayList<RentalAgreement> getAgreementsByLandlord(int landlordId) {
            ArrayList<RentalAgreement> list = new ArrayList<>();
            for (RentalAgreement a : store.values()) {
                if (a.getLandlordId() == landlordId) list.add(a);
            }
            return list;
        }

        @Override
        public ArrayList<RentalAgreement> getAgreementsByTenant(int tenantId) {
            ArrayList<RentalAgreement> list = new ArrayList<>();
            for (RentalAgreement a : store.values()) {
                if (a.getTenantId() == tenantId) list.add(a);
            }
            return list;
        }

        @Override
        public boolean updateAgreementStatus(int agreementId, int landlordId, String newStatus) {
            RentalAgreement a = store.get(agreementId);
            if (a == null || a.getLandlordId() != landlordId) return false;
            a.setAgreementStatus(newStatus);
            return true;
        }

        @Override
        public boolean hasOverlappingActiveAgreement(int roomId, Date startDate, Date endDate) {
            for (RentalAgreement a : store.values()) {
                if (a.getRoomId() == roomId
                        && RentalAgreement.STATUS_ACTIVE.equalsIgnoreCase(a.getAgreementStatus())
                        && !a.getStartDate().after(endDate)
                        && !a.getEndDate().before(startDate)) {
                    return true;
                }
            }
            return false;
        }
    }
}
