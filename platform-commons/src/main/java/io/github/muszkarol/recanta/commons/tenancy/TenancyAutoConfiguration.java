package io.github.muszkarol.recanta.commons.tenancy;

import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.kafka.listener.RecordInterceptor;
import org.springframework.security.oauth2.jwt.Jwt;

/** Row level security as a second line of tenant isolation; see ADR 0031. */
@AutoConfiguration(beforeName = "org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration")
@ConditionalOnProperty(name = "recanta.tenancy.row-security", havingValue = "true", matchIfMissing = true)
public class TenancyAutoConfiguration {

    /** Spring Security's filter chain runs at -100, so the token is known by now. */
    static final int FILTER_ORDER = 0;

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(DelegatingDataSource.class)
    static class Jdbc {

        @Bean
        static BeanPostProcessor tenantAwareDataSources() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    return bean instanceof DataSource ds && !(bean instanceof TenantAwareDataSource)
                            ? new TenantAwareDataSource(ds) : bean;
                }
            };
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(Jwt.class)
    static class Web {

        @Bean
        FilterRegistrationBean<TenantBindingFilter> tenantBindingFilter() {
            var registration = new FilterRegistrationBean<>(new TenantBindingFilter());
            registration.setOrder(FILTER_ORDER);
            return registration;
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(RecordInterceptor.class)
    static class Kafka {

        @Bean
        RecordInterceptor<Object, Object> tenantRecordInterceptor() {
            return new TenantRecordInterceptor();
        }
    }
}
