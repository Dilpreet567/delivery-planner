package plan;

import static org.junit.jupiter.api.Assertions.*;
import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.obj;

import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import plan.persistence.ProjectStore;
import plan.persistence.repository.NoticeRepository;

@EnabledIfEnvironmentVariable(named = "PLANNER_TEST_URL", matches = "jdbc:postgresql:.*")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.datasource.url=${PLANNER_TEST_URL}",
      "planner.demo=false",
      "planner.smtp-host=",
      "planner.startup-ms=3600000",
      "spring.flyway.baseline-on-migrate=false"
    })
@Transactional
class PostgresPersistenceTest {
  @Autowired ProjectStore store;
  @Autowired NoticeRepository notices;
  @Autowired Flyway flyway;

  @Test
  void migrationsJsonSnapshotsAndNoticeDeduplication() {
    flyway.validate();
    assertNotNull(flyway.info().current());
    String id = UUID.randomUUID().toString();
    var document = obj().put("id", id).put("revision", 1).put("forecast", "2027-01-01");
    store.append(id, 1, "test", "create", document);
    var updated = store.lock(id).put("revision", 2).put("forecast", "2027-02-01");
    store.append(id, 2, "test", "update", updated);
    assertEquals(1, notices.enqueue(id, id, "qa@example.invalid", "test", "body", PREVIEW));
    assertEquals(0, notices.enqueue(id, id, "qa@example.invalid", "test", "body", PREVIEW));
    assertEquals(1, notices.findByProjectOrderByCreatedDesc(id).size());
    assertEquals("2027-02-01", store.history(id).getFirst().getForecast());
    assertEquals(document, store.snapshot(id, 1));
    assertEquals(updated, store.read(id));
  }
}
