
package com.pashe.app.ambulance.booking.controller;

import com.pashe.app.ambulance.booking.service.BookingException;
import com.pashe.app.ambulance.fare.FareDtos.FareResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(
        assignableTypes = AmbulanceBookingController.class
)
public class BookingExceptionHandler {

    @ExceptionHandler(BookingException.class)
    public ResponseEntity<BookingErrorResponse> handleBookingException(
            BookingException exception
    ) {

        HttpStatus status = switch (exception.getKind()) {

            case NOT_FOUND -> HttpStatus.NOT_FOUND;

            case FORBIDDEN -> HttpStatus.FORBIDDEN;

            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;

            case CONFLICT, FARE_CHANGED ->
                    HttpStatus.CONFLICT;
        };

        BookingErrorResponse response =
                new BookingErrorResponse(
                        exception.getKind().name(),
                        exception.getMessage(),
                        exception.getCurrentFare()
                );

        return ResponseEntity.status(status)
                .body(response);
    }

    public record BookingErrorResponse(
            String code,
            String message,
            FareResponse currentFare
    ) {
    }
}
