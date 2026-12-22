package co.tumipay.payin.infrastructure.adapter.in.web;

import co.tumipay.payin.domain.merchant.MerchantId;
import co.tumipay.payin.domain.merchant.MerchantRepository;
import co.tumipay.payin.infrastructure.security.ApiKeyHasher;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/**
 * Un controlador que declara un {@link MerchantId} solo se ejecuta con una clave válida.
 * Debe ser el primer parámetro, para rechazar la petición antes de leer el cuerpo.
 */
@Component
class MerchantArgumentResolver implements HandlerMethodArgumentResolver {

    private static final String HEADER = "X-Api-Key";

    private final MerchantRepository merchants;

    MerchantArgumentResolver(MerchantRepository merchants) {
        this.merchants = merchants;
    }

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType().equals(MerchantId.class);
    }

    @Override
    public MerchantId resolveArgument(
            MethodParameter parameter, ModelAndViewContainer container, NativeWebRequest request,
            WebDataBinderFactory binderFactory) {
        String apiKey = request.getHeader(HEADER);
        if (apiKey == null || apiKey.isBlank()) {
            throw unauthorized();
        }
        return merchants.findActiveByApiKeyHash(ApiKeyHasher.hash(apiKey))
                .orElseThrow(MerchantArgumentResolver::unauthorized);
    }

    private static ApiException unauthorized() {
        return new ApiException(ApiError.UNAUTHORIZED, "Missing or invalid API key");
    }
}
