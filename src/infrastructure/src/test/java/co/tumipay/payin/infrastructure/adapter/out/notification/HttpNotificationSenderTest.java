package co.tumipay.payin.infrastructure.adapter.out.notification;

import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.application.command.notifymerchant.model.PendingNotification;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import co.tumipay.payin.domain.payin.model.PayinId;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class HttpNotificationSenderTest {

    private final HttpNotificationSender sender = new HttpNotificationSender(
            new NotificationProperties("s".repeat(32), Duration.ofSeconds(1), Duration.ofSeconds(1), false),
            Clock.systemUTC());

    private Optional<String> send(String url) {
        return sender.send(new PendingNotification(
                UUID.randomUUID(), PayinId.random(), new MerchantId(UUID.randomUUID()), url, "{}", 1));
    }

    @Test
    void neverContactsAnInternalAddress() throws IOException {
        AtomicInteger requests = new AtomicInteger();
        HttpServer internal = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        internal.createContext("/", exchange -> requests.incrementAndGet());
        internal.start();
        try {
            assertThat(send("http://localhost:" + internal.getAddress().getPort() + "/"))
                    .contains("Destination address is not public");
        } finally {
            internal.stop(0);
        }
        assertThat(requests).hasValue(0);
    }

    @Test
    void reportsAnUnknownHostWithoutFailing() {
        assertThat(send("https://merchant.invalid/hook")).contains("Unknown host");
    }
}
