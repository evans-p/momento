package gr.evansp.momento.annotation;

import gr.evansp.momento.constant.ValidationConstants;
import gr.evansp.momento.validator.PostIdValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Validates that a post id is a UUID. */
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = PostIdValidator.class)
@Documented
public @interface ValidPostId {
  String message() default ValidationConstants.INVALID_POST_ID;

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
