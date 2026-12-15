package com.rentproof.database;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Creates the RentProof database tables in foreign-key dependency order
 * and applies safe, additive migrations without dropping or resetting data.
 */
public class DatabaseInitializer {

    private static final String[] TABLE_NAMES = {
        "landlords",
        "properties",
        "rooms",
        "tenants",
        "payments",
        "reminders",
        "connection_requests",
        "maintenance_complaints",
        "rental_agreements",
        "room_inspections",
        "inspection_photos",
        "damage_reports",
        "tenant_disputes",
        "deposit_settlements"
    };

    private static final String[] CREATE_TABLE_SQL = {
        "CREATE TABLE IF NOT EXISTS landlords ("
                + "landlord_id INT NOT NULL AUTO_INCREMENT,"
                + "full_name VARCHAR(100) NOT NULL,"
                + "email VARCHAR(100) NOT NULL,"
                + "phone VARCHAR(20) NOT NULL,"
                + "password_hash VARCHAR(255) NOT NULL,"
                + "password_salt VARCHAR(255) NULL,"
                + "password_iterations INT NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (landlord_id),"
                + "CONSTRAINT uq_landlord_email UNIQUE (email)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS properties ("
                + "property_id INT NOT NULL AUTO_INCREMENT,"
                + "landlord_id INT NOT NULL,"
                + "property_name VARCHAR(100) NOT NULL,"
                + "property_type VARCHAR(50) NOT NULL,"
                + "address VARCHAR(255) NOT NULL,"
                + "city VARCHAR(50) NOT NULL,"
                + "state VARCHAR(50) NOT NULL,"
                + "pincode VARCHAR(10) NOT NULL,"
                + "total_rooms INT NOT NULL DEFAULT 1,"
                + "monthly_rent DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "description TEXT NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (property_id),"
                + "KEY idx_properties_landlord (landlord_id),"
                + "KEY idx_properties_city (city),"
                + "KEY idx_properties_type (property_type),"
                + "CONSTRAINT fk_properties_landlord FOREIGN KEY (landlord_id) "
                + "REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS rooms ("
                + "room_id INT NOT NULL AUTO_INCREMENT,"
                + "property_id INT NOT NULL,"
                + "room_number VARCHAR(20) NOT NULL,"
                + "monthly_rent DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "room_status VARCHAR(20) NOT NULL DEFAULT 'Vacant',"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (room_id),"
                + "CONSTRAINT uq_property_room UNIQUE (property_id, room_number),"
                + "KEY idx_rooms_property (property_id),"
                + "KEY idx_rooms_status (room_status),"
                + "CONSTRAINT fk_rooms_property FOREIGN KEY (property_id) "
                + "REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS tenants ("
                + "tenant_id INT NOT NULL AUTO_INCREMENT,"
                + "landlord_id INT NULL,"
                + "property_id INT NULL,"
                + "room_id INT NULL,"
                + "full_name VARCHAR(100) NOT NULL,"
                + "email VARCHAR(100) NOT NULL,"
                + "phone VARCHAR(20) NOT NULL,"
                + "monthly_rent DECIMAL(10,2) NULL DEFAULT NULL,"
                + "emergency_contact VARCHAR(20) NULL,"
                + "permanent_address VARCHAR(255) NULL,"
                + "id_proof_number VARCHAR(50) NULL,"
                + "move_in_date DATE NULL,"
                + "move_out_date DATE NULL,"
                + "security_deposit DECIMAL(10,2) DEFAULT 0.00,"
                + "tenant_status VARCHAR(20) NOT NULL DEFAULT 'Active',"
                + "connection_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (tenant_id),"
                + "KEY idx_tenants_landlord (landlord_id),"
                + "KEY idx_tenants_property (property_id),"
                + "KEY idx_tenants_room (room_id),"
                + "KEY idx_tenants_status (tenant_status),"
                + "KEY idx_tenants_connection_status (connection_status),"
                + "CONSTRAINT fk_tenants_landlord FOREIGN KEY (landlord_id) "
                + "REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_tenants_property FOREIGN KEY (property_id) "
                + "REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_tenants_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS payments ("
                + "payment_id INT NOT NULL AUTO_INCREMENT,"
                + "tenant_id INT NOT NULL,"
                + "property_id INT NOT NULL,"
                + "room_id INT NOT NULL,"
                + "amount DECIMAL(10,2) NOT NULL,"
                + "payment_date DATE NOT NULL,"
                + "payment_month VARCHAR(20) NOT NULL,"
                + "payment_mode VARCHAR(30) NOT NULL,"
                + "transaction_ref VARCHAR(100) NULL,"
                + "payment_status VARCHAR(20) NOT NULL DEFAULT 'Paid',"
                + "remarks TEXT NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (payment_id),"
                + "KEY idx_payments_tenant (tenant_id),"
                + "KEY idx_payments_property (property_id),"
                + "KEY idx_payments_status (payment_status),"
                + "CONSTRAINT fk_payments_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_payments_property FOREIGN KEY (property_id) "
                + "REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_payments_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS reminders ("
                + "reminder_id INT NOT NULL AUTO_INCREMENT,"
                + "landlord_id INT NOT NULL,"
                + "tenant_id INT NULL,"
                + "title VARCHAR(150) NOT NULL,"
                + "message TEXT NOT NULL,"
                + "due_date DATE NOT NULL,"
                + "reminder_type VARCHAR(50) NOT NULL,"
                + "reminder_status VARCHAR(20) NOT NULL DEFAULT 'Pending',"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (reminder_id),"
                + "KEY idx_reminders_landlord (landlord_id),"
                + "KEY idx_reminders_tenant (tenant_id),"
                + "KEY idx_reminders_status (reminder_status),"
                + "CONSTRAINT fk_reminders_landlord FOREIGN KEY (landlord_id) "
                + "REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_reminders_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE SET NULL ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS connection_requests ("
                + "request_id INT NOT NULL AUTO_INCREMENT,"
                + "tenant_id INT NOT NULL,"
                + "landlord_id INT NOT NULL,"
                + "property_id INT NOT NULL,"
                + "room_id INT NOT NULL,"
                + "request_date DATE NOT NULL,"
                + "request_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',"
                + "remarks TEXT NULL,"
                + "processed_at TIMESTAMP NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (request_id),"
                + "KEY idx_conn_req_landlord_status (landlord_id, request_status),"
                + "KEY idx_conn_req_tenant (tenant_id),"
                + "KEY idx_conn_req_room (room_id),"
                + "CONSTRAINT fk_conn_req_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_conn_req_landlord FOREIGN KEY (landlord_id) "
                + "REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_conn_req_property FOREIGN KEY (property_id) "
                + "REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_conn_req_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS maintenance_complaints ("
                + "complaint_id INT NOT NULL AUTO_INCREMENT,"
                + "tenant_id INT NOT NULL,"
                + "landlord_id INT NOT NULL,"
                + "property_id INT NOT NULL,"
                + "room_id INT NOT NULL,"
                + "category VARCHAR(50) NOT NULL,"
                + "description TEXT NOT NULL,"
                + "submission_date DATE NOT NULL,"
                + "complaint_status VARCHAR(20) NOT NULL DEFAULT 'Pending',"
                + "resolution_notes TEXT NULL,"
                + "updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (complaint_id),"
                + "KEY idx_complaints_landlord_status (landlord_id, complaint_status),"
                + "KEY idx_complaints_tenant (tenant_id),"
                + "CONSTRAINT fk_complaints_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_complaints_landlord FOREIGN KEY (landlord_id) "
                + "REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_complaints_property FOREIGN KEY (property_id) "
                + "REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_complaints_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS rental_agreements ("
                + "agreement_id INT NOT NULL AUTO_INCREMENT,"
                + "tenant_id INT NOT NULL,"
                + "landlord_id INT NOT NULL,"
                + "property_id INT NOT NULL,"
                + "room_id INT NOT NULL,"
                + "start_date DATE NOT NULL,"
                + "end_date DATE NOT NULL,"
                + "monthly_rent DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "security_deposit DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "agreement_status VARCHAR(20) NOT NULL DEFAULT 'Active',"
                + "terms_summary TEXT NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (agreement_id),"
                + "KEY idx_agreements_landlord (landlord_id),"
                + "KEY idx_agreements_tenant (tenant_id),"
                + "KEY idx_agreements_room_status (room_id, agreement_status),"
                + "CONSTRAINT fk_agreements_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_agreements_landlord FOREIGN KEY (landlord_id) "
                + "REFERENCES landlords(landlord_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_agreements_property FOREIGN KEY (property_id) "
                + "REFERENCES properties(property_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_agreements_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS room_inspections ("
                + "inspection_id INT NOT NULL AUTO_INCREMENT,"
                + "room_id INT NOT NULL,"
                + "tenant_id INT NULL,"
                + "landlord_id INT NULL,"
                + "inspection_type VARCHAR(20) NOT NULL,"
                + "inspection_date DATE NOT NULL,"
                + "tenant_confirmed BOOLEAN NOT NULL DEFAULT FALSE,"
                + "tenant_confirmed_at TIMESTAMP NULL,"
                + "overall_remarks TEXT NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (inspection_id),"
                + "KEY idx_inspections_room_type (room_id, inspection_type),"
                + "KEY idx_inspections_tenant (tenant_id),"
                + "CONSTRAINT fk_inspections_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_inspections_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE SET NULL ON UPDATE CASCADE,"
                + "CONSTRAINT fk_inspections_landlord FOREIGN KEY (landlord_id) "
                + "REFERENCES landlords(landlord_id) ON DELETE SET NULL ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS inspection_photos ("
                + "photo_id INT NOT NULL AUTO_INCREMENT,"
                + "inspection_id INT NOT NULL,"
                + "room_id INT NOT NULL,"
                + "inspection_type VARCHAR(20) NOT NULL,"
                + "file_name VARCHAR(255) NOT NULL,"
                + "stored_file_path VARCHAR(500) NOT NULL,"
                + "original_file_name VARCHAR(255) NULL,"
                + "file_size_bytes BIGINT NOT NULL DEFAULT 0,"
                + "captured_date DATE NOT NULL,"
                + "caption VARCHAR(255) NULL,"
                + "uploaded_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (photo_id),"
                + "KEY idx_photos_room_type (room_id, inspection_type),"
                + "KEY idx_photos_inspection (inspection_id),"
                + "CONSTRAINT fk_photos_inspection FOREIGN KEY (inspection_id) "
                + "REFERENCES room_inspections(inspection_id) ON DELETE CASCADE ON UPDATE CASCADE,"
                + "CONSTRAINT fk_photos_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS damage_reports ("
                + "damage_id INT NOT NULL AUTO_INCREMENT,"
                + "inspection_id INT NOT NULL,"
                + "room_id INT NOT NULL,"
                + "tenant_id INT NULL,"
                + "damage_description TEXT NOT NULL,"
                + "estimated_repair_cost DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "inspection_date DATE NOT NULL,"
                + "severity VARCHAR(20) NOT NULL DEFAULT 'Minor',"
                + "report_details TEXT NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (damage_id),"
                + "KEY idx_damage_room (room_id),"
                + "KEY idx_damage_inspection (inspection_id),"
                + "CONSTRAINT fk_damage_inspection FOREIGN KEY (inspection_id) "
                + "REFERENCES room_inspections(inspection_id) ON DELETE CASCADE ON UPDATE CASCADE,"
                + "CONSTRAINT fk_damage_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_damage_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE SET NULL ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS tenant_disputes ("
                + "dispute_id INT NOT NULL AUTO_INCREMENT,"
                + "damage_id INT NOT NULL,"
                + "inspection_id INT NOT NULL,"
                + "room_id INT NOT NULL,"
                + "tenant_id INT NOT NULL,"
                + "dispute_reason TEXT NOT NULL,"
                + "proposed_cost_adjustment DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "dispute_status VARCHAR(30) NOT NULL DEFAULT 'Open',"
                + "resolution_notes TEXT NULL,"
                + "raised_date DATE NOT NULL,"
                + "resolved_date DATE NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (dispute_id),"
                + "KEY idx_disputes_room (room_id),"
                + "KEY idx_disputes_status (dispute_status),"
                + "CONSTRAINT fk_dispute_damage FOREIGN KEY (damage_id) "
                + "REFERENCES damage_reports(damage_id) ON DELETE CASCADE ON UPDATE CASCADE,"
                + "CONSTRAINT fk_dispute_inspection FOREIGN KEY (inspection_id) "
                + "REFERENCES room_inspections(inspection_id) ON DELETE CASCADE ON UPDATE CASCADE,"
                + "CONSTRAINT fk_dispute_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_dispute_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci",

        "CREATE TABLE IF NOT EXISTS deposit_settlements ("
                + "settlement_id INT NOT NULL AUTO_INCREMENT,"
                + "tenant_id INT NOT NULL,"
                + "room_id INT NOT NULL,"
                + "inspection_id INT NULL,"
                + "security_deposit_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "damage_deduction_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "additional_deduction_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "total_deduction_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "refund_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "balance_due_from_tenant DECIMAL(10,2) NOT NULL DEFAULT 0.00,"
                + "deduction_reason TEXT NULL,"
                + "settlement_details TEXT NULL,"
                + "refund_status VARCHAR(30) NOT NULL DEFAULT 'Pending',"
                + "settlement_date DATE NOT NULL,"
                + "created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,"
                + "PRIMARY KEY (settlement_id),"
                + "KEY idx_settlements_tenant (tenant_id),"
                + "KEY idx_settlements_room (room_id),"
                + "KEY idx_settlements_status (refund_status),"
                + "CONSTRAINT fk_settlement_tenant FOREIGN KEY (tenant_id) "
                + "REFERENCES tenants(tenant_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_settlement_room FOREIGN KEY (room_id) "
                + "REFERENCES rooms(room_id) ON DELETE RESTRICT ON UPDATE CASCADE,"
                + "CONSTRAINT fk_settlement_inspection FOREIGN KEY (inspection_id) "
                + "REFERENCES room_inspections(inspection_id) ON DELETE SET NULL ON UPDATE CASCADE"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"
    };

