package co.edu.univalle.fleetops.fuel.crosscutting;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.fleetops.fuel.crosscutting.AccessTokenVerifier.InvalidTokenException;
import co.edu.univalle.fleetops.fuel.crosscutting.AccessTokenVerifier.VerifiedToken;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** 401 without a valid token, 403 for a role that cannot use the operation, and open paths. */
class JwtAuthorizationFilterTest {

    private static final Map<String, Set<String>> TOKENS = Map.of(
            "driver", Set.of("DRIVER"),
            "admin", Set.of("FLEET_ADMIN"),
            "nobody", Set.of());

    private final AccessTokenVerifier verifier = token -> {
        Set<String> groups = TOKENS.get(token);
        if (groups == null) {
            throw new InvalidTokenException("bad signature", null);
        }
        return new VerifiedToken("user-1", groups);
    };

    private final JwtAuthorizationFilter filter = new JwtAuthorizationFilter(verifier, "DRIVER", "FLEET_ADMIN",
            new ObjectMapper().registerModule(new JavaTimeModule()),
            Clock.fixed(Instant.parse("2026-12-03T15:00:00Z"), ZoneId.of("America/Bogota")));

    @Test
    void missingTokenIsUnauthenticated() throws Exception {
        MockHttpServletResponse response = run("POST", "/fuel_records", null);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("WWW-Authenticate")).isEqualTo("Bearer");
        assertThat(response.getContentAsString()).contains("\"code\":\"UNAUTHENTICATED\"", "/fuel_records");
    }

    @Test
    void headerWithoutBearerIsUnauthenticated() throws Exception {
        assertThat(run("GET", "/fuel_records", "Basic abc").getStatus()).isEqualTo(401);
        assertThat(run("GET", "/fuel_records", "Bearer ").getStatus()).isEqualTo(401);
    }

    @Test
    void invalidTokenIsUnauthenticated() throws Exception {
        assertThat(run("GET", "/fuel_records/1", "Bearer forged").getStatus()).isEqualTo(401);
    }

    @Test
    void driverRegistersButCannotListEveryRecord() throws Exception {
        assertThat(run("POST", "/fuel_records", "Bearer driver").getStatus()).isEqualTo(200);
        MockHttpServletResponse list = run("GET", "/fuel_records", "Bearer driver");

        assertThat(list.getStatus()).isEqualTo(403);
        assertThat(list.getContentAsString()).contains("\"code\":\"FORBIDDEN\"");
    }

    @Test
    void adminListsButCannotRegister() throws Exception {
        assertThat(run("GET", "/fuel_records", "Bearer admin").getStatus()).isEqualTo(200);
        assertThat(run("POST", "/fuel_records", "Bearer admin").getStatus()).isEqualTo(403);
    }

    @Test
    void bothRolesReadOneRecord() throws Exception {
        assertThat(run("GET", "/fuel_records/abc", "Bearer driver").getStatus()).isEqualTo(200);
        assertThat(run("GET", "/fuel_records/abc", "Bearer admin").getStatus()).isEqualTo(200);
        assertThat(run("GET", "/fuel_records/abc", "Bearer nobody").getStatus()).isEqualTo(403);
    }

    @Test
    void postOnOneRecordIsForbiddenAndOtherMethodsReachTheController() throws Exception {
        assertThat(run("POST", "/fuel_records/abc", "Bearer driver").getStatus()).isEqualTo(403);
        assertThat(run("DELETE", "/fuel_records/abc", "Bearer nobody").getStatus()).isEqualTo(200);
    }

    @Test
    void healthAndDocumentationStayOpen() throws Exception {
        assertThat(run("GET", "/health", null).getStatus()).isEqualTo(200);
        assertThat(run("GET", "/scalar", null).getStatus()).isEqualTo(200);
        assertThat(run("GET", "/fuel_records_other", null).getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse run(String method, String path, String authorization) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
