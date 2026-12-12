package com.cairedine.finance.app.shared.exceptions;

/**
 * Écart-type nul : le z-score n'est pas défini. HTTP 422 Unprocessable Content.
 */
public class ZeroStandardDeviationException extends RuntimeException {

    public ZeroStandardDeviationException(String message) {
        super(message);
    }
}
