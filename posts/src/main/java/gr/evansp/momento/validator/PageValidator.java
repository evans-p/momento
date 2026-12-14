package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidPage;
import gr.evansp.momento.constant.ValidationConstants;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/** Validator for {@link ValidPage}. */
public class PageValidator implements ConstraintValidator<ValidPage, Integer> {

  @Override
  public boolean isValid(Integer page, ConstraintValidatorContext context) {
    if (page == null || page < 0) {
      ValidatorUtils.addViolation(ValidationConstants.INVALID_PAGE, context);
      return false;
    }
    return true;
  }
}
