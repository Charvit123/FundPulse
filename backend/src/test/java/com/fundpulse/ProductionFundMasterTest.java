package com.fundpulse;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.DataProviders;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Invented funds must not appear in production, even if someone loads them into its database. */
@SpringBootTest
@ActiveProfiles({"test", "prod"})
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Transactional
@Sql("/fixtures/fund-master.sql")
class ProductionFundMasterTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    DataProviders providers;

    @Test
    void hidesInventedFunds() throws Exception {
        EmptyFundMasterTest.expectNoFunds(mvc);
    }

    /** Even if a database from someone's own computer is copied to a server. */
    @Test
    void ignoresRightsForPrivateUse() {
        assertThat(providers.find("BHARATSTOCK").orElseThrow().rights()).isEmpty();
        assertThat(providers.displayable()).extracting(DataProvider::code).doesNotContain("BHARATSTOCK");
    }
}
