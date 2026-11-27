package vn.rikkei.cinemabox;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CustomerApiTest {

    private static final String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper om;

    private String uniqueEmail() {
        return "u" + UUID.randomUUID().toString().replace("-", "") + "@example.com";
    }

    @Test
    void taoKhachHopLe_tra201_vaMacDinhSTANDARD() throws Exception {
        String email = uniqueEmail();
        String body = "{\"fullName\":\"Trần Thị Thu\",\"email\":\"" + email + "\",\"phone\":\"0912345678\"}";

        String resp = mvc.perform(post("/api/customers").contentType(JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        long id = om.readTree(resp).get("id").asLong();

        mvc.perform(get("/api/customers/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"));
    }

    @Test
    void taoKhachGOLD_tra201() throws Exception {
        String email = uniqueEmail();
        String body = "{\"fullName\":\"Khách Vàng\",\"email\":\"" + email + "\",\"memberLevel\":\"GOLD\"}";

        mvc.perform(post("/api/customers").contentType(JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.memberLevel").value("GOLD"));
    }

    @Test
    void duLieuSai_tra400_validationFailed_chiRaTruongSai() throws Exception {
        String body = "{\"fullName\":\"   \",\"email\":\"khong-phai-email\"}";

        mvc.perform(post("/api/customers").contentType(JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", hasItem("fullName")))
                .andExpect(jsonPath("$.details[*].field", hasItem("email")));
    }

    @Test
    void phoneSai_tra400() throws Exception {
        String body = "{\"fullName\":\"A\",\"email\":\"" + uniqueEmail() + "\",\"phone\":\"12345\"}";

        mvc.perform(post("/api/customers").contentType(JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", hasItem("phone")));
    }

    @Test
    void memberLevelSai_tra400() throws Exception {
        String body = "{\"fullName\":\"A\",\"email\":\"" + uniqueEmail() + "\",\"memberLevel\":\"VIP\"}";

        mvc.perform(post("/api/customers").contentType(JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", hasItem("memberLevel")));
    }

    @Test
    void emailTrung_tra409_conflict() throws Exception {
        String email = uniqueEmail();
        String body = "{\"fullName\":\"A\",\"email\":\"" + email + "\"}";

        mvc.perform(post("/api/customers").contentType(JSON).content(body))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/customers").contentType(JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void khachKhongTonTai_tra404() throws Exception {
        mvc.perform(get("/api/customers/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void danhSachPhanTrang_dungKhungPageResponse_vaSapXepTangDan() throws Exception {
        String resp = mvc.perform(get("/api/customers").param("page", "0").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.totalElements").value(greaterThanOrEqualTo(8)))
                .andExpect(jsonPath("$.content.length()").value(5))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        JsonNode content = om.readTree(resp).get("content");
        long previous = -1;
        for (JsonNode node : content) {
            long id = node.get("id").asLong();
            org.junit.jupiter.api.Assertions.assertTrue(id > previous, "id phải tăng dần");
            previous = id;
        }
    }

    @Test
    void trangVuotQua_tra200_contentRong() throws Exception {
        mvc.perform(get("/api/customers").param("page", "999").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(greaterThanOrEqualTo(8)));
    }

    @Test
    void pageAm_tra400() throws Exception {
        mvc.perform(get("/api/customers").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void sizeNgoaiKhoang_tra400() throws Exception {
        mvc.perform(get("/api/customers").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers").param("size", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void thamSoKhongPhaiSo_tra400() throws Exception {
        mvc.perform(get("/api/customers").param("page", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    void jsonHong_tra400_khongPhai500() throws Exception {
        mvc.perform(post("/api/customers").contentType(JSON).content("{ not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}
