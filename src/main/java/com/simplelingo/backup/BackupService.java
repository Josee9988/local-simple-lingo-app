package com.simplelingo.backup;

import com.simplelingo.common.LocalizedException;
import com.simplelingo.desktop.LocalDatabase;
import com.simplelingo.entry.StoredKeys;
import com.simplelingo.profile.ProfileEvents;
import com.simplelingo.profile.ProfileService;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Everything the learner has, in one file they can keep: entries, pictures, schedules, the whole review history and the
 * settings. A copy is made on its own about once a day (the last {@code keep} are kept), and any copy can be restored,
 * which replaces everything. The file is gzip-compressed JSON that does not depend on the database, so it also moves
 * a library from one computer to another.
 */
@Service
public class BackupService {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    static final int FORMAT = 1;
    static final Pattern NAME = Pattern.compile("simplelingo-\\d{4}-\\d{2}-\\d{2}(-\\d{6})?\\.json\\.gz");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** Parents before children: they are restored in this order and erased in the opposite one. */
    static final List<String> TABLES = List.of("study_language", "entry", "entry_image", "review_state", "review_log", "installed_pack", "earned_persona", "profile");

    /** Without these there is no library to bring back. */
    private static final List<String> REQUIRED = List.of("study_language", "entry", "review_state", "review_log", "profile");

    /** Copies kept whatever their day, so that making several by hand does not push the older days out. */
    private static final int RECENT = 5;

    public record Info(String name, long bytes, Instant createdAt) {
    }

    public record Restored(int entries, int reviews) {
    }

    private final JdbcTemplate jdbc;
    private final jakarta.persistence.EntityManager entityManager;
    private final JsonMapper mapper;
    private final Clock clock;
    private final ProfileService profile;
    private final ApplicationEventPublisher events;
    private final Path directory;
    private final int keep;
    private final boolean automatic;
    private final TransactionTemplate snapshot;

    public BackupService(JdbcTemplate jdbc, jakarta.persistence.EntityManager entityManager, JsonMapper mapper, Clock clock, ProfileService profile, ApplicationEventPublisher events,
                         PlatformTransactionManager transactions,
                         @Value("${simplelingo.backup.dir:}") String dir,
                         @Value("${simplelingo.backup.keep:14}") int keep,
                         @Value("${simplelingo.backup.automatic:true}") boolean automatic) {
        this.jdbc = jdbc;
        this.entityManager = entityManager;
        this.mapper = mapper;
        this.clock = clock;
        this.profile = profile;
        this.events = events;
        this.directory = dir == null || dir.isBlank() ? LocalDatabase.home().resolve("backups") : Path.of(dir);
        this.keep = Math.max(keep, 1);
        this.snapshot = new TransactionTemplate(transactions);
        this.snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        this.snapshot.setReadOnly(true);
        this.automatic = automatic;
    }

    /** Where the copies are kept. */
    public Path directory() {
        return directory;
    }

    // ---- making them ----------------------------------------------------------------------------------------

