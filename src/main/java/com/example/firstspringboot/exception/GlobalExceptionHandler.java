package com.example.firstspringboot.exception;

import com.example.firstspringboot.common.Result;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * 全局异常处理器
 *
 * 作用：
 * 捕获Controller、Service抛出的异常
 *
 * HTTP 状态码区分大类（401/400/200/500），body 里的 code 供前端细分解：
 * 前端现有 success 布尔判断不受影响
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {
    /** 路径参数类型不正确、缺少必填请求参数均属于输入错误。 */
    @ExceptionHandler({
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class
    })
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<?> handleRequestParameterException(Exception e) {
        return Result.error(Result.CODE_BAD_REQUEST, "请求参数缺失或格式不正确");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<?> handleValidation(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .findFirst().orElse("请求参数不正确");
        return Result.error(Result.CODE_BAD_REQUEST, message);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<?> handleMaxUploadSize(MaxUploadSizeExceededException e) {
        return Result.error(Result.CODE_BAD_REQUEST, "上传文件大小超出限制");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<?> handleUnreadable(HttpMessageNotReadableException e) {
        return Result.error(Result.CODE_BAD_REQUEST, "请求参数格式不正确");
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Result<?> handleDatabase(DataAccessException e) {
        log.error("数据库操作失败", e);
        return Result.error(Result.CODE_ERROR, "操作失败，请稍后再试");
    }

    @ExceptionHandler(CaptchaRequiredException.class)
    public Result<?> handleCaptchaRequired(CaptchaRequiredException e) {
        return Result.error(Result.CODE_CAPTCHA_REQUIRED, e.getMessage());
    }

    /** 处理未授权异常（HTTP 401，如 token 失效、Refresh Token 刷新失败）。 */
    @ExceptionHandler(UnauthorizedException.class)
    @ResponseStatus(HttpStatus.UNAUTHORIZED)
    public Result<?> handleUnauthorizedException(UnauthorizedException e) {
        return Result.error(Result.CODE_UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Result<Void> handleAccessDenied(AccessDeniedException e) {
        return Result.forbidden();
    }

    /** 处理参数错误（HTTP 400，如歌词对齐缺少音频文件）。 */
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Result<?> handleIllegalArgumentException(IllegalArgumentException e) {
        return Result.error(Result.CODE_BAD_REQUEST, e.getMessage());
    }


    /** 预期业务拒绝，兼容现有前端 success/code 判断。 */
    @ExceptionHandler(BusinessException.class)
    public Result<?> handleBusinessException(BusinessException e) {
        return Result.error(e.getCode(), e.getMessage());
    }

    /** 非预期错误只返回通用提示，详细原因留在服务端日志。 */
    @ExceptionHandler(Exception.class)
    public Result<?> handleUnexpectedException(Exception e, HttpServletResponse response) {
        log.error("请求处理异常", e);
        if (response.isCommitted()) return null;

        String contentType = response.getContentType();
        if (contentType != null && contentType.startsWith("audio/")) {
            response.resetBuffer();
            response.setContentLength(0);
            response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            return null;
        }
        response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        return Result.error(Result.CODE_ERROR, "操作失败，请稍后再试");
    }
}
