package plan.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import plan.persistence.ProjectStore;

@Component
public class RefreshJob {
  private final ProjectStore store;
  private final ProjectService projects;

  public RefreshJob(ProjectStore store, ProjectService projects) {
    this.store = store;
    this.projects = projects;
  }

  private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(RefreshJob.class);

  @Scheduled(
      fixedDelayString = "${planner.refresh-ms}",
      initialDelayString = "${planner.startup-ms}")
  public void run() {
    for (String id : store.ids()) {
      try {
        projects.refresh(id);
      } catch (RuntimeException ex) {
        log.error("Could not refresh project {}", id, ex);
      }
    }
  }
}
