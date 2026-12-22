package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.infrastructure.reactive.CorrelationId;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.AlternativeJdkIdGenerator;
import org.springframework.util.IdGenerator;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class CorrelationIdFilter implements WebFilter {

    private static final String HEADER = "X-Correlation-Id";
    /** Un formato estricto evita inyectar líneas falsas en los logs. */
    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    /** Solo identifica, no protege: {@code UUID.randomUUID()} leería /dev/urandom en el event loop. */
    private final IdGenerator ids = new AlternativeJdkIdGenerator();

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String correlationId = Optional.ofNullable(exchange.getRequest().getHeaders().getFirst(HEADER))
                .filter(FORMAT.asMatchPredicate())
                .orElseGet(() -> ids.generateId().toString());
        exchange.getResponse().getHeaders().set(HEADER, correlationId);
        return chain.filter(exchange).contextWrite(context -> context.put(CorrelationId.KEY, correlationId));
    }

    static String correlationIdOf(ServerRequest request) {
        return correlationIdOf(request.exchange());
    }

    static String correlationIdOf(ServerWebExchange exchange) {
        return exchange.getResponse().getHeaders().getFirst(HEADER);
    }
}
