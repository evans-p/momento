package gr.evansp.momento.controller;

import gr.evansp.momento.bean.Caller;
import gr.evansp.momento.dto.CommentDto;
import gr.evansp.momento.dto.CreateCommentDto;
import gr.evansp.momento.dto.PostDto;
import gr.evansp.momento.service.PostService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** REST API of the Posts service. */
@RestController
@RequestMapping("posts/v1/")
public class PostController implements PostControllerAPI {

  /** The caller's internal user id, set by the gateway (Architecture.md §6.1). */
  static final String USER_ID_HEADER = "X-User-Id";

  private final PostService service;

  public PostController(PostService service) {
    this.service = service;
  }

  @Override
  @PostMapping(value = "upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<PostDto> upload(
      @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
      @RequestHeader(value = USER_ID_HEADER, required = false) String userId,
      @RequestParam(value = "file", required = false) MultipartFile file,
      @RequestParam(value = "caption", required = false) String caption) {
    return ResponseEntity.ok(service.createPost(new Caller(userId, authorization), file, caption));
  }

  @Override
  @GetMapping("{postId}")
  public ResponseEntity<PostDto> getPost(@PathVariable String postId) {
    return ResponseEntity.ok(service.getPost(postId));
  }

  @Override
  @GetMapping("user/{userId}")
  public ResponseEntity<List<PostDto>> getUserPosts(
      @PathVariable String userId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size) {
    return ResponseEntity.ok(service.getUserPosts(userId, page, size));
  }

  @Override
  @PostMapping("{postId}/like")
  public ResponseEntity<PostDto> like(
      @PathVariable String postId,
      @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
      @RequestHeader(value = USER_ID_HEADER, required = false) String userId) {
    return ResponseEntity.ok(service.like(new Caller(userId, authorization), postId));
  }

  @Override
  @PostMapping("{postId}/unlike")
  public ResponseEntity<PostDto> unlike(
      @PathVariable String postId,
      @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
      @RequestHeader(value = USER_ID_HEADER, required = false) String userId) {
    return ResponseEntity.ok(service.unlike(new Caller(userId, authorization), postId));
  }

  @Override
  @GetMapping("{postId}/comments")
  public ResponseEntity<List<CommentDto>> getComments(
      @PathVariable String postId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size) {
    return ResponseEntity.ok(service.getComments(postId, page, size));
  }

  @Override
  @PostMapping("{postId}/comments")
  public ResponseEntity<CommentDto> comment(
      @PathVariable String postId,
      @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
      @RequestHeader(value = USER_ID_HEADER, required = false) String userId,
      @Valid @RequestBody CreateCommentDto body) {
    return ResponseEntity.ok(
        service.comment(new Caller(userId, authorization), postId, body.content()));
  }

  @Override
  @PostMapping("{postId}/comments/{commentId}/like")
  public ResponseEntity<CommentDto> likeComment(
      @PathVariable String postId,
      @PathVariable String commentId,
      @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
      @RequestHeader(value = USER_ID_HEADER, required = false) String userId) {
    return ResponseEntity.ok(
        service.likeComment(new Caller(userId, authorization), postId, commentId));
  }

  @Override
  @PostMapping("{postId}/comments/{commentId}/unlike")
  public ResponseEntity<CommentDto> unlikeComment(
      @PathVariable String postId,
      @PathVariable String commentId,
      @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
      @RequestHeader(value = USER_ID_HEADER, required = false) String userId) {
    return ResponseEntity.ok(
        service.unlikeComment(new Caller(userId, authorization), postId, commentId));
  }
}
