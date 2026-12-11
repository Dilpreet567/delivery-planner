package plan;

import static plan.Engine.obj;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Synthetic data only. No database access, tenant secrets or external calls. */
@RestController
@RequestMapping("/api/mock/planisware/projects")
@ConditionalOnProperty(name = "demo", havingValue = "true")
class MockPlanisware {
  static final String PROJECT = "ONBOARDING";
  static final List<String> SCENARIOS =
      List.of("standard", "reduced", "recovery", "missing", "duplicate", "outage");
  static final List<String> SERVICES =
      List.of(
          "Identity", "Customer profile", "Payments", "Messaging", "Audit log", "Account gateway");
  static final List<String> PHASES =
      List.of("Infrastructure", "Development", "Verification", "Deployment");

  static boolean enabled() {
    return "true".equals(App.env("DEMO", "false")) && App.env("PLANISWARE_URL", "").isBlank();
  }

  static void check(String project) {
    if (!enabled() || !PROJECT.equals(project))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  @GetMapping
  Object projects() {
    check(PROJECT);
    return Map.of(
        "projects",
        List.of(Map.of("id", PROJECT, "name", "Customer onboarding")),
        "scenarios",
        SCENARIOS);
  }

  @GetMapping("/{project}/work")
  ObjectNode work(@PathVariable String project) {
    check(project);
    var result = obj().put("project", project);
    for (int i = 0; i < SERVICES.size(); i++)
      for (int j = 0; j < PHASES.size(); j++) {
        result
            .withArray("work")
            .addObject()
            .put("workId", "WORK-" + i + "-" + j)
            .put("service", SERVICES.get(i))
            .put("phase", PHASES.get(j))
            .put("resource", "demo-" + i + "-" + j);
      }
    return result;
  }

  @GetMapping("/{project}/allocations")
  ObjectNode allocations(
      @PathVariable String project,
      @RequestParam(defaultValue = "standard") String scenario,
      @RequestParam(required = false) LocalDate start) {
    check(project);
    if (!SCENARIOS.contains(scenario)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    if (scenario.equals("outage"))
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    LocalDate from = start == null ? LocalDate.now(ZoneOffset.UTC) : start;
    if (from.getYear() < 1900 || from.getYear() > 2200)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    var result =
        obj().put("project", project).put("scenario", scenario).put("start", from.toString());
    var rows = result.putArray("allocations");
    for (var item : work(project).path("work")) {
      String id = item.path("workId").asText();
      boolean payments = id.equals("WORK-2-2");
      if (payments && scenario.equals("missing")) continue;
      for (int i = 0; i < 84; i++) {
        var day = from.plusDays(i);
        if (day.getDayOfWeek().getValue() > 5) continue;
        var a =
            rows.addObject()
                .put("workId", id)
                .put("resource", item.path("resource").asText())
                .put("date", day.toString());
        if (payments)
          a.put(
                  "percent",
                  switch (scenario) {
                    case "reduced" -> 25;
                    case "recovery" -> 100;
                    default -> 50;
                  })
              .put("dayHours", 8);
        else a.put("hours", id.equals("WORK-5-2") && !scenario.equals("recovery") ? 5.6 : 8);
      }
    }
    if (scenario.equals("duplicate")) rows.add(rows.get(0).deepCopy());
    return result;
  }
}
