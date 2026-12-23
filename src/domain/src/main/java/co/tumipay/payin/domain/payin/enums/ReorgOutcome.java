package co.tumipay.payin.domain.payin.enums;

public enum ReorgOutcome {
    NO_FINANCIAL_EFFECT,
    /** El pago ya estaba acreditado: hay que registrar el asiento de reverso en la misma transacción. */
    REVERSAL_REQUIRED
}
