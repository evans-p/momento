package gr.evansp.momento.annotation;

import gr.evansp.momento.constant.ValidationConstants;
import gr.evansp.momento.validator.FileValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Validates that an uploaded file is present and not empty. Content checks are done by the CDN. */
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = FileValidator.class)
@Documented
public @interface ValidFile {
  String message() default ValidationConstants.EMPTY_FILE;

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
