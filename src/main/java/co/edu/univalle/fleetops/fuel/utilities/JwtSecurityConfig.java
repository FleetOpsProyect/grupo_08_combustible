package co.edu.univalle.fleetops.fuel.utilities;

import co.edu.univalle.fleetops.fuel.crosscutting.AccessTokenVerifier;
import co.edu.univalle.fleetops.fuel.crosscutting.CognitoTokenVerifier;
import co.edu.univalle.fleetops.fuel.crosscutting.JwtAuthorizationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Turns on the JWT check of /fuel_records when COGNITO_ISSUER has the issuer of the shared user pool.
 * Empty (local, CI, or until the issuer is known) the filter is registered but disabled and the service
 * answers as before, so the deployment does not depend on this value.
 */
@Configuration
public class JwtSecurityConfig {

    private static final Logger LOG = LoggerFactory.getLogger(JwtSecurityConfig.class);

    @Bean
    FilterRegistrationBean<JwtAuthorizationFilter> jwtAuthorizationFilter(
            @Value("${fuel.security.cognito-issuer:}") String issuer,
            @Value("${fuel.security.driver-group:DRIVER}") String driverGroup,
            @Value("${fuel.security.fleet-admin-group:FLEET_ADMIN}") String fleetAdminGroup,
            ObjectMapper mapper, Clock clock) {
        boolean enabled = issuer != null && !issuer.isBlank();
        AccessTokenVerifier verifier = enabled ? new CognitoTokenVerifier(issuer.strip()) : token -> {
            throw new AccessTokenVerifier.InvalidTokenException("JWT check disabled", null);
        };
        FilterRegistrationBean<JwtAuthorizationFilter> registration = new FilterRegistrationBean<>(
                new JwtAuthorizationFilter(verifier, driverGroup, fleetAdminGroup, mapper, clock));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 2);
        registration.setEnabled(enabled);
        if (enabled) {
            LOG.info("JWT check of /fuel_records on, issuer {}", issuer);
        } else {
            LOG.warn("COGNITO_ISSUER is empty: /fuel_records does not check the JWT");
        }
        return registration;
    }
}
