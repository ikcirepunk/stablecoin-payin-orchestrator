package co.tumipay.payin.infrastructure.config;

import jakarta.validation.MessageInterpolator;
import jakarta.validation.Path;
import jakarta.validation.TraversableResolver;
import java.lang.annotation.ElementType;
import java.util.Locale;
import java.util.Set;
import org.hibernate.validator.messageinterpolation.ResourceBundleMessageInterpolator;
import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** La validación corre en el event loop: aquí se le quita todo lo que lee archivos durante una petición. */
@Configuration(proxyBeanMethods = false)
class ValidationConfiguration {

    @Bean
    ValidationConfigurationCustomizer validateWithoutBlocking() {
        return configuration -> configuration
                .traversableResolver(new EverythingIsLoaded())
                .messageInterpolator(englishMessagesLoadedAtStartup());
    }

    /** El idioma es fijo para que la respuesta no dependa de la máquina donde corre el servicio. */
    private static MessageInterpolator englishMessagesLoadedAtStartup() {
        boolean preload = true;
        return new ResourceBundleMessageInterpolator(
                Set.of(Locale.ENGLISH), Locale.ENGLISH, context -> Locale.ENGLISH, preload);
    }

    /**
     * Con JPA presente, el validador lee el classpath en cada petición para saber si un atributo es perezoso.
     * Aquí solo se validan peticiones, nunca entidades.
     */
    private static final class EverythingIsLoaded implements TraversableResolver {

        @Override
        public boolean isReachable(
                Object bean, Path.Node property, Class<?> rootType, Path pathToBean, ElementType elementType) {
            return true;
        }

        @Override
        public boolean isCascadable(
                Object bean, Path.Node property, Class<?> rootType, Path pathToBean, ElementType elementType) {
            return true;
        }
    }
}
