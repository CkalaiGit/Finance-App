package com.cairedine.finance.app.shared.exceptions;

/**
 * Échec d'une source de données externe. Le message est exposé au client : il ne doit contenir ni URL ni secret.
 */
public class ExternalSourceException extends RuntimeException {

    public ExternalSourceException(String message) {
        super(message);
    }
}
