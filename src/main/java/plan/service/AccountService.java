package plan.service;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;
import static plan.domain.User.allow;

import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Service;
import plan.config.PlannerSettings;
import plan.domain.JsonSupport;
import plan.domain.User;

@Service
public class AccountService {
  private final PlannerSettings settings;
  private final JsonSupport json;

  public AccountService(PlannerSettings settings, JsonSupport json) {
    this.settings = settings;
    this.json = json;
  }

  public User authenticate(ObjectNode data) {
    String name = s(data, "name"), role = s(data, "role");
    if (!settings.demo()) {
      var account =
          json.parse(settings.accounts().isBlank() ? "{}" : settings.accounts()).path(name);
      allow(
          !s(account, "password").isBlank()
              && java.security.MessageDigest.isEqual(
                  s(account, "password").getBytes(), s(data, "password").getBytes()));
      role = s(account, "role");
    }
    require(!name.isBlank() && ROLES.contains(role), "Check your account");
    return new User(name, role);
  }
}
