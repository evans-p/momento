package gr.evansp.momento.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** Unit tests for the equality of the JPA entities. */
class TestModels {

  private static final UUID ID = UUID.fromString("3f2b8c1e-6a4d-4e7b-9c2a-1d5e8f7a9b30");

  private static final UUID OTHER_ID = UUID.fromString("7c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f");

  static Stream<Arguments> entities() {
    return Stream.of(
        Arguments.of(
            "Post",
            (Function<UUID, Object>)
                id -> {
                  Post post = new Post();
                  post.setId(id);
                  return post;
                }),
        Arguments.of(
            "Comment",
            (Function<UUID, Object>)
                id -> {
                  Comment comment = new Comment();
                  comment.setId(id);
                  return comment;
                }),
        Arguments.of(
            "Like",
            (Function<UUID, Object>)
                id -> {
                  Like like = new Like();
                  like.setId(id);
                  return like;
                }),
        Arguments.of(
            "CommentLike",
            (Function<UUID, Object>)
                id -> {
                  CommentLike like = new CommentLike();
                  like.setId(id);
                  return like;
                }));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("entities")
  void testEquals(String name, Function<UUID, Object> factory) {
    Object entity = factory.apply(ID);
    assertEquals(entity, entity);
    assertEquals(entity, factory.apply(ID));
    assertNotEquals(entity, factory.apply(OTHER_ID));
    assertNotEquals(entity, ID);
    // assertNotEquals(null, x) short-circuits without calling equals, so call it directly.
    assertFalse(entity.equals(null));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("entities")
  void testHashCode(String name, Function<UUID, Object> factory) {
    assertEquals(Objects.hashCode(ID), factory.apply(ID).hashCode());
  }
}
