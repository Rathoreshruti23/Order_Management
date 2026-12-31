package com.shrunity.Itfirm.exception;


import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.HashMap;
import java.util.Map;

@ControllerAdvice
public class GlobalExceptionHandler { //makes this class a global error handler.
    //    It listens to all exceptions thrown by any controller in your app.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    //MethodArgumentNotValidException → thrown automatically when validation fails
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>(); // create map to store the error pairs : {
        // "productName"(String): "Product name cannot be blank"(String),
        //       "price": "Price must be positive"

        ex.getBindingResult().getFieldErrors().forEach(e -> errors.put(e.getField(), e.getDefaultMessage()));
        return new ResponseEntity<>(errors, HttpStatus.BAD_REQUEST);
//        @NotBlank, @NotNull → these are the rules
//✔️ Spring checks these rules
//✔️ If a rule is broken → it creates FieldErrors
//✔️ getFieldErrors() returns all of them
//✔️ Your exception class only reads these errors and sends them back to the client
// ex object of MethodArgumentNotValidException ,
//        gives a list of all field validation errors.
//.forEach(...) loops through each invalid field.
//                For every error:
//        e.getField() → gives the field name (e.g., productName)
//        e.getDefaultMessage() → gives the validation message (e.g., “cannot be blank”)
//        These are stored in the errors map.
    }

    @ExceptionHandler({ProductNotFoundException.class, OrderNotFoundException.class})
    public ResponseEntity<Map<String, String>> handleNotFound(RuntimeException ex) {
        Map<String, String> error = new HashMap<>();
        error.put("error", ex.getMessage());
        return new ResponseEntity<>(error, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler({InvalidOrderException.class, InvalidProductException.class, InvalidPasswordResetException.class,
            InvalidImageException.class, InvalidEmailConfirmationException.class, GoogleSignInException.class,
            InvalidNewsletterException.class, InvalidReviewException.class, InvalidCouponException.class})
    public ResponseEntity<Map<String, String>> handleInvalidRequest(RuntimeException ex) {
        Map<String, String> error = new HashMap<>();
        error.put("error", ex.getMessage());
        return new ResponseEntity<>(error, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(PaymentServiceException.class)
    public ResponseEntity<Map<String, String>> handlePaymentService(PaymentServiceException ex) {
        LoggerFactory.getLogger(GlobalExceptionHandler.class).error("Razorpay call failed", ex);
        return new ResponseEntity<>(Map.of("error", "We couldn't reach the payment service. Please try again in a minute."),
                HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(StylistUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleStylistUnavailable(StylistUnavailableException ex) {
        LoggerFactory.getLogger(GlobalExceptionHandler.class).warn("Luna's AI didn't answer: {}{}", ex.getMessage(),
                ex.getCause() == null ? "" : " (" + ex.getCause().getMessage() + ")");
        return new ResponseEntity<>(Map.of("error", "Luna's AI isn't available right now."), HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(EmailsOffException.class)
    public ResponseEntity<Map<String, String>> handleEmailsOff(EmailsOffException ex) {
        return new ResponseEntity<>(Map.of("error", ex.getMessage()), HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(GoogleUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleGoogleUnavailable(GoogleUnavailableException ex) {
        LoggerFactory.getLogger(GlobalExceptionHandler.class).error("Google sign-in failed", ex);
        return new ResponseEntity<>(Map.of("error", "Google sign-in isn't available right now. Please use your email instead."),
                HttpStatus.SERVICE_UNAVAILABLE);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> handleTooLarge(MaxUploadSizeExceededException ex) {
        return new ResponseEntity<>(Map.of("error", "That photo is too large. Use one of at most 5 MB."),
                HttpStatus.PAYLOAD_TOO_LARGE);
    }

    @ExceptionHandler(InvalidPriceException.class)
    public ResponseEntity<Map<String, String>> handleInvalidPrice(InvalidPriceException ex) {
        Map<String, String> error = new HashMap<>();
        error.put("error", ex.getMessage());
        return new ResponseEntity<>(error, HttpStatus.BAD_REQUEST);
    }
}



