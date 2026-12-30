package com.simplelingo.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * There is no login: whoever reaches the application is its owner, because it only listens on this machine. But the
 * owner's browser also runs other people's pages, and those could send requests here. This keeps them out:
 *
 * <ul>
 *   <li>a page of another site cannot change anything (its requests say where they come from);</li>
 *   <li>a site cannot pass itself off as this one by pointing its own name at this machine (DNS rebinding): only addresses
 *       and names that cannot belong to somebody on the internet are answered, plus the ones listed in
 *       {@code simplelingo.allowed-hosts} for those who put it behind a domain of their own.</li>
 * </ul>
 *
 * It also tells the browser that these pages load nothing from, and send nothing to, anywhere else.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class LocalRequestsFilter extends OncePerRequestFilter {

    private static final Set<String> READING = Set.of("GET", "HEAD", "OPTIONS");
    private static final Pattern ADDRESS = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}|\\[[0-9a-f:.%]+]");

    static final String POLICY = "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; "
            + "img-src 'self' data: blob:; font-src 'self' data:; media-src 'self' data: blob:; worker-src 'self' blob:; "
            + "connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    private final List<String> allowed;

    LocalRequestsFilter(@Value("${simplelingo.allowed-hosts:}") List<String> allowed) {
        this.allowed = allowed.stream().map(host -> host.strip().toLowerCase(Locale.ROOT)).filter(host -> !host.isEmpty()).toList();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        if (!knownHost(request.getServerName())) {
            refuse(response, "This address is not one SimpleLingo answers to. If it is yours, add it to simplelingo.allowed-hosts (SIMPLELINGO_ALLOWED_HOSTS).");
            return;
        }
        if (!READING.contains(request.getMethod()) && fromAnotherSite(request)) {
            refuse(response, "Changes are only accepted from SimpleLingo's own pages.");
            return;
        }
        response.setHeader("Content-Security-Policy", POLICY);
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "same-origin");
        response.setHeader("X-Frame-Options", "DENY");
        chain.doFilter(request, response);
    }

    private boolean knownHost(String name) {
        if (name == null) {
            return true;
        }
        String host = name.toLowerCase(Locale.ROOT);
        // an address is what it is, and nobody can register a name without a dot or ending in .localhost / .local
        return ADDRESS.matcher(host).matches() || host.contains(":") || !host.contains(".") || host.endsWith(".localhost") || host.endsWith(".local")
                || allowed.contains("*") || allowed.contains(host);
    }

    /** What the browser itself says about where a request comes from; tools that are not browsers (curl, scripts) say nothing. */
    private static boolean fromAnotherSite(HttpServletRequest request) {
        String site = request.getHeader("Sec-Fetch-Site");
        if (site != null) {
            return !site.equals("same-origin") && !site.equals("none");
        }
        String origin = request.getHeader("Origin");
        if (origin == null) {
            return false;
        }
        try {
            URI from = URI.create(origin);
            String host = request.getHeader("Host");
            return from.getAuthority() == null || host == null || !withoutDefaultPort(from.getAuthority()).equalsIgnoreCase(withoutDefaultPort(host));
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    private static String withoutDefaultPort(String authority) {
        return authority.replaceFirst(":(80|443)$", "");
    }

    private static void refuse(HttpServletResponse response, String why) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write("{\"type\":\"urn:simplelingo:problem:not-from-here\",\"title\":\"Forbidden\",\"status\":403,\"detail\":\"" + why + "\"}");
    }
}
