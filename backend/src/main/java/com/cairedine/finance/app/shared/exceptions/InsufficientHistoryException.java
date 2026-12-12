package com.cairedine.finance.app.shared.exceptions;

/**
 * Historique trop court pour calculer des statistiques. HTTP 422 Unprocessable Content.
 */
public class InsufficientHistoryException extends RuntimeException {

    public InsufficientHistoryException(String message) {
        super(message);
    }
}
