package com.kakum.lodge.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The stay from checkIn to checkOut must be at most {@link #nights()} nights.
 * A violation is reported on the checkOut field.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = MaxStayValidator.class)
public @interface MaxStay {

    int MAX_NIGHTS = 90;

    int nights() default MAX_NIGHTS;

    String message() default "must be at most {nights} nights after checkIn";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
