package co.tumipay.payin.infrastructure.bus;

import co.tumipay.payin.application.shared.Command;
import co.tumipay.payin.application.shared.CommandBus;
import co.tumipay.payin.application.shared.Query;
import co.tumipay.payin.application.shared.QueryBus;
import co.tumipay.payin.infrastructure.reactive.Blocking;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Entrada reactiva a los casos de uso. Cada uno corre completo en un solo hilo, igual que su transacción. */
@Component
public class ReactiveBus {

    private final CommandBus commands;
    private final QueryBus queries;

    ReactiveBus(CommandBus commands, QueryBus queries) {
        this.commands = commands;
        this.queries = queries;
    }

    public <R> Mono<R> send(Command<R> command) {
        return Blocking.call(() -> commands.send(command));
    }

    public <R> Mono<R> ask(Query<R> query) {
        return Blocking.call(() -> queries.ask(query));
    }
}
