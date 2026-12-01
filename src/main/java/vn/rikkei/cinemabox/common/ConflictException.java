package vn.rikkei.cinemabox.common;

/** Trùng dữ liệu duy nhất (ví dụ email). GlobalExceptionHandler chuyển thành 409 CONFLICT. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
