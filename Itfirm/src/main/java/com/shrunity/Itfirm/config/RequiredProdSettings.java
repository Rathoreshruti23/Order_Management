package com.shrunity.Itfirm.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Stops prod from starting without its secrets, and names the missing ones. Otherwise a forgotten DB_PASSWORD,
 * for example, looks like a wrong password. Runs before anything connects to the database.
 */
@Component
@Profile("prod")
public class RequiredProdSettings implements BeanFactoryPostProcessor, EnvironmentAware {

    // Property in application-prod.properties -> the environment variable it comes from
    private static final Map<String, String> REQUIRED = Map.of(
            "spring.datasource.url", "DB_URL",
            "spring.datasource.username", "DB_USERNAME",
            "spring.datasource.password", "DB_PASSWORD",
            "jwt.secret", "JWT_SECRET");

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory beanFactory) {
        // Reads settings the way Spring Boot does, so a password may contain ${
        Binder settings = Binder.get(environment);
        List<String> missing = REQUIRED.entrySet().stream()
                .filter(e -> isMissing(settings.bind(e.getKey(), String.class).orElse(""), e.getValue()))
                .map(Map.Entry::getValue).sorted().toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Set these environment variables before starting in prod: "
                    + String.join(", ", missing));
        }
    }

    // Spring leaves the placeholder as it is when the variable isn't set
    private static boolean isMissing(String value, String variable) {
        return value.isBlank() || value.equals("${" + variable + "}");
    }
}
