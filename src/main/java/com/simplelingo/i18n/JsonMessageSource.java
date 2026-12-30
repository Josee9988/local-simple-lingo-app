package com.simplelingo.i18n;

import java.text.MessageFormat;
import java.util.Locale;
import org.springframework.context.support.AbstractMessageSource;

/** Spring's {@code MessageSource} on top of {@link UiBundles}, so templates and error messages share the JSON files with the browser. */
public class JsonMessageSource extends AbstractMessageSource {

    private final UiBundles bundles;

    public JsonMessageSource(UiBundles bundles) {
        this.bundles = bundles;
        setUseCodeAsDefaultMessage(true);
    }

    /** Spring asks for wordings of its own errors under these codes and has a sentence ready when there is none: better that than the code. */
    @Override
    protected String getDefaultMessage(String code) {
        return code.startsWith("problemDetail.") ? null : super.getDefaultMessage(code);
    }

    @Override
    protected MessageFormat resolveCode(String code, Locale locale) {
        String template = bundles.bundle(bundles.resolve(locale.getLanguage())).get(code);
        // An apostrophe is a quoting character in MessageFormat; here it is just text.
        return template == null ? null : new MessageFormat(template.replace("'", "''"), locale);
    }
}
