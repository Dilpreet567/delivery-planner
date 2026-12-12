package plan.controller;

import static plan.config.PlannerConstants.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import plan.config.PlannerSettings;
import plan.domain.User;
import plan.service.AccountService;

@RestController
@RequestMapping(API)
public class SessionController {
  private final AccountService accounts;
  private final SessionUser sessions;
  private final PlannerSettings settings;

  public SessionController(
      AccountService accounts, PlannerSettings settings, SessionUser sessions) {
    this.sessions = sessions;
    this.accounts = accounts;
    this.settings = settings;
  }

  @GetMapping("/session")
  Map<String, Object> session(HttpSession session) {
    return Map.of(
        "demo",
        settings.demo(),
        "user",
        sessions.user(session),
        "configured",
        settings.mock() || !settings.endpoint().isBlank(),
        "mock",
        settings.mock(),
        "smtp",
        settings.mailEnabled());
  }

  @PostMapping("/login")
  void login(@RequestBody ObjectNode data, HttpServletRequest request) {
    User user = accounts.authenticate(data);
    request.getSession().invalidate();
    request.getSession(true).setAttribute(SESSION_USER, user);
  }

  @PostMapping("/logout")
  void logout(@RequestBody ObjectNode data, HttpSession session) {
    session.invalidate();
  }
}
