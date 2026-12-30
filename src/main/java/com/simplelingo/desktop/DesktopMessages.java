package com.simplelingo.desktop;

import com.simplelingo.i18n.UiBundles;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import javax.swing.JOptionPane;
import tools.jackson.databind.json.JsonMapper;

/** What the installed program has to say before (or instead of) opening its page: in a window where there is a desktop, and on the console. */
public final class DesktopMessages {

    private DesktopMessages() {
    }

    public static void error(String key, String detail) {
        String text = text(key, detail);
        System.err.println(text);
        // "false" is how scripts and tests say nobody is looking at the screen
        if (!java.awt.GraphicsEnvironment.isHeadless() && !"false".equalsIgnoreCase(System.getProperty("simplelingo.open-browser", System.getenv("SIMPLELINGO_OPEN_BROWSER")))) {
            try {
                JOptionPane.showMessageDialog(null, text, "SimpleLingo", JOptionPane.ERROR_MESSAGE);
            } catch (RuntimeException | java.awt.AWTError e) {
                // it is on the console already
            }
        }
    }

    static String text(String key, String detail) {
        try {
            UiBundles bundles = new UiBundles(JsonMapper.builder().build());
            Map<String, String> texts = bundles.bundle(bundles.resolve(Locale.getDefault().getLanguage()));
            return texts.get(key).replace("{0}", detail);
        } catch (IOException | RuntimeException e) {
            return key + " " + detail;
        }
    }
}
