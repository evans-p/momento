package gr.evansp.momento.annotation;

import gr.evansp.momento.constant.ValidationConstants;
import gr.evansp.momento.validator.PageValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Validates that a page number is not negative. */
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PageValidator.class)
@Documented
public @interface ValidPage {
  String message() default ValidationConstants.INVALID_PAGE;

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
