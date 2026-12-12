package com.cairedine.finance.app.shared.exceptions;

/**
 * Aucune donnée n'a encore été collectée. HTTP 409 Conflict.
 */
public class DataNotCollectedException extends RuntimeException {

    public DataNotCollectedException(String message) {
        super(message);
    }
}
