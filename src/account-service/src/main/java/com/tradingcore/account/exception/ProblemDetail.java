package com.tradingcore.account.exception;

import java.net.URI;

public class ProblemDetail {
    private URI type;
    private String title;
    private int status;
    private String detail;
    private URI instance;

    public ProblemDetail() {}

    public ProblemDetail(URI type, String title, int status, String detail, URI instance) {
        this.type = type;
        this.title = title;
        this.status = status;
        this.detail = detail;
        this.instance = instance;
    }

    public static ProblemDetail notFound(String detail, String path) {
        return new ProblemDetail(
                URI.create("https://tradingcore.io/errors/not-found"),
                "Not Found",
                404,
                detail,
                URI.create(path)
        );
    }

    public static ProblemDetail badRequest(String detail, String path) {
        return new ProblemDetail(
                URI.create("https://tradingcore.io/errors/bad-request"),
                "Bad Request",
                400,
                detail,
                URI.create(path)
        );
    }

    public static ProblemDetail insufficientFunds(String detail, String path) {
        return new ProblemDetail(
                URI.create("https://tradingcore.io/errors/insufficient-funds"),
                "Insufficient Funds",
                400,
                detail,
                URI.create(path)
        );
    }

    public static ProblemDetail internalError(String detail, String path) {
        return new ProblemDetail(
                URI.create("https://tradingcore.io/errors/internal-error"),
                "Internal Server Error",
                500,
                detail,
                URI.create(path)
        );
    }

    public URI getType() { return type; }
    public void setType(URI type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public int getStatus() { return status; }
    public void setStatus(int status) { this.status = status; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public URI getInstance() { return instance; }
    public void setInstance(URI instance) { this.instance = instance; }
}
