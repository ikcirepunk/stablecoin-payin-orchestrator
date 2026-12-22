package co.tumipay.payin.infrastructure.adapter.out.onchain;

import co.tumipay.payin.application.query.getonchaintransaction.OnChainTransactionView.TransferView;
import java.util.List;
import org.web3j.abi.EventEncoder;
import org.web3j.abi.EventValues;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Event;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.tx.Contract;

/** Extrae los eventos {@code Transfer(address indexed from, address indexed to, uint256 value)} de un recibo. */
final class Erc20Transfers {

    private static final Event TRANSFER = new Event("Transfer", List.of(
            new TypeReference<Address>(true) { },
            new TypeReference<Address>(true) { },
            new TypeReference<Uint256>() { }));
    private static final String SIGNATURE = EventEncoder.encode(TRANSFER);
    private static final int ONE_WORD = 66;

    private Erc20Transfers() {
    }

    static List<TransferView> in(List<Log> logs) {
        return logs.stream().filter(Erc20Transfers::isTransfer).map(Erc20Transfers::toView).toList();
    }

    /** Un NFT (ERC-721) usa la misma firma con un tema más: ahí el valor es un identificador, no un monto. */
    private static boolean isTransfer(Log log) {
        return log.getTopics().size() == 3
                && SIGNATURE.equals(log.getTopics().getFirst())
                && log.getData().length() == ONE_WORD;
    }

    private static TransferView toView(Log log) {
        EventValues values = Contract.staticExtractEventParameters(TRANSFER, log);
        return new TransferView(
                log.getLogIndex().intValueExact(),
                log.getAddress(),
                values.getIndexedValues().get(0).getValue().toString(),
                values.getIndexedValues().get(1).getValue().toString(),
                values.getNonIndexedValues().getFirst().getValue().toString());
    }
}
