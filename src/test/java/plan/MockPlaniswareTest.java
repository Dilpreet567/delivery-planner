package plan;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import plan.config.PlannerSettings;
import plan.controller.MockPlanisware;
import plan.service.MockAllocationService;

class MockPlaniswareTest {
  @Test
  void noMockDataWhenIntegrationNotInDemoMode() throws Exception {
    for (boolean demo : new boolean[] {true, false}) {
      var mvc =
          MockMvcBuilders.standaloneSetup(
                  new MockPlanisware(
                      new PlannerSettings(
                          demo, demo ? "https://example.invalid" : "", "", "", "", "", ""),
                      new MockAllocationService()))
              .build();
      mvc.perform(get("/api/mock/planisware/projects")).andExpect(status().isNotFound());
      mvc.perform(get("/api/mock/planisware/projects/ONBOARDING/allocations"))
          .andExpect(status().isNotFound());
    }
  }
}
