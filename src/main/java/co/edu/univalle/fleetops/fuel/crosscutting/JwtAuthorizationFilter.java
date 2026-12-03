package co.edu.univalle.fleetops.fuel.crosscutting;

import co.edu.univalle.fleetops.fuel.crosscutting.AccessTokenVerifier.InvalidTokenException;
import co.edu.univalle.fleetops.fuel.crosscutting.AccessTokenVerifier.VerifiedToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Every call to /fuel_records must bring a valid Cognito JWT (Authorization: Bearer ...), whether it comes
 * from the API Gateway or straight from another service. Without one the answer is 401; with a valid token
 * whose groups cannot use the operation, 403. Roles per operation (catalog of endpoints):
 * POST /fuel_records -> driver; GET /fuel_records -> fleet admin; GET /fuel_records/{id} -> both.
 * Health and the API documentation stay open.
 */
public class JwtAuthorizationFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(JwtAuthorizationFilter.class);
    private static final String RESOURCE = "/fuel_records";
    private static final String BEARER = "Bearer ";

    private final AccessTokenVerifier verifier;
    private final String driverGroup;
    private final String fleetAdminGroup;
    private final ObjectMapper mapper;
    private final Clock clock;

    /**
     * Creates the filter.
     *
     * @param verifier        checks the token
     * @param driverGroup     Cognito group of the drivers
     * @param fleetAdminGroup Cognito group of the fleet admins
     * @param mapper          writes the error body
     * @param clock           clock for the timestamp of the error
     */
    public JwtAuthorizationFilter(AccessTokenVerifier verifier, String driverGroup, String fleetAdminGroup,
            ObjectMapper mapper, Clock clock) {
        this.verifier = verifier;
        this.driverGroup = driverGroup;
        this.fleetAdminGroup = fleetAdminGroup;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.equals(RESOURCE) || path.startsWith(RESOURCE + "/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(BEARER) || header.length() == BEARER.length()) {
            reject(response, request, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "A valid bearer token is required");
            return;
        }
        VerifiedToken token;
        try {
            token = verifier.verify(header.substring(BEARER.length()).trim());
        } catch (InvalidTokenException error) {
            LOG.warn("Token rejected: {}", error.getMessage());
            reject(response, request, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "A valid bearer token is required");
            return;
        }
        if (!allowed(request, token.groups())) {
            reject(response, request, HttpStatus.FORBIDDEN, "FORBIDDEN", "Your role cannot use this operation");
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean allowed(HttpServletRequest request, Set<String> groups) {
        boolean collection = request.getRequestURI().equals(RESOURCE);
        return switch (request.getMethod()) {
            case "POST" -> collection && groups.contains(driverGroup);
            case "GET" -> collection
                    ? groups.contains(fleetAdminGroup)
                    : groups.contains(fleetAdminGroup) || groups.contains(driverGroup);
            default -> true;
        };
    }

    private void reject(HttpServletResponse response, HttpServletRequest request, HttpStatus status, String code,
            String message) throws IOException {
        response.setStatus(status.value());
        if (status == HttpStatus.UNAUTHORIZED) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ErrorResponse body = new ErrorResponse(code, message, OffsetDateTime.now(clock), request.getRequestURI(),
                List.of());
        mapper.writeValue(response.getOutputStream(), body);
    }
}
