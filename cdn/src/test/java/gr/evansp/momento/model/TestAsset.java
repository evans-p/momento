package gr.evansp.momento.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link Asset}. */
class TestAsset {

  private static final UUID ID = UUID.fromString("3f2b8c1e-6a4d-4e7b-9c2a-1d5e8f7a9b30");

  /** Test for {@link Asset#equals(Object)}. */
  @Test
  void testEquals_sameId() {
    assertEquals(asset(ID), asset(ID));
  }

  /** Test for {@link Asset#equals(Object)}. */
  @Test
  void testEquals_differentId() {
    assertNotEquals(asset(ID), asset(UUID.randomUUID()));
  }

  /** Test for {@link Asset#equals(Object)}. */
  @Test
  void testEquals_null() {
    // assertNotEquals(null, x) short-circuits without calling equals, so call it directly.
    assertFalse(asset(ID).equals(null));
  }

  /** Test for {@link Asset#equals(Object)}. */
  @Test
  void testEquals_otherType() {
    assertNotEquals(asset(ID), ID);
  }

  /** Test for {@link Asset#hashCode()}. */
  @Test
  void testHashCode() {
    assertEquals(Objects.hashCode(ID), asset(ID).hashCode());
  }

  private static Asset asset(UUID id) {
    Asset asset = new Asset();
    asset.setId(id);
    return asset;
  }
}
