package com.example.firstspringboot.service;

import com.example.firstspringboot.dto.LyricCorrectionDTO;
import com.example.firstspringboot.dto.LyricEditDTO;
import com.example.firstspringboot.dto.LyricReviewDTO;
import com.example.firstspringboot.dto.LyricRollbackDTO;
import com.example.firstspringboot.entity.Song;
import com.example.firstspringboot.entity.SongLyric;
import com.example.firstspringboot.vo.LyricCorrectionVO;
import com.example.firstspringboot.vo.LyricEditorVO;
import com.example.firstspringboot.vo.LyricVersionVO;
import com.example.firstspringboot.vo.PageVO;
import org.springframework.core.io.Resource;

import java.util.Optional;

public interface LyricEditorialService {

    LyricCorrectionVO suggest(LyricCorrectionDTO request);

    LyricEditorVO editor(Long songId);

    Optional<Resource> previewLocalAudio(Long songId);

    LyricEditorVO save(Long songId, LyricEditDTO request);

    PageVO<LyricCorrectionVO> corrections(Long songId, int page, int pageSize);

    LyricEditorVO review(Long songId, Long correctionId, LyricReviewDTO request);

    PageVO<LyricVersionVO> versions(Long songId, int page, int pageSize);

    LyricEditorVO rollback(Long songId, Long versionId, LyricRollbackDTO request);

    void publishApprovedDraft(Song song, SongLyric existing, String finalLrc, double offset);
}
