package co.tumipay.payin.infrastructure.adapter.out.custody;

import co.tumipay.payin.domain.asset.enums.AddressFormat;
import co.tumipay.payin.domain.asset.model.BlockchainAddress;
import co.tumipay.payin.domain.custody.model.DepositAddress;
import co.tumipay.payin.domain.custody.model.DepositAddressRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * Deriva la dirección del identificador de la orden, así que repetir la solicitud devuelve la misma.
 * Son direcciones de prueba sin llave privada: no se deben enviar fondos.
 */
@Component
class SimulatedCustodyAdapter implements CustodyAdapter {

    private static final String NAME = "simulated";
    private static final String BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int STELLAR_BODY_LENGTH = 55;

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public DepositAddress createDepositAddress(DepositAddressRequest request) {
        String network = request.assetNetwork().network().value();
        byte[] seed = sha512(network + ":" + request.payinId().value());
        BlockchainAddress address = "STELLAR".equals(network) ? stellar(seed) : evm(seed);
        return new DepositAddress(address, NAME, "sim-" + request.payinId().value());
    }

    private static BlockchainAddress evm(byte[] seed) {
        return AddressFormat.EVM.parse("address", "0x" + HexFormat.of().formatHex(seed, 0, 20));
    }

    private static BlockchainAddress stellar(byte[] seed) {
        StringBuilder address = new StringBuilder("G");
        for (int i = 0; i < STELLAR_BODY_LENGTH; i++) {
            address.append(BASE32.charAt(seed[i] & 31));
        }
        return AddressFormat.STELLAR.parse("address", address.toString());
    }

    private static byte[] sha512(String text) {
        try {
            return MessageDigest.getInstance("SHA-512").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-512 is not available", e);
        }
    }
}
