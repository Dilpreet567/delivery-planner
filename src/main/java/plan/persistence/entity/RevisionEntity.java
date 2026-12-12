package plan.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Immutable
@Table(name = "history")
public class RevisionEntity {
  @EmbeddedId private RevisionKey id;
  private String actor, event;

  @Column(insertable = false, updatable = false)
  private Instant recorded;

  @JdbcTypeCode(SqlTypes.JSON)
  private String snapshot;

  protected RevisionEntity() {}

  public RevisionEntity(RevisionKey id, String actor, String event, String snapshot) {
    this.id = id;
    this.actor = actor;
    this.event = event;
    this.snapshot = snapshot;
  }

  public String snapshot() {
    return snapshot;
  }
}
