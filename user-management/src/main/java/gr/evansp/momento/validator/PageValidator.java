package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidPage;
import gr.evansp.momento.constant.ValidationConstants;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class PageValidator implements ConstraintValidator<ValidPage, Integer> {
  @Override
  public void initialize(ValidPage constraintAnnotation) {
    // EMPTY
  }

  @Override
  public boolean isValid(Integer page, ConstraintValidatorContext context) {
    if (page == null || page < 0) {
      addViolation(ValidationConstants.INVALID_PAGE, context);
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
