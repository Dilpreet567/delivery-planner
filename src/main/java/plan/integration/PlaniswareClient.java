package plan.integration;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;
import static plan.domain.ProjectRules.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.stereotype.Component;
import plan.config.PlannerSettings;
import plan.domain.JsonSupport;

@Component
public class PlaniswareClient {
  private final PlannerSettings settings;
  private final JsonSupport json;
  private final ServletWebServerApplicationContext web;

  public PlaniswareClient(
      PlannerSettings settings, JsonSupport json, ServletWebServerApplicationContext web) {
    this.settings = settings;
    this.json = json;
    this.web = web;
  }

  public void sync(ObjectNode p) {
    boolean mock = settings.mock();
    String endpoint = settings.endpoint();
    require(mock || !endpoint.isBlank(), "Configure PLANISWARE_URL to enable sync");
    try {
      needed(p, "external");
      String scenario = s(p, "mockScenario").isBlank() ? STANDARD : s(p, "mockScenario");
      if (mock)
        require(
            SCENARIOS.contains(scenario) && PROJECT.equals(s(p, "external")),
            "Invalid mock mapping");
      var uri =
          mock
              ? URI.create(
                  MOCK_ORIGIN
                      + web.getWebServer().getPort()
                      + MOCK_PATH
                      + "/"
                      + PROJECT
                      + "/allocations?scenario="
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
      var builder = HttpRequest.newBuilder(uri).timeout(FETCH_TIMEOUT);
      if (!mock) builder.header("Authorization", "Bearer " + settings.token());
      var request = builder.build();
      var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
      require(response.statusCode() == 200, "Import failed");
      var payload = json.parse(response.body());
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
                      : a.path("percent").asDouble(-1)
                          * a.path("dayHours").asDouble(DAY_HOURS)
                          / 100;
              require(
                  !slots.has(day) && hours >= 0 && hours <= DAY_HOURS,
                  "Invalid or repeated work day");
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
}
