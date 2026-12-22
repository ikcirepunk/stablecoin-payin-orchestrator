package co.tumipay.payin.infrastructure.adapter.in.worker;

import co.tumipay.payin.application.command.expirepayins.ExpirePayinsCommand;
import co.tumipay.payin.application.shared.CommandBus;
import co.tumipay.payin.domain.payin.PayinId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ExpirationWorker {

    private static final Logger log = LoggerFactory.getLogger(ExpirationWorker.class);

    private final CommandBus commands;

    ExpirationWorker(CommandBus commands) {
        this.commands = commands;
    }

    @Scheduled(fixedDelayString = "${payin.workers.expiration-interval}")
    void expireOverduePayins() {
        List<PayinId> expired;
        do {
            expired = commands.send(new ExpirePayinsCommand());
            expired.forEach(id -> log.atInfo().addKeyValue("payin_id", id.value()).log("Overdue pay-in closed"));
        } while (!expired.isEmpty());
    }
}
