package com.jlearning.core.shared;

/** Why a {@link Result} failed. Outer layers map these to transport codes (e.g. HTTP status). */
public enum ErrorType {
    VALIDATION,
    NOT_FOUND,
    CONFLICT,
    UNAUTHORIZED,
    FORBIDDEN,
    LOCKED,
    UNEXPECTED
}
