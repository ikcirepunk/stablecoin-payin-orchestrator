package co.tumipay.payin.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ValidationConfigurationTest {

    private final Locale machineLocale = Locale.getDefault();

    @BeforeEach
    void runOnASpanishMachine() {
        Locale.setDefault(Locale.of("es", "CO"));
    }

    @AfterEach
    void restoreLocale() {
        Locale.setDefault(machineLocale);
    }

    @Test
    void answersInEnglishWhateverTheMachineLocale() {
        var configuration = Validation.byDefaultProvider().configure();
        new ValidationConfiguration().validateWithoutBlocking().customize(configuration);

        try (ValidatorFactory factory = configuration.buildValidatorFactory()) {
            assertThat(factory.getValidator().validate(new Sample(" ")))
                    .extracting(ConstraintViolation::getMessage)
                    .containsExactly("must not be blank");
        }
    }

    record Sample(@NotBlank String name) {}
}
