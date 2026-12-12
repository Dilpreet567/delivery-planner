package plan.domain;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Arrays;

public record User(String name, String role) {
  public boolean admin() {
    return role.equals(PMO);
  }

  public boolean manage(JsonNode p) {
    return admin() || role.equals(PM) && name.equalsIgnoreCase(s(p, "pm"));
  }

  public boolean see(JsonNode p) {
    return admin()
        || role.equals(LEADERSHIP)
        || manage(p)
        || rows(p, "services").stream()
            .anyMatch(v -> active(v) && name.equalsIgnoreCase(s(v, "owner")))
        || rows(p, "docs").stream()
            .anyMatch(
                d ->
                    name.equalsIgnoreCase(s(d, "reviewer")) || name.equalsIgnoreCase(s(d, "owner")))
        || Arrays.stream(s(p, "members").split(",")).anyMatch(v -> v.trim().equalsIgnoreCase(name));
  }

  public static void allow(boolean ok) {
    if (!ok) throw new SecurityException("Access denied");
  }
}
