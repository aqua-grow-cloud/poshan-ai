package com.poshanai.ai;

/** The provider could not give an answer (not reachable, refused, or an answer that is not a plan). */
public class PlanSuggestionException extends RuntimeException {

    public PlanSuggestionException(String message) {
        super(message);
    }

    public PlanSuggestionException(String message, Throwable cause) {
        super(message, cause);
    }
}
