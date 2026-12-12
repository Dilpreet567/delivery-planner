package plan.persistence.entity;

import static plan.config.PlannerConstants.*;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "notices")
public class NoticeEntity {
  @Id private String id;
  private String project, recipient, subject, body, state;
  private int attempts;
  private Instant retry, created;

  protected NoticeEntity() {}

  public String getSubject() {
    return subject;
  }

  public String getState() {
    return state;
  }

  public String getRecipient() {
    return recipient;
  }

  public String getBody() {
    return body;
  }

  public int getAttempts() {
    return attempts;
  }

  public Instant getCreated() {
    return created;
  }

  public void sent() {
    state = SENT;
    attempts++;
  }

  public void failed(Instant now) {
    attempts++;
    state = attempts >= MAX_ATTEMPTS ? FAILED : QUEUED;
    retry = now.plus(RETRY_DELAY);
  }
}
