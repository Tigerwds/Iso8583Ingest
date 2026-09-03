package dev.rdac.iso8583.api;

import dev.rdac.iso8583.parser.Iso8583ParseException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
class ApiExceptionHandler {
    @ExceptionHandler(Iso8583ParseException.class)
    ProblemDetail handleParseFailure(Iso8583ParseException e) {
        //RFC 7807
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
