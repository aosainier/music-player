package com.example.firstspringboot.controller;

import com.example.firstspringboot.common.Result;
import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.dto.AudioVerifyDTO;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.security.LoginUserContext;
import com.example.firstspringboot.service.FileUploadRecordService;
import com.example.firstspringboot.service.StorageService;
import com.example.firstspringboot.vo.AudioVerifyVO;
import com.example.firstspringboot.vo.FileUploadVO;
import com.example.firstspringboot.vo.PresignUploadVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 统一文件上传接口（前端经 /api 代理访问 /api/file/**）。
 */
@RestController
@RequestMapping("/file")
@RequiredArgsConstructor
public class FileController {

    private final StorageService storageService;
    private final FileUploadRecordService fileUploadRecordService;

    /** 普通图片上传（用于头像、封面）：仅限 jpg/png/webp 且不超过 5MB。 */
    @PreAuthorize("isAuthenticated()")
    @PostMapping("/upload")
    public Result<FileUploadVO> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "category", defaultValue = "cover") String category) {
        ImageCategory imageCategory = ImageCategory.from(category);
        FileUploadVO uploaded = storageService.uploadImage(file, imageCategory);
        fileUploadRecordService.recordImageUpload(
                LoginUserContext.getUserId(), imageCategory, uploaded, FileUploadStatus.VERIFIED, null);
        return Result.success(uploaded);
    }

    /** 大音频预签名直传（仅限创作者/管理员）：校验 mp3/flac/wav 与 <= 50MB，返回临时键 MinIO Presigned PUT URL。 */
    @PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
    @PostMapping("/presign-audio")
    public Result<PresignUploadVO> presignAudio(@Valid @RequestBody AudioPresignDTO request) {
        return Result.success(fileUploadRecordService.presignAudio(request));
    }

    /** 大音频直传完成后服务端校验：核对归属、存在性、实际大小、文件头魔数与可解析性。 */
    @PreAuthorize("hasAnyRole('CREATOR', 'ADMIN')")
    @PostMapping("/verify-audio")
    public Result<AudioVerifyVO> verifyAudio(@Valid @RequestBody AudioVerifyDTO request) {
        return Result.success(fileUploadRecordService.verifyUploadedAudio(request.objectKey()));
    }
}
