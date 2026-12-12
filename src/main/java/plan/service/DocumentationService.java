package plan.service;

import static plan.config.PlannerConstants.*;
import static plan.domain.Engine.*;
import static plan.domain.ProjectRules.*;
import static plan.domain.User.allow;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.time.Instant;
import org.springframework.stereotype.Service;
import plan.domain.Engine;
import plan.domain.User;

@Service
public class DocumentationService {
  void apply(ObjectNode p, String op, ObjectNode d, User u, String ref, boolean manager) {
    switch (op) {
      case "document" -> {
        needed(d, "title owner reviewer due");
        date(d, "due");
        var doc =
            ref.isEmpty()
                ? p.withArray("docs").addObject().put("id", id()).put("status", MISSING)
                : find(p, "docs", ref);
        if (!ref.isEmpty()) doc.put("status", MISSING).remove("url");
        copy(doc, d, "title owner reviewer required due scope");
        p.put("confirmed", false);
      }
      case "confirm" -> {
        allow(u.admin());
        require(p.path("docs").size() > 0, "Add documents before confirming coverage");
        p.put("confirmed", true).put("confirmedBy", u.name());
      }
      case "evidence", "review" -> {
        var doc = find(p, "docs", ref);
        if (op.equals("evidence")) {
          allow(manager || u.name().equalsIgnoreCase(s(doc, "owner")));
          needed(d, "url version");
          var uri = URI.create(s(d, "url"));
          require(
              "https".equals(uri.getScheme()) && uri.getHost() != null,
              "Use an HTTPS evidence link");
          copy(doc, d, "url version");
          doc.put("status", IN_REVIEW);
        } else {
          allow(u.name().equalsIgnoreCase(s(doc, "reviewer")));
          require(s(doc, "status").equals(IN_REVIEW), "Submit evidence first");
          if (!d.path("approve").asBoolean()) needed(d, "comment");
          doc.put("status", d.path("approve").asBoolean() ? APPROVED : CHANGES_REQUESTED);
        }
        doc.withArray("history")
            .addObject()
            .put("actor", u.name())
            .put("at", Instant.now().toString())
            .put("url", s(doc, "url"))
            .put("version", s(doc, "version"))
            .put("status", s(doc, "status"))
            .put("comment", s(d, "comment"));
      }
      case "close" -> {
        allow(u.admin());
        require(ready(p), "Confirm the checklist and approve all required revisions");
        require(
            p.has("baseline") && s(p, "state").equals(APPROVED) && !phases(p).isEmpty(),
            "An approved plan is required");
        for (var v : rows(p, "services"))
          if (active(v) && v.path("required").asBoolean())
            require(rows(v, "tasks").stream().allMatch(Engine::done), "Finish required work first");
        p.put("state", COMPLETE).put("actual", today(p).toString());
      }
      case "reopen" -> {
        allow(u.admin());
        p.put("state", APPROVED).remove("actual");
      }
      default -> throw new IllegalArgumentException("Invalid operation");
    }
  }
}
