package gr.evansp.momento.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unit tests for the equality of the JPA entities. */
class TestModels {

  private static final UUID ID = UUID.fromString("3f2b8c1e-6a4d-4e7b-9c2a-1d5e8f7a9b30");

  @Test
  void testUserProfile_equals() {
    assertEquals(profile(ID), profile(ID));
    assertNotEquals(profile(ID), profile(UUID.randomUUID()));
    assertNotEquals(profile(ID), ID);
    // assertNotEquals(null, x) short-circuits without calling equals, so call it directly.
    assertFalse(profile(ID).equals(null));
  }

  @Test
  void testUserProfile_hashCode() {
    assertEquals(Objects.hashCode(ID), profile(ID).hashCode());
  }

  @Test
  void testUserFollow_equals() {
    assertEquals(follow(ID), follow(ID));
    assertNotEquals(follow(ID), follow(UUID.randomUUID()));
    assertNotEquals(follow(ID), ID);
    assertFalse(follow(ID).equals(null));
  }

  @Test
  void testUserFollow_hashCode() {
    assertEquals(Objects.hashCode(ID), follow(ID).hashCode());
  }

  private static UserProfile profile(UUID id) {
    UserProfile profile = new UserProfile();
    profile.setId(id);
    return profile;
  }

  private static UserFollow follow(UUID id) {
    UserFollow follow = new UserFollow();
    follow.setId(id);
    return follow;
  }
}
