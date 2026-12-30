package com.simplelingo.desktop;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the installed program decides before anything else: whether it needs a database of its own, where, and what to open. */
class DesktopTest {

    @AfterEach
    void clean() {
        System.clearProperty("simplelingo.local");
        System.clearProperty("spring.datasource.url");
        System.clearProperty("server.port");
    }

    @Test
    void itStartsItsOwnDatabaseOnlyWhenNoneWasConfigured() {
        if (System.getenv("SPRING_DATASOURCE_URL") == null) {
            assertThat(LocalDatabase.wanted(new String[0])).isTrue();
        }
        assertThat(LocalDatabase.wanted(new String[] {"--spring.datasource.url=jdbc:postgresql://db/x"})).isFalse();
        System.setProperty("spring.datasource.url", "jdbc:postgresql://db/x");
        assertThat(LocalDatabase.wanted(new String[0])).isFalse();
    }

    @Test
    void itCanBeToldNeverToDoIt() {
        System.setProperty("simplelingo.local", "false");
        assertThat(LocalDatabase.wanted(new String[0])).isFalse();
    }

    @Test
    void theAddressIsTheFamiliarOneUnlessAskedOtherwise() {
        if (System.getenv("SERVER_PORT") == null) {
            assertThat(LocalDatabase.port(new String[0])).isEqualTo(65517);
            System.setProperty("server.port", "7000");
            assertThat(LocalDatabase.port(new String[0])).isEqualTo(7000);
        }
        assertThat(LocalDatabase.port(new String[] {"--other", "--server.port=8123"})).isEqualTo(8123);
    }

    @Test
    void itNoticesWhenSomethingAlreadyAnswersOnThePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            assertThat(LocalDatabase.listening(socket.getLocalPort())).isTrue();
        }
        try (ServerSocket free = new ServerSocket(0)) {
            int port = free.getLocalPort();
            free.close();
            assertThat(LocalDatabase.listening(port)).isFalse();
        }
    }

    @Test
    void everythingLivesInTheFolderItWasGivenOrTheUsersOwn() {
        assertThat(LocalDatabase.home()).isNotNull();
        if (System.getenv("SIMPLELINGO_HOME") == null) {
            assertThat(LocalDatabase.home()).isEqualTo(Path.of(System.getProperty("user.home"), ".simplelingo"));
        }
    }

    @Test
    void aLeftoverDatabaseFileNeverHarmsAnUnrelatedProcess(@TempDir Path data) throws IOException {
        // the file names this very test process, which is not a PostgreSQL: it must be left alone
        Files.writeString(data.resolve("postmaster.pid"), ProcessHandle.current().pid() + "\n" + data + "\n");
        LocalDatabase.stopLeftover(data);
        assertThat(ProcessHandle.current().isAlive()).isTrue();
    }

    @Test
    void aMissingOrBrokenLeftoverFileIsNotAProblem(@TempDir Path data) throws IOException {
        LocalDatabase.stopLeftover(data);
        Files.writeString(data.resolve("postmaster.pid"), "not a number");
        LocalDatabase.stopLeftover(data);
        Files.writeString(data.resolve("postmaster.pid"), "999999999\n");
        LocalDatabase.stopLeftover(data);
    }

    @Test
    void eachSystemOpensAddressesItsOwnWay() {
        assertThat(Browsers.command("Windows 11", "http://x")).containsExactly("rundll32", "url.dll,FileProtocolHandler", "http://x");
        assertThat(Browsers.command("Mac OS X", "http://x")).containsExactly("open", "http://x");
        assertThat(Browsers.command("Linux", "http://x")).containsExactly("xdg-open", "http://x");
    }

    @Test
    void onlyOneCopyCanHaveTheInstallationAtATime(@TempDir Path home) throws IOException {
        assertThat(LocalDatabase.reserve(home)).isTrue();
        assertThat(LocalDatabase.reserve(home)).isFalse();
    }

    @Test
    void anotherProgramOnThePortIsNotTakenForSimpleLingo() throws IOException {
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        var body = new java.util.concurrent.atomic.AtomicReference<>("<html>Something else</html>");
        server.createContext("/", exchange -> {
            byte[] bytes = body.get().getBytes();
            exchange.sendResponseHeaders(200, bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        try {
            assertThat(LocalDatabase.isSimpleLingo(server.getAddress().getPort())).isFalse();
            body.set("{\"name\":\"SimpleLingo\"}");
            assertThat(LocalDatabase.isSimpleLingo(server.getAddress().getPort())).isTrue();
        } finally {
            server.stop(0);
        }
        assertThat(LocalDatabase.isSimpleLingo(server.getAddress().getPort())).isFalse();
    }

    @Test
    void aDatabaseCutShortWhileBeingCreatedIsPutAsideAndAFinishedOneIsLeftAlone(@TempDir Path home) throws IOException {
        Path data = home.resolve("postgres");
        Files.createDirectories(data);
        Files.writeString(data.resolve("PG_VERSION"), "16");
        LocalDatabase.putAsideUnfinished(data);
        assertThat(data).isEmptyDirectory();
        try (var files = Files.list(home)) {
            assertThat(files.map(f -> f.getFileName().toString())).anyMatch(name -> name.startsWith("postgres-unfinished-"));
        }

        Files.delete(home.resolve("postgres.creating")); // what a good start does
        Files.createDirectories(data.resolve("global"));
        for (String file : new String[] {"PG_VERSION", "postgresql.conf", "global/pg_control"}) {
            Files.writeString(data.resolve(file), "x");
        }
        LocalDatabase.putAsideUnfinished(data);
        assertThat(data.resolve("PG_VERSION")).exists();
        assertThat(home.resolve("postgres.creating")).doesNotExist();
    }

    @Test
    void theRuntimeOfWindowsIsLeftWhereItsDatabaseLooksForIt(@TempDir Path home) throws IOException {
        Path java = Files.createDirectories(home.resolve("java"));
        Files.writeString(java.resolve("vcruntime140.dll"), "dll");
        LocalDatabase.shareRuntime(home, new java.io.ByteArrayInputStream("package".getBytes()), java);
        // PG-<md5 of the package>/bin: where the library unpacks it, without replacing what is already there
        assertThat(home.resolve("PG-efe90a8e604a7c840e88d03a67f6b7d8").resolve("bin").resolve("vcruntime140.dll")).hasContent("dll");
        LocalDatabase.shareRuntime(home, null, java); // no package for this system: nothing to do
    }

    @Test
    void whatGoesWrongIsToldInTheLanguageOfTheComputer() {
        var before = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.of("es"));
            assertThat(DesktopMessages.text("desktop.portTaken", "65517")).contains("Otro programa", "65517");
            java.util.Locale.setDefault(java.util.Locale.of("ja"));
            assertThat(DesktopMessages.text("desktop.portTaken", "65517")).contains("Another program");
        } finally {
            java.util.Locale.setDefault(before);
        }
    }
}
