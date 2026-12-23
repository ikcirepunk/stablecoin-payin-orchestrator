package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.domain.asset.model.AssetAmount;
import co.tumipay.payin.domain.asset.model.NetworkCode;
import co.tumipay.payin.domain.custody.enums.CustodyEventType;
import co.tumipay.payin.domain.custody.model.CustodyEvent;
import co.tumipay.payin.domain.onchain.model.TransferKey;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;

record CustodyEventRequest(
        @NotBlank @Size(max = 128) String eventId,
        @NotNull @Pattern(
                regexp = "TRANSFER_DETECTED|CONFIRMATIONS_UPDATED|TRANSFER_REORGED",
                message = "must be TRANSFER_DETECTED, CONFIRMATIONS_UPDATED or TRANSFER_REORGED")
        String eventType,
        @NotNull @Pattern(regexp = "[A-Z0-9_]{2,20}") String network,
        @NotNull @Pattern(regexp = "(0x)?[0-9a-fA-F]{64}") String txHash,
        @NotNull @PositiveOrZero Integer logIndex,
        @NotBlank @Size(max = 128) String fromAddress,
        @NotBlank @Size(max = 128) String toAddress,
        @NotBlank @Size(max = 128) String asset,
        @NotNull @Pattern(regexp = "[1-9][0-9]{0,77}", message = "must be a positive integer in minor units")
        String amount,
        @NotNull @PositiveOrZero Long blockNumber,
        @NotNull @PositiveOrZero Integer confirmations,
        @NotNull Instant occurredAt) {

    CustodyEvent toEvent(String provider) {
        return new CustodyEvent(
                provider, eventId, CustodyEventType.valueOf(eventType),
                new TransferKey(new NetworkCode(network), txHash, logIndex), fromAddress, toAddress, asset,
                AssetAmount.parse("amount", amount), blockNumber, confirmations, occurredAt);
    }
}
