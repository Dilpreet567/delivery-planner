package plan.bootstrap;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;
import static plan.domain.ProjectRules.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import plan.config.PlannerSettings;
import plan.domain.User;
import plan.persistence.ProjectStore;
import plan.service.ProjectService;

@Component
public class DemoSeeder implements ApplicationRunner {
  private final ProjectService projects;
  private final ProjectStore store;
  private final PlannerSettings settings;

  public DemoSeeder(ProjectService projects, ProjectStore store, PlannerSettings settings) {
    this.projects = projects;
    this.store = store;
    this.settings = settings;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (!settings.demo() || !store.empty()) return;
    var today = LocalDate.now(ZoneOffset.UTC);
    var p =
        project(
            obj()
                .put("name", DEMO_PROJECT)
                .put("start", today.minusDays(DEMO_LEAD_DAYS).toString())
                .put("zone", "UTC")
                .put("target", today.plusDays(DEMO_TARGET_DAYS).toString())
                .put("pm", DEMO_PM)
                .put("sponsor", DEMO_SPONSOR)
                .put("email", DEFAULT_USER_EMAIL)
                .put("members", String.join(",", DEMO_OWNERS))
                .put(
                    "introduction",
                    "Unify account creation, identity checks and payment setup across the customer"
                        + " journey.")
                .put("outcome", "Launch a single onboarding experience."));

    for (int i = 0; i < SERVICES.size(); i++) {
      String owner = DEMO_OWNERS.get(i % DEMO_OWNERS.size());
      var v =
          p.withArray("services")
              .addObject()
              .put("id", id())
              .put("name", SERVICES.get(i))
              .put("owner", owner)
              .put("team", i % 2 == 0 ? "Platform" : "Experience")
              .put(
                  "scope",
                  "Integrate " + SERVICES.get(i).toLowerCase() + " into customer registration")
              .put("kind", i == 0 || i == 3 || i == 4 ? REUSED : NEW_SERVICE)
              .put("version", "2.1")
              .put("required", true);
      int k = 0;
      for (String n : PHASES) {
        int days = PHASE_DURATIONS.get(k);
        int offset = PHASE_OFFSETS.get(k) + i * STAGGER_DAYS - DEMO_LEAD_DAYS;
        var t =
            v.withArray("tasks")
                .addObject()
                .put("id", id())
                .put("name", n)
                .put("role", DEMO_ROLES.get(k))
                .put("estimate", days * DAY_HOURS)
                .put("remaining", days * DAY_HOURS)
                .put("weekly", DAY_HOURS * WORK_DAYS)
                .put("mapping", "WORK-" + i + "-" + k);
        if (offset < 0 && !(i == 2 && k == 2)) {
          t.put("started", today.plusDays(offset).toString());
          if (offset + days <= 0)
            t.put("ended", today.plusDays(offset + days - 1).toString()).put("remaining", 0);
          else t.put("remaining", (days + offset) * DAY_HOURS);
        }
        k++;
      }
    }
    forecast(p);
    baseline(p, new User(DEMO_ADMIN, PMO), "Initial release plan");
    var tasks = phases(p);
    tasks.get(10).put("baseStart", today.minusDays(3).toString()).put("weekly", 20);
    tasks.get(22).put("weekly", 28);
    ((ObjectNode) p.path("baselines").get(0)).set("services", p.path("services").deepCopy());
    int i = 0;
    for (String title : REQUIRED_DOCUMENTS) {
      var doc =
          p.withArray("docs")
              .addObject()
              .put("id", id())
              .put("title", title)
              .put("owner", DEMO_OWNERS.getFirst())
              .put("reviewer", DEMO_ADMIN)
              .put("required", true)
              .put("due", today.plusDays(i * 6 - 16).toString())
              .put("status", i < 3 ? APPROVED : MISSING);
      if (i < 3) doc.put("url", "https://example.org/").put("version", "1.0");
      i++;
    }
    p.put("confirmed", true);
    projects.save(p, DEMO_ADMIN, "Demo release plan");
  }
}
