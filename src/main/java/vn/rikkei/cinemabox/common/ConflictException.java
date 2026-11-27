package vn.rikkei.cinemabox.common;

/** Xung đột dữ liệu duy nhất (ví dụ email đã tồn tại). GlobalExceptionHandler trả 409 CONFLICT. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
