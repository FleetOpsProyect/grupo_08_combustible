package co.edu.univalle.fleetops.fuel.utilities;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.fleetops.fuel.crosscutting.JwtAuthorizationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/** The JWT check only turns on when COGNITO_ISSUER has a value. */
class JwtSecurityConfigTest {

    private final JwtSecurityConfig config = new JwtSecurityConfig();

    @Test
    void emptyIssuerLeavesTheCheckOff() throws Exception {
        FilterRegistrationBean<JwtAuthorizationFilter> registration = config.jwtAuthorizationFilter(
                " ", "DRIVER", "FLEET_ADMIN", new ObjectMapper().registerModule(new JavaTimeModule()),
                Clock.systemUTC());

        assertThat(registration.isEnabled()).isFalse();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/fuel_records/1");
        request.addHeader("Authorization", "Bearer token");
        registration.getFilter().doFilter(request, response, new MockFilterChain());
        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void issuerTurnsTheCheckOn() {
        FilterRegistrationBean<JwtAuthorizationFilter> registration = config.jwtAuthorizationFilter(
                "https://cognito-idp.us-east-2.amazonaws.com/us-east-2_test", "DRIVER", "FLEET_ADMIN",
                new ObjectMapper(), Clock.systemUTC());

        assertThat(registration.isEnabled()).isTrue();
    }
}
