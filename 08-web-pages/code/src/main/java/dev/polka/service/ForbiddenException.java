package dev.polka.service;

/** Действие запрещено этому пользователю: например, вернуть чужую книгу. В API — 403 Forbidden. */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
