package com.example.firstspringboot.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DtoContractTest {

    @Test
    void credentialsBindFromJsonButStayOutOfLogOutput() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        String body = """
                {"username":"listener","password":"sample-password","captchaCode":"sample-code"}
                """;
        LoginDTO login = mapper.readValue(body, LoginDTO.class);
        RegisterDTO register = mapper.readValue(body, RegisterDTO.class);

        assertThat(login.getPassword()).isEqualTo("sample-password");
        assertThat(register.getPassword()).isEqualTo("sample-password");
        assertThat(login.getCaptchaCode()).isEqualTo("sample-code");
        assertThat(register.getCaptchaCode()).isEqualTo("sample-code");
        assertThat(login.toString()).doesNotContain("sample-password", "sample-code");
        assertThat(register.toString()).doesNotContain("sample-password", "sample-code");
    }

    @Test
    void lyricCorrectionReportsMissingFieldsInChinese() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var errors = factory.getValidator().validate(new LyricCorrectionDTO());
            assertThat(errors).extracting(error -> error.getMessage())
                    .containsExactlyInAnyOrder("歌曲ID不能为空", "歌词时间戳不能为空",
                            "原歌词不能为空", "建议歌词不能为空");
        }
    }
}
