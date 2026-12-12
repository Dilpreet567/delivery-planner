package plan.service;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;
import static plan.domain.ProjectRules.*;
import static plan.domain.User.allow;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import plan.config.PlannerSettings;
import plan.domain.User;
import plan.integration.PlaniswareClient;
import plan.persistence.ProjectStore;
import plan.persistence.repository.NoticeRepository;

@Service
public class ProjectService {
  private final ProjectStore store;
  private final AlertService alerts;
  private final PlaniswareClient client;
  private final NoticeRepository notices;
  private final PlannerSettings settings;
  private final DocumentationService documentationService;
  private final PhaseService phaseService;

  public ProjectService(
      ProjectStore store,
      AlertService alerts,
      PlaniswareClient client,
      NoticeRepository notices,
      PlannerSettings settings,
      DocumentationService documentationService,
      PhaseService phaseService) {
    this.store = store;
    this.alerts = alerts;
    this.client = client;
    this.notices = notices;
    this.settings = settings;
    this.documentationService = documentationService;
    this.phaseService = phaseService;
  }

  @Transactional(readOnly = true)
  public List<ObjectNode> list(User u) {
    return store.all().stream()
        .filter(u::see)
        .peek(
            p -> {
              forecast(p);
              p.put("editable", u.manage(p));
              p.put(
                  "stale",
                  p.has("syncError")
                      || p.has("synced")
                          && Instant.parse(s(p, "synced"))
                              .isBefore(Instant.now().minus(STALE_AFTER)));
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public Map<String, Object> log(String key, User u) {
    allow(u.see(store.read(key)));
    return Map.of(
        "history", store.history(key), "mail", notices.findByProjectOrderByCreatedDesc(key));
  }

  @Transactional(readOnly = true)
  public ObjectNode snapshot(String key, long ver, User u) {
    allow(u.see(store.read(key)));
    return store.snapshot(key, ver);
  }

  @Transactional
  public ObjectNode create(ObjectNode data, User u) {
    var p = project(data);
    allow(u.manage(p));
    save(p, u.name(), "Project created");
    return p;
  }

  @Transactional
  public ObjectNode command(String key, String op, ObjectNode d, User u) {
    var p = store.lock(key);
    allow(u.see(p) && !u.role().equals(LEADERSHIP));
    require(
        p.path("revision").asLong() == d.path("revision").asLong(),
        "Project updated elsewhere. Refresh and retry.");
    String ref = s(d, "id");
    boolean manager = u.manage(p);
    if (!SCOPED_UPDATES.contains(op)) allow(manager);
    require(!s(p, "state").equals(COMPLETE) || op.equals("reopen"), "Project is closed");
    forecast(p);
    switch (op) {
      case "edit" -> {
        if (!s(p, "external").equals(s(d, "external"))) {
          for (var t : phases(p)) t.remove("slots");
          p.remove(
              List.of(
                  "attempted",
                  "synced",
                  "syncError",
                  "unmapped",
                  "mockScenario",
                  "lastMockScenario"));
        }
        copy(p, d, DETAILS);
        allow(u.manage(p));
        validateProject(p);
        p.put("confirmed", false);
      }
      case "service" -> changeService(p, d);
      case "archive" -> {
        find(p, "services", ref).put("archived", true);
        p.put("confirmed", false);
      }
      case "submit" -> {
        needed(p, "sponsor outcome introduction forecast");
        p.put("state", SUBMITTED);
      }
      case "approve" -> {
        allow(u.admin());
        require(s(p, "state").equals(SUBMITTED), "Submit the plan first");
        baseline(p, u, s(d, "reason"));
      }
      case "estimate", "progress" -> phaseService.apply(p, op, d, u, ref, manager);
      case "scenario" -> {
        var t = phases(p).stream().filter(x -> s(x, "id").equals(ref)).findFirst().orElseThrow();
        t.remove("slots");
        copy(t, d, "weekly");
        validateHours(t);
        forecast(p);
        return p;
      }
      case "document", "confirm", "evidence", "review", "close", "reopen" ->
          documentationService.apply(p, op, d, u, ref, manager);
      case "action" -> {
        var a = find(p, "actions", ref);
        needed(d, "owner due status");
        date(d, "due");
        if (s(d, "status").equals(CLOSED)) needed(d, "evidence");
        copy(a, d, "owner due cause status evidence");
      }
      case "manual" -> {
        allow(u.admin() && settings.mock() && p.has("mockScenario"));
        for (var task : phases(p)) task.remove("slots");
        p.remove(
            List.of(
                "mockScenario",
                "lastMockScenario",
                "attempted",
                "synced",
                "syncError",
                "unmapped"));
      }
      case "sync" -> {
        allow(u.admin());
        if (settings.mock()) {
          String mode = s(d, "scenario").isEmpty() ? STANDARD : s(d, "scenario");
          require(SCENARIOS.contains(mode), "Unknown sample scenario");
          require(
              s(p, "external").isBlank() || s(p, "external").equals(PROJECT),
              "Set the sample project ID to ONBOARDING.");
          require(
              phases(p).stream().anyMatch(t -> s(t, "mapping").matches(WORK_PATTERN)),
              "Map at least one sample work ID before syncing.");
          p.put("external", PROJECT);
          p.put("mockScenario", mode);
        }
        p.put("attempted", Instant.now().toString());
        client.sync(p);
      }
      default -> throw new IllegalArgumentException("Unknown operation");
    }
    if (SCOPE_CHANGES.contains(op)) p.put("state", DRAFT);
    save(p, u.name(), op + " " + s(d, "name") + s(d, "title") + s(d, "mode"));
    return p;
  }

  @Transactional
  public void save(ObjectNode p, String actor, String event) {
    p.put("previous", s(p, "forecast"));
    forecast(p);
    alerts.alerts(p);
    long rev = p.path("revision").asLong() + 1;
    p.put("revision", rev);
    String key = s(p, "id");

    store.append(key, rev, actor, event, p);
  }

  @Transactional
  public void refresh(String id) {
    var p = store.lock(id);
    if (s(p, "state").equals(COMPLETE)) return;
    var old = p.deepCopy();
    boolean connected =
        settings.mock()
            ? p.has("mockScenario")
            : !settings.endpoint().isBlank() && !p.has("mockScenario");
    if (connected
        && !s(p, "external").isBlank()
        && (!p.has("attempted")
            || Instant.parse(s(p, "attempted")).isBefore(Instant.now().minus(SYNC_PERIOD)))) {
      p.put("attempted", Instant.now().toString());
      client.sync(p);
    }
    forecast(p);
    alerts.alerts(p);
    if (!p.equals(old)) save(p, "Scheduler", "Schedule refresh");
  }
}
