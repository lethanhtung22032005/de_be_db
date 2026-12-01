package vn.rikkei.cinemabox.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body tạo khách hàng. Bean Validation báo lỗi theo đúng tên trường. */
public record CreateCustomerRequest(
        @NotBlank(message = "Tên không được để trống")
        @Size(max = 100, message = "Tên tối đa 100 ký tự")
        String fullName,

        @NotBlank(message = "Email không được để trống")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 150, message = "Email tối đa 150 ký tự")
        String email,

        // null hợp lệ với @Pattern; nếu có phải đúng 10 chữ số bắt đầu bằng 0
        @Pattern(regexp = "^0[0-9]{9}$", message = "Số điện thoại phải gồm 10 chữ số bắt đầu bằng 0")
        String phone,

        // null hợp lệ; nếu có chỉ nhận STANDARD hoặc GOLD
        @Pattern(regexp = "STANDARD|GOLD", message = "memberLevel chỉ nhận STANDARD hoặc GOLD")
        String memberLevel) {
}
