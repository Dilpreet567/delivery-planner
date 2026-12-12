package plan.controller;

import static plan.config.PlannerConstants.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import plan.config.PlannerSettings;
import plan.service.MockAllocationService;

@RestController
@RequestMapping(MOCK_PATH)
public class MockPlanisware {
  private final PlannerSettings settings;

  private final MockAllocationService feed;

  public MockPlanisware(PlannerSettings settings, MockAllocationService feed) {
    this.feed = feed;
    this.settings = settings;
  }

  void check(String project) {
    if (!settings.mock() || !PROJECT.equals(project))
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
  }

  @GetMapping
  Object projects() {
    check(PROJECT);
    return Map.of(
        "projects", List.of(Map.of("id", PROJECT, "name", DEMO_PROJECT)), "scenarios", SCENARIOS);
  }

  @GetMapping("/{project}/work")
  ObjectNode work(@PathVariable String project) {
    check(project);
    return feed.work(project);
  }

  @GetMapping("/{project}/allocations")
  ObjectNode allocations(
      @PathVariable String project,
      @RequestParam(defaultValue = STANDARD) String scenario,
      @RequestParam(required = false) LocalDate start) {
    check(project);
    if (!SCENARIOS.contains(scenario)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    if (scenario.equals(OUTAGE)) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
    LocalDate from = start == null ? LocalDate.now(ZoneOffset.UTC) : start;
    if (from.getYear() < MIN_YEAR || from.getYear() > MAX_YEAR)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    return feed.allocations(project, scenario, from);
  }
}
