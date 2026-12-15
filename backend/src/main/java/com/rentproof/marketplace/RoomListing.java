package com.rentproof.marketplace;

import com.rentproof.property.Room;

import java.util.Objects;

/**
 * RoomListing wraps the common {@link Room} model with marketplace display attributes
 * such as effective monthly rent, derived room type, and property facilities.
 *
 * Concepts used:
 * - Composition over duplicating existing Room model fields
 * - Encapsulation and Comparable natural ordering (rent ascending, then room number)
 */
public class RoomListing implements Comparable<RoomListing> {

    private final Room room;
    private String propertyType;
    private String roomType;
    private String facilities;
    private double effectiveRent;

    public RoomListing(Room room, String propertyType, String roomType, String facilities, double effectiveRent) {
        this.room = Objects.requireNonNull(room, "Room model cannot be null.");
        this.propertyType = propertyType;
        this.roomType = deriveRoomType(room.getRoomNumber(), roomType, propertyType);
        this.facilities = facilities;
        this.effectiveRent = effectiveRent > 0 ? effectiveRent : room.getMonthlyRent();
    }

    public Room getRoom() {
        return room;
    }

    public int getRoomId() {
        return room.getRoomId();
    }

    public int getPropertyId() {
        return room.getPropertyId();
    }

    public String getRoomNumber() {
        return room.getRoomNumber();
    }

    public String getRoomStatus() {
        return room.getRoomStatus();
    }

    public boolean isVacant() {
        return "Vacant".equalsIgnoreCase(room.getRoomStatus());
    }

    public String getPropertyType() {
        return propertyType;
    }

    public void setPropertyType(String propertyType) {
        this.propertyType = propertyType;
    }

    public String getRoomType() {
        return roomType;
    }

    public void setRoomType(String roomType) {
        this.roomType = deriveRoomType(room.getRoomNumber(), roomType, propertyType);
    }

    public String getFacilities() {
        return facilities;
    }

    public void setFacilities(String facilities) {
        this.facilities = facilities;
    }

    public double getEffectiveRent() {
        return effectiveRent;
    }

    public void setEffectiveRent(double effectiveRent) {
        this.effectiveRent = effectiveRent;
    }

    /**
     * Derives a searchable room type label from explicit room_type (if present) or
     * existing room_number/property_type metadata without requiring schema changes.
     */
    private static String deriveRoomType(String roomNumber, String explicitRoomType, String propertyType) {
        if (explicitRoomType != null && !explicitRoomType.trim().isEmpty()) {
            return explicitRoomType.trim();
        }
        if (roomNumber != null) {
            String normalized = roomNumber.trim().toLowerCase();
            if (normalized.contains("master")) return "Master";
            if (normalized.contains("guest")) return "Guest";
            if (normalized.contains("standard")) return "Standard";
            if (normalized.contains("single")) return "Single";
            if (normalized.contains("double") || normalized.contains("shared")) return "Shared";
        }
        return (propertyType != null && !propertyType.trim().isEmpty()) ? propertyType.trim() : "Standard";
    }

    @Override
    public int compareTo(RoomListing other) {
        if (other == null) {
            return 1;
        }
        int rentCmp = Double.compare(this.effectiveRent, other.effectiveRent);
        if (rentCmp != 0) {
            return rentCmp;
        }
        return this.room.compareTo(other.room);
    }
}
