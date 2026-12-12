package plan.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("planner")
public record PlannerSettings(
    boolean demo,
    String endpoint,
    String token,
    String accounts,
    String appUrl,
    String smtpHost,
    String sender) {
  public boolean mock() {
    return demo && endpoint.isBlank();
  }

  public boolean mailEnabled() {
    return !demo && !smtpHost.isBlank();
  }

  public String fromAddress() {
    return sender.isBlank() ? PlannerConstants.DEFAULT_SENDER : sender;
  }

  @Override
  public String toString() {
    return "PlannerSettings[demo=" + demo + ", mock=" + mock() + "]";
  }
}
