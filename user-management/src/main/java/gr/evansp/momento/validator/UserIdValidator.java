package gr.evansp.momento.validator;

import static gr.evansp.momento.constant.ValidationConstants.INVALID_USER_ID;

import gr.evansp.momento.annotation.ValidUserId;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.regex.Pattern;

public class UserIdValidator implements ConstraintValidator<ValidUserId, String> {

  private static final Pattern USER_ID_PATTERN =
      Pattern.compile(
          "^[a-zA-Z0-9]{8}-[a-zA-Z0-9]{4}-[a-zA-Z0-9]{4}-[a-zA-Z0-9]{4}-[a-zA-Z0-9]{12}$");

  @Override
  public void initialize(ValidUserId constraintAnnotation) {
    // EMPTY
  }

  @Override
  public boolean isValid(String userId, ConstraintValidatorContext context) {
    // Blank values never match the pattern.
    if (userId == null || !USER_ID_PATTERN.matcher(userId).matches()) {
      addViolation(INVALID_USER_ID, context);
      return false;
    }
    return true;
  }

  /**
   * Adds a validation message, replacing the default one.
   *
   * @param messageCode messageCode
   * @param context context
   */
  private void addViolation(String messageCode, ConstraintValidatorContext context) {
    context.disableDefaultConstraintViolation();
    context.buildConstraintViolationWithTemplate(messageCode).addConstraintViolation();
  }
}
