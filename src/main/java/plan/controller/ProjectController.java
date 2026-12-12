package plan.controller;

import static plan.config.PlannerConstants.*;

import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.servlet.http.HttpSession;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import plan.service.ProjectService;

@RestController
@RequestMapping(API + "/projects")
public class ProjectController {
  private final ProjectService projects;
  private final SessionUser sessions;

  public ProjectController(ProjectService projects, SessionUser sessions) {
    this.projects = projects;
    this.sessions = sessions;
  }

  @GetMapping
  List<ObjectNode> list(HttpSession h) {
    return projects.list(sessions.user(h));
  }

  @GetMapping("/{key}/log")
  Map<String, Object> log(@PathVariable String key, HttpSession h) {
    return projects.log(key, sessions.user(h));
  }

  @GetMapping("/{key}/history/{ver}")
  ObjectNode snapshot(@PathVariable String key, @PathVariable long ver, HttpSession h) {
    return projects.snapshot(key, ver, sessions.user(h));
  }

  @PostMapping
  ObjectNode create(@RequestBody ObjectNode data, HttpSession h) {
    return projects.create(data, sessions.user(h));
  }

  @PostMapping("/{key}/{op}")
  ObjectNode command(
      @PathVariable String key,
      @PathVariable String op,
      @RequestBody ObjectNode data,
      HttpSession h) {
    return projects.command(key, op, data, sessions.user(h));
  }
}
