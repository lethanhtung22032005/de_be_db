package vn.rikkei.cinemabox.booking;

/** Thao tác không hợp lệ với trạng thái hiện tại của vé. GlobalExceptionHandler trả 409 INVALID_STATE. */
public class InvalidStateException extends RuntimeException {

    public InvalidStateException(String message) {
        super(message);
    }
}
