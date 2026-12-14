package gr.evansp.momento.validator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gr.evansp.momento.AbstractUnitTest;
import gr.evansp.momento.annotation.ValidCaption;
import gr.evansp.momento.annotation.ValidCommentContent;
import gr.evansp.momento.annotation.ValidCommentId;
import gr.evansp.momento.annotation.ValidFile;
import gr.evansp.momento.annotation.ValidPage;
import gr.evansp.momento.annotation.ValidPaging;
import gr.evansp.momento.annotation.ValidPostId;
import gr.evansp.momento.annotation.ValidUserId;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/** Unit tests for the validators of the Posts service. */
class TestValidators extends AbstractUnitTest {

  private static ValidatorFactory factory;
  private static Validator validator;

  /** Holder of annotated properties, validated with {@link Validator#validateValue}. */
  @SuppressWarnings("unused")
  static class Holder {
    @ValidPostId String postId;
    @ValidCommentId String commentId;
    @ValidUserId String userId;
    @ValidPage Integer page;
    @ValidPaging Integer size;
    @ValidCaption String caption;
    @ValidCommentContent String content;
    @ValidFile MultipartFile file;
  }

  @BeforeAll
  static void setup() {
    factory = Validation.buildDefaultValidatorFactory();
    validator = factory.getValidator();
  }

  @AfterAll
  static void tearDown() {
    factory.close();
  }

  private static Set<String> violations(String property, Object value) {
    return validator.validateValue(Holder.class, property, value).stream()
        .map(ConstraintViolation::getMessage)
        .collect(Collectors.toSet());
  }

  private static void assertViolation(String property, Object value, String key) {
    assertEquals(Set.of(VALIDATION_MESSAGES.getString(key)), violations(property, value));
  }

  private static void assertValid(String property, Object value) {
    assertTrue(violations(property, value).isEmpty());
  }

  @Test
  void testIds_valid() {
    assertValid("postId", "3f1c2d4e-5a6b-4c7d-8e9f-0a1b2c3d4e5f");
    assertValid("commentId", "3F1C2D4E-5A6B-4C7D-8E9F-0A1B2C3D4E5F");
    assertValid("userId", USER_ID.toString());
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        " ",
        "abc",
        "3f1c2d4e-5a6b-4c7d-8e9f-0a1b2c3d4e5",
        "zzzzzzzz-5a6b-4c7d-8e9f-0a1b2c3d4e5f"
      })
  void testIds_invalid(String id) {
    assertViolation("postId", id, "invalid.post.id");
    assertViolation("commentId", id, "invalid.comment.id");
    assertViolation("userId", id, "invalid.user.id");
  }

  @Test
  void testPage() {
    assertValid("page", 0);
    assertValid("page", 100);
    assertViolation("page", -1, "invalid.page");
    assertViolation("page", null, "invalid.page");
  }

  @Test
  void testPaging() {
    assertValid("size", 1);
    assertValid("size", 30);
    assertViolation("size", 0, "invalid.paging");
    assertViolation("size", 31, "invalid.paging");
    assertViolation("size", null, "invalid.paging");
  }

  @Test
  void testFile() {
    assertValid("file", new MockMultipartFile("file", "a.png", "image/png", new byte[] {1, 2}));
    assertViolation("file", null, "empty.file");
    assertViolation("file", new MockMultipartFile("file", new byte[0]), "empty.file");
  }

  @Test
  void testCaption_valid() {
    assertValid("caption", null);
    assertValid("caption", "");
    assertValid("caption", "   ");
    assertValid("caption", "Sunset & friends, it's \"great\"!\nSecond line\twith tab");
    assertValid("caption", "Windows\r\nline break");
    assertValid("caption", "Ηλιοβασίλεμα 🌅");
    assertValid("caption", "a".repeat(2048));
  }

  @Test
  void testCaption_invalid() {
    assertViolation("caption", "a".repeat(2049), "caption.too.long");
    assertViolation("caption", "<script>alert(1)</script>", "caption.contains.invalid.characters");
    assertViolation("caption", "bell\u0007", "caption.contains.invalid.characters");
    assertViolation("caption", "a < b", "caption.contains.invalid.characters");
    assertViolation("caption", "a > b", "caption.contains.invalid.characters");
    assertEquals(
        Set.of(
            VALIDATION_MESSAGES.getString("caption.too.long"),
            VALIDATION_MESSAGES.getString("caption.contains.invalid.characters")),
        violations("caption", "<".repeat(2049)));
  }

  @Test
  void testCaption_emptyCode() {
    // Captions are optional, so the validator never reports this code itself.
    assertEquals("{invalid.caption}", new CaptionValidator().emptyCode());
  }

  @Test
  void testCommentContent() {
    assertValid("content", "Great photo!");
    assertValid("content", "a".repeat(1024));
    assertViolation("content", null, "comment.cannot.be.empty");
    assertViolation("content", " ", "comment.cannot.be.empty");
    assertViolation("content", "a".repeat(1025), "comment.too.long");
    assertViolation("content", "<b>hi</b>", "comment.contains.invalid.characters");
  }
}
