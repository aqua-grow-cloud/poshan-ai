package com.poshanai.platform;

import org.springframework.http.HttpStatus;

/**
 * A deliberate, client-visible failure. The detail is fixed text chosen by the caller and must never
 * echo request content, tokens or another family's data.
 */
public class ApiProblem extends RuntimeException {

    private final HttpStatus status;

    private ApiProblem(HttpStatus status, String detail) {
        super(detail);
        this.status = status;
    }

    public static ApiProblem badRequest(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, detail);
    }

    public static ApiProblem forbidden(String detail) {
        return new ApiProblem(HttpStatus.FORBIDDEN, detail);
    }

    /** Also the answer for another family's ids, so their existence is not revealed. */
    public static ApiProblem notFound(String detail) {
        return new ApiProblem(HttpStatus.NOT_FOUND, detail);
    }

    public static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, detail);
    }

    public HttpStatus status() {
        return status;
    }
}
