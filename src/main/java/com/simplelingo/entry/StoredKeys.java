package com.simplelingo.entry;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.Map;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.migration.Context;
import org.flywaydb.core.api.migration.JavaMigration;
import org.springframework.stereotype.Component;

/**
 * Entries keep the key that tells duplicates apart. When the way of building it changes, or a backup made by an older
 * version comes back, the stored ones are built again from the texts.
 */
@Component
public class StoredKeys implements JavaMigration {

    @Override
    public MigrationVersion getVersion() {
        return MigrationVersion.fromVersion("10");
    }

    @Override
    public String getDescription() {
        return "duplicate keys tell clozes and scripts apart";
    }

    @Override
    public Integer getChecksum() {
        return null; // code, not a script: there is no text to compare
    }

    @Override
    public boolean canExecuteInTransaction() {
        return true;
    }

    @Override
    public void migrate(Context context) throws SQLException {
        rebuild(context.getConnection());
    }

    /** Pictures are identified by their contents, which do not change: only texts are looked at. */
    public static void rebuild(Connection connection) throws SQLException {
        Map<Long, String> changed = new LinkedHashMap<>();
        try (Statement read = connection.createStatement();
             ResultSet rows = read.executeQuery("SELECT id, front, back, dedup_key FROM entry WHERE type <> 'IMAGE'")) {
            while (rows.next()) {
                String key = Entry.dedupKey(rows.getString(2), rows.getString(3));
                if (!key.equals(rows.getString(4))) {
                    changed.put(rows.getLong(1), key);
                }
            }
        }
        try (PreparedStatement write = connection.prepareStatement("UPDATE entry SET dedup_key = ? WHERE id = ?")) {
            for (var row : changed.entrySet()) {
                write.setString(1, row.getValue());
                write.setLong(2, row.getKey());
                write.addBatch();
            }
            write.executeBatch();
        }
    }
}
