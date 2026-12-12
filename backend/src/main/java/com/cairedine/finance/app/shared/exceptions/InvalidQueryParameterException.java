package com.cairedine.finance.app.shared.exceptions;

/**
 * Paramètre de requête invalide. HTTP 400 Bad Request.
 */
public class InvalidQueryParameterException extends RuntimeException {

    public InvalidQueryParameterException(String message) {
        super(message);
    }
}
