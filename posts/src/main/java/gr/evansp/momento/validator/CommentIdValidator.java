package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidCommentId;
import gr.evansp.momento.constant.ValidationConstants;

/** Validator for {@link ValidCommentId}. */
public class CommentIdValidator extends AbstractUuidValidator<ValidCommentId> {

  @Override
  String messageCode() {
    return ValidationConstants.INVALID_COMMENT_ID;
  }
}
