package com.weftiq.server;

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
class WeftiqApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void systemInfoReturnsCommunityEditionMetadata() throws Exception {
        mockMvc.perform(get("/api/v1/system/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.edition.edition").value("CE"))
                .andExpect(jsonPath("$.edition.displayName").value("Weftiq Community"))
                .andExpect(jsonPath("$.channels[0]").value("web_widget"));
    }
}
