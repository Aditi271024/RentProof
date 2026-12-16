package com.rentproof.marketplace;

import com.rentproof.connection.ConnectionRequest;
import com.rentproof.property.Property;
import com.rentproof.property.Room;
import com.rentproof.tenant.Tenant;

/**
 * TenantDashboardSummary encapsulates the logged-in tenant's active housing assignment,
 * landlord contact information, rental terms, and latest move-out request status.
 */
public class TenantDashboardSummary {

    private Tenant tenant;
    private Property assignedProperty;
    private Room assignedRoom;
    private int landlordId;
    private String landlordName;
    private String landlordEmail;
    private String landlordPhone;
    private double effectiveMonthlyRent;
    private String connectionStatus;
    private ConnectionRequest latestMoveOutRequest;

    public Tenant getTenant() {
        return tenant;
    }

    public void setTenant(Tenant tenant) {
        this.tenant = tenant;
    }

    public Property getAssignedProperty() {
        return assignedProperty;
    }

    public void setAssignedProperty(Property assignedProperty) {
        this.assignedProperty = assignedProperty;
    }

    public Room getAssignedRoom() {
        return assignedRoom;
    }

    public void setAssignedRoom(Room assignedRoom) {
        this.assignedRoom = assignedRoom;
    }

    public int getLandlordId() {
        return landlordId;
    }

    public void setLandlordId(int landlordId) {
        this.landlordId = landlordId;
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

    public double getEffectiveMonthlyRent() {
        return effectiveMonthlyRent;
    }

    public void setEffectiveMonthlyRent(double effectiveMonthlyRent) {
        this.effectiveMonthlyRent = effectiveMonthlyRent;
    }

    public String getConnectionStatus() {
        return connectionStatus;
    }

    public void setConnectionStatus(String connectionStatus) {
        this.connectionStatus = connectionStatus;
    }

    public ConnectionRequest getLatestMoveOutRequest() {
        return latestMoveOutRequest;
    }

    public void setLatestMoveOutRequest(ConnectionRequest latestMoveOutRequest) {
        this.latestMoveOutRequest = latestMoveOutRequest;
    }

    public boolean hasAssignedPropertyAndRoom() {
        return assignedProperty != null
                && assignedRoom != null
                && assignedProperty.getPropertyId() > 0
                && assignedRoom.getRoomId() > 0;
    }
}
