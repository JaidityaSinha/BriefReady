package com.briefready.backend.exception;

public class InvitationDeliveryException extends RuntimeException {
    public InvitationDeliveryException(String message) {
        super(message);
    }

    public InvitationDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}