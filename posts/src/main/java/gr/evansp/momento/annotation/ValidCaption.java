package gr.evansp.momento.annotation;

import gr.evansp.momento.constant.ValidationConstants;
import gr.evansp.momento.validator.CaptionValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Validates an optional post caption. */
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CaptionValidator.class)
@Documented
public @interface ValidCaption {
  String message() default ValidationConstants.INVALID_CAPTION;

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
