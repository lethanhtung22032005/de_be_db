package vn.rikkei.cinemabox.common;

/** Yêu cầu không hợp lệ nhưng không thuộc lỗi kiểm tra dữ liệu từng trường. Trả 400 BAD_REQUEST. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
