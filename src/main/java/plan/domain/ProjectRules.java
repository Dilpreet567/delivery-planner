package plan.domain;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ProjectRules {
  private ProjectRules() {}

  public static void copy(ObjectNode to, JsonNode data, String fields) {
    for (String k : fields.split(" ")) if (data.has(k)) to.set(k, data.get(k));
  }

  public static void needed(JsonNode n, String fields) {
    for (String f : fields.split(" ")) require(!s(n, f).isBlank(), "Required field: " + f);
  }

  public static void validateProject(ObjectNode p) {
    needed(p, "name start target zone pm");
    require(!date(p, "start").isAfter(date(p, "target")), "Target must follow start");
    require(
        date(p, "start").getYear() >= MIN_YEAR && date(p, "target").getYear() < MAX_YEAR,
        "Use dates between 1900 and 2199");
    for (String holiday : s(p, "holidays").split("[, ]+"))
      if (!holiday.isBlank()) LocalDate.parse(holiday);
    today(p);
    require(s(p, "email").matches("[^\\s,@;]+@[^\\s,@;]+\\.[^\\s,@;]+"), "Enter a valid PMO email");
  }

  public static ObjectNode project(JsonNode data) {
    var p = obj().put("id", id()).put("revision", 0).put("state", DRAFT);
    copy(p, data, DETAILS);
    validateProject(p);
    for (String k : List.of("services", "docs", "actions", "baselines")) p.putArray(k);
    return p;
  }

  public static void validateHours(JsonNode t) {
    needed(t, "name role estimate remaining weekly");
    for (String k : List.of("estimate", "remaining", "weekly"))
      require(t.path(k).isNumber() && t.path(k).asDouble() >= 0, "Hours must be nonnegative");
    if (t.path("estimate").asDouble() == 0) needed(t, "reason");
  }

  public static void changeService(ObjectNode p, ObjectNode data) {
    needed(data, "name owner team scope kind");
    String key = s(data, "id");
    require(List.of(NEW_SERVICE, REUSED).contains(s(data, "kind")), "Choose New or Reused");
    for (var v : rows(p, "services"))
      require(
          key.equals(s(v, "id")) || !s(v, "name").equalsIgnoreCase(s(data, "name")),
          "Duplicate service name");
    var v =
        key.isBlank()
            ? p.withArray("services").addObject().put("id", id())
            : find(p, "services", key);
    if (s(data, "kind").equals(REUSED)) needed(data, "version");
    copy(
        v,
        data,
        "name owner team scope kind required version exclusions assumptions criteria changes");
    if (!v.has("tasks")) v.putArray("tasks");
    for (var input : rows(data, "tasks")) {
      var t =
          s(input, "id").isBlank()
              ? v.withArray("tasks").addObject().put("id", id())
              : find(v, "tasks", s(input, "id"));
      validateHours(input);
      require(
          !done(t) || input.path("remaining").asDouble() == 0,
          "Completed phases cannot have remaining work");
      if (!s(input, "mapping").equals(s(t, "mapping"))) {
        t.remove("slots");
        if (p.has("synced")) {
          t.putObject("slots");
          p.remove("attempted");
        }
      }
      copy(t, input, "name role estimate remaining weekly resource mapping reason deps");
    }
    require(v.path("tasks").size() > 0, "Add at least one phase");
    p.put("confirmed", false);
  }

  public static void baseline(ObjectNode p, User u, String reason) {
    needed(p, "introduction outcome sponsor forecast");
    require(!reason.isBlank(), "Provide the approval reason");
    int version = p.path("baselines").size() + 1;
    for (var t : phases(p)) {
      needed(t, "from to");
      t.put("baseStart", s(t, "from")).put("baseEnd", s(t, "to"));
    }
    p.put("baseline", s(p, "forecast")).put("state", APPROVED);
    var b =
        p.withArray("baselines")
            .addObject()
            .put("version", version)
            .put("actor", u.name())
            .put("reason", reason)
            .put("date", Instant.now().toString())
            .put("finish", s(p, "forecast"));
    b.set("services", p.path("services").deepCopy());
  }
}
