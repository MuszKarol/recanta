package io.github.muszkarol.recanta.commons.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.muszkarol.recanta.commons.error.ErrorKind;
import io.github.muszkarol.recanta.commons.error.ProblemCode;
import io.github.muszkarol.recanta.commons.error.RecantaException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.ResourceAccessException;

class RecantaProblemHandlerTest {

    enum Code implements ProblemCode {
        TEMPLATE_MISSING;

        @Override
        public ErrorKind kind() {
            return ErrorKind.NOT_FOUND;
        }
    }

    static class TestException extends RecantaException {

        private static final long serialVersionUID = 1L;

        TestException(String message) {
            super(message);
        }

        @Override
        public Code code() {
            return Code.TEMPLATE_MISSING;
        }
    }

    record Draft(@NotBlank String subject) {}

    @RestController
    static class TestController {

        @GetMapping("/domain")
        String domain() {
            throw new TestException("No approved template for LEAK");
        }

        @GetMapping("/upstream")
        String upstream() {
            throw new ResourceAccessException("Connection refused");
        }

        @GetMapping("/duplicate")
        String duplicate() {
            throw new DuplicateKeyException("duplicate key value violates unique constraint \"grants_pkey\"");
        }

        @PostMapping("/drafts")
        String draft(@Valid @RequestBody Draft draft) {
            return draft.subject();
        }
    }

    private final MockMvc mvc = mvc();

    private static MockMvc mvc() {
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        return MockMvcBuilders.standaloneSetup(new TestController())
                .setControllerAdvice(new RecantaProblemHandler(), new JdbcProblemHandler())
                .setValidator(validator)
                .build();
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void answersDomainExceptionsWithTheirStatusAndCode() throws Exception {
        mvc.perform(get("/domain"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("TEMPLATE_MISSING"))
                .andExpect(jsonPath("$.detail").value("No approved template for LEAK"));
    }

    @Test
    void answersUnreachableDownstreamWithServiceUnavailable() throws Exception {
        mvc.perform(get("/upstream"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("UPSTREAM_UNAVAILABLE"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("refused"))));
    }

    @Test
    void answersDuplicateKeysWithConflictWithoutTheSqlMessage() throws Exception {
        mvc.perform(get("/duplicate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("grants_pkey"))));
    }

    @Test
    void listsTheFieldsThatFailedValidation() throws Exception {
        mvc.perform(post("/drafts").contentType(MediaType.APPLICATION_JSON).content("{\"subject\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID"))
                .andExpect(jsonPath("$.errors[0].field").value("subject"));
    }

    @Test
    void answersMalformedJsonWithBadRequest() throws Exception {
        mvc.perform(post("/drafts").contentType(MediaType.APPLICATION_JSON).content("{\"subject\":"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void carriesTheTraceIdOfTheRequest() throws Exception {
        MDC.put("traceId", "4bf92f3577b34da6a3ce929d0e0e4736");

        mvc.perform(get("/domain"))
                .andExpect(jsonPath("$.traceId").value("4bf92f3577b34da6a3ce929d0e0e4736"));
    }
}
