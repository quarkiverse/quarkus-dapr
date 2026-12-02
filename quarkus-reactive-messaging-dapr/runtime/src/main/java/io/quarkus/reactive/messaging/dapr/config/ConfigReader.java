package io.quarkus.reactive.messaging.dapr.config;

import static java.util.regex.Pattern.quote;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.annotation.PostConstruct;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;
import org.eclipse.microprofile.config.spi.ConfigProviderResolver;

import io.quarkus.reactive.messaging.dapr.DaprConfig;
import io.quarkus.reactive.messaging.dapr.DaprConnector;

@Singleton
public class ConfigReader {

    private static final String CONNECTOR = ".connector";

    private static final String MP_MSG_IN = "mp.messaging.incoming.";
    private static final String IN_KEY = "mp.messaging.incoming.%s.%s";
    private static final Pattern IN_PATTERN = Pattern.compile(quote(MP_MSG_IN) + "[^.]+" + quote(CONNECTOR));

    private List<DaprConfig> configs;

    @PostConstruct
    void init() {
        configs = readIncomingHttpConfigs();
    }

    public List<DaprConfig> getConfigs() {
        return configs;
    }

    /**
     * Reads the configuration of the incoming Dapr channels. The values are runtime configuration, so this must not
     * be called during the build.
     *
     * @return list of Dapr configurations
     */
    public static List<DaprConfig> readIncomingHttpConfigs() {
        List<DaprConfig> daprConfigs = new ArrayList<>();
        Config config = ConfigProviderResolver.instance().getConfig();
        for (String propertyName : config.getPropertyNames()) {
            String connectorName = getConnectorNameIfMatching(propertyName);
            if (connectorName != null) {
                String pubsubName = getConfigProperty(connectorName, "pubsubName", String.class);
                String topic = getConfigProperty(connectorName, "topic", String.class);
                daprConfigs.add(new DaprConfig(pubsubName, topic));
            }
        }
        return daprConfigs;
    }

    /**
     * Reads the configuration of the incoming Dapr channels known when the application is built, skipping the ones
     * whose pub/sub or topic is only provided at runtime. Only meant for development tooling, such as the endpoints
     * listed on the dev mode not found page.
     *
     * @return list of Dapr configurations
     */
    public static List<DaprConfig> findIncomingHttpConfigs() {
        List<DaprConfig> daprConfigs = new ArrayList<>();
        Config config = ConfigProviderResolver.instance().getConfig();
        for (String propertyName : config.getPropertyNames()) {
            String connectorName = getConnectorNameIfMatching(propertyName);
            if (connectorName != null) {
                Optional<String> pubsubName = findConfigProperty(connectorName, "pubsubName");
                Optional<String> topic = findConfigProperty(connectorName, "topic");
                if (pubsubName.isPresent() && topic.isPresent()) {
                    daprConfigs.add(new DaprConfig(pubsubName.get(), topic.get()));
                }
            }
        }
        return daprConfigs;
    }

    private static Optional<String> findConfigProperty(String connectorName, String property) {
        return ConfigProvider.getConfig().getOptionalValue(String.format(IN_KEY, connectorName, property), String.class);
    }

    private static String getConnectorNameIfMatching(String propertyName) {
        Matcher matcher = ConfigReader.IN_PATTERN.matcher(propertyName);
        if (matcher.matches()) {
            String connectorName = propertyName.substring(ConfigReader.MP_MSG_IN.length(),
                    propertyName.length() - CONNECTOR.length());
            String connectorType = getConfigProperty(connectorName, "connector", String.class);
            boolean matches = DaprConnector.NAME.equals(connectorType);
            return matches ? connectorName : null;
        } else {
            return null;
        }
    }

    private static <T> T getConfigProperty(String connectorName, String property, Class<T> type) {
        String key = String.format(ConfigReader.IN_KEY, connectorName, property);
        return ConfigProvider.getConfig().getOptionalValue(key, type)
                .orElseThrow(() -> noPropertyFound(connectorName, property));
    }

    private static IllegalStateException noPropertyFound(String key, String propertyName) {
        String message = String.format("No %s defined for reactive dapr connector '%s'", propertyName, key);
        return new IllegalStateException(message);
    }
}