    /**
     * Writes the whole library as it is now to {@code out} (gzip-compressed JSON). Everything is read as it was at one single
     * moment, however long it takes and whatever is being added meanwhile, and row by row, so that a library full of pictures
     * does not have to fit in memory.
     */
    public void write(OutputStream out) throws IOException {
        try {
            snapshot.executeWithoutResult(status -> {
                entityManager.flush(); // what is waiting to be written belongs in the copy
                try (GZIPOutputStream gzip = new GZIPOutputStream(out); JsonGenerator json = mapper.createGenerator(gzip)) {
                    json.writeStartObject();
                    json.writeStringProperty("app", "simplelingo");
                    json.writeNumberProperty("format", FORMAT);
                    json.writeStringProperty("createdAt", clock.instant().toString());
                    json.writeObjectPropertyStart("tables");
                    for (String table : TABLES) {
                        write(table, json);
                    }
                    json.writeEndObject();
                    json.writeEndObject();
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
        } catch (java.io.UncheckedIOException e) {
            throw e.getCause();
        }
    }

    private void write(String table, JsonGenerator json) {
        jdbc.query(connection -> {
            var statement = connection.prepareStatement("SELECT * FROM " + table);
            statement.setFetchSize(50);
            return statement;
        }, (ResultSet rs) -> {
            ResultSetMetaData meta = rs.getMetaData();
            int n = meta.getColumnCount();
            List<String> types = new ArrayList<>();
            json.writeObjectPropertyStart(table);
            json.writeArrayPropertyStart("columns");
            for (int i = 1; i <= n; i++) {
                json.writeString(meta.getColumnName(i));
                types.add(meta.getColumnTypeName(i));
            }
            json.writeEndArray();
            json.writeArrayPropertyStart("types");
            types.forEach(json::writeString);
            json.writeEndArray();
            json.writeArrayPropertyStart("rows");
            while (rs.next()) {
                json.writeStartArray();
                for (int i = 1; i <= n; i++) {
                    json.writePOJO(export(rs, i, types.get(i - 1)));
                }
                json.writeEndArray();
            }
            json.writeEndArray();
            json.writeEndObject();
            return null;
        });
    }

    private static Object export(java.sql.ResultSet rs, int i, String type) throws java.sql.SQLException {
        Object value = switch (type) {
            case "bytea" -> rs.getBytes(i);
            case "timestamptz" -> rs.getObject(i, OffsetDateTime.class);
            case "date" -> rs.getObject(i, LocalDate.class);
            default -> rs.getObject(i);
        };
        if (value == null || rs.wasNull()) {
            return null;
        }
        return switch (value) {
            case byte[] bytes -> Base64.getEncoder().encodeToString(bytes);
            case OffsetDateTime time -> time.toInstant().toString();
            case LocalDate date -> date.toString();
            case UUID uuid -> uuid.toString();
            case BigDecimal number -> number.toPlainString();
            default -> value;
        };
    }

    /** Saves a copy in the backup folder and tidies the old ones. */
    public Info create() throws IOException {
        Info made = save();
        prune(made.name());
        return made;
    }

    /**
     * A copy of what there is now, before replacing or erasing it: what cannot be undone, at least can be brought back. Not
     * being able to make it (a full disk) is no reason to stop somebody from bringing a good copy back.
     */
    public void saveBeforeReplacing() {
        try {
            Long entries = jdbc.queryForObject("SELECT count(*) FROM entry", Long.class);
            if (entries != null && entries > 0) {
                log.info("Safety copy: {}", save().name());
            }
        } catch (IOException | RuntimeException e) {
            log.warn("The safety copy could not be made: {}", e.getMessage());
        }
    }

    @EventListener
    void onAboutToErase(ProfileEvents.AboutToErase event) {
        saveBeforeReplacing();
    }

    private synchronized Info save() throws IOException {
        Files.createDirectories(directory);
        try (Stream<Path> files = Files.list(directory)) { // what a copy that was cut short left behind
            for (Path left : files.filter(f -> f.getFileName().toString().endsWith(".json.gz.part")).toList()) {
                Files.deleteIfExists(left);
            }
        }
        var moment = clock.instant().atZone(clock.getZone());
        String name;
        do { // two in the same second (a copy, and at once the one made before restoring it) must not become one
            name = "simplelingo-" + STAMP.format(moment) + ".json.gz";
            moment = moment.plusSeconds(1);
        } while (Files.exists(directory.resolve(name)));
        Path target = directory.resolve(name);
        Path partial = directory.resolve(name + ".part");
        try {
            try (FileOutputStream out = new FileOutputStream(partial.toFile())) {
                // the file is only a copy once it is on the disk for good: closing the inner stream leaves this one open
                write(new FilterOutputStream(new BufferedOutputStream(out)) {
                    @Override
                    public void write(byte[] bytes, int from, int length) throws IOException {
                        this.out.write(bytes, from, length);
                    }

                    @Override
                    public void close() throws IOException {
                        flush();
                    }
                });
                out.getFD().sync();
            }
            Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(partial);
        }
        return info(target);
    }

    /** Once a day, if there is anything to keep and no copy was made today. */
    @Scheduled(initialDelayString = "${simplelingo.backup.initial-delay:PT20S}", fixedDelayString = "${simplelingo.backup.every:PT6H}")
    void daily() {
        if (!automatic) {
            return;
        }
        try {
            Long entries = jdbc.queryForObject("SELECT count(*) FROM entry", Long.class);
            String today = "simplelingo-" + DAY.format(clock.instant().atZone(clock.getZone()));
            boolean done = list().stream().anyMatch(b -> b.name().startsWith(today));
            if (entries != null && entries > 0 && !done) {
                log.info("Daily backup: {}", create().name());
            }
        } catch (IOException | RuntimeException e) {
            log.warn("The daily backup failed: {}", e.getMessage());
        }
    }

    /**
     * Keeps the newest copy of each of the last {@code keep} days there are copies of, plus the last few whatever their day.
     * "Newest" is when the file was written, not what its name says, in case the clock of the computer was wrong one day.
     */
    private void prune(String justMade) throws IOException {
        List<Info> newest = list().stream().sorted(Comparator.comparing(Info::createdAt).thenComparing(Info::name).reversed()).toList();
        Set<String> days = new HashSet<>();
        int position = 0;
        for (Info copy : newest) {
            boolean firstOfItsDay = days.size() < keep && days.add(copy.name().substring(0, "simplelingo-yyyy-MM-dd".length()));
            if (!firstOfItsDay && position >= RECENT && !copy.name().equals(justMade)) {
                Files.deleteIfExists(directory.resolve(copy.name()));
            }
            position++;
        }
    }

    // ---- looking at them ------------------------------------------------------------------------------------

    public List<Info> list() throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(f -> NAME.matcher(f.getFileName().toString()).matches())
                    .map(BackupService::info).sorted(Comparator.comparing(Info::name).reversed()).toList();
        }
    }

    private static Info info(Path file) {
        try {
            return new Info(file.getFileName().toString(), Files.size(file), Files.getLastModifiedTime(file).toInstant());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The file of a copy, only for names this service made (so no path can be asked for). */
    public Path file(String name) {
        if (!NAME.matcher(name).matches() || !Files.isRegularFile(directory.resolve(name))) {
            throw new LocalizedException(404, "error.backupNotFound", name);
        }
        return directory.resolve(name);
    }

    public void delete(String name) throws IOException {
        Files.delete(file(name));
    }

    // ---- bringing one back ----------------------------------------------------------------------------------

    /**
     * Replaces everything with the contents of a copy. Nothing changes if the file is not a SimpleLingo copy. It is read
     * twice, row by row (once to check it, once to load it), so its size does not matter.
     */
    @Transactional
    public Restored restore(InputStream in) throws IOException {
        Path file = Files.createTempFile("simplelingo-restore", ".tmp");
        try {
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            Contents contents;
            try {
                contents = read(file, null);
            } catch (RuntimeException | IOException e) {
                throw invalid(e);
            }
            if (!contents.complete()) {
                throw new LocalizedException("error.backupInvalid");
            }
            try {
                return replaceWith(file, contents);
            } catch (DataIntegrityViolationException | BadSqlGrammarException | IllegalArgumentException | DateTimeException | JacksonException e) {
                throw invalid(e); // the transaction is undone: nothing has changed
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static LocalizedException invalid(Exception why) {
        log.warn("That file cannot be restored: {}", why.toString());
        return new LocalizedException("error.backupInvalid");
    }

    /** One table of a copy: its columns, the type of each and how many rows it has. */
    private record Table(List<String> columns, List<String> types, int rows) {
    }

    /** What a copy says it is and holds, without the rows themselves. */
    private record Contents(String app, int format, Map<String, Table> tables) {

        /** Everything a copy must have, looked at before touching anything: restoring half a file would erase the rest. */
        boolean complete() {
            return "simplelingo".equals(app) && format >= 1 && format <= FORMAT && tables.keySet().containsAll(REQUIRED) && tables.get("profile").rows() == 1;
        }
    }

    /** Receives the rows of a copy as they are read. */
    private interface Rows {
        void row(String table, Table shape, JsonNode row);
    }

    private Contents read(Path file, Rows rows) throws IOException {
        String app = "";
        int format = 0;
        Map<String, Table> tables = new LinkedHashMap<>();
        try (InputStream source = new BufferedInputStream(Files.newInputStream(file))) {
            source.mark(2);
            boolean gzip = source.read() == 0x1f && source.read() == 0x8b;
            source.reset();
            try (JsonParser json = mapper.createParser(gzip ? new GZIPInputStream(source) : source)) {
                expect(json.nextToken() == JsonToken.START_OBJECT);
                while (json.nextToken() == JsonToken.PROPERTY_NAME) {
                    String name = json.currentName();
                    JsonToken value = json.nextToken();
                    if (name.equals("tables")) {
                        expect(value == JsonToken.START_OBJECT);
                        while (json.nextToken() == JsonToken.PROPERTY_NAME) {
                            String table = json.currentName();
                            tables.put(table, readTable(json, table, TABLES.contains(table) ? rows : null));
                        }
                    } else if (name.equals("app")) {
                        app = json.getString();
                    } else if (name.equals("format")) {
                        format = json.getIntValue();
                    } else {
                        json.skipChildren();
                    }
                }
                expect(json.currentToken() == JsonToken.END_OBJECT); // a file cut short ends before
            }
        }
        return new Contents(app, format, tables);
    }

    private static Table readTable(JsonParser json, String table, Rows rows) {
        expect(json.nextToken() == JsonToken.START_OBJECT);
        List<String> columns = new ArrayList<>();
        List<String> types = new ArrayList<>();
        int count = 0;
        boolean listed = false;
        while (json.nextToken() == JsonToken.PROPERTY_NAME) {
            String name = json.currentName();
            expect(json.nextToken() == JsonToken.START_ARRAY);
            if (name.equals("rows")) {
                expect(!columns.isEmpty() && columns.size() == types.size());
                Table shape = new Table(columns, types, 0);
                listed = true;
                while (json.nextToken() == JsonToken.START_ARRAY) {
                    JsonNode row = json.readValueAsTree();
                    expect(row.size() == columns.size());
                    count++;
                    if (rows != null) {
                        rows.row(table, shape, row);
                    }
                }
            } else {
                while (json.nextToken() == JsonToken.VALUE_STRING) {
                    (name.equals("columns") ? columns : types).add(json.getString());
                }
            }
            expect(json.currentToken() == JsonToken.END_ARRAY);
        }
        expect(listed);
        return new Table(columns, types, count);
    }

    private static void expect(boolean asItShouldBe) {
        if (!asItShouldBe) {
            throw new IllegalArgumentException("It is not written the way a copy is");
        }
    }

    private Restored replaceWith(Path file, Contents contents) throws IOException {
        entityManager.flush();
        // erase, children first (the profile row stays: it is updated)
        for (String table : TABLES.reversed()) {
            if (!table.equals("profile")) {
                jdbc.update("DELETE FROM " + table);
            }
        }
        Map<String, Loader> loaders = new HashMap<>();
        read(file, (table, shape, row) -> {
            if (!loaders.containsKey(table)) {
                loaders.values().forEach(Loader::flush); // the parents first: a table starts when the one before it has finished
                loaders.put(table, new Loader(table, shape));
            }
            loaders.get(table).add(row);
        });
        loaders.values().forEach(Loader::flush);
        for (String table : List.of("entry", "review_log")) {
            jdbc.queryForObject("SELECT setval(pg_get_serial_sequence('" + table + "', 'id'), COALESCE((SELECT max(id) FROM " + table + "), 1), (SELECT count(*) > 0 FROM " + table + "))", Long.class);
        }
        bringUpToDate(contents.tables().get("review_state").columns().contains("hidden_with_pack"));
        entityManager.clear(); // what was loaded before is not what is stored now
        events.publishEvent(new ProfileEvents.RetentionChanged(profile.desiredRetention()));
        Integer entries = jdbc.queryForObject("SELECT count(*) FROM entry", Integer.class);
        Integer reviews = jdbc.queryForObject("SELECT count(*) FROM review_log", Integer.class);
        return new Restored(entries == null ? 0 : entries, reviews == null ? 0 : reviews);
    }

    /** What the migrations did to the data that was here has to be done to a copy made before them. */
    private void bringUpToDate(boolean knowsWhatIsHidden) {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            StoredKeys.rebuild(connection);
            return null;
        });
        if (!knowsWhatIsHidden) {
            jdbc.update("""
                    UPDATE review_state SET hidden_with_pack = TRUE WHERE suspended AND entry_id IN (
                        SELECT e.id FROM entry e LEFT JOIN installed_pack p ON p.pack_id = e.pack_id
                        WHERE e.pack_id IS NOT NULL AND (p.visible = FALSE OR (SELECT NOT starter_material FROM profile WHERE id = 1)))""");
        }
    }

    /** Puts the rows of one table back, a few at a time. */
    private final class Loader {

        private static final int BATCH = 50;

        private final List<Integer> positions = new ArrayList<>();
        private final List<String> types = new ArrayList<>();
        private final String sql;
        private final List<Object[]> batch = new ArrayList<>();

        Loader(String table, Table shape) {
            List<String> existing = jdbc.queryForList("SELECT column_name FROM information_schema.columns WHERE table_name = ? AND table_schema = current_schema()", String.class, table);
            boolean profile = table.equals("profile");
            List<String> columns = new ArrayList<>();
            for (int i = 0; i < shape.columns().size(); i++) {
                String column = shape.columns().get(i);
                if (existing.contains(column) && !(profile && column.equals("id"))) { // a column this version no longer has is simply left out
                    columns.add(column);
                    types.add(shape.types().get(i));
                    positions.add(i);
                }
            }
            sql = profile
                    ? "UPDATE profile SET " + String.join(", ", columns.stream().map(c -> c + " = ?").toList()) + " WHERE id = 1"
                    : "INSERT INTO " + table + " (" + String.join(", ", columns) + ") VALUES (" + String.join(", ", columns.stream().map(c -> "?").toList()) + ")";
        }

        void add(JsonNode row) {
            Object[] values = new Object[positions.size()];
            for (int k = 0; k < values.length; k++) {
                values[k] = convert(row.get(positions.get(k)), types.get(k));
            }
            batch.add(values);
            if (batch.size() == BATCH) {
                flush();
            }
        }

        void flush() {
            if (!batch.isEmpty()) {
                jdbc.batchUpdate(sql, batch);
                batch.clear();
            }
        }
    }

    private static Object convert(JsonNode node, String type) {
        if (node == null || node.isNull()) {
            return null;
        }
        return switch (type) {
            case "int2", "int4", "serial" -> node.asInt();
            case "int8", "bigserial" -> node.asLong();
            case "bool" -> node.asBoolean();
            case "float4", "float8" -> node.asDouble();
            case "numeric" -> new BigDecimal(node.asString());
            case "timestamptz" -> java.sql.Timestamp.from(Instant.parse(node.asString()));
            case "date" -> java.sql.Date.valueOf(node.asString());
            case "uuid" -> UUID.fromString(node.asString());
            case "bytea" -> Base64.getDecoder().decode(node.asString());
            default -> node.asString();
        };
    }
}
