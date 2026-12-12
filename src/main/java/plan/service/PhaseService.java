package plan.service;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;
import static plan.domain.ProjectRules.*;
import static plan.domain.User.allow;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import plan.domain.User;

@Service
public class PhaseService {
  void apply(ObjectNode p, String op, ObjectNode d, User u, String ref, boolean manager) {
    switch (op) {
      case "estimate" -> {
        var v = find(p, "services", s(d, "service"));
        allow(manager || s(v, "owner").equalsIgnoreCase(u.name()));
        var t = find(v, "tasks", ref);
        require(!done(t), "Phase already complete");
        copy(t, d, "estimate remaining reason");
        validateHours(t);
        p.put("state", DRAFT);
      }
      case "progress" -> {
        var v = find(p, "services", s(d, "service"));
        allow(manager || s(v, "owner").equalsIgnoreCase(u.name()));
        var t = find(v, "tasks", ref);
        require(!done(t), "Phase already complete");
        require(PROGRESS_MODES.contains(s(d, "mode")), "Choose an update");
        copy(t, d, "remaining blocker comment");
        validateHours(t);
        var at = date(d, "at");
        require(!at.isBefore(date(p, "start")), "Actual date precedes project start");
        require(!at.isAfter(today(p)), "Actual dates cannot be in the future");
        if (!s(d, "mode").equals("update")) {
          for (var a : rows(v, "tasks")) {
            if (a == t) break;
            require(done(a) && !date(a, "ended").isAfter(at), "Complete earlier phases first");
          }
          for (var dep : t.path("deps"))
            require(
                phases(p).stream()
                    .anyMatch(
                        a ->
                            s(a, "id").equals(dep.asText())
                                && done(a)
                                && !date(a, "ended").isAfter(at)),
                "Complete linked work first");
          if (!t.has("started")) t.put("started", at.toString());
          if (s(d, "mode").equals("finish")) {
            require(!date(t, "started").isAfter(at), "Finish cannot precede start");
            t.put("ended", at.toString()).put("remaining", 0).put("blocker", "");
          }
        }
        t.withArray("events")
            .addObject()
            .put("actor", u.name())
            .put("date", at.toString())
            .put("event", s(d, "mode"))
            .put("comment", s(d, "comment"));
      }
      default -> throw new IllegalArgumentException("Invalid operation");
    }
  }
}
