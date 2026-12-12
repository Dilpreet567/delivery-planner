package plan.service;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import plan.config.PlannerSettings;
import plan.persistence.repository.NoticeRepository;

@Service
public class AlertService {
  private final NoticeRepository notices;
  private final PlannerSettings settings;

  public AlertService(NoticeRepository notices, PlannerSettings settings) {
    this.notices = notices;
    this.settings = settings;
  }

  void notify(ObjectNode p, String key, String title, String detail) {
    String body =
        s(p, "name")
            + " • "
            + title
            + "\n"
            + detail
            + "\nForecast: "
            + s(p, "forecast")
            + "\nAssign recovery owner and date: "
            + settings.appUrl()
            + "/?project="
            + s(p, "id");
    notices.enqueue(
        key,
        s(p, "id"),
        s(p, "email"),
        NOTICE_PREFIX + title,
        body,
        settings.mailEnabled() ? QUEUED : PREVIEW);
  }

  void check(ObjectNode p, Set<String> open, String ref, String title, String due, String owner) {
    open.add(ref);
    for (var a : rows(p, "actions"))
      if (ref.equals(s(a, "ref")) && a.path("active").asBoolean()) {
        if (overdue(a, "due", today(p)) && !s(a, "status").equals(CLOSED))
          notify(
              p,
              s(a, "id") + today(p),
              "Reminder · " + title,
              "Recovery due " + s(a, "due") + " · " + s(a, "owner"));
        return;
      }
    var a =
        p.withArray("actions")
            .addObject()
            .put("id", id())
            .put("active", true)
            .put("ref", ref)
            .put("title", title)
            .put("owner", owner)
            .put("due", today(p).plusDays(1).toString())
            .put("missed", due)
            .put("opened", today(p).toString())
            .put("status", OPEN);
    notify(
        p,
        s(a, "id"),
        title,
        "Due "
            + due
            + " · "
            + owner
            + " · "
            + java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(due), today(p))
            + " days overdue");
  }

  void alerts(ObjectNode p) {
    Set<String> open = new HashSet<>();
    var now = today(p);
    for (var v : rows(p, "services"))
      if (active(v))
        for (var t : rows(v, "tasks")) {
          for (var k : List.of("baseStart", "baseEnd")) {
            boolean start = k.equals("baseStart");
            if (overdue(t, k, now) && !t.has(start ? "started" : "ended"))
              check(
                  p,
                  open,
                  s(t, "id") + k + s(t, k),
                  s(v, "name") + " · " + s(t, "name") + (start ? " start" : " finish"),
                  s(t, k),
                  s(v, "owner"));
          }
        }
    for (var d : rows(p, "docs"))
      if (d.path("required").asBoolean() && !approved(d) && overdue(d, "due", now))
        check(p, open, s(d, "id"), s(d, "title") + " · approval", s(d, "due"), s(d, "owner"));
    if (p.has("syncError")) check(p, open, "sync", "Planisware import", now.toString(), s(p, "pm"));
    for (var a : rows(p, "actions"))
      if (a.path("active").asBoolean() && !open.contains(s(a, "ref")))
        a.put("active", false).put("resolved", now.toString());
  }
}
