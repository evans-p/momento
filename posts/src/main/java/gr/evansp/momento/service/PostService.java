package gr.evansp.momento.service;

import gr.evansp.momento.dto.CommentDto;
import gr.evansp.momento.dto.PostDto;
import java.util.List;
import org.springframework.web.multipart.MultipartFile;

/**
 * Entry point used by the controller. Resolves the logged-in user through the user-management
 * service, delegates to {@link PostManagementService} and maps entities to DTOs.
 */
public interface PostService {

  PostDto createPost(String authorization, MultipartFile file, String caption);

  PostDto getPost(String postId);

  List<PostDto> getUserPosts(String userId, int page, int pageSize);

  PostDto like(String authorization, String postId);

  PostDto unlike(String authorization, String postId);

  List<CommentDto> getComments(String postId, int page, int pageSize);

  CommentDto comment(String authorization, String postId, String content);

  CommentDto likeComment(String authorization, String postId, String commentId);

  CommentDto unlikeComment(String authorization, String postId, String commentId);
}
