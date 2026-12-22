package co.tumipay.payin.infrastructure.adapter.out.notification;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * El comercio elige la URL, así que podría apuntar a servicios internos (SSRF). Se verifica al enviar y no al
 * crear la orden, porque el DNS puede cambiar entre ambos momentos.
 */
final class PublicAddressGuard {

    private PublicAddressGuard() {
    }

    static boolean isPublic(String host) throws UnknownHostException {
        for (InetAddress address : InetAddress.getAllByName(host)) {
            if (!isPublic(address)) {
                return false;
            }
        }
        return true;
    }

    static boolean isPublic(InetAddress address) {
        boolean reserved = address.isLoopbackAddress() || address.isAnyLocalAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress();
        return !reserved && switch (address) {
            case Inet4Address v4 -> isPublicV4(v4.getAddress());
            case Inet6Address v6 -> isPublicV6(v6.getAddress());
            default -> false;
        };
    }

    private static boolean isPublicV4(byte[] bytes) {
        int first = Byte.toUnsignedInt(bytes[0]);
        int second = Byte.toUnsignedInt(bytes[1]);
        boolean carrierNat = first == 100 && second >= 64 && second <= 127;
        return first != 0 && first < 240 && !carrierNat;
    }

    /** Solo 2000::/3 es enrutable en internet; 2002::/16 (6to4) puede contener una IPv4 privada. */
    private static boolean isPublicV6(byte[] bytes) {
        boolean globalUnicast = (bytes[0] & 0xE0) == 0x20;
        boolean sixToFour = bytes[0] == 0x20 && bytes[1] == 0x02;
        return globalUnicast && !sixToFour;
    }
}
