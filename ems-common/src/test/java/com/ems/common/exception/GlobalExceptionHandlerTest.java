package com.ems.common.exception;

import com.ems.common.api.ErrorCode;
import com.ems.common.api.Result;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void bizExceptionShouldMapCodeToHttpStatus() {
        ResponseEntity<Result<Object>> response = handler.handleBiz(new BizException(ErrorCode.CONFLICT, "设备已被其他工单占用"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(409);
        assertThat(response.getBody().getMessage()).isEqualTo("设备已被其他工单占用");
    }

    @Test
    void bizExceptionShouldCarryConflictPayload() {
        ResponseEntity<Result<Object>> response = handler.handleBiz(
                new BizException(ErrorCode.CONFLICT, "设备已被占用", java.util.Map.of("workOrderNo", "GD-20261220-0003")));

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getData()).isEqualTo(java.util.Map.of("workOrderNo", "GD-20261220-0003"));
    }

    @Test
    void validationErrorShouldReturn400WithFirstFieldMessage() {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "loginDTO");
        binding.addError(new FieldError("loginDTO", "username", "不能为空"));
        BindException ex = new BindException(binding);

        ResponseEntity<Result<Object>> response = handler.handleValidation(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getMessage()).contains("username");
    }

    @Test
    void unexpectedExceptionShouldReturn500WithoutStackTrace() {
        ResponseEntity<Result<Object>> response = handler.handleUnexpected(new IllegalStateException("boom"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getMessage()).isEqualTo(ErrorCode.INTERNAL_ERROR.getDefaultMessage());
    }

    @Test
    void unauthorizedShouldBe401() {
        ResponseEntity<Result<Object>> response = handler.handleBiz(new BizException(ErrorCode.UNAUTHORIZED));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
