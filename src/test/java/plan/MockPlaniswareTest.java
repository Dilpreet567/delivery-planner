package plan;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class MockPlaniswareTest {
  @Test
  void noMockDataWhenIntegrationNotInDemoMode() throws Exception {
    if (!MockPlanisware.enabled()) {
      var mvc = MockMvcBuilders.standaloneSetup(new MockPlanisware()).build();
      mvc.perform(get("/api/mock/planisware/projects")).andExpect(status().isNotFound());
      mvc.perform(get("/api/mock/planisware/projects/ONBOARDING/allocations"))
          .andExpect(status().isNotFound());
    }
  }
}
