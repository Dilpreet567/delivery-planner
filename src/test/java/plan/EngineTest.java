package plan;

import static org.junit.jupiter.api.Assertions.*;
import static plan.domain.Engine.*;

import com.fasterxml.jackson.databind.node.*;
import java.time.*;
import org.junit.jupiter.api.*;

class EngineTest {
  ObjectNode p, t, next;
  LocalDate monday = LocalDate.now(ZoneOffset.UTC).plusWeeks(2).with(DayOfWeek.MONDAY);

  @BeforeEach
  void setUp() {
    p = obj().put("zone", "UTC").put("start", monday.toString());
    t =
        p.withArray("services")
            .addObject()
            .put("required", true)
            .withArray("tasks")
            .addObject()
            .put("id", "a")
            .put("weekly", 20)
            .put("remaining", 16);
    next =
        p.withArray("services")
            .addObject()
            .put("required", true)
            .withArray("tasks")
            .addObject()
            .put("id", "b")
            .put("weekly", 40)
            .put("remaining", 8);
  }

  @Test
  void holidaysAndPropagation() {
    next.withArray("deps").add("a");
    forecast(p);
    assertEquals(monday.plusDays(4), date(p, "forecast"));
    p.put("holidays", monday.plusDays(2).toString());
    forecast(p);
    assertEquals(monday.plusWeeks(1), date(p, "forecast"));
  }

  @Test
  void unavailable() {
    t.put("weekly", 0);
    forecast(p);
    assertEquals("", s(p, "forecast"));
    t.put("weekly", 40).putObject("slots").putObject(monday.toString()).put("hours", 4);
    forecast(p);
    assertTrue(t.has("gap"));
  }

  @Test
  void resourceConflicts() {
    t.put("resource", "Alice").put("weekly", 40);
    next.put("resource", "Alice");
    forecast(p);
    assertEquals("Alice", s(p, "conflicts"));
    assertEquals(monday.plusDays(2), date(next, "from"));
  }

  @Test
  void cycle() {
    next.withArray("deps").add("a");
    t.withArray("deps").add("b");
    assertThrows(IllegalArgumentException.class, () -> forecast(p));
  }

  @Test
  void baselineIsFrozen() {
    p.put("introduction", "Test").put("outcome", "Launch").put("sponsor", "Ops");
    forecast(p);
    plan.domain.ProjectRules.baseline(p, new plan.domain.User("PMO", "PMO"), "approved");
    t.put("weekly", 10);
    forecast(p);
    assertNotEquals(s(p, "forecast"), s(p, "baseline"));
    assertEquals(20, p.at("/baselines/0/services/0/tasks/0/weekly").asInt());
  }

  @Test
  void coverage() {
    assertFalse(ready(p));
    p.put("confirmed", true);
    var d = p.withArray("docs").addObject().put("required", true);
    assertFalse(ready(p));
    d.put("status", "Approved");
    assertTrue(ready(p));
    d.put("status", "In review");
    assertFalse(ready(p));
  }
}
