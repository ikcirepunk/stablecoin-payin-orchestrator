package co.tumipay.payin.infrastructure.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ErrorDictionaryTest {

    @ParameterizedTest
    @EnumSource(ApiError.class)
    void everyErrorIsDocumentedInTheContract(ApiError error) throws IOException {
        String contract = Files.readString(Path.of("..", "..", "docs", "api", "openapi.yaml"));
        assertThat(contract).contains("| " + error.code() + " | " + error.status().value() + " |");
    }
}
