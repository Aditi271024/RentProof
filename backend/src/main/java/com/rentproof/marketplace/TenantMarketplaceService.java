package com.rentproof.marketplace;

import com.rentproof.connection.ConnectionRequest;
import com.rentproof.connection.ConnectionRequestComparators;
import com.rentproof.connection.ConnectionRequestService;
import com.rentproof.tenant.Tenant;

import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * TenantMarketplaceService implements business logic, Stream API filtering,
 * Comparator/Lambda sorting, Iterator traversal, and HashMap analytics for
 * Shweta's Tenant Marketplace and Tenant Dashboard module.
 *
 * Coordinates with Gungun's {@link ConnectionRequestService} for submitting
 * connection requests that landlords approve/reject.
 */
public class TenantMarketplaceService {

    public static final String SORT_RENT_ASC = "RENT_ASC";
    public static final String SORT_RENT_DESC = "RENT_DESC";
    public static final String SORT_NAME_ASC = "NAME_ASC";
    public static final String SORT_VACANT_DESC = "VACANT_DESC";

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[6-9][0-9]{9}$");

    private final TenantMarketplaceDAO marketplaceDAO;
    private final ConnectionRequestService connectionRequestService;

    public TenantMarketplaceService() {
        this(new TenantMarketplaceDAO(), new ConnectionRequestService());
    }

    public TenantMarketplaceService(TenantMarketplaceDAO marketplaceDAO,
                                    ConnectionRequestService connectionRequestService) {
        this.marketplaceDAO = marketplaceDAO;
        this.connectionRequestService = connectionRequestService;
    }

    /**
     * Authenticates a tenant dynamically against MySQL (no hardcoded tenant IDs).
     */
    public Tenant authenticateTenant(String email, String phone) throws SQLException {
        if (email == null || email.trim().isEmpty()) {
            throw new IllegalArgumentException("Tenant email is required.");
        }
        if (phone == null || phone.trim().isEmpty()) {
            throw new IllegalArgumentException("Registered phone number is required.");
        }
        return marketplaceDAO.findTenantByEmailAndPhone(email, phone);
    }

