package co.tumipay.payin.infrastructure.demo;

import static org.springframework.web.reactive.function.server.RouterFunctions.route;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.ServerResponse;

/** Página para ver pagos en vivo. Solo existe en el perfil local: en producción estas rutas responden 404. */
@Configuration(proxyBeanMethods = false)
@Profile("local")
class DemoRoutes {

    @Bean
    RouterFunction<ServerResponse> demo(DemoHandler demo) {
        return route()
                .GET("/demo", demo::page)
                .GET("/demo/stream", demo::stream)
                .POST("/demo/orders", demo::createOrder)
                .POST("/demo/custody-events", demo::custodyEvent)
                .build();
    }
}
