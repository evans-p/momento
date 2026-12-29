package gr.evansp.momento.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import feign.RetryableException;
import gr.evansp.momento.AbstractIntegrationTest;
import gr.evansp.momento.exception.RemoteServiceException;
import gr.evansp.momento.model.Comment;
import gr.evansp.momento.model.Post;
import gr.evansp.momento.service.PostManagementService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/** Integration tests for {@link PostController}. */
@SpringBootTest
@AutoConfigureMockMvc
class TestPostController extends AbstractIntegrationTest {

  private static final String BASE_URI = "/posts/v1/";

  @Autowired MockMvc mockMvc;

  @Autowired PostManagementService postManagementService;

  private final MockMultipartFile file =
      new MockMultipartFile("file", "photo.png", "image/png", new byte[] {1, 2, 3, 4, 5});

  private Post createPost() {
    return postManagementService.createPost(USER_ID, file, "caption");
  }

  @Test
  void testFaultyUrl() throws Exception {
    mockMvc
        .perform(get("/faulty"))
        .andExpect(status().isNotFound())
        .andExpect(
            content()
                .json(
                    "{\"messages\":{\"resource.not.found\":\"No content found at the specified URL.\"}}"));
  }

  @Test
  void testUpload_ok() throws Exception {
    mockMvc
        .perform(
            multipart(BASE_URI + "upload")
                .file(file)
                .param("caption", "Sunset")
                .header("Authorization", AUTHORIZATION))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ownerId").value(USER_ID.toString()))
        .andExpect(jsonPath("$.imageUrl").value("/cdn/v1/assets/" + ASSET_FILE_NAME))
        .andExpect(jsonPath("$.caption").value("Sunset"))
        .andExpect(jsonPath("$.likesCount").value(0));
  }

  @Test
  void testUpload_noAuthorizationHeader() throws Exception {
    mockMvc
        .perform(multipart(BASE_URI + "upload").file(file))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.messages['authorization.header.not.present']").exists());
  }

  @Test
  void testUpload_invalidToken_isPassedThroughFromUserManagement() throws Exception {
    when(userManagementClient.getLoggedInUser(anyString()))
        .thenThrow(new RemoteServiceException(400, Map.of("invalid.token", "Invalid Token.")));

    mockMvc
        .perform(multipart(BASE_URI + "upload").file(file).header("Authorization", "Bearer bad"))
        .andExpect(status().isBadRequest())
        .andExpect(content().json("{\"messages\":{\"invalid.token\":\"Invalid Token.\"}}"));
  }

  @Test
  void testUpload_userManagementDown() throws Exception {
    when(userManagementClient.getLoggedInUser(anyString()))
        .thenThrow(
            new RetryableException(
                -1,
                "Connection refused",
                feign.Request.HttpMethod.GET,
                (Long) null,
                feign.Request.create(
                    feign.Request.HttpMethod.GET,
                    "http://user-management:8080/users/v1/",
                    Map.of(),
                    null,
                    null,
                    null)));

    mockMvc
        .perform(multipart(BASE_URI + "upload").file(file).header("Authorization", AUTHORIZATION))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.messages['service.unavailable']").exists());
  }

  @Test
  void testUpload_missingFile() throws Exception {
    mockMvc
        .perform(multipart(BASE_URI + "upload").header("Authorization", AUTHORIZATION))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.messages['empty.file']").exists());
  }

