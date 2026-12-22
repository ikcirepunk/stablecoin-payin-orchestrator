package co.tumipay.payin.infrastructure.bus;

import co.tumipay.payin.application.shared.Query;
import co.tumipay.payin.application.shared.QueryBus;
import co.tumipay.payin.application.shared.QueryHandler;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
class HandlerQueryBus implements QueryBus {

    private final Map<Class<?>, QueryHandler<?, ?>> handlers;

    HandlerQueryBus(List<QueryHandler<?, ?>> handlers) {
        this.handlers = handlers.stream()
                .collect(Collectors.toUnmodifiableMap(QueryHandler::queryType, Function.identity()));
    }

    @Override
    public <R> R ask(Query<R> query) {
        return handlerFor(query).handle(query);
    }

    @SuppressWarnings("unchecked") // Seguro: el handler se registró con el tipo exacto de la query.
    private <R> QueryHandler<Query<R>, R> handlerFor(Query<R> query) {
        QueryHandler<?, ?> handler = handlers.get(query.getClass());
        if (handler == null) {
            throw new IllegalStateException("No handler for " + query.getClass().getSimpleName());
        }
        return (QueryHandler<Query<R>, R>) handler;
    }
}
