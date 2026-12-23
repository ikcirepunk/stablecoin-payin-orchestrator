package co.tumipay.payin.domain.payin.model;

import static co.tumipay.payin.domain.payin.model.PayinOrderFixture.*;
import static co.tumipay.payin.domain.payin.enums.PayinStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

import co.tumipay.payin.domain.onchain.model.OnChainTransfer;
import co.tumipay.payin.domain.payin.enums.ReorgOutcome;
import co.tumipay.payin.domain.payin.enums.StatusReason;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Eventos que contradicen o reemplazan lo que la orden ya sabía de una transferencia. */
class PayinOrderHistoryTest {

    private static final Instant SEEN = T0.plusSeconds(60);

    private static OnChainTransfer only(PayinOrder order) {
        assertThat(order.transfers()).hasSize(1);
        return order.transfers().getFirst();
    }

    @Test
    void restartsTheCountWhenTheTransferMovesToANewBlock() {
        PayinOrder order = awaitingPayment();
        order.observeTransfer(transfer(1).block(100).confirmations(REQUIRED - 1).build(), T0);
        order.observeTransfer(transfer(1).block(105).confirmations(2).at(SEEN.plusSeconds(5)).build(), T0);

        assertThat(order.status()).isEqualTo(DETECTED);
        assertThat(only(order).blockNumber()).isEqualTo(105);
        assertThat(only(order).confirmations()).isEqualTo(2);
    }

    @Test
    void confirmsInTheNewBlock() {
        PayinOrder order = detected();
        order.observeTransfer(transfer(1).block(105).confirmations(REQUIRED).at(SEEN.plusSeconds(5)).build(), T0);
        assertThat(order.status()).isEqualTo(CONFIRMED);
    }

    @Test
    void ignoresAnOldEventFromAnAbandonedBlock() {
        PayinOrder order = detected();
        order.observeTransfer(transfer(1).block(99).confirmations(REQUIRED).at(SEEN.minusSeconds(5)).build(), T0);

        assertThat(order.status()).isEqualTo(DETECTED);
        assertThat(only(order).blockNumber()).isEqualTo(100);
    }

    @Test
    void aRestoredOrderKeepsApplyingTheSameRules() {
        PayinOrder original = settled();
        OnChainTransfer payment = only(original);
        OnChainTransfer saved = OnChainTransfer.restore(
                transfer(1).confirmations(REQUIRED).build(), payment.status(), payment.isAllocated());
        PayinOrder restored = PayinOrder.restore(
                original.details(), original.status(), null, original.depositAddress().orElseThrow(),
                List.of(saved), 7);

        assertThat(restored.version()).isEqualTo(7);
        assertThat(restored.pullStatusChanges()).isEmpty();
        assertThat(restored.revertTransfer(transfer(1).at(SEEN.plusSeconds(5)).build(), T0))
                .isEqualTo(ReorgOutcome.REVERSAL_REQUIRED);
        assertThat(restored.status()).isEqualTo(ON_HOLD);
    }

    @Test
    void aCreditedPaymentThatReturnsAfterAReorgStaysOnHold() {
        PayinOrder order = settled();
        order.revertTransfer(transfer(1).at(SEEN.plusSeconds(5)).build(), T0);
        order.observeTransfer(transfer(1).confirmations(REQUIRED).at(SEEN.plusSeconds(9)).build(), T0);

        assertThat(order.status()).isEqualTo(ON_HOLD);
        assertThat(order.statusReason()).contains(StatusReason.REORG_AFTER_SETTLEMENT);
    }

    @Test
    void recordsWhyAnOrderFailed() {
        PayinOrder order = created();
        order.fail(StatusReason.CUSTODY_REJECTED, T0);
        assertThat(order.status()).isEqualTo(FAILED);
        assertThat(order.statusReason()).contains(StatusReason.CUSTODY_REJECTED);
    }
}
