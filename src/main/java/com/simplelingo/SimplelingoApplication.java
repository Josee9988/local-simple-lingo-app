package com.simplelingo;

import com.simplelingo.desktop.Browsers;
import com.simplelingo.desktop.DesktopMessages;
import com.simplelingo.desktop.LocalDatabase;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.nio.file.Path;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class SimplelingoApplication {

    public static void main(String[] args) throws IOException {
        if (LocalDatabase.wanted(args)) {
            runAsProgram(args);
        } else {
            SpringApplication.run(SimplelingoApplication.class, args);
        }
    }

    /** With its own database, started by a double click: there is no console to read, so what goes wrong is told in a window. */
    private static void runAsProgram(String[] args) throws IOException {
        int port = LocalDatabase.port(args);
        String url = "http://localhost:" + port;
        if (LocalDatabase.listening(port)) {
            if (LocalDatabase.isSimpleLingo(port)) {
                Browsers.open(url); // double-clicking the icon twice: it is already running, just show it
            } else {
                DesktopMessages.error("desktop.portTaken", String.valueOf(port));
                System.exit(1);
            }
            return;
        }
        if (!LocalDatabase.reserve()) {
            if (waitFor(port)) { // the other copy was still starting
                Browsers.open(url);
            } else {
                DesktopMessages.error("desktop.notAnswering", LocalDatabase.home().toString());
                System.exit(1);
            }
            return;
        }
        Path log = LocalDatabase.home().resolve("logs").resolve("simplelingo.log");
        if (System.getProperty("logging.file.name") == null) {
            System.setProperty("logging.file.name", log.toString());
        }
        EmbeddedPostgres database = null;
        try {
            database = LocalDatabase.start(args);
            EmbeddedPostgres started = database;
            // after the application has closed, never at the same time: it may be saving something
            SpringApplication.getShutdownHandlers().add(() -> close(started));
            SpringApplication app = new SpringApplication(SimplelingoApplication.class);
            // the tray icon needs a desktop: only where there is one (a server or a test runner has none, and still works)
            app.setHeadless(java.awt.GraphicsEnvironment.isHeadless());
            app.run(args);
        } catch (IOException | RuntimeException | Error e) {
            e.printStackTrace();
            if (database != null) {
                close(database);
            }
            DesktopMessages.error("desktop.failed", log.toString());
            System.exit(1);
        }
    }

    private static boolean waitFor(int port) {
        for (int second = 0; second < 120; second++) {
            if (LocalDatabase.listening(port) && LocalDatabase.isSimpleLingo(port)) {
                return true;
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    private static void close(EmbeddedPostgres database) {
        try {
            database.close();
        } catch (IOException e) {
            System.err.println("The database did not stop cleanly: " + e.getMessage());
        }
    }
}
