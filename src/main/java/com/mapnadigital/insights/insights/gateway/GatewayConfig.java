package com.mapnadigital.insights.insights.gateway;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * Configuration class for proxy routes.
 * This class is annotated with {@code @Configuration} and {@code @ConfigurationProperties} to enable loading of properties with the "proxy" prefix.
 *
 * @author Mohammad Khosrojerdi khosrojerdi.mohammad@gmail.com
 * @since 1.0
 */

@Configuration
@ConfigurationProperties(prefix = "proxy")
public class GatewayConfig {

    /**
     * Map of routes where the key represents the source path and the value represents the target URL.
     */
    private Map<String, String> routes;

    /**
     * Retrieves the map of routes.
     *
     * @return the map of routes
     */
    public Map<String, String> getRoutes() {
        return routes;
    }

    /**
     * Sets the map of routes.
     *
     * @param routes the map of routes to set
     */
    public void setRoutes(Map<String, String> routes) {
        this.routes = routes;
    }

}