  @Test
  void testGetPost_ok() throws Exception {
    Post post = createPost();
    mockMvc
        .perform(get(BASE_URI + post.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(post.getId().toString()));
  }

  @Test
  void testGetPost_notFound_greek() throws Exception {
    String id = "99999999-9999-9999-9999-999999999999";
    mockMvc
        .perform(get(BASE_URI + id).header("Accept-Language", "el-GR"))
        .andExpect(status().isNotFound())
        .andExpect(
            content()
                .json("{\"messages\":{\"post.not.found\":\"Η ανάρτηση δε βρέθηκε " + id + ".\"}}"));
  }

  @Test
  void testGetPost_invalidId() throws Exception {
    mockMvc
        .perform(get(BASE_URI + "abc"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.messages['invalid.post.id']").exists());
  }

  @Test
  void testGetUserPosts() throws Exception {
    createPost();
    createPost();
    mockMvc
        .perform(get(BASE_URI + "user/" + USER_ID).param("size", "1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1));
  }

  @Test
  void testGetUserPosts_invalidPaging() throws Exception {
    mockMvc
        .perform(get(BASE_URI + "user/" + USER_ID).param("size", "100"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.messages['invalid.paging']").exists());
  }

  @Test
  void testLikeAndUnlike() throws Exception {
    Post post = createPost();
    mockMvc
        .perform(post(BASE_URI + post.getId() + "/like").header("Authorization", AUTHORIZATION))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likesCount").value(1));
    mockMvc
        .perform(
            post(BASE_URI + post.getId() + "/like").header("Authorization", OTHER_AUTHORIZATION))
        .andExpect(jsonPath("$.likesCount").value(2));
    mockMvc
        .perform(post(BASE_URI + post.getId() + "/unlike").header("Authorization", AUTHORIZATION))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likesCount").value(1));
  }

  @Test
  void testUserIdFromGateway_noCallToUserManagement() throws Exception {
    UUID gatewayUser = UUID.randomUUID();

    mockMvc
        .perform(
            multipart(BASE_URI + "upload")
                .file(file)
                .header("Authorization", "Bearer not-resolved-by-posts")
                .header("X-User-Id", gatewayUser.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ownerId").value(gatewayUser.toString()));

    verify(userManagementClient, never()).getLoggedInUser(anyString());
  }

  @Test
  void testUserIdFromGateway_usedForLikesAndComments() throws Exception {
    Post post = createPost();
    UUID gatewayUser = UUID.randomUUID();

    mockMvc
        .perform(
            post(BASE_URI + post.getId() + "/comments")
                .header("Authorization", "Bearer not-resolved-by-posts")
                .header("X-User-Id", gatewayUser.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"hi\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.userId").value(gatewayUser.toString()));
    mockMvc
        .perform(
            post(BASE_URI + post.getId() + "/like")
                .header("Authorization", "Bearer not-resolved-by-posts")
                .header("X-User-Id", gatewayUser.toString()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likesCount").value(1));

    verify(userManagementClient, never()).getLoggedInUser(anyString());
  }

  @Test
  void testMalformedUserIdFromGateway_fallsBackToUserManagement() throws Exception {
    mockMvc
        .perform(
            multipart(BASE_URI + "upload")
                .file(file)
                .header("Authorization", AUTHORIZATION)
                .header("X-User-Id", "not-a-uuid"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ownerId").value(USER_ID.toString()));

    verify(userManagementClient).getLoggedInUser(AUTHORIZATION);
  }

  @Test
  void testComment_ok() throws Exception {
    Post post = createPost();
    mockMvc
        .perform(
            post(BASE_URI + post.getId() + "/comments")
                .header("Authorization", OTHER_AUTHORIZATION)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Great photo!\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.postId").value(post.getId().toString()))
        .andExpect(jsonPath("$.userId").value(OTHER_USER_ID.toString()))
        .andExpect(jsonPath("$.content").value("Great photo!"));

    mockMvc.perform(get(BASE_URI + post.getId())).andExpect(jsonPath("$.commentsCount").value(1));
  }

  @Test
  void testComment_invalidContent() throws Exception {
    Post post = createPost();
    mockMvc
        .perform(
            post(BASE_URI + post.getId() + "/comments")
                .header("Authorization", AUTHORIZATION)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"<script>\"}"))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.messages['comment.contains.invalid.characters']").exists());
  }

  @Test
  void testComment_faultyBody() throws Exception {
    Post post = createPost();
    mockMvc
        .perform(
            post(BASE_URI + post.getId() + "/comments")
                .header("Authorization", AUTHORIZATION)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{not json"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.messages['faulty.message.body']").exists());
  }

  @Test
  void testGetComments() throws Exception {
    Post post = createPost();
    postManagementService.comment(USER_ID, post.getId().toString(), "first");
    postManagementService.comment(OTHER_USER_ID, post.getId().toString(), "second");

    mockMvc
        .perform(get(BASE_URI + post.getId() + "/comments"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].content").value("first"))
        .andExpect(jsonPath("$[1].content").value("second"));
  }

  @Test
  void testLikeAndUnlikeComment() throws Exception {
    Post post = createPost();
    Comment comment = postManagementService.comment(USER_ID, post.getId().toString(), "hello");
    String uri = BASE_URI + post.getId() + "/comments/" + comment.getId();

    mockMvc
        .perform(post(uri + "/like").header("Authorization", OTHER_AUTHORIZATION))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likesCount").value(1));
    mockMvc
        .perform(post(uri + "/unlike").header("Authorization", OTHER_AUTHORIZATION))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.likesCount").value(0));
  }

  @Test
  void testMethodNotSupported() throws Exception {
    Post post = createPost();
    mockMvc
        .perform(put(BASE_URI + post.getId()))
        .andExpect(status().isMethodNotAllowed())
        .andExpect(jsonPath("$.messages['method.not.supported']").exists());
  }
}
