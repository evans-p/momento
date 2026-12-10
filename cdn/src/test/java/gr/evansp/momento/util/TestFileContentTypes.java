package gr.evansp.momento.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Unit tests for {@link FileContentTypes}. */
class TestFileContentTypes {

  /** Test for {@link FileContentTypes#getContentType(String)}. */
  @ParameterizedTest
  @CsvSource({
    "a.png, image/png",
    "a.PNG, image/png",
    "a.jpg, image/jpeg",
    "a.jpeg, image/jpeg",
    "a.JPG, image/jpeg",
    "a.JPEG, image/jpeg",
    "10283bb6-8664-474d-9240-2036b59b4ece-f1e8af53.jpg, image/jpeg"
  })
  void testGetContentType_mapsExtension(String fileName, String expected) {
    assertEquals(expected, FileContentTypes.getContentType(fileName));
  }

  /** Test for {@link FileContentTypes#getContentType(String)}. */
  @Test
  void testGetContentType_unknownExtensionDefaultsToPng() {
    assertEquals("image/png", FileContentTypes.getContentType("a.gif"));
  }

  /** Test for {@link FileContentTypes#getContentTypeAsString(byte[])}. */
  @Test
  void testGetContentTypeAsString_jpeg() {
    assertEquals("image/jpeg", FileContentTypes.getContentTypeAsString(hex("FFD8FFE000")));
  }

  /** Test for {@link FileContentTypes#getContentTypeAsString(byte[])}. */
  @Test
  void testGetContentTypeAsString_png() {
    assertEquals("image/png", FileContentTypes.getContentTypeAsString(hex("89504E470D")));
  }

  /**
   * Test for {@link FileContentTypes#getContentTypeAsString(byte[])}. Data of up to 4 bytes is too
   * short to be inspected, even if it starts with a known magic number.
   */
  @ParameterizedTest
  @ValueSource(strings = {"", "FF", "FFD8FF", "FFD8FFE0", "89504E47"})
  void testGetContentTypeAsString_tooShort(String data) {
    assertNull(FileContentTypes.getContentTypeAsString(hex(data)));
  }

  /**
   * Test for {@link FileContentTypes#getContentTypeAsString(byte[])}. Every byte of the magic
   * number has to match.
   */
  @ParameterizedTest
  @ValueSource(
      strings = {
        "00D8FFE000",
        "FF00FFE000",
        "FFD800E000",
        "00504E470D",
        "89004E470D",
        "8950004700",
        "89504E000D"
      })
  void testGetContentTypeAsString_unknownMagicNumber(String data) {
    assertNull(FileContentTypes.getContentTypeAsString(hex(data)));
  }

  private static byte[] hex(String data) {
    return HexFormat.of().parseHex(data);
  }
}
