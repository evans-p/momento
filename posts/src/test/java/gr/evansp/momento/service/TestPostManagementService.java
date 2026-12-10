package gr.evansp.momento.service;

import static gr.evansp.momento.constant.ExceptionConstants.COMMENT_NOT_FOUND;
import static gr.evansp.momento.constant.ExceptionConstants.POST_NOT_FOUND;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gr.evansp.momento.AbstractIntegrationTest;
import gr.evansp.momento.exception.RemoteServiceException;
import gr.evansp.momento.exception.ResourceNotFoundException;
import gr.evansp.momento.model.Comment;
import gr.evansp.momento.model.Post;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;

/** Integration tests for {@link PostManagementService}. */
@SpringBootTest
class TestPostManagementService extends AbstractIntegrationTest {

  private static final String UNKNOWN_ID = "99999999-9999-9999-9999-999999999999";

  @Autowired PostManagementService service;

  private final MockMultipartFile file =
      new MockMultipartFile("file", "photo.png", "image/png", new byte[] {1, 2, 3, 4, 5});

  private Post createPost() {
    return service.createPost(USER_ID, file, "caption");
  }

  private static String violationMessage(ConstraintViolationException e) {
    return e.getConstraintViolations().iterator().next().getMessage();
  }

  @Test
  void testCreatePost_ok() {
    Post post = createPost();

    assertNotNull(post.getId());
    assertEquals(USER_ID, post.getOwnerId());
    assertEquals("/cdn/v1/assets/" + ASSET_FILE_NAME, post.getImageUrl());
    assertEquals("caption", post.getCaption());
    assertEquals(0L, post.getLikesCount());
    assertEquals(0L, post.getCommentsCount());
    assertEquals(1, postRepository.count());
  }

  @Test
  void testCreatePost_blankCaptionIsStoredAsNull() {
    assertNull(service.createPost(USER_ID, file, "  ").getCaption());
  }

  @Test
  void testCreatePost_emptyFile_doesNotCallCdn() {
    MockMultipartFile empty = new MockMultipartFile("file", new byte[0]);
    ConstraintViolationException e =
        assertThrows(
            ConstraintViolationException.class, () -> service.createPost(USER_ID, empty, null));
    assertEquals(VALIDATION_MESSAGES.getString("empty.file"), violationMessage(e));
    verify(cdnClient, never()).upload(any());
  }

  @Test
  void testCreatePost_invalidCaption_doesNotCallCdn() {
    assertThrows(
        ConstraintViolationException.class, () -> service.createPost(USER_ID, file, "<b>x</b>"));
    verify(cdnClient, never()).upload(any());
  }

  @Test
  void testCreatePost_cdnRejectsFile_noPostCreated() {
    when(cdnClient.upload(any()))
        .thenThrow(new RemoteServiceException(422, Map.of("invalid.file.content", "Invalid.")));
    assertThrows(RemoteServiceException.class, this::createPost);
    assertEquals(0, postRepository.count());
  }

  @Test
  void testGetPost() {
    Post post = createPost();
    assertEquals(post.getId(), service.getPost(post.getId().toString()).getId());
  }

  @Test
  void testGetPost_notFound() {
    ResourceNotFoundException e =
        assertThrows(ResourceNotFoundException.class, () -> service.getPost(UNKNOWN_ID));
    assertEquals(POST_NOT_FOUND, e.getMessage());
  }

  @Test
  void testGetPost_invalidId() {
    ConstraintViolationException e =
        assertThrows(ConstraintViolationException.class, () -> service.getPost("abc"));
    assertEquals(VALIDATION_MESSAGES.getString("invalid.post.id"), violationMessage(e));
  }

  @Test
  void testGetUserPosts_newestFirstAndPaged() {
    Post first = createPost();
    Post second = createPost();
    Post third = createPost();
    service.createPost(OTHER_USER_ID, file, null);

    List<Post> page0 = service.getUserPosts(USER_ID.toString(), 0, 2);
    List<Post> page1 = service.getUserPosts(USER_ID.toString(), 1, 2);

    assertEquals(List.of(third.getId(), second.getId()), page0.stream().map(Post::getId).toList());
    assertEquals(List.of(first.getId()), page1.stream().map(Post::getId).toList());
  }

