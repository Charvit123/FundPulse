package com.fundpulse.shared.api;

/** Something the caller asked for does not exist. The message is shown to the caller as a 404 response. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
