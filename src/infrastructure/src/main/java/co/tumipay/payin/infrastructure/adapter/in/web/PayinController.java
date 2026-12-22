package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.application.command.createpayin.CreatePayinResult;
import co.tumipay.payin.application.query.getpayin.GetPayinQuery;
import co.tumipay.payin.application.query.getpayin.PayinView;
import co.tumipay.payin.application.shared.CommandBus;
import co.tumipay.payin.application.shared.QueryBus;
import co.tumipay.payin.domain.merchant.MerchantId;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/payins")
class PayinController {

    private static final Logger log = LoggerFactory.getLogger(PayinController.class);
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("[A-Za-z0-9_-]{8,128}");

    private final CommandBus commands;
    private final QueryBus queries;

    PayinController(CommandBus commands, QueryBus queries) {
        this.commands = commands;
        this.queries = queries;
    }

    @PostMapping
    ResponseEntity<ApiResponse<PayinResponse>> create(
            MerchantId merchantId,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreatePayinRequest request) {
        requireValid(idempotencyKey);
        CreatePayinResult result = commands.send(request.toCommand(merchantId, idempotencyKey));
        UUID payinId = result.payinId().value();
        PayinView view = queries.ask(new GetPayinQuery(merchantId, payinId));
        log.atInfo()
                .addKeyValue("payin_id", payinId)
                .addKeyValue("merchant_id", merchantId.value())
                .addKeyValue("status", view.status())
                .addKeyValue("replayed", result.replayed())
                .log("Pay-in creation handled");

        ResponseEntity.BodyBuilder response = result.replayed()
                ? ResponseEntity.ok()
                : ResponseEntity.created(URI.create("/v1/payins/" + payinId));
        return response.body(ApiResponse.success(PayinResponse.from(view)));
    }

    @GetMapping("/{payinId}")
    ApiResponse<PayinView> get(MerchantId merchantId, @PathVariable UUID payinId) {
        return ApiResponse.success(queries.ask(new GetPayinQuery(merchantId, payinId)));
    }

    private static void requireValid(String idempotencyKey) {
        if (idempotencyKey == null || !IDEMPOTENCY_KEY.matcher(idempotencyKey).matches()) {
            throw new ApiException(
                    ApiError.INVALID_IDEMPOTENCY_KEY,
                    "Idempotency-Key is required: 8 to 128 letters, digits, hyphens or underscores");
        }
    }
}
