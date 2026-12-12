package plan.service;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.obj;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

@Service
public class MockAllocationService {
  public ObjectNode work(String project) {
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

  public ObjectNode allocations(String project, String scenario, LocalDate from) {
    var result =
        obj().put("project", project).put("scenario", scenario).put("start", from.toString());
    var rows = result.putArray("allocations");
    for (var item : work(project).path("work")) {
      String id = item.path("workId").asText();
      boolean payments = id.equals(PAYMENTS_QA);
      if (payments && scenario.equals(MISSING_FEED)) continue;
      for (int i = 0; i < MOCK_DAYS; i++) {
        var day = from.plusDays(i);
        if (day.getDayOfWeek().getValue() > WORK_DAYS) continue;
        var a =
            rows.addObject()
                .put("workId", id)
                .put("resource", item.path("resource").asText())
                .put("date", day.toString());
        if (payments)
          a.put(
                  "percent",
                  switch (scenario) {
                    case REDUCED -> REDUCED_PERCENT;
                    case RECOVERY -> FULL_PERCENT;
                    default -> STANDARD_PERCENT;
                  })
              .put("dayHours", DAY_HOURS);
        else
          a.put(
              "hours",
              id.equals(GATEWAY_QA) && !scenario.equals(RECOVERY)
                  ? GATEWAY_DAILY_HOURS
                  : DAY_HOURS);
      }
    }
    if (scenario.equals(DUPLICATE)) rows.add(rows.get(0).deepCopy());
    return result;
  }
}
