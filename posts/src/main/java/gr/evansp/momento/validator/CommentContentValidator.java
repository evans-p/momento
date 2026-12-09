package gr.evansp.momento.validator;

import gr.evansp.momento.annotation.ValidCommentContent;
import gr.evansp.momento.constant.ValidationConstants;

/** Validator for {@link ValidCommentContent}. Comments cannot be blank. */
public class CommentContentValidator extends AbstractTextValidator<ValidCommentContent> {

  @Override
  boolean optional() {
    return false;
  }

  @Override
  int maxLength() {
    return ValidationConstants.COMMENT_MAX_LENGTH;
  }

  @Override
  String emptyCode() {
    return ValidationConstants.COMMENT_CANNOT_BE_EMPTY;
  }

  @Override
  String tooLongCode() {
    return ValidationConstants.COMMENT_TOO_LONG;
  }

  @Override
  String invalidCharactersCode() {
    return ValidationConstants.COMMENT_CONTAINS_INVALID_CHARACTERS;
  }
}