    private DatabaseInitializer() {
    }

    /**
     * Creates the database if needed, ensures every required table exists,
     * and applies additive schema migrations while preserving all existing rows.
     *
     * @throws SQLException if the database or any table cannot be initialized
     */
    public static void initializeDatabase() throws SQLException {
        String dbName = resolveDatabaseName(DBConnection.getUrl());
        try (Connection connection = DBConnection.getServerConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("CREATE DATABASE IF NOT EXISTS `" + dbName
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci");
            statement.execute("USE `" + dbName + "`");

            statement.executeUpdate(CREATE_TABLE_SQL[0]);
            System.out.println("Table ready: " + TABLE_NAMES[0]);

            DatabaseMetaData meta = connection.getMetaData();
            ensureColumn(meta, statement, dbName, "landlords", "password_salt", "VARCHAR(255) NULL");
            ensureColumn(meta, statement, dbName, "landlords", "password_iterations", "INT NULL");

            for (int i = 1; i < CREATE_TABLE_SQL.length; i++) {
                statement.executeUpdate(CREATE_TABLE_SQL[i]);
                System.out.println("Table ready: " + TABLE_NAMES[i]);
            }

            migrateTenantsTable(meta, statement, dbName);
        }
    }

    private static void migrateTenantsTable(DatabaseMetaData meta, Statement statement, String dbName)
            throws SQLException {
        ensureColumn(meta, statement, dbName, "tenants", "monthly_rent", "DECIMAL(10,2) NULL DEFAULT NULL");
        ensureColumn(meta, statement, dbName, "tenants", "permanent_address", "VARCHAR(255) NULL");
        ensureColumn(meta, statement, dbName, "tenants", "landlord_id", "INT NULL AFTER tenant_id");
        ensureColumn(meta, statement, dbName, "tenants", "connection_status",
                "VARCHAR(20) NOT NULL DEFAULT 'PENDING' AFTER tenant_status");

        ensureColumnNullable(meta, statement, dbName, "tenants", "property_id", "INT NULL");
        ensureColumnNullable(meta, statement, dbName, "tenants", "room_id", "INT NULL");
        ensureColumnNullable(meta, statement, dbName, "tenants", "move_in_date", "DATE NULL");

        ensureIndex(meta, statement, dbName, "tenants", "idx_tenants_landlord", "landlord_id");
        ensureIndex(meta, statement, dbName, "tenants", "idx_tenants_connection_status", "connection_status");
        ensureForeignKey(meta, statement, dbName, "tenants", "fk_tenants_landlord",
                "FOREIGN KEY (landlord_id) REFERENCES landlords(landlord_id) "
                        + "ON DELETE RESTRICT ON UPDATE CASCADE");

        // Safely backfill landlord_id and connection_status for pre-existing assigned tenants
        statement.executeUpdate(
                "UPDATE tenants t "
                        + "JOIN properties p ON t.property_id = p.property_id "
                        + "SET t.landlord_id = COALESCE(t.landlord_id, p.landlord_id), "
                        + "    t.connection_status = CASE "
                        + "        WHEN t.tenant_status IN ('Active', 'Pending') AND t.connection_status = 'PENDING' "
                        + "            THEN 'ACTIVE' "
                        + "        ELSE t.connection_status "
                        + "    END "
                        + "WHERE t.landlord_id IS NULL "
                        + "   OR (t.tenant_status IN ('Active', 'Pending') AND t.connection_status = 'PENDING')");
    }

    private static void ensureColumn(DatabaseMetaData meta, Statement statement, String dbName,
                                     String tableName, String columnName, String columnDefinition)
            throws SQLException {
        try (ResultSet column = meta.getColumns(dbName, null, tableName, columnName)) {
            if (!column.next()) {
                statement.executeUpdate("ALTER TABLE `" + tableName + "` ADD COLUMN "
                        + columnName + " " + columnDefinition);
            }
        }
    }

    private static void ensureColumnNullable(DatabaseMetaData meta, Statement statement, String dbName,
                                             String tableName, String columnName, String nullableDefinition)
            throws SQLException {
        try (ResultSet column = meta.getColumns(dbName, null, tableName, columnName)) {
            if (column.next() && "NO".equalsIgnoreCase(column.getString("IS_NULLABLE"))) {
                statement.executeUpdate("ALTER TABLE `" + tableName + "` MODIFY COLUMN "
                        + columnName + " " + nullableDefinition);
            }
        }
    }

    private static void ensureIndex(DatabaseMetaData meta, Statement statement, String dbName,
                                    String tableName, String indexName, String columnName)
            throws SQLException {
        boolean exists = false;
        try (ResultSet indexes = meta.getIndexInfo(dbName, null, tableName, false, false)) {
            while (indexes.next()) {
                if (indexName.equalsIgnoreCase(indexes.getString("INDEX_NAME"))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            statement.executeUpdate("CREATE INDEX " + indexName + " ON `" + tableName + "` (" + columnName + ")");
        }
    }

    private static void ensureForeignKey(DatabaseMetaData meta, Statement statement, String dbName,
                                         String tableName, String constraintName, String fkDefinition)
            throws SQLException {
        boolean exists = false;
        try (ResultSet keys = meta.getImportedKeys(dbName, null, tableName)) {
            while (keys.next()) {
                if (constraintName.equalsIgnoreCase(keys.getString("FK_NAME"))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            statement.executeUpdate("ALTER TABLE `" + tableName + "` ADD CONSTRAINT "
                    + constraintName + " " + fkDefinition);
        }
    }

    private static String resolveDatabaseName(String url) {
        if (url != null) {
            int protocolEnd = url.indexOf("://");
            if (protocolEnd >= 0) {
                int pathStart = url.indexOf('/', protocolEnd + 3);
                if (pathStart >= 0 && pathStart + 1 < url.length()) {
                    int queryStart = url.indexOf('?', pathStart + 1);
                    String candidate = (queryStart >= 0
                            ? url.substring(pathStart + 1, queryStart)
                            : url.substring(pathStart + 1)).trim();
                    if (candidate.matches("[A-Za-z0-9_]+")) {
                        return candidate;
                    }
                }
            }
        }
        return "rentproof";
    }

    public static void main(String[] args) {
        try {
            initializeDatabase();
            System.out.println("RentProof database initialization completed successfully.");
        } catch (SQLException e) {
            System.err.println("RentProof database initialization failed: " + e.getMessage());
            System.err.println("SQLState: " + e.getSQLState() + ", error code: " + e.getErrorCode());
        }
    }
}
