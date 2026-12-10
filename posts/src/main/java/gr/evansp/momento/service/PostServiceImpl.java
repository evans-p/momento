package gr.evansp.momento.service;

import gr.evansp.momento.client.UserManagementClient;
import gr.evansp.momento.dto.CommentDto;
import gr.evansp.momento.dto.PostDto;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Implementation of {@link PostService}.
 *
 * <p>The user is resolved here, before any transaction starts, so the HTTP call to user-management
 * doesn't hold a database connection open.
 */
@Service
public class PostServiceImpl implements PostService {

  private final PostManagementService postManagementService;
  private final UserManagementClient userManagementClient;

  public PostServiceImpl(
      PostManagementService postManagementService, UserManagementClient userManagementClient) {
    this.postManagementService = postManagementService;
    this.userManagementClient = userManagementClient;
  }

  @Override
  public PostDto createPost(String authorization, MultipartFile file, String caption) {
    return PostDto.of(postManagementService.createPost(currentUser(authorization), file, caption));
  }

  @Override
  public PostDto getPost(String postId) {
    return PostDto.of(postManagementService.getPost(postId));
  }

  @Override
  public List<PostDto> getUserPosts(String userId, int page, int pageSize) {
    return postManagementService.getUserPosts(userId, page, pageSize).stream()
        .map(PostDto::of)
        .toList();
  }

  @Override
  public PostDto like(String authorization, String postId) {
    return PostDto.of(postManagementService.like(currentUser(authorization), postId));
  }

  @Override
  public PostDto unlike(String authorization, String postId) {
    return PostDto.of(postManagementService.unlike(currentUser(authorization), postId));
  }

  @Override
  public List<CommentDto> getComments(String postId, int page, int pageSize) {
    return postManagementService.getComments(postId, page, pageSize).stream()
        .map(CommentDto::of)
        .toList();
  }

  @Override
  public CommentDto comment(String authorization, String postId, String content) {
    return CommentDto.of(
        postManagementService.comment(currentUser(authorization), postId, content));
  }

  @Override
  public CommentDto likeComment(String authorization, String postId, String commentId) {
    return CommentDto.of(
        postManagementService.likeComment(currentUser(authorization), postId, commentId));
  }

  @Override
  public CommentDto unlikeComment(String authorization, String postId, String commentId) {
    return CommentDto.of(
        postManagementService.unlikeComment(currentUser(authorization), postId, commentId));
  }

  /**
   * Resolves the logged-in user. Errors from user-management (invalid token, unregistered user) are
   * passed back to the client unchanged.
   */
  private UUID currentUser(String authorization) {
    return UUID.fromString(userManagementClient.getLoggedInUser(authorization).id());
  }
}
