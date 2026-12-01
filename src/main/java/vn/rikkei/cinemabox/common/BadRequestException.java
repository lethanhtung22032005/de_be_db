package vn.rikkei.cinemabox.common;

/** Tham số không hợp lệ (ví dụ page âm, size ngoài khoảng). Chuyển thành 400 BAD_REQUEST. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
