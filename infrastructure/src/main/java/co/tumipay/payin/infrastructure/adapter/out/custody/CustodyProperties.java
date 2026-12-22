package co.tumipay.payin.infrastructure.adapter.out.custody;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** @param providers proveedor que atiende cada red */
@ConfigurationProperties("payin.custody")
record CustodyProperties(Map<String, String> providers) {
}
