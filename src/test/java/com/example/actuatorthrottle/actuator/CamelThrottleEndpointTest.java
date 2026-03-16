package com.example.actuatorthrottle.actuator;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CamelThrottleEndpointTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturnResolvedThrottleValuesForAllRoutes() throws Exception {
        mockMvc.perform(get("/actuator/camelthrottle"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.routeCount").value(2))
            .andExpect(jsonPath("$.routes[0].routeId").exists())
            .andExpect(jsonPath("$.routes[0].throttles[0].maxRequestsPropertyKey").exists())
            .andExpect(jsonPath("$.routes[0].throttles[0].maxRequestsResolved").exists())
            .andExpect(jsonPath("$.routes[0].throttles[0].timePeriodMillisPropertyKey").exists())
            .andExpect(jsonPath("$.routes[0].throttles[0].timePeriodMillisResolved").exists());
    }

    @Test
    void shouldFilterByRouteId() throws Exception {
        mockMvc.perform(get("/actuator/camelthrottle").param("routeId", "orders-route"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.routeFilter").value("orders-route"))
            .andExpect(jsonPath("$.routeCount").value(1))
            .andExpect(jsonPath("$.routes[0].routeId").value("orders-route"))
            .andExpect(jsonPath("$.routes[0].throttles[0].maxRequestsPropertyKey").value("throttle.orders.maxRequests"))
            .andExpect(jsonPath("$.routes[0].throttles[0].timePeriodMillisPropertyKey").value("throttle.orders.periodMillis"));
    }
}
