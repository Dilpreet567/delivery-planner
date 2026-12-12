package plan.domain;

import static plan.config.PlannerConstants.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

@Component
public class JsonSupport {
  private final ObjectMapper json;

  public JsonSupport(ObjectMapper json) {
    this.json = json;
  }

  public ObjectNode parse(String raw) {
    try {
      return (ObjectNode) json.readTree(raw);
    } catch (Exception e) {
      throw new IllegalArgumentException("Invalid JSON");
    }
  }
}
