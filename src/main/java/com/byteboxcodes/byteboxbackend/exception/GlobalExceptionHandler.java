package com.byteboxcodes.byteboxbackend.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.byteboxcodes.byteboxbackend.dto.ApiResponse;
import com.razorpay.RazorpayException;

import lombok.extern.slf4j.Slf4j;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(UserAlreadyExists.class)
    public ResponseEntity<ApiResponse<String>> handleUserExists(UserAlreadyExists exception) {

        ApiResponse<String> response = ApiResponse.<String>builder()
                .success(false)
                .message(exception.getMessage())
                .data(null)
                .build();
        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler({ IllegalArgumentException.class, IllegalStateException.class })
    public ResponseEntity<ApiResponse<String>> handleBadRequest(RuntimeException exception) {
        ApiResponse<String> response = ApiResponse.<String>builder()
                .success(false)
                .message(exception.getMessage())
                .data(null)
                .build();
        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<ApiResponse<String>> handleSecurityException(SecurityException exception) {
        ApiResponse<String> response = ApiResponse.<String>builder()
                .success(false)
                .message(exception.getMessage())
                .data(null)
                .build();
        return new ResponseEntity<>(response, HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(RazorpayException.class)
    public ResponseEntity<ApiResponse<String>> handleRazorpayException(RazorpayException exception) {
        log.error("Razorpay API error: {}", exception.getMessage());
        ApiResponse<String> response = ApiResponse.<String>builder()
                .success(false)
                .message("Payment gateway error: " + exception.getMessage())
                .data(null)
                .build();
        return new ResponseEntity<>(response, HttpStatus.BAD_GATEWAY);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<String>> handleGenericException(Exception exception) {

        ApiResponse<String> response = ApiResponse.<String>builder()
                .success(false)
                .message(exception.getMessage())
                .data(null)
                .build();
        return new ResponseEntity<>(response, HttpStatus.INTERNAL_SERVER_ERROR);
    }
}
