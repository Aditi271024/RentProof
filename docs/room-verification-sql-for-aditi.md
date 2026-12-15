# RentProof – Room Verification, Damage Reporting, Disputes & Deposit Settlement SQL Requirements

**To:** Aditi Sharma (Database Owner)  
**From:** Room Verification & Security Deposit Settlement Module  
**Target Database:** `rentproof` (Engine: `InnoDB`, Charset: `utf8mb4`, Collation: `utf8mb4_unicode_ci`)

Per project rules, existing finalized tables (`landlords`, `properties`, `rooms`, `tenants`, `payments`, `reminders`) remain untouched. The existing `tenants.security_deposit` column is reused directly.

Please add the following **5 tables** to `database/rentproof.sql` (and `DatabaseInitializer.java` if desired):

```sql
-- ==============================================================================
-- TABLE: room_inspections
-- Purpose: Stores Move-In and Move-Out inspection headers and tenant confirmation
-- ==============================================================================
CREATE TABLE IF NOT EXISTS room_inspections (
    inspection_id INT AUTO_INCREMENT PRIMARY KEY,
    room_id INT NOT NULL,
    tenant_id INT NULL,
    landlord_id INT NULL,
    inspection_type VARCHAR(20) NOT NULL, -- 'MOVE_IN', 'MOVE_OUT'
    inspection_date DATE NOT NULL,
    tenant_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    tenant_confirmed_at TIMESTAMP NULL,
    overall_remarks TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_inspections_room
        FOREIGN KEY (room_id) REFERENCES rooms(room_id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_inspections_tenant
        FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)
        ON DELETE SET NULL
        ON UPDATE CASCADE,
    CONSTRAINT fk_inspections_landlord
        FOREIGN KEY (landlord_id) REFERENCES landlords(landlord_id)
        ON DELETE SET NULL
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_inspections_room_type ON room_inspections(room_id, inspection_type);
CREATE INDEX idx_inspections_tenant ON room_inspections(tenant_id);


-- ==============================================================================
-- TABLE: inspection_photos
-- Purpose: Stores copied photo metadata and relative paths in the photos/ folder
-- ==============================================================================
CREATE TABLE IF NOT EXISTS inspection_photos (
    photo_id INT AUTO_INCREMENT PRIMARY KEY,
    inspection_id INT NOT NULL,
    room_id INT NOT NULL,
    inspection_type VARCHAR(20) NOT NULL, -- 'MOVE_IN', 'MOVE_OUT'
    file_name VARCHAR(255) NOT NULL,
    stored_file_path VARCHAR(500) NOT NULL,
    original_file_name VARCHAR(255) NULL,
    file_size_bytes BIGINT NOT NULL DEFAULT 0,
    captured_date DATE NOT NULL,
    caption VARCHAR(255) NULL,
    uploaded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_photos_inspection
        FOREIGN KEY (inspection_id) REFERENCES room_inspections(inspection_id)
        ON DELETE CASCADE
        ON UPDATE CASCADE,
    CONSTRAINT fk_photos_room
        FOREIGN KEY (room_id) REFERENCES rooms(room_id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_photos_room_type ON inspection_photos(room_id, inspection_type);
CREATE INDEX idx_photos_inspection ON inspection_photos(inspection_id);


-- ==============================================================================
-- TABLE: damage_reports
-- Purpose: Stores manual damage descriptions, severity, and repair cost estimates
-- ==============================================================================
CREATE TABLE IF NOT EXISTS damage_reports (
    damage_id INT AUTO_INCREMENT PRIMARY KEY,
    inspection_id INT NOT NULL,
    room_id INT NOT NULL,
    tenant_id INT NULL,
    damage_description TEXT NOT NULL,
    estimated_repair_cost DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    inspection_date DATE NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'Minor', -- 'Minor', 'Moderate', 'Major'
    report_details TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_damage_inspection
        FOREIGN KEY (inspection_id) REFERENCES room_inspections(inspection_id)
        ON DELETE CASCADE
        ON UPDATE CASCADE,
    CONSTRAINT fk_damage_room
        FOREIGN KEY (room_id) REFERENCES rooms(room_id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_damage_tenant
        FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)
        ON DELETE SET NULL
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_damage_room ON damage_reports(room_id);
CREATE INDEX idx_damage_inspection ON damage_reports(inspection_id);


-- ==============================================================================
-- TABLE: tenant_disputes
-- Purpose: Tracks tenant challenges against damage items and resolution status
-- ==============================================================================
CREATE TABLE IF NOT EXISTS tenant_disputes (
    dispute_id INT AUTO_INCREMENT PRIMARY KEY,
    damage_id INT NOT NULL,
    inspection_id INT NOT NULL,
    room_id INT NOT NULL,
    tenant_id INT NOT NULL,
    dispute_reason TEXT NOT NULL,
    proposed_cost_adjustment DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    dispute_status VARCHAR(30) NOT NULL DEFAULT 'Open', -- 'Open', 'Under Review', 'Resolved', 'Rejected'
    resolution_notes TEXT NULL,
    raised_date DATE NOT NULL,
    resolved_date DATE NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_dispute_damage
        FOREIGN KEY (damage_id) REFERENCES damage_reports(damage_id)
        ON DELETE CASCADE
        ON UPDATE CASCADE,
    CONSTRAINT fk_dispute_inspection
        FOREIGN KEY (inspection_id) REFERENCES room_inspections(inspection_id)
        ON DELETE CASCADE
        ON UPDATE CASCADE,
    CONSTRAINT fk_dispute_room
        FOREIGN KEY (room_id) REFERENCES rooms(room_id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_dispute_tenant
        FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_disputes_room ON tenant_disputes(room_id);
CREATE INDEX idx_disputes_status ON tenant_disputes(dispute_status);


-- ==============================================================================
-- TABLE: deposit_settlements
-- Purpose: Stores final security deposit calculations, deductions, and refund state
-- ==============================================================================
CREATE TABLE IF NOT EXISTS deposit_settlements (
    settlement_id INT AUTO_INCREMENT PRIMARY KEY,
    tenant_id INT NOT NULL,
    room_id INT NOT NULL,
    inspection_id INT NULL,
    security_deposit_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    damage_deduction_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    additional_deduction_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    total_deduction_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    refund_amount DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    balance_due_from_tenant DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    deduction_reason TEXT NULL,
    settlement_details TEXT NULL,
    refund_status VARCHAR(30) NOT NULL DEFAULT 'Pending', -- 'Pending', 'On Hold (Disputed)', 'Approved', 'Refunded'
    settlement_date DATE NOT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_settlement_tenant
        FOREIGN KEY (tenant_id) REFERENCES tenants(tenant_id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_settlement_room
        FOREIGN KEY (room_id) REFERENCES rooms(room_id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE,
    CONSTRAINT fk_settlement_inspection
        FOREIGN KEY (inspection_id) REFERENCES room_inspections(inspection_id)
        ON DELETE SET NULL
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_settlements_tenant ON deposit_settlements(tenant_id);
CREATE INDEX idx_settlements_room ON deposit_settlements(room_id);
CREATE INDEX idx_settlements_status ON deposit_settlements(refund_status);
```
