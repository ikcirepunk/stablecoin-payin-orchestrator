package co.tumipay.payin.application.shared;

public interface QueryBus {

    <R> R ask(Query<R> query);
}
