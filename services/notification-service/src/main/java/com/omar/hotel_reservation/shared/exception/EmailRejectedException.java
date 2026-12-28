package com.omar.hotel_reservation.shared.exception;

public class EmailRejectedException extends RuntimeException {
    public EmailRejectedException(String message, Throwable cause) {
        super(message, cause);
    }
}
