package co.tumipay.payin.infrastructure.adapter.out.onchain;

import java.time.Duration;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param rpcUrls nodo de cada red que se puede leer; pueden contener una clave, así que no se registran */
@ConfigurationProperties("payin.onchain")
record OnChainProperties(Duration timeout, Map<String, String> rpcUrls) {
}
