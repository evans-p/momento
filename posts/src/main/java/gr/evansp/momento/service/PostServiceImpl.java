package gr.evansp.momento.service;

import gr.evansp.momento.bean.Caller;
import gr.evansp.momento.client.UserManagementClient;
import gr.evansp.momento.dto.CommentDto;
import gr.evansp.momento.dto.PostDto;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Implementation of {@link PostService}.
 *
 * <p>The user is resolved here, before any transaction starts. Normally the gateway has already
 * resolved it ({@code X-User-Id}), and no remote call is needed. Otherwise (the gateway couldn't
 * resolve it, or the service is called without the gateway) it is resolved through user-management,
 * still outside any transaction, so the HTTP call doesn't hold a database connection open.
 */
@Slf4j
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
  public PostDto createPost(Caller caller, MultipartFile file, String caption) {
    return PostDto.of(postManagementService.createPost(currentUser(caller), file, caption));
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
  public PostDto like(Caller caller, String postId) {
    return PostDto.of(postManagementService.like(currentUser(caller), postId));
  }

  @Override
  public PostDto unlike(Caller caller, String postId) {
    return PostDto.of(postManagementService.unlike(currentUser(caller), postId));
  }

  @Override
  public List<CommentDto> getComments(String postId, int page, int pageSize) {
    return postManagementService.getComments(postId, page, pageSize).stream()
        .map(CommentDto::of)
        .toList();
  }

  @Override
  public CommentDto comment(Caller caller, String postId, String content) {
    return CommentDto.of(postManagementService.comment(currentUser(caller), postId, content));
  }

  @Override
  public CommentDto likeComment(Caller caller, String postId, String commentId) {
    return CommentDto.of(postManagementService.likeComment(currentUser(caller), postId, commentId));
  }

  @Override
  public CommentDto unlikeComment(Caller caller, String postId, String commentId) {
    return CommentDto.of(
        postManagementService.unlikeComment(currentUser(caller), postId, commentId));
  }

  /**
   * Resolves the logged-in user: the gateway's {@code X-User-Id} when present, otherwise through
   * user-management. Errors from user-management (invalid token, unregistered user) are passed back
   * to the client unchanged.
   */
  private UUID currentUser(Caller caller) {
    if (caller.userId() != null) {
      try {
        return UUID.fromString(caller.userId());
      } catch (IllegalArgumentException e) {
        // Only the gateway sets this header, so a malformed value means a misconfiguration.
        log.warn("Ignoring malformed X-User-Id header; resolving the user through user-management");
      }
    }
    return UUID.fromString(userManagementClient.getLoggedInUser(caller.authorization()).id());
  }
}
