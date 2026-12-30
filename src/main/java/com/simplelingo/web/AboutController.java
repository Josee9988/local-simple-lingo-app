package com.simplelingo.web;

import com.simplelingo.backup.BackupService;
import com.simplelingo.desktop.LocalDatabase;
import com.simplelingo.i18n.UiBundles;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HexFormat;
import javax.sql.DataSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.info.BuildProperties;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What this installation is: version, when and from what it was built, where it runs and where it keeps things. */
@RestController
@RequestMapping("/api")
@Tag(name = "About")
class AboutController {

    @Schema(description = "This installation of SimpleLingo")
    record About(
            String name,
            String version,
            @Schema(description = "When it was built (ISO 8601); null for a build without build information", nullable = true) Instant buildTime,
            @Schema(description = "Short identifier of this build: the first characters of the commit when it is known, otherwise a hash of version and time") String buildId,
            @Schema(description = "Full commit it was built from, or \"unknown\"") String commit,
            String java,
            String springBoot,
            String os,
            @Schema(description = "Database product and version") String database,
            @Schema(description = "true when it is the PostgreSQL the program started by itself (no Docker)") boolean ownDatabase,
            @Schema(description = "desktop: the installed program; server: Docker or a database somebody configured") String mode,
            @Schema(description = "Folder where the program keeps everything, in desktop mode", nullable = true) String dataDir,
            @Schema(description = "Where the copies of the library are kept") String backupDir,
            Instant startedAt,
            String timezone,
            int languages) {
    }

    private final ObjectProvider<BuildProperties> build;
    private final Environment environment;
    private final DataSource dataSource;
    private final UiBundles bundles;
    private final BackupService backups;

    AboutController(ObjectProvider<BuildProperties> build, Environment environment, DataSource dataSource, UiBundles bundles, BackupService backups) {
        this.backups = backups;
        this.build = build;
        this.environment = environment;
        this.dataSource = dataSource;
        this.bundles = bundles;
    }

    @GetMapping("/about")
    @Operation(summary = "About this installation", description = "Version, build date and id, Java, database, system and folders: what to mention when asking for help.")
    About about() {
        BuildProperties info = build.getIfAvailable();
        String commit = info == null || info.get("commit") == null ? "unknown" : info.get("commit");
        String version = info == null ? "dev" : info.getVersion();
        Instant time = info == null ? null : info.getTime();
        boolean desktop = environment.getProperty("simplelingo.local", Boolean.class, false);
        return new About(
                "SimpleLingo",
                version,
                time,
                buildId(commit, version, time),
                commit,
                System.getProperty("java.vendor", "") + " " + System.getProperty("java.version", ""),
                SpringBootVersion.getVersion(),
                System.getProperty("os.name", "") + " " + System.getProperty("os.arch", ""),
                databaseVersion(),
                desktop,
                desktop ? "desktop" : "server",
                desktop ? LocalDatabase.home().toString() : null,
                backups.directory().toString(),
                Instant.ofEpochMilli(ManagementFactory.getRuntimeMXBean().getStartTime()),
                ZoneId.systemDefault().getId(),
                bundles.supported().size());
    }

    static String buildId(String commit, String version, Instant time) {
        if (commit != null && commit.length() >= 7 && !"unknown".equals(commit)) {
            return commit.substring(0, 7);
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest((version + "|" + time).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash, 0, 4);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private String databaseVersion() {
        try (var connection = dataSource.getConnection()) {
            var meta = connection.getMetaData();
            return meta.getDatabaseProductName() + " " + meta.getDatabaseProductVersion();
        } catch (SQLException e) {
            return "unknown";
        }
    }
}
