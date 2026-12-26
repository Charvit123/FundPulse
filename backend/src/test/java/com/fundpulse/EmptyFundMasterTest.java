package com.fundpulse;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** The migrations must not bring any funds. */
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Transactional
class EmptyFundMasterTest {

    @Autowired
    MockMvc mvc;

    @Test
    void hasNoFundsAfterMigration() throws Exception {
        expectNoFunds(mvc);
    }

    static void expectNoFunds(MockMvc mvc) throws Exception {
        for (String path : new String[]{"/api/v1/funds", "/api/v1/amcs", "/api/v1/fund-categories"}) {
            mvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data").isEmpty())
                    .andExpect(jsonPath("$.meta.demo").value(false))
                    .andExpect(jsonPath("$.meta.sources").isEmpty());
        }
    }
}
