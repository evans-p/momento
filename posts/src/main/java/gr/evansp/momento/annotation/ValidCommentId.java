package gr.evansp.momento.annotation;

import gr.evansp.momento.constant.ValidationConstants;
import gr.evansp.momento.validator.CommentIdValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Validates that a comment id is a UUID. */
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CommentIdValidator.class)
@Documented
public @interface ValidCommentId {
  String message() default ValidationConstants.INVALID_COMMENT_ID;

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
