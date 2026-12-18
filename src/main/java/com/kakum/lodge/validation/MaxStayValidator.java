package com.kakum.lodge.validation;

import com.kakum.lodge.dto.CabinBookingRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.time.temporal.ChronoUnit;

public class MaxStayValidator implements ConstraintValidator<MaxStay, CabinBookingRequest> {

    private int maxNights;

    @Override
    public void initialize(MaxStay annotation) {
        this.maxNights = annotation.nights();
    }

    @Override
    public boolean isValid(CabinBookingRequest request, ConstraintValidatorContext context) {
        if (request == null || request.checkIn() == null || request.checkOut() == null) {
            return true;    // @NotNull reports missing dates
        }
        if (ChronoUnit.DAYS.between(request.checkIn(), request.checkOut()) <= maxNights) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("checkOut")
                .addConstraintViolation();
        return false;
    }
}
