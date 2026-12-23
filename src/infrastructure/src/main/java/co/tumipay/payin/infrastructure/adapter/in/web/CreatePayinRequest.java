package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.application.command.createpayin.CreatePayinCommand;
import co.tumipay.payin.domain.merchant.model.MerchantId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * Valida presencia y formato para devolver todos los problemas juntos.
 * País, URL y wallet los valida el dominio, que conoce sus reglas.
 */
public record CreatePayinRequest(
        @NotNull @Pattern(regexp = "[A-Za-z0-9._:-]{1,64}") String merchantOrderId,
        @NotNull @Pattern(regexp = "[1-9][0-9]{0,77}", message = "must be a positive integer in minor units")
        String expectedAmount,
        @NotNull @Pattern(regexp = "[A-Z0-9]{2,12}") String asset,
        @NotNull @Pattern(regexp = "[A-Z0-9_]{2,20}") String network,
        @NotBlank String country,
        @NotBlank @Size(max = 2048) String webhookUrl,
        @NotNull @Valid PayerRequest payer,
        @Size(max = 255) String description,
        @Min(1) @Max(10_080) Integer expiresInMinutes,
        @Size(max = 20) Map<@NotBlank @Size(max = 40) String, @NotNull @Size(max = 255) String> metadata) {

    public record PayerRequest(
            @NotNull @Pattern(regexp = "[A-Z]{2,10}") String documentType,
            @NotNull @Pattern(regexp = "[A-Za-z0-9-]{3,30}") String documentNumber,
            @NotBlank @Size(max = 150) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @Size(max = 128) String walletAddress) {

        @Override
        public String toString() {
            return "PayerRequest[redacted]";
        }
    }

    CreatePayinCommand toCommand(MerchantId merchantId, String idempotencyKey) {
        return new CreatePayinCommand(
                merchantId, idempotencyKey, merchantOrderId, expectedAmount, asset, network, country, webhookUrl,
                new CreatePayinCommand.PayerData(
                        payer.documentType(), payer.documentNumber(), payer.fullName(), payer.email(),
                        payer.walletAddress()),
                description, expiresInMinutes, metadata);
    }
}
