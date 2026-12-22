package co.tumipay.payin.domain.shared;

/** El mensaje nunca incluye el valor recibido: puede contener datos personales. */
public final class InvalidValueException extends DomainException {

    private final String field;

    public InvalidValueException(String field, String message) {
        super(ErrorCode.INVALID_VALUE, field + " " + message);
        this.field = field;
    }

    public String field() {
        return field;
    }
}
