package com.kancrew.common.exception;

import com.kancrew.common.FieldErrorDetail;
import org.springframework.http.HttpStatus;

import java.util.List;

public class ConflictException extends ApiException {

    public ConflictException(String message) {
        super(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    public ConflictException(String code, String message) {
        super(HttpStatus.CONFLICT, code, message);
    }

    public ConflictException(String code, String message, List<FieldErrorDetail> fieldErrors) {
        super(HttpStatus.CONFLICT, code, message, fieldErrors);
    }
}
