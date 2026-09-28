package dev.polka.service;

/**
 * Запрошенного объекта нет. В API превращается в ответ 404 Not Found.
 *
 * <p>Наследуемся от RuntimeException (непроверяемое исключение):
 * не нужно писать throws в каждом методе, а @Transactional
 * при таком исключении откатывает транзакцию.
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
