package co.tumipay.payin.infrastructure.bus;

import co.tumipay.payin.application.shared.Command;
import co.tumipay.payin.application.shared.CommandBus;
import co.tumipay.payin.application.shared.CommandHandler;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Dos handlers para el mismo command impiden que la aplicación arranque. */
@Component
class HandlerCommandBus implements CommandBus {

    private final Map<Class<?>, CommandHandler<?, ?>> handlers;

    HandlerCommandBus(List<CommandHandler<?, ?>> handlers) {
        this.handlers = handlers.stream()
                .collect(Collectors.toUnmodifiableMap(CommandHandler::commandType, Function.identity()));
    }

    @Override
    public <R> R send(Command<R> command) {
        return handlerFor(command).handle(command);
    }

    @SuppressWarnings("unchecked") // Seguro: el handler se registró con el tipo exacto del command.
    private <R> CommandHandler<Command<R>, R> handlerFor(Command<R> command) {
        CommandHandler<?, ?> handler = handlers.get(command.getClass());
        if (handler == null) {
            throw new IllegalStateException("No handler for " + command.getClass().getSimpleName());
        }
        return (CommandHandler<Command<R>, R>) handler;
    }
}
