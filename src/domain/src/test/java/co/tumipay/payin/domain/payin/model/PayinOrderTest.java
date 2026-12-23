package co.tumipay.payin.domain.payin.model;

import static co.tumipay.payin.domain.payin.model.PayinOrderFixture.*;
import static co.tumipay.payin.domain.payin.enums.PayinStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import co.tumipay.payin.domain.onchain.model.OnChainTransfer;
import co.tumipay.payin.domain.payin.enums.PayinStatus;
import co.tumipay.payin.domain.payin.enums.ReorgOutcome;
import co.tumipay.payin.domain.payin.enums.StatusReason;
import co.tumipay.payin.domain.payin.exception.InvalidTransitionException;
import co.tumipay.payin.domain.shared.exception.InvalidValueException;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PayinOrderTest {

    private static final Instant LATER = T0.plusSeconds(600);

    private static void assertHeld(PayinOrder order, StatusReason reason) {
        assertThat(order.status()).isEqualTo(ON_HOLD);
        assertThat(order.statusReason()).contains(reason);
    }

    @Nested
    @DisplayName("Transiciones")
    class Transitions {

        @Test
        void rejectsAnInvalidTransitionWithoutChangingTheOrder() {
            PayinOrder order = created();
            order.pullStatusChanges();

            assertThatThrownBy(() -> order.settle(T0)).isInstanceOf(InvalidTransitionException.class);

            assertThat(order.status()).isEqualTo(CREATED);
            assertThat(order.pullStatusChanges()).isEmpty();
        }

        @Test
        void cannotReceiveTransfersWithoutADepositAddress() {
            assertThatThrownBy(() -> created().observeTransfer(transfer(1).build(), T0))
                    .isInstanceOf(InvalidTransitionException.class);
        }

        @Test
        void recordsEveryStepInOrder() {
            assertThat(settled().pullStatusChanges()).extracting(StatusChange::to)
                    .containsExactly(CREATED, AWAITING_PAYMENT, DETECTED, CONFIRMED, SETTLED);
        }

        @Test
        void cannotSettleTwice() {
            assertThatThrownBy(() -> settled().settle(LATER)).isInstanceOf(InvalidTransitionException.class);
        }
    }

    @Nested
    @DisplayName("Confirmaciones")
    class Confirmations {

        @ParameterizedTest
        @CsvSource({"0, DETECTED", "11, DETECTED", "12, CONFIRMED", "500, CONFIRMED"})
        void confirmsOnlyAtTheNetworkThreshold(int confirmations, PayinStatus expected) {
            PayinOrder order = awaitingPayment();
            order.observeTransfer(transfer(1).confirmations(confirmations).build(), T0);
            assertThat(order.status()).isEqualTo(expected);
        }

        @Test
        void aDuplicatedEventHasNoEffect() {
            PayinOrder order = detected();
            order.pullStatusChanges();

            order.observeTransfer(transfer(1).build(), LATER);

            assertThat(order.transfers()).hasSize(1);
            assertThat(order.pullStatusChanges()).isEmpty();
        }

        @Test
        void aLateDetectionDoesNotReduceConfirmations() {
            PayinOrder order = awaitingPayment();
            order.observeTransfer(transfer(1).confirmations(5).at(T0.plusSeconds(90)).build(), T0);
            order.observeTransfer(transfer(1).confirmations(0).at(T0.plusSeconds(30)).build(), T0);

            assertThat(order.payment()).get().extracting(OnChainTransfer::confirmations).isEqualTo(5);
            assertThat(order.status()).isEqualTo(DETECTED);
        }

        @Test
        void rejectsAnEventThatContradictsTheRecordedAmount() {
            assertThatThrownBy(() -> detected().observeTransfer(transfer(1).units(5).build(), LATER))
                    .isInstanceOf(InvalidValueException.class);
        }
    }

    @Nested
    @DisplayName("Cuarentena")
    class Quarantine {

        @ParameterizedTest
        @CsvSource({"999999, UNDERPAID", "1000001, OVERPAID"})
        void holdsAnyDifferenceInAmount(long units, StatusReason reason) {
            PayinOrder order = awaitingPayment();
            order.observeTransfer(transfer(1).units(units).confirmations(REQUIRED).build(), T0);
            assertHeld(order, reason);
        }

        @Test
        void holdsAPaymentMadeAtTheExpirationInstant() {
            PayinOrder order = awaitingPayment();
            order.observeTransfer(transfer(1).at(EXPIRES_AT).build(), EXPIRES_AT);
            assertHeld(order, StatusReason.LATE_PAYMENT);
        }

        @Test
        void holdsAPaymentOnAnExpiredOrder() {
            PayinOrder order = awaitingPayment();
            order.expireIfDue(EXPIRES_AT);
            order.observeTransfer(transfer(1).build(), EXPIRES_AT);
            assertHeld(order, StatusReason.LATE_PAYMENT);
        }

        @Test
        void holdsASecondTransferBeforeSettlement() {
            PayinOrder order = confirmed();
            order.observeTransfer(transfer(2).build(), LATER);
            assertHeld(order, StatusReason.MULTIPLE_TRANSFERS);
        }

        @Test
        void keepsTheSettlementWhenASecondTransferArrives() {
            PayinOrder order = settled();
            order.observeTransfer(transfer(2).build(), LATER);

            assertThat(order.status()).isEqualTo(SETTLED);
            assertThat(order.transfers()).extracting(OnChainTransfer::isAllocated).containsExactly(true, false);
        }
    }

    @Nested
    @DisplayName("Reorganizaciones")
    class Reorgs {

        @Test
        void returnsToAwaitingPaymentBeforeSettlement() {
            for (PayinOrder order : new PayinOrder[] {detected(), confirmed()}) {
                ReorgOutcome outcome = order.revertTransfer(transfer(1).at(LATER).build(), LATER);

                assertThat(outcome).isEqualTo(ReorgOutcome.NO_FINANCIAL_EFFECT);
                assertThat(order.status()).isEqualTo(AWAITING_PAYMENT);
                assertThat(order.payment()).isEmpty();
            }
        }

        @Test
        void acceptsAnotherTransferAfterAReorg() {
            PayinOrder order = detected();
            order.revertTransfer(transfer(1).at(LATER).build(), LATER);
            order.observeTransfer(transfer(2).confirmations(REQUIRED).at(LATER).build(), LATER);
            assertThat(order.status()).isEqualTo(CONFIRMED);
        }

        @Test
        void requiresAReversalAfterSettlementOnlyOnce() {
            PayinOrder order = settled();

            assertThat(order.revertTransfer(transfer(1).at(LATER).build(), LATER))
                    .isEqualTo(ReorgOutcome.REVERSAL_REQUIRED);
            assertHeld(order, StatusReason.REORG_AFTER_SETTLEMENT);

            assertThat(order.revertTransfer(transfer(1).at(LATER).build(), LATER))
                    .isEqualTo(ReorgOutcome.NO_FINANCIAL_EFFECT);
            assertHeld(order, StatusReason.REORG_AFTER_SETTLEMENT);
        }

        @Test
        void ignoresADetectionOlderThanTheReorg() {
            PayinOrder order = awaitingPayment();
            order.revertTransfer(transfer(1).at(LATER).build(), LATER);
            order.observeTransfer(transfer(1).build(), LATER);

            assertThat(order.status()).isEqualTo(AWAITING_PAYMENT);
            assertThat(order.payment()).isEmpty();
        }

        @Test
        void ignoresAReorgOlderThanTheLastSighting() {
            PayinOrder order = detected();
            order.revertTransfer(transfer(1).at(T0).build(), LATER);
            assertThat(order.status()).isEqualTo(DETECTED);
        }

        @Test
        void evaluatesAgainATransactionIncludedInAnotherBlock() {
            PayinOrder order = detected();
            order.revertTransfer(transfer(1).at(LATER).build(), LATER);
            order.observeTransfer(
                    transfer(1).block(105).confirmations(REQUIRED).at(LATER.plusSeconds(1)).build(), LATER);

            assertThat(order.status()).isEqualTo(CONFIRMED);
            assertThat(order.transfers()).hasSize(1);
        }

        @Test
        void releasesAnUnderpaidOrder() {
            PayinOrder order = awaitingPayment();
            order.observeTransfer(transfer(1).units(1).build(), T0);
            order.revertTransfer(transfer(1).units(1).at(LATER).build(), LATER);

            assertThat(order.status()).isEqualTo(AWAITING_PAYMENT);
            assertThat(order.statusReason()).isEmpty();
        }

        @Test
        void staysOnHoldWhileAnotherTransferIsAlive() {
            PayinOrder order = detected();
            order.observeTransfer(transfer(2).build(), LATER);

            order.revertTransfer(transfer(1).at(LATER).build(), LATER);
            assertHeld(order, StatusReason.MULTIPLE_TRANSFERS);

            order.revertTransfer(transfer(2).at(LATER).build(), LATER);
            assertThat(order.status()).isEqualTo(AWAITING_PAYMENT);
        }
    }

    @Nested
    @DisplayName("Expiración")
    class Expiration {

        @Test
        void expiresExactlyAtTheDeadline() {
            PayinOrder order = awaitingPayment();
            assertThat(order.expireIfDue(EXPIRES_AT.minusNanos(1))).isFalse();
            assertThat(order.expireIfDue(EXPIRES_AT)).isTrue();
            assertThat(order.status()).isEqualTo(EXPIRED);
        }

        @Test
        void doesNotExpireAnOrderWithAPaymentInProgress() {
            PayinOrder order = detected();
            assertThat(order.expireIfDue(EXPIRES_AT)).isFalse();
            assertThat(order.status()).isEqualTo(DETECTED);
        }

        @Test
        void failsAnOrderThatNeverHadADepositAddress() {
            PayinOrder order = created();
            assertThat(order.expireIfDue(EXPIRES_AT)).isTrue();
            assertThat(order.status()).isEqualTo(FAILED);
            assertThat(order.statusReason()).contains(StatusReason.DEPOSIT_ADDRESS_UNAVAILABLE);
        }
    }
}
