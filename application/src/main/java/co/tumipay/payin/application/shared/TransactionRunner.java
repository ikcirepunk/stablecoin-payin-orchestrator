package co.tumipay.payin.application.shared;

import java.util.function.Supplier;

/** Límite transaccional explícito: permite llamar a un proveedor externo entre dos transacciones. */
public interface TransactionRunner {

    <T> T inTransaction(Supplier<T> work);
}
