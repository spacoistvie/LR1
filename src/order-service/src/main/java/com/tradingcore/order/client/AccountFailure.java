package com.tradingcore.order.client;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

public class AccountFailure extends RuntimeException {
    private final ProblemDetail problem;

    public AccountFailure(ProblemDetail problem, Throwable cause) {
        super(problem.getDetail(), cause);
        this.problem = problem;
    }

    public ProblemDetail problem() {
        return problem;
    }

    public static AccountFailure unavailable(HttpStatus status, String detail, Throwable cause) {
        return new AccountFailure(ProblemDetail.forStatusAndDetail(status, detail), cause);
    }
}
