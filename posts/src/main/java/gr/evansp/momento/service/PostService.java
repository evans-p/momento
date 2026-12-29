package gr.evansp.momento.service;

import gr.evansp.momento.bean.Caller;
import gr.evansp.momento.dto.CommentDto;
import gr.evansp.momento.dto.PostDto;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * Entry point used by the controller. Resolves the logged-in user (from the gateway's {@code
 * X-User-Id}, or through the user-management service), delegates to {@link PostManagementService}
 * and maps entities to DTOs.
 */
public interface PostService {

  PostDto createPost(Caller caller, MultipartFile file, String caption);

  PostDto getPost(String postId);

  List<PostDto> getUserPosts(String userId, int page, int pageSize);

  PostDto like(Caller caller, String postId);

  PostDto unlike(Caller caller, String postId);

  List<CommentDto> getComments(String postId, int page, int pageSize);

  CommentDto comment(Caller caller, String postId, String content);

  CommentDto likeComment(Caller caller, String postId, String commentId);

  CommentDto unlikeComment(Caller caller, String postId, String commentId);
}
