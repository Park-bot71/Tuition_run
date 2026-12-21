package com.tuitionmanagement.app.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Documented
@Constraint(validatedBy = AllowedResponseFileValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface AllowedResponseFile {

    String message() default "Response file must be a PDF, PNG, JPEG, TXT, or DOCX document";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