    /**
     * Registers a new unassigned tenant profile (Pending / PENDING) with validated contact info.
     */
    public Tenant registerTenant(String fullName,
                                 String email,
                                 String phone,
                                 String emergencyContact,
                                 String permanentAddress,
                                 String idProofNumber) throws SQLException {
        if (fullName == null || fullName.trim().length() < 3) {
            throw new IllegalArgumentException("Tenant full name must be at least 3 characters long.");
        }
        if (email == null || !EMAIL_PATTERN.matcher(email.trim()).matches()) {
            throw new IllegalArgumentException("Invalid email address format (e.g. tenant@domain.com).");
        }
        if (phone == null || !PHONE_PATTERN.matcher(phone.trim()).matches()) {
            throw new IllegalArgumentException("Phone number must be a valid 10-digit mobile number.");
        }
        if (emergencyContact != null && !emergencyContact.trim().isEmpty()
                && !PHONE_PATTERN.matcher(emergencyContact.trim()).matches()) {
            throw new IllegalArgumentException("Emergency contact must be a valid 10-digit mobile number.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (marketplaceDAO.tenantEmailExists(normalizedEmail)) {
            throw new IllegalArgumentException("A tenant account with this email already exists. Please login instead.");
        }

        Tenant tenant = new Tenant();
        tenant.setFullName(fullName.trim());
        tenant.setEmail(normalizedEmail);
        tenant.setPhone(phone.trim());
        tenant.setEmergencyContact(emergencyContact != null && !emergencyContact.trim().isEmpty()
                ? emergencyContact.trim() : null);
        tenant.setPermanentAddress(permanentAddress != null && !permanentAddress.trim().isEmpty()
                ? permanentAddress.trim() : null);
        tenant.setIdProofNumber(idProofNumber != null && !idProofNumber.trim().isEmpty()
                ? idProofNumber.trim() : null);
        tenant.setSecurityDeposit(0.0);
        tenant.setTenantStatus("Pending");

        marketplaceDAO.createSelfRegisteredTenant(tenant);
        return tenant;
    }

    /**
     * Loads a tenant profile using an already-authenticated tenant ID.
     */
    public Tenant getAuthenticatedTenant(int tenantId) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid authenticated tenant ID is required.");
        }
        return marketplaceDAO.getTenantProfile(tenantId);
    }

    // =========================================================================
    // A. BROWSE PROPERTIES
    // =========================================================================

    /**
     * Returns all landlord-registered properties sorted naturally by name (Comparable).
     */
    public ArrayList<PropertyListing> browseAllProperties() throws SQLException {
        ArrayList<PropertyListing> listings = marketplaceDAO.getAllPropertyListings();
        Collections.sort(listings);
        return listings;
    }

    // =========================================================================
    // B. SEARCH AND FILTER (Stream API + Lambdas + Comparator)
    // =========================================================================

    /**
     * Filters properties by location, min/max rent, room/property type, and vacancy,
     * then sorts the result using Comparator + Lambda expressions.
     */
    public ArrayList<PropertyListing> searchAndFilterProperties(String location,
                                                                Double minRent,
                                                                Double maxRent,
                                                                String roomType,
                                                                boolean onlyAvailableRooms,
                                                                String sortOrder) throws SQLException {
        if (minRent != null && minRent < 0) {
            throw new IllegalArgumentException("Minimum rent cannot be negative.");
        }
        if (maxRent != null && maxRent < 0) {
            throw new IllegalArgumentException("Maximum rent cannot be negative.");
        }
        if (minRent != null && maxRent != null && minRent > maxRent) {
            throw new IllegalArgumentException("Minimum rent cannot exceed maximum rent.");
        }

        ArrayList<PropertyListing> allListings = marketplaceDAO.getAllPropertyListings();
        Comparator<PropertyListing> comparator = resolveComparator(sortOrder);

        return allListings.stream()
                .filter(listing -> listing.matchesLocation(location))
                .filter(listing -> listing.matchesRentRange(minRent, maxRent, onlyAvailableRooms))
                .filter(listing -> listing.matchesRoomType(roomType, onlyAvailableRooms))
                .filter(listing -> !onlyAvailableRooms || listing.hasVacantRooms())
                .sorted(comparator)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Extracts unique city names across registered properties using Stream map + distinct.
     */
    public ArrayList<String> getDistinctCities() throws SQLException {
        return marketplaceDAO.getAllPropertyListings().stream()
                .map(PropertyListing::getCity)
                .filter(city -> city != null && !city.trim().isEmpty())
                .map(String::trim)
                .distinct()
                .sorted(String::compareToIgnoreCase)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Extracts unique room/property types using Stream flatMap + map + distinct.
     */
    public ArrayList<String> getDistinctRoomTypes() throws SQLException {
        ArrayList<PropertyListing> listings = marketplaceDAO.getAllPropertyListings();
        ArrayList<String> propertyTypes = listings.stream()
                .map(PropertyListing::getPropertyType)
                .filter(type -> type != null && !type.trim().isEmpty())
                .map(String::trim)
                .collect(Collectors.toCollection(ArrayList::new));

        listings.stream()
                .flatMap(listing -> listing.getRooms().stream())
                .map(RoomListing::getRoomType)
                .filter(type -> type != null && !type.trim().isEmpty())
                .map(String::trim)
                .forEach(propertyTypes::add);

        return propertyTypes.stream()
                .distinct()
                .sorted(String::compareToIgnoreCase)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Uses Iterator to extract strictly vacant rooms for a property listing.
     */
    public ArrayList<RoomListing> extractVacantRoomsWithIterator(PropertyListing listing) {
        ArrayList<RoomListing> vacant = new ArrayList<>();
        if (listing == null || listing.getRooms() == null) {
            return vacant;
        }
        Iterator<RoomListing> iterator = listing.getRooms().iterator();
        while (iterator.hasNext()) {
            RoomListing room = iterator.next();
            if (room != null && room.isVacant()) {
                vacant.add(room);
            }
        }
        Collections.sort(vacant);
        return vacant;
    }

    /**
     * Groups properties by city using HashMap.
     */
    public HashMap<String, ArrayList<PropertyListing>> groupPropertiesByCity() throws SQLException {
        ArrayList<PropertyListing> listings = browseAllProperties();
        HashMap<String, ArrayList<PropertyListing>> grouped = new HashMap<>();
        Iterator<PropertyListing> iterator = listings.iterator();
        while (iterator.hasNext()) {
            PropertyListing listing = iterator.next();
            String city = listing.getCity() != null ? listing.getCity().trim() : "Unknown";
            ArrayList<PropertyListing> bucket = grouped.get(city);
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(city, bucket);
            }
            bucket.add(listing);
        }
        return grouped;
    }

    /**
     * Aggregates marketplace statistics in a HashMap.
     */
    public HashMap<String, Long> getMarketplaceStats() throws SQLException {
        ArrayList<PropertyListing> listings = marketplaceDAO.getAllPropertyListings();
        long totalProperties = listings.size();
        long totalRooms = listings.stream()
                .mapToLong(listing -> listing.getRooms().size())
                .sum();
        long vacantRooms = listings.stream()
                .mapToLong(PropertyListing::getVacantRoomCount)
                .sum();
        long distinctCities = listings.stream()
                .map(PropertyListing::getCity)
                .filter(c -> c != null && !c.trim().isEmpty())
                .distinct()
                .count();

        HashMap<String, Long> stats = new HashMap<>();
        stats.put("totalProperties", totalProperties);
        stats.put("totalRooms", totalRooms);
        stats.put("vacantRooms", vacantRooms);
        stats.put("distinctCities", distinctCities);
        return stats;
    }

    // =========================================================================
    // C. PROPERTY DETAILS
    // =========================================================================

    /**
     * Returns full details (property, landlord, rooms, facilities) for one property.
     */
    public PropertyListing getPropertyDetails(int propertyId) throws SQLException {
        if (propertyId <= 0) {
            throw new IllegalArgumentException("Property ID must be greater than zero.");
        }
        PropertyListing listing = marketplaceDAO.getPropertyListingById(propertyId);
        if (listing == null) {
            throw new IllegalArgumentException("Property #" + propertyId + " was not found.");
        }
        return listing;
    }

    // =========================================================================
    // D. CONNECTION REQUEST INTERFACE (Coordinates with Gungun's Module)
    // =========================================================================

    /**
     * Submits a connection request from the logged-in tenant to the property's landlord
     * for a vacant room, storing it as PENDING via ConnectionRequestService.
     */
    public int sendConnectionRequest(int tenantId,
                                     int propertyId,
                                     int roomId,
                                     Date requestDate,
                                     String remarks) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        if (propertyId <= 0) {
            throw new IllegalArgumentException("Valid property ID is required.");
        }
        if (roomId <= 0) {
            throw new IllegalArgumentException("Valid room ID is required.");
        }

        Tenant tenant = marketplaceDAO.getTenantProfile(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("Authenticated tenant #" + tenantId + " does not exist.");
        }

        PropertyListing property = getPropertyDetails(propertyId);
        RoomListing targetRoom = property.getRooms().stream()
                .filter(room -> room.getRoomId() == roomId)
                .findFirst()
                .orElse(null);

        if (targetRoom == null) {
            throw new IllegalArgumentException("Room #" + roomId + " does not belong to property #" + propertyId + ".");
        }
        if (!targetRoom.isVacant()) {
            throw new IllegalStateException("Room #" + roomId + " (" + targetRoom.getRoomNumber()
                    + ") is not vacant (status: " + targetRoom.getRoomStatus() + ").");
        }
        if (marketplaceDAO.hasPendingConnectionRequest(tenantId, roomId)) {
            throw new IllegalStateException("You already have a PENDING connection request for room #"
                    + roomId + ".");
        }

        Date effectiveDate = requestDate != null ? requestDate : Date.valueOf(LocalDate.now());
        ConnectionRequest request = new ConnectionRequest(
                tenantId,
                property.getProperty().getLandlordId(),
                propertyId,
                roomId,
                effectiveDate,
                remarks
        );
        return connectionRequestService.submitConnectionRequest(request, false);
    }

    /**
     * Returns all connection requests submitted by the logged-in tenant (excluding move-out requests).
     */
    public ArrayList<ConnectionRequest> getMyConnectionRequests(int tenantId) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        List<ConnectionRequest> all = connectionRequestService.getRequestsForTenant(tenantId);
        return all.stream()
                .filter(req -> req.getRequestStatus() == null
                        || !req.getRequestStatus().toUpperCase(Locale.ROOT).startsWith("MOVE_OUT_"))
                .sorted(new ConnectionRequestComparators.ByRequestDateDescComparator())
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Cancels a PENDING connection request belonging to the logged-in tenant.
     */
    public boolean cancelPendingRequest(int requestId, int tenantId) throws SQLException {
        if (requestId <= 0) {
            throw new IllegalArgumentException("Valid request ID is required.");
        }
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }

        ConnectionRequest existing = connectionRequestService.getRequestById(requestId);
        if (existing == null || existing.getTenantId() != tenantId) {
            throw new IllegalArgumentException("Connection request #" + requestId + " was not found for your account.");
        }
        if (!ConnectionRequest.STATUS_PENDING.equalsIgnoreCase(existing.getRequestStatus())) {
            throw new IllegalStateException("Only PENDING requests can be cancelled (current status: "
                    + existing.getRequestStatus() + ").");
        }
        return marketplaceDAO.cancelPendingConnectionRequest(requestId, tenantId);
    }

    // =========================================================================
    // E. TENANT DASHBOARD (My Property & Room)
    // =========================================================================

    /**
     * Returns complete Tenant Dashboard information once assigned by landlord.
     */
    public TenantDashboardSummary getTenantDashboard(int tenantId) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        TenantDashboardSummary summary = marketplaceDAO.getTenantDashboard(tenantId);
        if (summary == null) {
            throw new IllegalArgumentException("Tenant #" + tenantId + " was not found.");
        }
        ArrayList<ConnectionRequest> moveOutRequests = getMyMoveOutRequests(tenantId);
        if (!moveOutRequests.isEmpty()) {
            summary.setLatestMoveOutRequest(moveOutRequests.get(0));
        }
        return summary;
    }

    // =========================================================================
    // F. MOVE-OUT REQUEST
    // =========================================================================

    /**
     * Submits a move-out request for an Active tenant with an assigned property and room.
     */
    public int submitMoveOutRequest(int tenantId, Date requestedMoveOutDate, String reason) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        if (requestedMoveOutDate == null) {
            throw new IllegalArgumentException("Preferred move-out date is required.");
        }

        TenantDashboardSummary dashboard = getTenantDashboard(tenantId);
        Tenant tenant = dashboard.getTenant();
        if (!"Active".equalsIgnoreCase(tenant.getTenantStatus()) || !dashboard.hasAssignedPropertyAndRoom()) {
            throw new IllegalStateException("Only an Active tenant with an assigned room can submit a move-out request.");
        }
        if (dashboard.getLandlordId() <= 0) {
            throw new IllegalStateException("Assigned landlord details could not be resolved for this tenancy.");
        }
        if (marketplaceDAO.hasPendingMoveOutRequest(tenantId)) {
            throw new IllegalStateException("You already have an active move-out request awaiting review.");
        }

        return marketplaceDAO.submitMoveOutRequest(
                tenantId,
                dashboard.getLandlordId(),
                dashboard.getAssignedProperty().getPropertyId(),
                dashboard.getAssignedRoom().getRoomId(),
                requestedMoveOutDate,
                reason
        );
    }

    /**
     * Retrieves all move-out requests submitted by the logged-in tenant.
     */
    public ArrayList<ConnectionRequest> getMyMoveOutRequests(int tenantId) throws SQLException {
        if (tenantId <= 0) {
            throw new IllegalArgumentException("Valid tenant ID is required.");
        }
        ArrayList<ConnectionRequest> list = marketplaceDAO.getMoveOutRequestsByTenant(tenantId);
        Collections.sort(list, new ConnectionRequestComparators.ByRequestDateDescComparator());
        return list;
    }

    private Comparator<PropertyListing> resolveComparator(String sortOrder) {
        if (SORT_RENT_ASC.equalsIgnoreCase(sortOrder)) {
            return Comparator.comparingDouble(PropertyListing::getMinEffectiveRent)
                    .thenComparing(PropertyListing::getPropertyName, String.CASE_INSENSITIVE_ORDER);
        }
        if (SORT_RENT_DESC.equalsIgnoreCase(sortOrder)) {
            return Comparator.comparingDouble(PropertyListing::getMinEffectiveRent).reversed()
                    .thenComparing(PropertyListing::getPropertyName, String.CASE_INSENSITIVE_ORDER);
        }
        if (SORT_VACANT_DESC.equalsIgnoreCase(sortOrder)) {
            return Comparator.comparingLong(PropertyListing::getVacantRoomCount).reversed()
                    .thenComparingDouble(PropertyListing::getMinEffectiveRent);
        }
        return Comparator.naturalOrder();
    }
}
