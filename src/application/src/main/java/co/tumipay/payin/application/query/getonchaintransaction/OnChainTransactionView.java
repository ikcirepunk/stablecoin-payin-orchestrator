package co.tumipay.payin.application.query.getonchaintransaction;

import java.util.List;

/** Lo que dice la red, sin pasar por el proveedor de custodia. Los montos están en unidades mínimas del token. */
public record OnChainTransactionView(
        String network, String txHash, Status status, long blockNumber, long confirmations,
        List<TransferView> transfers) {

    public enum Status {
        SUCCEEDED,
        /** Quedó en un bloque, pero el contrato la rechazó: no movió dinero. */
        REVERTED
    }

    public record TransferView(int logIndex, String contract, String fromAddress, String toAddress, String amount) {
    }
}
