package gr.evansp.momento.constant;

/**
 * Message templates of validation errors, resolved from {@code ValidationMessages_*.properties}.
 */
public final class ValidationConstants {
  public static final String INVALID_POST_ID = "{invalid.post.id}";
  public static final String INVALID_COMMENT_ID = "{invalid.comment.id}";
  public static final String INVALID_USER_ID = "{invalid.user.id}";
  public static final String INVALID_PAGE = "{invalid.page}";
  public static final String INVALID_PAGING = "{invalid.paging}";
  public static final String EMPTY_FILE = "{empty.file}";
  public static final String INVALID_CAPTION = "{invalid.caption}";
  public static final String CAPTION_TOO_LONG = "{caption.too.long}";
  public static final String CAPTION_CONTAINS_INVALID_CHARACTERS =
      "{caption.contains.invalid.characters}";
  public static final String INVALID_COMMENT = "{invalid.comment}";
  public static final String COMMENT_CANNOT_BE_EMPTY = "{comment.cannot.be.empty}";
  public static final String COMMENT_TOO_LONG = "{comment.too.long}";
  public static final String COMMENT_CONTAINS_INVALID_CHARACTERS =
      "{comment.contains.invalid.characters}";

  /** Maximum caption length, matching {@code POST.CAPTION VARCHAR(2048)}. */
  public static final int CAPTION_MAX_LENGTH = 2048;

  /** Maximum comment length, matching {@code COMMENT.CONTENT VARCHAR(1024)}. */
  public static final int COMMENT_MAX_LENGTH = 1024;

  /** Maximum page size. */
  public static final int MAX_PAGE_SIZE = 30;

  private ValidationConstants() {
    // EMPTY
  }
}
