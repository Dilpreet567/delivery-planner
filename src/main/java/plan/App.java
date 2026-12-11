package plan;

import static plan.Engine.*;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.*;
import jakarta.servlet.http.*;
import java.net.*;
import java.net.http.*;
import java.time.*;
import java.util.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@SpringBootApplication
@EnableScheduling
@RestController
@RequestMapping("/api")
public class App implements ApplicationRunner {
  final JdbcTemplate db;
  final ObjectMapper json;
  final MailSender mail;

  static String env(String key, String fallback) {
    return System.getenv().getOrDefault(key, fallback);
  }

  final boolean demo = "true".equals(env("DEMO", "false"));
  final String endpoint = env("PLANISWARE_URL", "");
  final boolean mock = MockPlanisware.enabled();

  @org.springframework.beans.factory.annotation.Autowired
  org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext web;

  final String host = env("APP_URL", "http://localhost:3000");

  public App(JdbcTemplate db, ObjectMapper json, MailSender mail) {
    this.db = db;
    this.json = json;
    this.mail = mail;
  }

  public static void main(String[] args) {
    SpringApplication.run(App.class, args);
  }

  ObjectNode parse(String raw) {
    try {
      return (ObjectNode) json.readTree(raw);
    } catch (Exception e) {
      throw new IllegalArgumentException("Invalid JSON");
    }
  }

  @ExceptionHandler({IllegalArgumentException.class, DateTimeException.class})
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  Map<String, String> problem(Exception e) {
    return Map.of("message", e.getMessage());
  }

  record User(String name, String role) {
    boolean admin() {
      return role.equals("PMO");
    }

    boolean manage(JsonNode p) {
      return admin() || role.equals("PM") && name.equalsIgnoreCase(s(p, "pm"));
    }

    boolean see(JsonNode p) {
      return admin()
          || role.equals("Leadership")
          || manage(p)
          || rows(p, "services").stream()
              .anyMatch(v -> active(v) && name.equalsIgnoreCase(s(v, "owner")))
          || rows(p, "docs").stream()
              .anyMatch(
                  d ->
                      name.equalsIgnoreCase(s(d, "reviewer"))
                          || name.equalsIgnoreCase(s(d, "owner")))
          || Arrays.stream(s(p, "members").split(","))
              .anyMatch(v -> v.trim().equalsIgnoreCase(name));
    }
  }

  static void allow(boolean ok) {
    if (!ok) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied");
  }

