package com.omar.hotel_reservation.shared.exception;

public class EntityDoesntBelongException extends RuntimeException {
    public EntityDoesntBelongException(String message) {
        super(message);
    }

    public EntityDoesntBelongException(){
        super("Entity doesnt belong");
    }
}
