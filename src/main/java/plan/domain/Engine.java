package plan.domain;

import static plan.config.PlannerConstants.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Engine {
  private Engine() {}

  public static ObjectNode obj() {
    return JsonNodeFactory.instance.objectNode();
  }

  public static String id() {
    return UUID.randomUUID().toString();
  }

  public static String s(JsonNode n, String k) {
    return n.path(k).asText("").trim();
  }

  public static void require(boolean ok, String why) {
    if (!ok) throw new IllegalArgumentException(why);
  }

  public static List<ObjectNode> rows(JsonNode n, String k) {
    List<ObjectNode> list = new ArrayList<>();
    for (var v : n.path(k)) list.add((ObjectNode) v);
    return list;
  }

  public static ObjectNode find(JsonNode n, String k, String id) {
    return rows(n, k).stream()
        .filter(x -> s(x, "id").equals(id))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Item no longer available"));
  }

  public static LocalDate today(JsonNode p) {
    return LocalDate.now(ZoneId.of(s(p, "zone")));
  }

  public static LocalDate date(JsonNode n, String key) {
    return LocalDate.parse(s(n, key));
  }

  public static boolean work(LocalDate d, JsonNode p) {
    return d.getDayOfWeek().getValue() <= WORK_DAYS
        && !Arrays.asList(s(p, "holidays").split("[, ]+")).contains(d.toString());
  }

  public static boolean done(JsonNode t) {
    return !s(t, "ended").isEmpty();
  }

  public static boolean active(JsonNode v) {
    return !v.path("archived").asBoolean();
  }

  public static boolean approved(JsonNode d) {
    return s(d, "status").equals(APPROVED);
  }

  public static boolean overdue(JsonNode t, String key, LocalDate now) {
    return !s(t, key).isEmpty() && date(t, key).isBefore(now);
  }

  public static boolean ready(JsonNode p) {
    return p.path("confirmed").asBoolean()
        && rows(p, "docs").stream().allMatch(d -> !d.path("required").asBoolean() || approved(d));
  }

  public static List<ObjectNode> phases(JsonNode p) {
    return rows(p, "services").stream()
        .filter(Engine::active)
        .flatMap(v -> rows(v, "tasks").stream())
        .toList();
  }

  public static int variance(LocalDate a, LocalDate b, JsonNode p) {
    int sign = a.isAfter(b) ? -1 : 1, n = 0;
    while (!a.equals(b) && n < MAX_VARIANCE) {
      if (sign > 0) a = a.plusDays(1);
      if (work(a, p)) n++;
      if (sign < 0) a = a.minusDays(1);
    }
    return sign * n;
  }

  public static void forecast(ObjectNode p) {
    LocalDate now = today(p), start = date(p, "start"), end = null;
    Map<String, ObjectNode> tasks = new LinkedHashMap<>();
    Map<String, List<String>> needs = new HashMap<>();
    Map<String, Double> booked = new HashMap<>();
    Set<String> conflicts = new LinkedHashSet<>();
    for (var v : rows(p, "services"))
      if (active(v)) {
        String prev = "";
        for (var t : rows(v, "tasks")) {
          String key = s(t, "id");
          tasks.put(key, t);
          List<String> deps = new ArrayList<>();
          if (!prev.isBlank()) deps.add(prev);
          for (var d : t.path("deps")) deps.add(d.asText());
          needs.put(key, deps);
          prev = key;
          t.remove(List.of("from", "to", "status", "gap"));
        }
      }
    Set<String> finished = new HashSet<>();
    while (finished.size() < tasks.size()) {
      int before = finished.size();
      for (var entry : tasks.entrySet()) {
        String key = entry.getKey();
        var t = entry.getValue();
        if (finished.contains(key) || !finished.containsAll(needs.get(key))) continue;
        finished.add(key);
        LocalDate first = start.isAfter(now) ? start : now;
        boolean missing = false;
        for (String d : needs.get(key)) {
          var pre = tasks.get(d);
          if (s(pre, "to").isBlank()) missing = true;
          else if (!date(pre, "to").isBefore(first)) first = date(pre, "to").plusDays(1);
        }
        boolean started = !s(t, "started").isBlank();
        if (started) t.put("from", s(t, "started"));
        if (done(t)) t.put("to", s(t, "ended"));
        else if (!missing) {
          double left = t.path("remaining").asDouble();
          for (int day = 0; day < FORECAST_DAYS; day++) {
            var d = first.plusDays(day);
            if (!work(d, p)) continue;
            double hrs = t.path("weekly").asDouble() / WORK_DAYS;
            String resource = s(t, "resource");
            if (t.has("slots")) {
              var slot = t.path("slots").path(d.toString());
              hrs = slot.path("hours").asDouble();
              resource = s(slot, "resource");
            }
            String booking = resource + "@" + d;
            if (!resource.isBlank() && hrs > 0 && left > 0) {
              double used = booked.getOrDefault(booking, 0d);
              if (used + hrs > DAY_HOURS + CAPACITY_TOLERANCE) conflicts.add(resource);
              hrs = Math.min(hrs, Math.max(0, DAY_HOURS - used));
              booked.put(booking, used + Math.min(left, hrs));
            }
            if (hrs <= 0 && left > 0) continue;
            if (!t.has("from")) t.put("from", d.toString());
            left -= hrs;
            if (left <= EFFORT_TOLERANCE) {
              t.put("to", d.toString());
              break;
            }
          }
        }
        if (!t.has("to"))
          t.put("gap", missing ? "Waiting for predecessor" : "Insufficient capacity");
        boolean late =
            (!started && overdue(t, "baseStart", now)) || (!done(t) && overdue(t, "baseEnd", now));
        boolean risk = t.has("to") && t.has("baseEnd") && date(t, "to").isAfter(date(t, "baseEnd"));
        t.put(
            "status",
            done(t)
                ? COMPLETED
                : late
                    ? URGENT
                    : !s(t, "blocker").isBlank()
                        ? BLOCKED
                        : t.has("gap")
                            ? UNSCHEDULED
                            : risk ? AT_RISK : started ? IN_PROGRESS : PLANNED);
      }
      require(
          before != finished.size(),
          "Circular dependency or missing predecessor. Check linked phases.");
    }
    boolean unknown = false, any = false;
    var order = HEALTH_ORDER;
    for (var v : rows(p, "services"))
      if (active(v)) {
        int status = 0;
        String finish = "";
        for (var t : rows(v, "tasks")) {
          status = Math.max(status, order.indexOf(s(t, "status")));
          finish = s(t, "to");
          if (v.path("required").asBoolean()) {
            any = true;
            if (finish.isEmpty()) unknown = true;
            else if (end == null || date(t, "to").isAfter(end)) end = date(t, "to");
          }
        }
        v.put("finish", finish).put("status", order.get(status));
      }
    if (!unknown && end != null && p.has("baseline"))
      p.put("variance", variance(date(p, "baseline"), end, p));
    else p.remove("variance");
    p.put("today", now.toString())
        .put("forecast", !any || unknown ? "" : end.toString())
        .put("ready", ready(p))
        .put("conflicts", String.join(", ", conflicts));
  }
}