  User user(HttpSession session) {
    User u = (User) session.getAttribute("user");
    if (u == null && demo) return new User("Alex Morgan", "PMO");
    if (u == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    return u;
  }

  @GetMapping("/session")
  Map<String, Object> session(HttpSession h) {
    return Map.of(
        "demo",
        demo,
        "user",
        user(h),
        "configured",
        !endpoint.isBlank() || mock,
        "mock",
        mock,
        "smtp",
        !demo && !env("SMTP_HOST", "").isEmpty());
  }

  @PostMapping("/login")
  void login(@RequestBody ObjectNode data, HttpServletRequest r) {
    String name = s(data, "name"), role = s(data, "role");
    if (!demo) {
      var account =
          parse(env("PLANNER_ACCOUNTS", "{}").isBlank() ? "{}" : env("PLANNER_ACCOUNTS", "{}"))
              .path(name);
      allow(
          !s(account, "password").isBlank()
              && java.security.MessageDigest.isEqual(
                  s(account, "password").getBytes(), s(data, "password").getBytes()));
      role = s(account, "role");
    }
    require(
        !name.isBlank() && List.of("PMO", "Leadership", "PM", "Owner").contains(role),
        "Check your account");
    r.getSession().invalidate();
    r.getSession(true).setAttribute("user", new User(name, role));
  }

  @PostMapping("/logout")
  void logout(@RequestBody ObjectNode b, HttpSession h) {
    h.invalidate();
  }

  List<ObjectNode> all() {
    return db.query(
        "select data from projects order by data->>'name'", (r, i) -> parse(r.getString(1)));
  }

  ObjectNode load(String key) {
    return db
        .query(
            "select data from projects where id=? for update", (r, i) -> parse(r.getString(1)), key)
        .stream()
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Project missing"));
  }

  @GetMapping("/projects")
  List<ObjectNode> list(HttpSession h) {
    var u = user(h);
    return all().stream()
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
                              .isBefore(Instant.now().minusSeconds(86400)));
            })
        .toList();
  }

  @GetMapping("/projects/{key}/log")
  Map<String, Object> log(@PathVariable String key, HttpSession h) {
    var u = user(h);
    allow(u.see(load(key)));
    return Map.of(
        "history",
        db.queryForList(
            "select revision,actor,event,recorded,snapshot->>'forecast' as forecast from history"
                + " where project=? order by revision desc",
            key),
        "mail",
        db.queryForList(
            "select subject,state,created,attempts,recipient,body from notices where project=?"
                + " order by created desc",
            key));
  }

  @GetMapping("/projects/{key}/history/{ver}")
  ObjectNode snapshot(@PathVariable String key, @PathVariable long ver, HttpSession h) {
    allow(user(h).see(load(key)));
    return parse(
        db.queryForObject(
            "select snapshot from history where project=? and revision=?", String.class, key, ver));
  }

  static void copy(ObjectNode to, JsonNode data, String fields) {
    for (String k : fields.split(" ")) if (data.has(k)) to.set(k, data.get(k));
  }

  static void needed(JsonNode n, String fields) {
    for (String f : fields.split(" ")) require(!s(n, f).isBlank(), "Required field: " + f);
  }

  static void validateProject(ObjectNode p) {
    needed(p, "name start target zone pm");
    require(!date(p, "start").isAfter(date(p, "target")), "Target must follow start");
    require(
        date(p, "start").getYear() >= 1900 && date(p, "target").getYear() < 2200,
        "Use dates between 1900 and 2199");
    for (String holiday : s(p, "holidays").split("[, ]+"))
      if (!holiday.isBlank()) LocalDate.parse(holiday);
    today(p);
    require(s(p, "email").matches("[^\\s,@;]+@[^\\s,@;]+\\.[^\\s,@;]+"), "Enter a valid PMO email");
  }

  static final String DETAILS =
      "name introduction outcome sponsor pm target start zone email members holidays external";

  static ObjectNode project(JsonNode data) {
    var p = obj().put("id", id()).put("revision", 0).put("state", "Draft");
    copy(p, data, DETAILS);
    validateProject(p);
    for (String k : List.of("services", "docs", "actions", "baselines")) p.putArray(k);
    return p;
  }

  static void validateHours(JsonNode t) {
    needed(t, "name role estimate remaining weekly");
    for (String k : List.of("estimate", "remaining", "weekly"))
      require(t.path(k).isNumber() && t.path(k).asDouble() >= 0, "Hours must be nonnegative");
    if (t.path("estimate").asDouble() == 0) needed(t, "reason");
  }

  static void changeService(ObjectNode p, ObjectNode data) {
    needed(data, "name owner team scope kind");
    String key = s(data, "id");
    require(List.of("New", "Reused").contains(s(data, "kind")), "Choose New or Reused");
    for (var v : rows(p, "services"))
      require(
          key.equals(s(v, "id")) || !s(v, "name").equalsIgnoreCase(s(data, "name")),
          "Duplicate service name");
    var v =
        key.isBlank()
            ? p.withArray("services").addObject().put("id", id())
            : find(p, "services", key);
    if (s(data, "kind").equals("Reused")) needed(data, "version");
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

  static void baseline(ObjectNode p, User u, String reason) {
    needed(p, "introduction outcome sponsor forecast");
    require(!reason.isBlank(), "Provide the approval reason");
    int version = p.path("baselines").size() + 1;
    for (var t : phases(p)) {
      needed(t, "from to");
      t.put("baseStart", s(t, "from")).put("baseEnd", s(t, "to"));
    }
    p.put("baseline", s(p, "forecast")).put("state", "Approved");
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

  @PostMapping("/projects")
  @Transactional
  ObjectNode create(@RequestBody ObjectNode data, HttpSession h) {
    var u = user(h);
    var p = project(data);
    allow(u.manage(p));
    save(p, u.name(), "Project created");
    return p;
  }

  @PostMapping("/projects/{key}/{op}")
  @Transactional
  ObjectNode command(
      @PathVariable String key, @PathVariable String op, @RequestBody ObjectNode d, HttpSession h) {
    var u = user(h);
    var p = load(key);
    allow(u.see(p) && !u.role().equals("Leadership"));
    require(
        p.path("revision").asLong() == d.path("revision").asLong(),
        "Project updated elsewhere. Refresh and retry.");
    String ref = s(d, "id");
    boolean manager = u.manage(p);
    if (!List.of("progress", "evidence", "review", "estimate").contains(op)) allow(manager);
    require(!s(p, "state").equals("Complete") || op.equals("reopen"), "Project is closed");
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
        p.put("state", "Submitted");
      }
      case "approve" -> {
        allow(u.admin());
        require(s(p, "state").equals("Submitted"), "Submit the plan first");
        baseline(p, u, s(d, "reason"));
      }
      case "estimate" -> {
        var v = find(p, "services", s(d, "service"));
        allow(manager || s(v, "owner").equalsIgnoreCase(u.name()));
        var t = find(v, "tasks", ref);
        require(!done(t), "Phase already complete");
        copy(t, d, "estimate remaining reason");
        validateHours(t);
        p.put("state", "Draft");
      }
      case "progress" -> {
        var v = find(p, "services", s(d, "service"));
        allow(manager || s(v, "owner").equalsIgnoreCase(u.name()));
        var t = find(v, "tasks", ref);
        require(!done(t), "Phase already complete");
        require(List.of("start", "update", "finish").contains(s(d, "mode")), "Choose an update");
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
      case "scenario" -> {
        var t = phases(p).stream().filter(x -> s(x, "id").equals(ref)).findFirst().orElseThrow();
        t.remove("slots");
        copy(t, d, "weekly");
        validateHours(t);
        forecast(p);
        return p;
      }
      case "document" -> {
        needed(d, "title owner reviewer due");
        date(d, "due");
        var doc =
            ref.isEmpty()
                ? p.withArray("docs").addObject().put("id", id()).put("status", "Missing")
                : find(p, "docs", ref);
        if (!ref.isEmpty()) doc.put("status", "Missing").remove("url");
        copy(doc, d, "title owner reviewer required due scope");
        p.put("confirmed", false);
      }
      case "confirm" -> {
        allow(u.admin());
        require(p.path("docs").size() > 0, "Add documents before confirming coverage");
        p.put("confirmed", true).put("confirmedBy", u.name());
      }
      case "evidence", "review" -> {
        var doc = find(p, "docs", ref);
        if (op.equals("evidence")) {
          allow(manager || u.name().equalsIgnoreCase(s(doc, "owner")));
          needed(d, "url version");
          var uri = URI.create(s(d, "url"));
          require(
              "https".equals(uri.getScheme()) && uri.getHost() != null,
              "Use an HTTPS evidence link");
          copy(doc, d, "url version");
          doc.put("status", "In review");
        } else {
          allow(u.name().equalsIgnoreCase(s(doc, "reviewer")));
          require(s(doc, "status").equals("In review"), "Submit evidence first");
          if (!d.path("approve").asBoolean()) needed(d, "comment");
          doc.put("status", d.path("approve").asBoolean() ? "Approved" : "Changes requested");
        }
        doc.withArray("history")
            .addObject()
            .put("actor", u.name())
            .put("at", Instant.now().toString())
            .put("url", s(doc, "url"))
            .put("version", s(doc, "version"))
            .put("status", s(doc, "status"))
            .put("comment", s(d, "comment"));
      }
      case "close" -> {
        allow(u.admin());
        require(ready(p), "Confirm the checklist and approve all required revisions");
        require(
            p.has("baseline") && s(p, "state").equals("Approved") && !phases(p).isEmpty(),
            "An approved plan is required");
        for (var v : rows(p, "services"))
          if (active(v) && v.path("required").asBoolean())
            require(rows(v, "tasks").stream().allMatch(Engine::done), "Finish required work first");
        p.put("state", "Complete").put("actual", today(p).toString());
      }
      case "reopen" -> {
        allow(u.admin());
        p.put("state", "Approved").remove("actual");
      }
      case "action" -> {
        var a = find(p, "actions", ref);
        needed(d, "owner due status");
        date(d, "due");
        if (s(d, "status").equals("Closed")) needed(d, "evidence");
        copy(a, d, "owner due cause status evidence");
      }
      case "manual" -> {
        allow(u.admin() && mock && p.has("mockScenario"));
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
        if (mock) {
          String mode = s(d, "scenario").isEmpty() ? "standard" : s(d, "scenario");
          require(MockPlanisware.SCENARIOS.contains(mode), "Unknown sample scenario");
          require(
              s(p, "external").isBlank() || s(p, "external").equals(MockPlanisware.PROJECT),
              "Set the sample project ID to ONBOARDING.");
          require(
              phases(p).stream().anyMatch(t -> s(t, "mapping").matches("WORK-[0-5]-[0-3]")),
              "Map at least one sample work ID before syncing.");
          p.put("external", MockPlanisware.PROJECT);
          p.put("mockScenario", mode);
        }
        p.put("attempted", Instant.now().toString());
        sync(p);
      }
      default -> throw new IllegalArgumentException("Unknown operation");
    }
    if (List.of("edit", "archive", "service").contains(op)) p.put("state", "Draft");
    save(p, u.name(), op + " " + s(d, "name") + s(d, "title") + s(d, "mode"));
    return p;
  }

  void sync(ObjectNode p) {
    require(mock || !endpoint.isBlank(), "Configure PLANISWARE_URL to enable sync");
    try {
      needed(p, "external");
      String scenario = s(p, "mockScenario").isBlank() ? "standard" : s(p, "mockScenario");
      if (mock)
        require(
            MockPlanisware.SCENARIOS.contains(scenario)
                && MockPlanisware.PROJECT.equals(s(p, "external")),
            "Invalid mock mapping");
      var uri =
          mock
              ? URI.create(
                  "http://127.0.0.1:"
                      + web.getWebServer().getPort()
                      + "/api/mock/planisware/projects/ONBOARDING/allocations?scenario="
                      + scenario
                      + "&start="
                      + today(p))
              : URI.create(
                  endpoint.replace(
                      "{project}",
                      URLEncoder.encode(
                          s(p, "external"), java.nio.charset.StandardCharsets.UTF_8)));
      require(
          mock || "https".equals(uri.getScheme()) || "localhost".equals(uri.getHost()),
          "HTTPS required");
      var builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12));
      if (!mock) builder.header("Authorization", "Bearer " + env("PLANISWARE_TOKEN", ""));
      var request = builder.build();
      var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
      require(response.statusCode() == 200, "Import failed");
      var payload = parse(response.body());
      require(payload.path("allocations").isArray(), "Missing allocations");
      var allocations = rows(payload, "allocations");
      Set<List<String>> uniqueRows = new HashSet<>();
      for (var row : allocations) {
        needed(row, "workId date resource");
        require(uniqueRows.add(List.of(s(row, "workId"), s(row, "date"))), "Repeated work day");
      }
      var trial = p.deepCopy();
      Set<String> seen = new HashSet<>();
      int gaps = 0;
      for (var t : phases(trial)) {
        String mapping = s(t, "mapping");
        var slots = t.putObject("slots");
        if (!mapping.isBlank()) {
          require(seen.add(mapping), "Duplicate mapping");
          for (var a : allocations)
            if (mapping.equals(s(a, "workId"))) {
              needed(a, "resource date");
              var day = date(a, "date").toString();
              double hours =
                  a.has("hours")
                      ? a.path("hours").asDouble(-1)
                      : a.path("percent").asDouble(-1) * a.path("dayHours").asDouble(8) / 100;
              require(!slots.has(day) && hours >= 0 && hours <= 8, "Invalid or repeated work day");
              slots.putObject(day).put("resource", s(a, "resource")).put("hours", hours);
            }
        }
        if (slots.isEmpty() && !done(t)) gaps++;
      }
      p.set("services", trial.get("services"));
      p.put("synced", Instant.now().toString()).put("unmapped", gaps);
      p.remove("syncError");
      if (mock) p.put("lastMockScenario", scenario);
      else p.remove(List.of("lastMockScenario", "mockScenario"));
    } catch (Exception ex) {
      p.put(
          "syncError",
          mock
              ? "Mock import failed. Previous allocations retained. Select a valid scenario and"
                  + " sync again."
              : "Import failed. Last successful allocations retained. Check project mapping,"
                  + " credentials and dated rows.");
    }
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
            + host
            + "/?project="
            + s(p, "id");
    db.update(
        "insert into notices(id,project,recipient,subject,body,state) values (?,?,?,?,?,?) on"
            + " conflict do nothing",
        key,
        s(p, "id"),
        s(p, "email"),
        "[Urgent] " + title,
        body,
        demo || env("SMTP_HOST", "").isBlank() ? "Preview" : "Queued");
  }

  void check(ObjectNode p, Set<String> open, String ref, String title, String due, String owner) {
    open.add(ref);
    for (var a : rows(p, "actions"))
      if (ref.equals(s(a, "ref")) && a.path("active").asBoolean()) {
        if (overdue(a, "due", today(p)) && !s(a, "status").equals("Closed"))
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
            .put("status", "Open");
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

  void save(ObjectNode p, String actor, String event) {
    p.put("previous", s(p, "forecast"));
    forecast(p);
    alerts(p);
    long rev = p.path("revision").asLong() + 1;
    p.put("revision", rev);
    String key = s(p, "id");
    db.update(
        "insert into projects values (?,?,?::jsonb) on conflict(id) do update set"
            + " revision=excluded.revision,data=excluded.data",
        key,
        rev,
        p.toString());
    db.update(
        "insert into history(project,revision,actor,event,snapshot) values(?,?,?,?,?::jsonb)",
        key,
        rev,
        actor,
        event,
        p.toString());
  }

  @Scheduled(fixedDelayString = "${CHECK_MS:60000}", initialDelay = 15000)
  @Transactional
  public void tick() {
    for (var row : all()) {
      var p = load(s(row, "id"));
      if (s(p, "state").equals("Complete")) continue;
      var old = p.deepCopy();
      if (((!endpoint.isBlank() && !p.has("mockScenario")) || (mock && p.has("mockScenario")))
          && !s(p, "external").isBlank()
          && (!p.has("attempted")
              || Instant.parse(s(p, "attempted")).isBefore(Instant.now().minusSeconds(3600)))) {
        p.put("attempted", Instant.now().toString());
        sync(p);
      }
      forecast(p);
      alerts(p);
      if (!p.equals(old)) save(p, "Scheduler", "Schedule refresh");
    }
  }

  @Scheduled(fixedDelay = 30000, initialDelay = 15000)
  @Transactional
  public void deliver() {
    if (demo || env("SMTP_HOST", "").isBlank()) return;
    for (var row :
        db.queryForList(
            "select * from notices where state='Queued' and retry<=now() limit 10 for update skip"
                + " locked")) {
      try {
        var m = new SimpleMailMessage();
        m.setFrom(env("SMTP_FROM", "").isBlank() ? "planner@localhost" : env("SMTP_FROM", ""));
        m.setTo((String) row.get("recipient"));
        m.setSubject((String) row.get("subject"));
        m.setText((String) row.get("body"));
        mail.send(m);
        db.update("update notices set state='Sent',attempts=attempts+1 where id=?", row.get("id"));
      } catch (MailException ex) {
        db.update(
            "update notices set attempts=attempts+1,state=case when attempts>=4 then 'Failed' else"
                + " 'Queued' end,retry=now()+interval '5 minutes' where id=?",
            row.get("id"));
      }
    }
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (!demo || !all().isEmpty()) return;
    var today = LocalDate.now(ZoneOffset.UTC);
    var p =
        project(
            obj()
                .put("name", "Customer onboarding")
                .put("start", today.minusDays(24).toString())
                .put("zone", "UTC")
                .put("target", today.plusDays(28).toString())
                .put("pm", "Jordan Lee")
                .put("sponsor", "Product Operations")
                .put("email", "pmo@example.invalid")
                .put("members", "Priya Shah,Sam Rivera,Casey Bell")
                .put(
                    "introduction",
                    "Unify account creation, identity checks and payment setup across the customer"
                        + " journey.")
                .put("outcome", "Launch a single onboarding experience."));
    String[] names = {
      "Identity", "Customer profile", "Payments", "Messaging", "Audit log", "Account gateway"
    };
    for (int i = 0; i < 6; i++) {
      String owner = List.of("Priya Shah", "Sam Rivera", "Casey Bell").get(i % 3);
      var v =
          p.withArray("services")
              .addObject()
              .put("id", id())
              .put("name", names[i])
              .put("owner", owner)
              .put("team", i % 2 == 0 ? "Platform" : "Experience")
              .put("scope", "Integrate " + names[i].toLowerCase() + " into customer registration")
              .put("kind", i == 0 || i == 3 || i == 4 ? "Reused" : "New")
              .put("version", "2.1")
              .put("required", true);
      int k = 0;
      for (String n : List.of("Infrastructure", "Development", "Verification", "Deployment")) {
        int days = new int[] {4, 9, 6, 3}[k];
        int offset = new int[] {0, 4, 13, 19}[k] + i * 3 - 24;
        var t =
            v.withArray("tasks")
                .addObject()
                .put("id", id())
                .put("name", n)
                .put("role", List.of("Cloud", "Engineering", "QA", "Release").get(k))
                .put("estimate", days * 8)
                .put("remaining", days * 8)
                .put("weekly", 40)
                .put("mapping", "WORK-" + i + "-" + k);
        if (offset < 0 && !(i == 2 && k == 2)) {
          t.put("started", today.plusDays(offset).toString());
          if (offset + days <= 0)
            t.put("ended", today.plusDays(offset + days - 1).toString()).put("remaining", 0);
          else t.put("remaining", (days + offset) * 8);
        }
        k++;
      }
    }
    forecast(p);
    baseline(p, new User("Alex Morgan", "PMO"), "Initial release plan");
    var tasks = phases(p);
    tasks.get(10).put("baseStart", today.minusDays(3).toString()).put("weekly", 20);
    tasks.get(22).put("weekly", 28);
    ((ObjectNode) p.path("baselines").get(0)).set("services", p.path("services").deepCopy());
    int i = 0;
    for (String title :
        List.of(
            "Project brief",
            "Architecture and ERD",
            "Infrastructure checklist",
            "Verification report",
            "Deployment and rollback plan",
            "Operations handover")) {
      var doc =
          p.withArray("docs")
              .addObject()
              .put("id", id())
              .put("title", title)
              .put("owner", "Priya Shah")
              .put("reviewer", "Alex Morgan")
              .put("required", true)
              .put("due", today.plusDays(i * 6 - 16).toString())
              .put("status", i < 3 ? "Approved" : "Missing");
      if (i < 3) doc.put("url", "https://example.org/").put("version", "1.0");
      i++;
    }
    p.put("confirmed", true);
    save(p, "Alex Morgan", "Demo release plan");
  }
}
