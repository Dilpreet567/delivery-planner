package plan.controller;

import static plan.config.PlannerConstants.*;

import java.time.DateTimeException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiErrors {
  @ExceptionHandler({IllegalArgumentException.class, DateTimeException.class})
  @ResponseStatus(HttpStatus.BAD_REQUEST)
  Map<String, String> problem(Exception e) {
    return Map.of("message", e.getMessage());
  }

  @ExceptionHandler(SecurityException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  Map<String, String> forbidden(SecurityException ex) {
    return Map.of("message", "Access denied");
  }
}
