package co.tumipay.payin.domain.payin.enums;

import static co.tumipay.payin.domain.payin.enums.PayinStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PayinStatusTest {

    private static final Map<PayinStatus, Set<PayinStatus>> SPECIFIED = Map.of(
            CREATED, Set.of(AWAITING_PAYMENT, FAILED),
            AWAITING_PAYMENT, Set.of(DETECTED, EXPIRED, ON_HOLD, FAILED),
            DETECTED, Set.of(CONFIRMED, AWAITING_PAYMENT, ON_HOLD, FAILED),
            CONFIRMED, Set.of(SETTLED, AWAITING_PAYMENT, ON_HOLD, FAILED),
            SETTLED, Set.of(ON_HOLD),
            EXPIRED, Set.of(ON_HOLD),
            ON_HOLD, Set.of(AWAITING_PAYMENT),
            FAILED, Set.of());

    static Stream<Arguments> everyPair() {
        return Arrays.stream(values()).flatMap(from -> Arrays.stream(values()).map(to -> Arguments.of(from, to)));
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @MethodSource("everyPair")
    void allowsOnlyTheSpecifiedTransitions(PayinStatus from, PayinStatus to) {
        assertThat(from.canMoveTo(to)).isEqualTo(SPECIFIED.get(from).contains(to));
    }
}
