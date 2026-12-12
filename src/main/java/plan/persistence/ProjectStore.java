package plan.persistence;

import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityManager;
import java.util.List;
import org.springframework.stereotype.Repository;
import plan.domain.JsonSupport;
import plan.persistence.entity.ProjectEntity;
import plan.persistence.entity.RevisionEntity;
import plan.persistence.entity.RevisionKey;
import plan.persistence.repository.ProjectRepository;
import plan.persistence.repository.RevisionRepository;

@Repository
public class ProjectStore {
  private final ProjectRepository projects;
  private final RevisionRepository revisions;
  private final EntityManager em;
  private final JsonSupport json;

  public ProjectStore(
      ProjectRepository projects,
      RevisionRepository revisions,
      EntityManager em,
      JsonSupport json) {
    this.projects = projects;
    this.revisions = revisions;
    this.em = em;
    this.json = json;
  }

  public List<ObjectNode> all() {
    return projects.byName().stream().map(row -> json.parse(row.data())).toList();
  }

  public List<String> ids() {
    return projects.ids();
  }

  public boolean empty() {
    return projects.count() == 0;
  }

  public ObjectNode read(String id) {
    return json.parse(
        projects
            .findById(id)
            .orElseThrow(() -> new IllegalArgumentException("Project missing"))
            .data());
  }

  public ObjectNode lock(String id) {
    return json.parse(
        projects
            .lockById(id)
            .orElseThrow(() -> new IllegalArgumentException("Project missing"))
            .data());
  }

  public List<RevisionRepository.Summary> history(String id) {
    return revisions.timeline(id);
  }

  public ObjectNode snapshot(String id, long version) {
    return json.parse(
        revisions
            .findById(new RevisionKey(id, version))
            .orElseThrow(() -> new IllegalArgumentException("Revision missing"))
            .snapshot());
  }

  public void append(String id, long revision, String actor, String event, ObjectNode data) {
    String payload = data.toString();
    var row = new ProjectEntity(id, revision, payload);
    if (revision == 1) em.persist(row);
    else em.merge(row);
    em.persist(new RevisionEntity(new RevisionKey(id, revision), actor, event, payload));
  }
}