  @Test
  void testGetUserPosts_invalidPaging() {
    assertThrows(
        ConstraintViolationException.class, () -> service.getUserPosts(USER_ID.toString(), -1, 10));
    assertThrows(
        ConstraintViolationException.class, () -> service.getUserPosts(USER_ID.toString(), 0, 31));
  }

  @Test
  void testLike_isIdempotent() {
    String postId = createPost().getId().toString();

    assertEquals(1L, service.like(USER_ID, postId).getLikesCount());
    assertEquals(1L, service.like(USER_ID, postId).getLikesCount());
    assertEquals(2L, service.like(OTHER_USER_ID, postId).getLikesCount());
    assertEquals(2, likeRepository.count());
  }

  @Test
  void testUnlike_isIdempotent() {
    String postId = createPost().getId().toString();
    service.like(USER_ID, postId);

    assertEquals(0L, service.unlike(USER_ID, postId).getLikesCount());
    assertEquals(0L, service.unlike(USER_ID, postId).getLikesCount());
    assertEquals(0, likeRepository.count());
  }

  @Test
  void testLike_postNotFound() {
    assertThrows(ResourceNotFoundException.class, () -> service.like(USER_ID, UNKNOWN_ID));
  }

  @Test
  void testComment_ok() {
    String postId = createPost().getId().toString();

    Comment comment = service.comment(OTHER_USER_ID, postId, "Great photo!");

    assertNotNull(comment.getId());
    assertEquals(OTHER_USER_ID, comment.getUserId());
    assertEquals("Great photo!", comment.getContent());
    assertEquals(1L, service.getPost(postId).getCommentsCount());
  }

  @Test
  void testComment_invalidContent() {
    String postId = createPost().getId().toString();
    ConstraintViolationException e =
        assertThrows(
            ConstraintViolationException.class, () -> service.comment(USER_ID, postId, ""));
    assertEquals(VALIDATION_MESSAGES.getString("comment.cannot.be.empty"), violationMessage(e));
  }

  @Test
  void testGetComments_oldestFirst() {
    String postId = createPost().getId().toString();
    Comment first = service.comment(USER_ID, postId, "first");
    Comment second = service.comment(OTHER_USER_ID, postId, "second");

    assertEquals(
        List.of(first.getId(), second.getId()),
        service.getComments(postId, 0, 10).stream().map(Comment::getId).toList());
  }

  @Test
  void testLikeAndUnlikeComment() {
    String postId = createPost().getId().toString();
    String commentId = service.comment(USER_ID, postId, "hello").getId().toString();

    assertEquals(1L, service.likeComment(USER_ID, postId, commentId).getLikesCount());
    assertEquals(1L, service.likeComment(USER_ID, postId, commentId).getLikesCount());
    assertEquals(2L, service.likeComment(OTHER_USER_ID, postId, commentId).getLikesCount());
    assertEquals(1L, service.unlikeComment(USER_ID, postId, commentId).getLikesCount());
    assertEquals(1L, service.unlikeComment(USER_ID, postId, commentId).getLikesCount());
  }

  @Test
  void testLikeComment_commentOfAnotherPost() {
    String postId = createPost().getId().toString();
    String otherPostId = createPost().getId().toString();
    String commentId = service.comment(USER_ID, otherPostId, "hello").getId().toString();

    ResourceNotFoundException e =
        assertThrows(
            ResourceNotFoundException.class, () -> service.likeComment(USER_ID, postId, commentId));
    assertEquals(COMMENT_NOT_FOUND, e.getMessage());
  }

  @Test
  void testLikeComment_unknownComment() {
    String postId = createPost().getId().toString();
    assertThrows(
        ResourceNotFoundException.class,
        () -> service.likeComment(USER_ID, postId, UUID.randomUUID().toString()));
  }
}
