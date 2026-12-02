package co.edu.univalle.fleetops.fuel.crosscutting;

import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.headerDoesNotExist;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** The Cognito token of the incoming request travels to G2 and G6; without a request nothing is added. */
class AuthorizationPropagationInterceptorTest {

    private static final String URL = "http://routes.test/route";

    private MockRestServiceServer server;
    private RestClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().requestInterceptor(new AuthorizationPropagationInterceptor());
        server = MockRestServiceServer.bindTo(builder).build();
        client = builder.build();
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void incomingRequest(String authorization) {
        MockHttpServletRequest incoming = new MockHttpServletRequest();
        if (authorization != null) {
            incoming.addHeader(HttpHeaders.AUTHORIZATION, authorization);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(incoming));
    }

    @Test
    void should_forward_the_bearer_token_of_the_incoming_request() {
        // Given
        incomingRequest("Bearer id-token");
        server.expect(requestTo(URL)).andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer id-token"))
                .andRespond(withSuccess());

        // When
        client.get().uri(URL).retrieve().toBodilessEntity();

        // Then
        server.verify();
    }

    @Test
    void should_not_add_the_header_when_the_request_has_no_token() {
        incomingRequest(null);
        server.expect(requestTo(URL)).andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andRespond(withSuccess());

        client.get().uri(URL).retrieve().toBodilessEntity();

        server.verify();
    }

    @Test
    void should_not_add_the_header_outside_a_request() {
        server.expect(requestTo(URL)).andExpect(headerDoesNotExist(HttpHeaders.AUTHORIZATION))
                .andRespond(withSuccess());

        client.get().uri(URL).retrieve().toBodilessEntity();

        server.verify();
    }
}
