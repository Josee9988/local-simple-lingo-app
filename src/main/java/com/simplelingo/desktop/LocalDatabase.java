package com.simplelingo.desktop;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;

/**
 * Running SimpleLingo without Docker: when no database was configured, a real PostgreSQL (the same major version as the one
 * in compose.yaml) is started inside the machine, its files kept in {@code ~/.simplelingo/data}, and the application is
 * pointed at it. Configure a database (SPRING_DATASOURCE_URL) and none of this happens, which is how Docker and the
 * development setup work.
 */
public final class LocalDatabase {

    /** The address the application has always had: bookmarks, the installed PWA and the daily notification rely on it. */
    public static final int DEFAULT_PORT = 65517;

    /** Held (not just locked) for as long as the program runs: a lock nobody refers to could be released. */
    private static FileLock reservation;

    private LocalDatabase() {
    }

    /** Where everything of this installation lives: the database, dictionaries, backups. */
    public static Path home() {
        String configured = System.getenv("SIMPLELINGO_HOME");
        return configured != null && !configured.isBlank() ? Path.of(configured) : Path.of(System.getProperty("user.home"), ".simplelingo");
    }

    /** True when nobody said which database to use (and nobody asked for this to be off). */
    public static boolean wanted(String[] args) {
        if ("false".equalsIgnoreCase(System.getenv("SIMPLELINGO_LOCAL")) || "false".equalsIgnoreCase(System.getProperty("simplelingo.local"))) {
            return false;
        }
        boolean configured = System.getenv("SPRING_DATASOURCE_URL") != null
                || System.getProperty("spring.datasource.url") != null
                || Arrays.stream(args).anyMatch(arg -> arg.startsWith("--spring.datasource.url"));
        return !configured;
    }

    public static int port(String[] args) {
        for (String arg : args) {
            if (arg.startsWith("--server.port=")) {
                return Integer.parseInt(arg.substring("--server.port=".length()));
            }
        }
        String configured = System.getenv("SERVER_PORT") != null ? System.getenv("SERVER_PORT") : System.getProperty("server.port");
        return configured != null ? Integer.parseInt(configured) : DEFAULT_PORT;
    }

