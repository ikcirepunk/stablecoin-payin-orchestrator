package co.tumipay.payin.application.shared;

public interface CommandBus {

    <R> R send(Command<R> command);
}
