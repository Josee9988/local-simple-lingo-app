package com.simplelingo.desktop;

import com.simplelingo.i18n.UiBundles;
import java.awt.AWTException;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.Toolkit;
import java.awt.TrayIcon;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * What a program with its own icon does: when SimpleLingo runs with its own database (no Docker) it opens the page in
 * the browser once it is ready and leaves a tray icon to open it again or to quit.
 */
@Component
@ConditionalOnProperty(name = "simplelingo.local", havingValue = "true")
class DesktopShell {

    private static final Logger log = LoggerFactory.getLogger(DesktopShell.class);

    private final ConfigurableApplicationContext context;
    private final UiBundles bundles;

    DesktopShell(ConfigurableApplicationContext context, UiBundles bundles) {
        this.context = context;
        this.bundles = bundles;
    }

    @EventListener
    void ready(ApplicationReadyEvent event) {
        String url = "http://localhost:" + context.getEnvironment().getProperty("local.server.port", "65517");
        log.info("SimpleLingo is ready: {}", url);
        System.out.println("SimpleLingo -> " + url);
        if (!"false".equalsIgnoreCase(context.getEnvironment().getProperty("simplelingo.open-browser"))) {
            Browsers.open(url);
        }
        tray(url);
    }

    private void tray(String url) {
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) {
            return;
        }
        try {
            Map<String, String> texts = bundles.bundle(bundles.resolve(Locale.getDefault().getLanguage()));
            Image icon = Toolkit.getDefaultToolkit().getImage(new ClassPathResource("static/icons/icon-192.png").getURL());
            PopupMenu menu = new PopupMenu();
            MenuItem open = new MenuItem(texts.get("desktop.open"));
            open.addActionListener(e -> Browsers.open(url));
            MenuItem quit = new MenuItem(texts.get("desktop.quit"));
            quit.addActionListener(e -> {
                int code = SpringApplication.exit(context);
                System.exit(code);
            });
            menu.add(open);
            menu.addSeparator();
            menu.add(quit);
            TrayIcon tray = new TrayIcon(icon, texts.get("desktop.tooltip"), menu);
            tray.setImageAutoSize(true);
            tray.addActionListener(e -> Browsers.open(url));
            SystemTray.getSystemTray().add(tray);
        } catch (AWTException | java.io.IOException | RuntimeException | java.awt.AWTError e) {
            log.warn("No tray icon: {}", e.getMessage());
        }
    }
}
