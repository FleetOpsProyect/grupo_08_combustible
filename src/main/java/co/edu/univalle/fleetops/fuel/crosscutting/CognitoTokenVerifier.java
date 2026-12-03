package co.edu.univalle.fleetops.fuel.crosscutting;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import java.net.MalformedURLException;
import java.net.URI;
import java.text.ParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Checks a Cognito JWT locally: RS256 signature with the public keys of the user pool (downloaded once from
 * {issuer}/.well-known/jwks.json and cached), the issuer of our user pool and the expiry. It does not call
 * Cognito for every request, so it adds no latency and no cost.
 */
public class CognitoTokenVerifier implements AccessTokenVerifier {

    static final String GROUPS_CLAIM = "cognito:groups";

    private final DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();

    /**
     * Creates the verifier for a user pool.
     *
     * @param issuer issuer of the user pool, https://cognito-idp.{region}.amazonaws.com/{user-pool-id}
     */
    public CognitoTokenVerifier(String issuer) {
        this(issuer, remoteKeys(issuer));
    }

    CognitoTokenVerifier(String issuer, JWKSource<SecurityContext> keys) {
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256, keys));
        processor.setJWTClaimsSetVerifier(new DefaultJWTClaimsVerifier<>(
                new JWTClaimsSet.Builder().issuer(issuer).build(), Set.of("sub", "exp")));
    }

    private static JWKSource<SecurityContext> remoteKeys(String issuer) {
        try {
            return JWKSourceBuilder.<SecurityContext>create(URI.create(issuer + "/.well-known/jwks.json").toURL())
                    .retrying(true)
                    .build();
        } catch (MalformedURLException | IllegalArgumentException error) {
            throw new IllegalStateException("COGNITO_ISSUER is not a valid URL: " + issuer, error);
        }
    }

    @Override
    public VerifiedToken verify(String token) {
        try {
            JWTClaimsSet claims = processor.process(token, null);
            List<String> groups = claims.getStringListClaim(GROUPS_CLAIM);
            return new VerifiedToken(claims.getSubject(), groups == null ? Set.of() : new HashSet<>(groups));
        } catch (ParseException | BadJOSEException | JOSEException error) {
            throw new InvalidTokenException(error.getMessage(), error);
        }
    }
}
