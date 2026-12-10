package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidUserId;
import gr.evansp.momento.constant.ValidationConstants;

/** Validator for {@link ValidUserId}. */
public class UserIdValidator extends AbstractUuidValidator<ValidUserId> {

  @Override
  String messageCode() {
    return ValidationConstants.INVALID_USER_ID;
  }
}
