package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.AudioPresignDTO;
import com.example.firstspringboot.dto.BoundAudioDTO;
import com.example.firstspringboot.enums.FileUploadStatus;
import com.example.firstspringboot.enums.ImageCategory;
import com.example.firstspringboot.vo.AudioVerifyVO;
import com.example.firstspringboot.vo.FileUploadVO;
import com.example.firstspringboot.vo.PresignUploadVO;

public interface FileUploadRecordService {

    void recordImageUpload(Long uploaderId,
                           ImageCategory category,
                           FileUploadVO uploaded,
                           FileUploadStatus initialStatus,
                           Long boundTargetId);

    PresignUploadVO presignAudio(AudioPresignDTO request);

    AudioVerifyVO verifyUploadedAudio(String rawObjectKey);

    BoundAudioDTO prepareAudioForSongCreation(Long userId, String rawObjectKey);

    void completeSongBind(BoundAudioDTO prepared, Long songId);
}
