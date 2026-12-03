package co.edu.univalle.fleetops.fuel.crosscutting;

import java.util.Set;

/** Checks the bearer token of a request and returns who sent it. */
public interface AccessTokenVerifier {

    /**
     * Checks the token.
     *
     * @param token JWT without the "Bearer " prefix
     * @return subject and Cognito groups of the token
     * @throws InvalidTokenException if the signature, issuer or expiry is not valid
     */
    VerifiedToken verify(String token);

    /** Subject (user id in Cognito) and groups (roles) of a valid token. */
    record VerifiedToken(String subject, Set<String> groups) {
    }

    /** The token cannot be trusted. */
    class InvalidTokenException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param message why the token was rejected (only for the log)
         * @param cause   error of the JWT library, if any
         */
        public InvalidTokenException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
