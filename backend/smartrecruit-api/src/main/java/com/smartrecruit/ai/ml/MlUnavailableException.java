package com.smartrecruit.ai.ml;

/** Le service ML est injoignable, trop lent ou a renvoyé une réponse inexploitable. Le message ne contient aucune donnée personnelle. */
public class MlUnavailableException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public MlUnavailableException(String message) { super(message); }
    public MlUnavailableException(String message, Throwable cause) { super(message, cause); }
}
