package co.tumipay.payin.infrastructure.demo;

import co.tumipay.payin.infrastructure.IntegrationTest;
import org.junit.jupiter.api.Test;

class DemoDisabledTest extends IntegrationTest {

    @Test
    void theDemoDoesNotExistOutsideTheLocalProfile() {
        http.get().uri("/demo").exchange().expectStatus().isNotFound();
        http.post().uri("/demo/custody-events").exchange().expectStatus().isNotFound();
    }
}
