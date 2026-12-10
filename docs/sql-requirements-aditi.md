# SQL Requirements for Aditi (RentProof Schema Coordinator)

> **Module Owner:** Gungun (Landlord Connection Requests, Room Assignment Workflow, Maintenance Complaints, Rental Agreement Records)  
> **Database:** `rentproof` (InnoDB, `utf8mb4_unicode_ci`)  
> **Note:** Existing tables (`landlords`, `properties`, `rooms`, `tenants`, `payments`, `reminders`) were preserved without modifications. Please review and apply the additive changes below to `database/rentproof.sql` and `DatabaseInitializer.java`.

---

## 1. Updates Required on Existing `tenants` Table

To support tenant connection workflow before and after room assignment:

```sql
ALTER TABLE tenants
    ADD COLUMN landlord_id INT NULL AFTER tenant_id,
    ADD COLUMN connection_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' AFTER tenant_status,
    MODIFY COLUMN property_id INT NULL,
    MODIFY COLUMN room_id INT NULL,
    MODIFY COLUMN move_in_date DATE NULL,
    ADD CONSTRAINT fk_tenants_landlord
        FOREIGN KEY (landlord_id) REFERENCES landlords(landlord_id)
        ON DELETE RESTRICT ON UPDATE CASCADE;

CREATE INDEX idx_tenants_landlord ON tenants(landlord_id);
CREATE INDEX idx_tenants_connection_status ON tenants(connection_status);
```

*Why nullable `property_id`, `room_id`, and `move_in_date`?*  
When Shweta creates a tenant profile prior to landlord approval, a room is not assigned yet. Once the landlord approves the connection request in `ConnectionRequestDAO.approveRequestAndAssignRoom(...)`, `landlord_id`, `property_id`, `room_id`, `move_in_date`, `tenant_status = 'Active'`, and `connection_status = 'ACTIVE'` are updated atomically in the same transaction that marks `rooms.room_status = 'Occupied'`.

*(For existing seeded active tenants, backfill `landlord_id` from `properties.landlord_id` and set `connection_status = 'ACTIVE'`.)*

---

## 2. New Table: `connection_requests`

```sql
CREATE TABLE IF NOT EXISTS connection_requests (
    request_id INT NOT NULL AUTO_INCREMENT,
    tenant_id INT NOT NULL,
    landlord_id INT NOT NULL,
    property_id INT NOT NULL,
    room_id INT NOT NULL,
    request_date DATE NOT NULL,
    request_status VARCHAR(20) NOT NULL DEFAULT 'PENDING', -- 'PENDING', 'APPROVED', 'REJECTED'
    remarks TEXT NULL,
    processed_at TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (request_id),
    KEY idx_conn_req_landlord_status (landlord_id, request_status),
    KEY idx_conn_req_tenant (tenant_id),
    KEY idx_conn_req_room (room_id),
    CONSTRAINT fk_conn_req_tenant FOREIGN KEY (tenant_id)
        REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_conn_req_landlord FOREIGN KEY (landlord_id)
        REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_conn_req_property FOREIGN KEY (property_id)
        REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_conn_req_room FOREIGN KEY (room_id)
        REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

---

## 3. New Table: `maintenance_complaints`

```sql
CREATE TABLE IF NOT EXISTS maintenance_complaints (
    complaint_id INT NOT NULL AUTO_INCREMENT,
    tenant_id INT NOT NULL,
    landlord_id INT NOT NULL,
    property_id INT NOT NULL,
    room_id INT NOT NULL,
    category VARCHAR(50) NOT NULL,
    description TEXT NOT NULL,
    submission_date DATE NOT NULL,
    complaint_status VARCHAR(20) NOT NULL DEFAULT 'Pending', -- 'Pending', 'In Progress', 'Resolved'
    resolution_notes TEXT NULL,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (complaint_id),
    KEY idx_complaints_landlord_status (landlord_id, complaint_status),
    KEY idx_complaints_tenant (tenant_id),
    CONSTRAINT fk_complaints_tenant FOREIGN KEY (tenant_id)
        REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_complaints_landlord FOREIGN KEY (landlord_id)
        REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_complaints_property FOREIGN KEY (property_id)
        REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_complaints_room FOREIGN KEY (room_id)
        REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```

---

## 4. New Table: `rental_agreements`

```sql
CREATE TABLE IF NOT EXISTS rental_agreements (
    agreement_id INT NOT NULL AUTO_INCREMENT,
    tenant_id INT NOT NULL,
    landlord_id INT NOT NULL,
    property_id INT NOT NULL,
    room_id INT NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    monthly_rent DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    security_deposit DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    agreement_status VARCHAR(20) NOT NULL DEFAULT 'Active', -- 'Draft', 'Active', 'Expired', 'Terminated'
    terms_summary TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (agreement_id),
    KEY idx_agreements_landlord (landlord_id),
    KEY idx_agreements_tenant (tenant_id),
    KEY idx_agreements_room_status (room_id, agreement_status),
    CONSTRAINT fk_agreements_tenant FOREIGN KEY (tenant_id)
        REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_agreements_landlord FOREIGN KEY (landlord_id)
        REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_agreements_property FOREIGN KEY (property_id)
        REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_agreements_room FOREIGN KEY (room_id)
        REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
```
