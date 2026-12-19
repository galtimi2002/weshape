package com.weshape.backend.alerts;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Wraps every request; when one ends in a 500, or an error escapes everything else, the team gets
 * an email (see {@link ServerErrorAlerts}). Outermost, so it also sees errors from the sign-in
 * filter, which runs before Spring MVC's error handling.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ServerErrorFilter extends OncePerRequestFilter {

    private final ServerErrorAlerts alerts;

    public ServerErrorFilter(ServerErrorAlerts alerts) {
        this.alerts = alerts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException e) {
            Object known = request.getAttribute(ServerErrorAlerts.ERROR_ATTRIBUTE);
            alerts.report(request, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, known instanceof Throwable t ? t : e);
            throw e;
        }
        // Only 500: the 503s the app gives on purpose (e.g. address search down) have emails of their own.
        if (response.getStatus() == HttpServletResponse.SC_INTERNAL_SERVER_ERROR) {
            Object known = request.getAttribute(ServerErrorAlerts.ERROR_ATTRIBUTE);
            alerts.report(request, response.getStatus(), known instanceof Throwable t ? t : null);
        }
    }
}
