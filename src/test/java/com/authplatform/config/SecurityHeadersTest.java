package com.authplatform.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// MockMvc requests are not secure by default, like requests behind a TLS-terminating proxy.
// The exact value also pins the absence of includeSubDomains.
@SpringBootTest
@AutoConfigureMockMvc
class SecurityHeadersTest {

    private static final String HSTS = "Strict-Transport-Security";
    private static final String ONE_YEAR_THIS_HOST_ONLY = "max-age=31536000";

    @Autowired MockMvc mockMvc;

    @Test
    void plainRequestGetsHsts() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(header().string(HSTS, ONE_YEAR_THIS_HOST_ONLY));
    }

    @Test
    void rejectedRequestGetsHsts() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HSTS, ONE_YEAR_THIS_HOST_ONLY));
    }

    @Test
    void secureRequestGetsSameHsts() throws Exception {
        mockMvc.perform(get("/actuator/health").secure(true))
                .andExpect(header().string(HSTS, ONE_YEAR_THIS_HOST_ONLY));
    }
}
