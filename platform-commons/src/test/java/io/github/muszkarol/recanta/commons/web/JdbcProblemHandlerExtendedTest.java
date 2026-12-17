package io.github.muszkarol.recanta.commons.web;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.ServletException;
import java.sql.SQLException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@Tag("extended")
class JdbcProblemHandlerExtendedTest {

    @RestController
    static class Failing {

        @GetMapping("/fail/{state}")
        String fail(@PathVariable String state) {
            SQLException cause = new SQLException("ERROR: invalid byte sequence for encoding \"UTF8\": 0x00",
                    state.equals("none") ? null : state);
            throw new DataIntegrityViolationException("PreparedStatementCallback; bad SQL", cause);
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new Failing())
            .setControllerAdvice(new RecantaProblemHandler(), new JdbcProblemHandler()).build();

    @ParameterizedTest
    @ValueSource(strings = {"22001", "22021", "22P05"})
    void answersUnstorableTextWithABadRequest(String state) throws Exception {
        mvc.perform(get("/fail/" + state))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("0x00"))))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("SQL"))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"23502", "23503", "23514", "22012", "none"})
    void leavesOtherViolationsToTheRemainingResolvers(String state) {
        assertThatThrownBy(() -> mvc.perform(get("/fail/" + state)))
                .isInstanceOf(ServletException.class)
                .hasRootCauseInstanceOf(SQLException.class);
    }
}
