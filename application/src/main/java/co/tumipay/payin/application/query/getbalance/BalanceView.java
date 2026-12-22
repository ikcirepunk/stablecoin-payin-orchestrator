package co.tumipay.payin.application.query.getbalance;

import java.util.List;

/** {@code total} está en unidades mínimas de {@code decimals}, la mayor escala entre las redes del activo. */
public record BalanceView(String asset, String total, int decimals, List<NetworkBalanceView> networks) {

    public record NetworkBalanceView(String network, String balance, int decimals) {
    }
}
