package com.karako.chanu.loader;

/**
 * Failure description kept for source compatibility with the old image loader API.
 */
public class FailReason {

    public enum FailType {
        IO_ERROR,
        DECODING_ERROR,
        NETWORK_DENIED,
        OUT_OF_MEMORY,
        UNKNOWN
    }

    private final FailType type;
    private final Throwable cause;

    public FailReason(FailType type, Throwable cause) {
        this.type = type;
        this.cause = cause;
    }

    public FailType getType() {
        return type;
    }

    public Throwable getCause() {
        return cause;
    }

    @Override
    public String toString() {
        return cause == null ? String.valueOf(type) : type + ": " + cause;
    }
}
