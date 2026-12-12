package plan.config;

import java.time.Duration;
import java.util.List;

public final class PlannerConstants {
  public static final String NOTICE_PREFIX = "[Urgent] ",
      DEFAULT_USER_EMAIL = "pmo@example.invalid";
  public static final String DEMO_SPONSOR = "Product Operations", DEMO_PM = "Jordan Lee";
  public static final List<String> DEMO_OWNERS = List.of("Priya Shah", "Sam Rivera", "Casey Bell");
  public static final List<String> DEMO_ROLES = List.of("Cloud", "Engineering", "QA", "Release");
  public static final List<Integer> PHASE_DURATIONS = List.of(4, 9, 6, 3),
      PHASE_OFFSETS = List.of(0, 4, 13, 19);
  public static final int DEMO_LEAD_DAYS = 24, DEMO_TARGET_DAYS = 28, STAGGER_DAYS = 3;
  public static final List<String> REQUIRED_DOCUMENTS =
      List.of(
          "Project brief",
          "Architecture and ERD",
          "Infrastructure checklist",
          "Verification report",
          "Deployment and rollback plan",
          "Operations handover");
  public static final int REDUCED_PERCENT = 25, STANDARD_PERCENT = 50, FULL_PERCENT = 100;
  public static final double GATEWAY_DAILY_HOURS = 5.6;

  private PlannerConstants() {}

  public static final String API = "/api",
      SESSION_USER = "user",
      MOCK_PATH = API + "/mock/planisware/projects";
  public static final int DAY_HOURS = 8,
      WORK_DAYS = 5,
      FORECAST_DAYS = 1826,
      MAX_VARIANCE = 10000,
      MIN_YEAR = 1900,
      MAX_YEAR = 2200,
      MOCK_DAYS = 84;
  public static final double CAPACITY_TOLERANCE = 0.0001, EFFORT_TOLERANCE = 0.00001;
  public static final Duration STALE_AFTER = Duration.ofDays(1),
      SYNC_PERIOD = Duration.ofHours(1),
      FETCH_TIMEOUT = Duration.ofSeconds(12),
      RETRY_DELAY = Duration.ofMinutes(5);
  public static final int BATCH_SIZE = 10, MAX_ATTEMPTS = 5;
  public static final String DEFAULT_SENDER = "planner@localhost",
      MOCK_ORIGIN = "http://127.0.0.1:",
      WORK_PATTERN = "WORK-[0-5]-[0-3]";
  public static final String PMO = "PMO";
  public static final String PM = "PM";
  public static final String OWNER = "Owner";
  public static final String LEADERSHIP = "Leadership";
  public static final String DRAFT = "Draft";
  public static final String APPROVED = "Approved";
  public static final String SUBMITTED = "Submitted";
  public static final String COMPLETE = "Complete";
  public static final String COMPLETED = "Completed";
  public static final String PLANNED = "Planned";
  public static final String IN_PROGRESS = "In progress";
  public static final String AT_RISK = "At risk";
  public static final String UNSCHEDULED = "Unscheduled";
  public static final String BLOCKED = "Blocked";
  public static final String URGENT = "Urgent";
  public static final String MISSING = "Missing";
  public static final String IN_REVIEW = "In review";
  public static final String CHANGES_REQUESTED = "Changes requested";
  public static final String NEW_SERVICE = "New";
  public static final String REUSED = "Reused";
  public static final String CLOSED = "Closed";
  public static final String OPEN = "Open";
  public static final String PREVIEW = "Preview";
  public static final String QUEUED = "Queued";
  public static final String FAILED = "Failed";
  public static final String SENT = "Sent";
  public static final String DEMO_ADMIN = "Alex Morgan";
  public static final String DEMO_PROJECT = "Customer onboarding";
  public static final String STANDARD = "standard";
  public static final String REDUCED = "reduced";
  public static final String RECOVERY = "recovery";
  public static final String OUTAGE = "outage";
  public static final String DUPLICATE = "duplicate";
  public static final String MISSING_FEED = "missing";
  public static final String PAYMENTS_QA = "WORK-2-2";
  public static final String GATEWAY_QA = "WORK-5-2";
  public static final String PROJECT = "ONBOARDING";
  public static final List<String> SCENARIOS =
      List.of(STANDARD, REDUCED, RECOVERY, MISSING_FEED, DUPLICATE, OUTAGE);
  public static final List<String> SERVICES =
      List.of(
          "Identity", "Customer profile", "Payments", "Messaging", "Audit log", "Account gateway");
  public static final List<String> PHASES =
      List.of("Infrastructure", "Development", "Verification", "Deployment");

  public static final String DETAILS =
      "name introduction outcome sponsor pm target start zone email members holidays external";

  public static final List<String> ROLES = List.of(PMO, PM, LEADERSHIP, OWNER);
  public static final List<String> HEALTH_ORDER =
      List.of(COMPLETED, PLANNED, IN_PROGRESS, AT_RISK, UNSCHEDULED, BLOCKED, URGENT);
  public static final List<String> SCOPED_UPDATES =
      List.of("progress", "evidence", "review", "estimate");
  public static final List<String> SCOPE_CHANGES = List.of("edit", "archive", "service");
  public static final List<String> PROGRESS_MODES = List.of("start", "update", "finish");
}
