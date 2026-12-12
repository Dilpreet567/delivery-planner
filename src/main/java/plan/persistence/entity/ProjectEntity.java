package plan.persistence.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "projects")
public class ProjectEntity {
  @Id private String id;
  private long revision;

  @JdbcTypeCode(SqlTypes.JSON)
  private String data;

  protected ProjectEntity() {}

  public ProjectEntity(String id, long revision, String data) {
    this.id = id;
    this.revision = revision;
    this.data = data;
  }

  public String data() {
    return data;
  }
}
