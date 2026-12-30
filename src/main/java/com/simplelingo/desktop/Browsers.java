package com.simplelingo.desktop;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Locale;

/** Opens a page in the person's own browser, the way their system does it. */
public final class Browsers {

    private Browsers() {
    }

    /** The command that opens an address on this system (null when there is none to try). */
    static List<String> command(String os, String url) {
        String system = os.toLowerCase(Locale.ROOT);
        if (system.contains("win")) {
            return List.of("rundll32", "url.dll,FileProtocolHandler", url);
        }
        if (system.contains("mac")) {
            return List.of("open", url);
        }
        return List.of("xdg-open", url);
    }

    public static void open(String url) {
        try {
            new ProcessBuilder(command(System.getProperty("os.name", ""), url)).start();
            return;
        } catch (IOException e) {
            // the system has no such command: the desktop integration of Java may still know what to do
        }
        try {
            if (!java.awt.GraphicsEnvironment.isHeadless() && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
                return;
            }
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
            // nothing else to try
        }
        System.out.println("Open " + url + " in your browser.");
    }
}
