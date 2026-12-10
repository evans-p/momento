package gr.evansp.momento.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/** A post: an image uploaded to the CDN, owned by a user, with an optional caption. */
@Setter
@Getter
@Entity
@ToString
@Table(schema = "POST_MANAGEMENT", name = "POST")
public class Post {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "ID", nullable = false, unique = true)
  private UUID id;

  @Column(name = "IMAGE_URL", nullable = false)
  private String imageUrl;

  @Column(name = "CAPTION")
  private String caption;

  @Column(name = "OWNER_ID", nullable = false)
  private UUID ownerId;

  @Column(name = "LIKES_COUNT", nullable = false)
  private Long likesCount = 0L;

  @Column(name = "COMMENTS_COUNT", nullable = false)
  private Long commentsCount = 0L;

  @ToString.Exclude
  @OneToMany(
      mappedBy = "post",
      cascade = CascadeType.ALL,
      fetch = FetchType.LAZY,
      orphanRemoval = true)
  private List<Like> likes = new ArrayList<>();

  @ToString.Exclude
  @OneToMany(
      mappedBy = "post",
      cascade = CascadeType.ALL,
      fetch = FetchType.LAZY,
      orphanRemoval = true)
  private List<Comment> comments = new ArrayList<>();

  @Column(name = "CREATED_AT", nullable = false)
  private OffsetDateTime createdAt = OffsetDateTime.now();

  @Column(name = "UPDATED_AT", nullable = false)
  private OffsetDateTime updatedAt = OffsetDateTime.now();

  @Override
  public boolean equals(Object o) {
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    Post post = (Post) o;
    return Objects.equals(id, post.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