    /** Is something already answering on that port (a second double-click on the icon)? */
    public static boolean listening(int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 400);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /** Is it SimpleLingo that answers there, and not some other program that happens to use the same port? */
    public static boolean isSimpleLingo(int port) {
        try (HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/about")).timeout(Duration.ofSeconds(10)).build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 && response.body().contains("\"SimpleLingo\"");
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /**
     * Reserves this installation for this process until it ends, and says whether it could. Without it, opening the program a
     * second time while the first is still starting would take the first one's database for a leftover and stop it.
     */
    public static boolean reserve() throws IOException {
        return reserve(home());
    }

    static boolean reserve(Path home) throws IOException {
        Files.createDirectories(home);
        FileChannel channel = FileChannel.open(home.resolve("simplelingo.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock lock = channel.tryLock();
            if (lock != null) {
                reservation = lock; // the system releases it when the process ends, however it ends
                return true;
            }
        } catch (OverlappingFileLockException e) {
            // held by this very process
        }
        channel.close();
        return false;
    }

    /**
     * If the program was killed (a crash, a forced quit), its database may still be running on its own and would not let a
     * new one use the same files: this one is told to stop first. A file left by a computer that lost power names a process
     * that no longer exists or, by now, something else entirely, which is left alone.
     */
    static void stopLeftover(Path data) {
        Path file = data.resolve("postmaster.pid");
        try {
            if (!Files.isRegularFile(file)) {
                return;
            }
            List<String> lines = Files.readAllLines(file); // process, data folder, when it started (seconds)...
            long pid = Long.parseLong(lines.getFirst().strip());
            ProcessHandle.of(pid).filter(handle -> isOurs(handle, data, lines)).ifPresent(handle -> {
                handle.destroy(); // a "smart" shutdown: nobody is connected any more, so it ends at once
                try {
                    handle.onExit().get(30, TimeUnit.SECONDS);
                } catch (TimeoutException | ExecutionException e) {
                    handle.destroyForcibly();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        } catch (IOException | RuntimeException e) {
            // nothing to clean up, or no way to know: starting will say what is wrong
        }
    }

    /** A PostgreSQL on these very files: its command says so or, where commands cannot be seen, it started when the file says. */
    private static boolean isOurs(ProcessHandle handle, Path data, List<String> lines) {
        ProcessHandle.Info info = handle.info();
        if (!info.command().map(command -> command.toLowerCase(Locale.ROOT).contains("postgres")).orElse(false)) {
            return false;
        }
        if (info.arguments().isPresent()) {
            return Arrays.asList(info.arguments().get()).contains(data.toString());
        }
        if (lines.size() < 3 || info.startInstant().isEmpty()) {
            return false;
        }
        long said = Long.parseLong(lines.get(2).strip());
        return Math.abs(info.startInstant().get().getEpochSecond() - said) <= 60;
    }

    /**
     * Creating the database takes a few seconds the first time. If that was cut short, what is there is half a database that
     * would never start: it is put aside (nothing of the learner's can be in it yet) and a new one is made.
     */
    static void putAsideUnfinished(Path data) throws IOException {
        Path creating = creatingMark(data);
        if (Files.isDirectory(data)) {
            boolean empty;
            try (Stream<Path> files = Files.list(data)) {
                empty = files.findAny().isEmpty();
            }
            boolean complete = Files.exists(data.resolve("PG_VERSION")) && Files.exists(data.resolve("postgresql.conf"))
                    && Files.exists(data.resolve("global").resolve("pg_control"));
            if (!empty && (!complete || Files.exists(creating))) {
                Files.move(data, data.resolveSibling(data.getFileName() + "-unfinished-" + System.currentTimeMillis()));
            } else if (!empty) {
                return;
            }
        }
        Files.createDirectories(data);
        Files.writeString(creating, "The database is being created. This file goes away when it is ready.\n");
    }

    private static Path creatingMark(Path data) {
        return data.resolveSibling(data.getFileName() + ".creating");
    }

    /**
     * PostgreSQL for Windows needs Microsoft's C++ runtime, which not every Windows has. The Java that comes with the program
     * brings those files: they are left next to PostgreSQL's own, where Windows looks first.
     *
     * @param binaries  folder in which the library unpacks PostgreSQL, in one called after the hash of the package
     * @param pack      the package, or {@code null} when there is none for this system
     * @param javaFiles where the runtime files are
     */
    static void shareRuntime(Path binaries, InputStream pack, Path javaFiles) throws IOException {
        if (pack == null) {
            return;
        }
        MessageDigest md5;
        try (pack) {
            md5 = MessageDigest.getInstance("MD5");
            pack.transferTo(new DigestOutputStream(OutputStream.nullOutputStream(), md5));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        Path bin = binaries.resolve("PG-" + HexFormat.of().formatHex(md5.digest())).resolve("bin");
        for (String name : List.of("vcruntime140.dll", "vcruntime140_1.dll", "msvcp140.dll")) {
            Path source = javaFiles.resolve(name);
            if (Files.isRegularFile(source) && !Files.exists(bin.resolve(name))) {
                Files.createDirectories(bin);
                Files.copy(source, bin.resolve(name));
            }
        }
    }

    /** Starts the database and sets the properties the application reads. Whoever starts it closes it. */
    public static EmbeddedPostgres start(String[] args) throws IOException {
        Path data = home().resolve("data").resolve("postgres");
        Files.createDirectories(data.getParent());
        stopLeftover(data);
        putAsideUnfinished(data);
        // its program files go with the rest, not in the shared temporary folder that systems (and other people) clean and write
        Path binaries = home().resolve("postgresql");
        Files.createDirectories(binaries);
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            shareRuntime(binaries, LocalDatabase.class.getResourceAsStream("/postgres-windows-x86_64.txz"), Path.of(System.getProperty("java.home"), "bin"));
        }
        EmbeddedPostgres postgres = EmbeddedPostgres.builder()
                .setDataDirectory(data)
                .setCleanDataDirectory(false)
                .setOverrideWorkingDirectory(binaries.toFile())
                // a slow disk, an antivirus looking at every new file or recovering from a power cut take their time
                .setPGStartupWait(Duration.ofMinutes(2))
                // it has to outlive the application, which may be saving the last answer: see SimplelingoApplication
                .setRegisterShutdownHook(false)
                // the library is meant for tests (no fsync, no write-ahead guarantees): a person's vocabulary is not,
                // so a power cut must not be able to damage it
                .setServerConfig("fsync", "on")
                .setServerConfig("synchronous_commit", "on")
                .setServerConfig("full_page_writes", "on")
                .start();
        Files.deleteIfExists(creatingMark(data));
        System.setProperty("spring.datasource.url", postgres.getJdbcUrl("postgres", "postgres"));
        System.setProperty("spring.datasource.username", "postgres");
        System.setProperty("spring.datasource.password", "postgres");
        System.setProperty("server.port", String.valueOf(port(args)));
        System.setProperty("simplelingo.local", "true");
        setUnlessChosen("simplelingo.backup.dir", home().resolve("backups"));
        setUnlessChosen("simplelingo.dictionary.dir", home().resolve("dictionaries"));
        return postgres;
    }

    private static void setUnlessChosen(String property, Path value) {
        String variable = property.toUpperCase(Locale.ROOT).replace('.', '_');
        if (System.getProperty(property) == null && System.getenv(variable) == null) {
            System.setProperty(property, value.toString());
        }
    }
}
