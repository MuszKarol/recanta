package io.github.muszkarol.recanta.commons.web;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ProblemAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ResponseEntityExceptionHandler.class)
    RecantaProblemHandler recantaProblemHandler() {
        return new RecantaProblemHandler();
    }

    @Bean
    UnexpectedErrorResolver unexpectedErrorResolver() {
        return new UnexpectedErrorResolver();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.dao.DuplicateKeyException")
    static class Jdbc {

        @Bean
        JdbcProblemHandler jdbcProblemHandler() {
            return new JdbcProblemHandler();
        }
    }
}
