package gr.evansp.momento.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/** A like on a {@link Comment}. */
@Setter
@Getter
@Entity
@ToString
@Table(
    schema = "POST_MANAGEMENT",
    name = "COMMENT_LIKE",
    uniqueConstraints = {@UniqueConstraint(columnNames = {"COMMENT_ID", "USER_ID"})})
public class CommentLike {
  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "ID", nullable = false, unique = true)
  private UUID id;

  @ToString.Exclude
  @ManyToOne(fetch = FetchType.EAGER)
  @JoinColumn(name = "COMMENT_ID", nullable = false)
  private Comment comment;

  @Column(name = "USER_ID", nullable = false)
  private UUID userId;

  @Column(name = "CREATED_AT", nullable = false)
  private OffsetDateTime createdAt = OffsetDateTime.now();

  @Override
  public boolean equals(Object o) {
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    CommentLike like = (CommentLike) o;
    return Objects.equals(id, like.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
