package gr.evansp.momento.validator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gr.evansp.momento.AbstractUnitTest;
import gr.evansp.momento.annotation.ValidFile;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.Setter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

/** Unit tests for {@link FileValidator}. */
class TestFileValidator extends AbstractUnitTest {

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_nullFile() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      FileWrapper wrapper = new FileWrapper(null);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("empty.file"), violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_emptyFile() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "test.jpg", "image/jpeg", (byte[]) null);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("empty.file"), violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_originalNameNull() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", null, "image/jpeg", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("faulty.file.name"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_originalNameEmpty() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "", "image/jpeg", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("faulty.file.name"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_originalNameBlank() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "   ", "image/jpeg", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("faulty.file.name"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_originalNameNoDot() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "Yosuke", "image/jpeg", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("faulty.file.name"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_originalNameNoSuffix() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "Yosuke.", "image/jpeg", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("faulty.file.name"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_nullContentType() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "Yosuke.jpg", null, JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("invalid.content.type"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_emptyContentType() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "Yosuke.jpg", "", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("invalid.content.type"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_faultyContentType() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file =
          new MockMultipartFile("file", "Yosuke.jpg", "multipart/mixed", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("invalid.content.type"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_mismatchBetweenFileExtensionAndContentType() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "Yosuke.jpg", "image/png", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());

      assertEquals(
          VALIDATION_MESSAGES.getString("type.mismatch"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_ok() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "Yosuke.jpg", "image/jpeg", JPG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertTrue(violations.isEmpty());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_faultyFileContentType() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "Yosuke.jpg", "image/jpeg", PNG_IMAGE);

      FileWrapper wrapper = new FileWrapper(file);

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(wrapper);

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString("invalid.file.content"),
          violations.iterator().next().getMessage());
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_fileSmallerThanMinimumSize() {
    MultipartFile file =
        new MockMultipartFile("file", "Yosuke.png", "image/png", new byte[] {1, 2, 3});

    assertSingleViolation(file, "empty.file");
  }

  /**
   * Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. A file of
   * exactly the minimum size passes the size check and is rejected for its content instead.
   */
  @Test
  public void testIsValid_fileOfMinimumSize() {
    MultipartFile file =
        new MockMultipartFile(
            "file", "Yosuke.png", "image/png", new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47});

    assertSingleViolation(file, "invalid.file.content");
  }

  /**
   * Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. The magic
   * number matches the content type, but the content is not a readable image.
   */
  @Test
  public void testIsValid_matchingMagicNumberButUnreadableImage() {
    MultipartFile file =
        new MockMultipartFile(
            "file",
            "Yosuke.png",
            "image/png",
            new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0, 0, 0, 0});

    assertSingleViolation(file, "invalid.file.content");
  }

  /**
   * Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. A full PNG
   * signature followed by garbage makes the image reader fail with an exception.
   */
  @Test
  public void testIsValid_corruptImage() {
    MultipartFile file =
        new MockMultipartFile(
            "file",
            "Yosuke.png",
            "image/png",
            new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0});

    assertSingleViolation(file, "invalid.file.content");
  }

  /**
   * Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. {@link
   * MockMultipartFile} turns a null original file name into "", so a mock is needed here.
   */
  @Test
  public void testIsValid_nullOriginalFileName() {
    MultipartFile file = mock(MultipartFile.class);
    when(file.getSize()).thenReturn(100L);
    when(file.getOriginalFilename()).thenReturn(null);
    when(file.getContentType()).thenReturn("image/png");

    assertSingleViolation(file, "faulty.file.name");
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_contentCannotBeRead() throws IOException {
    MultipartFile file = mock(MultipartFile.class);
    when(file.getSize()).thenReturn(100L);
    when(file.getOriginalFilename()).thenReturn("Yosuke.png");
    when(file.getContentType()).thenReturn("image/png");
    when(file.getBytes()).thenThrow(new IOException("boom"));

    assertSingleViolation(file, "invalid.file.content");
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_faultyNameAndContentType() {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      MultipartFile file = new MockMultipartFile("file", "Yosuke", "text/plain", JPG_IMAGE);

      Set<String> messages =
          validator.validate(new FileWrapper(file)).stream()
              .map(ConstraintViolation::getMessage)
              .collect(Collectors.toSet());

      assertEquals(
          Set.of(
              VALIDATION_MESSAGES.getString("faulty.file.name"),
              VALIDATION_MESSAGES.getString("invalid.content.type")),
          messages);
    }
  }

  /** Test for {@link FileValidator#isValid(MultipartFile, ConstraintValidatorContext)}. */
  @Test
  public void testIsValid_okPng() {
    MultipartFile file = new MockMultipartFile("file", "Yosuke.png", "image/png", PNG_IMAGE);

    assertTrue(new FileValidator().isValid(file, null));
  }

  /**
   * Validates the file and asserts exactly one violation with the given message.
   *
   * @param file file
   * @param messageKey key of the expected message
   */
  private static void assertSingleViolation(MultipartFile file, String messageKey) {
    try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
      Validator validator = factory.getValidator();

      Set<ConstraintViolation<FileWrapper>> violations = validator.validate(new FileWrapper(file));

      assertEquals(1, violations.size());
      assertEquals(
          VALIDATION_MESSAGES.getString(messageKey), violations.iterator().next().getMessage());
    }
  }

  @Setter
  @Getter
  private static class FileWrapper {

    @ValidFile private MultipartFile file;

    public FileWrapper(MultipartFile file) {
      this.file = file;
    }
  }
}
