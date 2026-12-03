package co.edu.univalle.fleetops.fuel.crosscutting;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.edu.univalle.fleetops.fuel.crosscutting.AccessTokenVerifier.InvalidTokenException;
import co.edu.univalle.fleetops.fuel.crosscutting.AccessTokenVerifier.VerifiedToken;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Signature, issuer and expiry of a Cognito-like token, signed with a key made for the test. */
class CognitoTokenVerifierTest {

    private static final String ISSUER = "https://cognito-idp.us-east-2.amazonaws.com/us-east-2_test";

    private static RSAKey poolKey;
    private static RSAKey otherKey;
    private static CognitoTokenVerifier verifier;

    @BeforeAll
    static void keys() throws Exception {
        poolKey = new RSAKeyGenerator(2048).keyID("pool").generate();
        otherKey = new RSAKeyGenerator(2048).keyID("pool").generate();
        verifier = new CognitoTokenVerifier(ISSUER, new ImmutableJWKSet<>(new JWKSet(poolKey.toPublicJWK())));
    }

    @Test
    void validTokenGivesSubjectAndGroups() throws Exception {
        VerifiedToken token = verifier.verify(sign(poolKey, ISSUER, 600, List.of("DRIVER")));

        assertThat(token.subject()).isEqualTo("user-1");
        assertThat(token.groups()).containsExactly("DRIVER");
    }

    @Test
    void tokenWithoutGroupsHasNoRoles() throws Exception {
        assertThat(verifier.verify(sign(poolKey, ISSUER, 600, null)).groups()).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() throws Exception {
        String token = sign(otherKey, ISSUER, 600, List.of("DRIVER"));

        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void tokenOfAnotherUserPoolIsRejected() throws Exception {
        String token = sign(poolKey, "https://cognito-idp.us-east-2.amazonaws.com/other", 600, List.of("DRIVER"));

        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        String token = sign(poolKey, ISSUER, -600, List.of("DRIVER"));

        assertThatThrownBy(() -> verifier.verify(token)).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void textThatIsNotAJwtIsRejected() {
        assertThatThrownBy(() -> verifier.verify("not-a-jwt")).isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void issuerThatIsNotAUrlStopsTheStart() {
        assertThatThrownBy(() -> new CognitoTokenVerifier("not a url")).isInstanceOf(IllegalStateException.class);
    }

    private static String sign(RSAKey key, String issuer, long secondsToExpire, List<String> groups)
            throws Exception {
        JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                .subject("user-1")
                .issuer(issuer)
                .expirationTime(new Date(System.currentTimeMillis() + secondsToExpire * 1000));
        if (groups != null) {
            claims.claim(CognitoTokenVerifier.GROUPS_CLAIM, groups);
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(),
                claims.build());
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }
}
