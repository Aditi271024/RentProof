package com.rentproof.marketplace;

import com.rentproof.property.Property;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * PropertyListing combines the common {@link Property} model with landlord details,
 * room listings, and derived facility tags for the Tenant Marketplace.
 *
 * Concepts used:
 * - Composition reusing existing Property and Room models (no duplicate model fields)
 * - Comparable natural sorting by Property name
 * - Stream API & Lambda helpers for vacancy count and rent ranges
 */
public class PropertyListing implements Comparable<PropertyListing> {

    private final Property property;
    private String landlordName;
    private String landlordEmail;
    private String landlordPhone;
    private final ArrayList<RoomListing> rooms;
    private final ArrayList<String> facilities;

    public PropertyListing(Property property, String landlordName, String landlordEmail, String landlordPhone) {
        this.property = Objects.requireNonNull(property, "Property model cannot be null.");
        this.landlordName = landlordName;
        this.landlordEmail = landlordEmail;
        this.landlordPhone = landlordPhone;
        this.rooms = new ArrayList<>();
        this.facilities = parseFacilities(property.getDescription());
    }

    public Property getProperty() {
        return property;
    }

    public int getPropertyId() {
        return property.getPropertyId();
    }

    public String getPropertyName() {
        return property.getPropertyName();
    }

    public String getPropertyType() {
        return property.getPropertyType();
    }

    public String getCity() {
        return property.getCity();
    }

    public String getState() {
        return property.getState();
    }

    public String getLandlordName() {
        return landlordName;
    }

    public void setLandlordName(String landlordName) {
        this.landlordName = landlordName;
    }

    public String getLandlordEmail() {
        return landlordEmail;
    }

    public void setLandlordEmail(String landlordEmail) {
        this.landlordEmail = landlordEmail;
    }

    public String getLandlordPhone() {
        return landlordPhone;
    }

    public void setLandlordPhone(String landlordPhone) {
        this.landlordPhone = landlordPhone;
    }

    public ArrayList<RoomListing> getRooms() {
        return rooms;
    }

    public void addRoom(RoomListing roomListing) {
        if (roomListing != null) {
            rooms.add(roomListing);
        }
    }

    public ArrayList<String> getFacilities() {
        return facilities;
    }

    public String getFacilitiesSummary() {
        if (facilities.isEmpty()) {
            return property.getDescription() != null && !property.getDescription().trim().isEmpty()
                    ? property.getDescription().trim()
                    : "Standard amenities";
        }
        return String.join(", ", facilities);
    }

    public List<RoomListing> getAvailableRooms() {
        return rooms.stream()
                .filter(RoomListing::isVacant)
                .sorted()
                .collect(Collectors.toList());
    }

    public long getVacantRoomCount() {
        return rooms.stream()
                .filter(RoomListing::isVacant)
                .count();
    }

    public double getMinEffectiveRent() {
        return rooms.stream()
                .mapToDouble(RoomListing::getEffectiveRent)
                .filter(rent -> rent > 0)
                .min()
                .orElse(property.getMonthlyRent());
    }

    public double getMaxEffectiveRent() {
        return rooms.stream()
                .mapToDouble(RoomListing::getEffectiveRent)
                .filter(rent -> rent > 0)
                .max()
                .orElse(property.getMonthlyRent());
    }

    public boolean hasVacantRooms() {
        return getVacantRoomCount() > 0;
    }

    public boolean matchesLocation(String locationQuery) {
        if (locationQuery == null || locationQuery.trim().isEmpty()) {
            return true;
        }
        String needle = locationQuery.trim().toLowerCase(Locale.ROOT);
        return containsIgnoreCase(property.getCity(), needle)
                || containsIgnoreCase(property.getState(), needle)
                || containsIgnoreCase(property.getAddress(), needle)
                || containsIgnoreCase(property.getPincode(), needle);
    }

    public boolean matchesRoomType(String roomTypeQuery, boolean onlyAvailableRooms) {
        if (roomTypeQuery == null || roomTypeQuery.trim().isEmpty()) {
            return true;
        }
        String needle = roomTypeQuery.trim().toLowerCase(Locale.ROOT);
        if (containsIgnoreCase(property.getPropertyType(), needle)) {
            return !onlyAvailableRooms || hasVacantRooms();
        }
        return rooms.stream()
                .filter(room -> !onlyAvailableRooms || room.isVacant())
                .anyMatch(room -> containsIgnoreCase(room.getRoomType(), needle)
                        || containsIgnoreCase(room.getRoomNumber(), needle));
    }

    public boolean matchesRentRange(Double minRent, Double maxRent, boolean onlyAvailableRooms) {
        if (minRent == null && maxRent == null) {
            return true;
        }
        if (rooms.isEmpty()) {
            if (onlyAvailableRooms) {
                return false;
            }
            double rent = property.getMonthlyRent();
            boolean aboveMin = (minRent == null) || rent >= minRent;
            boolean belowMax = (maxRent == null) || rent <= maxRent;
            return aboveMin && belowMax;
        }
        return rooms.stream()
                .filter(room -> !onlyAvailableRooms || room.isVacant())
                .anyMatch(room -> {
                    double rent = room.getEffectiveRent();
                    boolean aboveMin = (minRent == null) || rent >= minRent;
                    boolean belowMax = (maxRent == null) || rent <= maxRent;
                    return aboveMin && belowMax;
                });
    }

    private static boolean containsIgnoreCase(String value, String lowercaseNeedle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(lowercaseNeedle);
    }

    private static ArrayList<String> parseFacilities(String description) {
        ArrayList<String> tags = new ArrayList<>();
        if (description == null || description.trim().isEmpty()) {
            return tags;
        }
        String cleaned = description.replace(" and ", ", ").replace(".", "");
        Arrays.stream(cleaned.split(","))
                .map(String::trim)
                .filter(token -> !token.isEmpty())
                .distinct()
                .forEach(tags::add);
        return tags;
    }

    @Override
    public int compareTo(PropertyListing other) {
        if (other == null) {
            return 1;
        }
        return this.property.compareTo(other.property);
    }
}
