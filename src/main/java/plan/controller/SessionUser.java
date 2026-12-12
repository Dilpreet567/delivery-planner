package plan.controller;

import static plan.config.PlannerConstants.*;

import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import plan.config.PlannerSettings;
import plan.domain.User;

@Component
public class SessionUser {
  private final PlannerSettings settings;

  public SessionUser(PlannerSettings settings) {
    this.settings = settings;
  }

  public User user(HttpSession session) {
    User u = (User) session.getAttribute(SESSION_USER);
    if (u == null && settings.demo()) return new User(DEMO_ADMIN, PMO);
    if (u == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
    return u;
  }
}
