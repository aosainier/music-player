package com.example.firstspringboot.service;

import org.springframework.core.io.Resource;

import java.util.Optional;

public interface LegacyAudioService {

    Optional<Resource> findPublicAudio(String objectPath);

    Optional<Resource> findPreviewAudio(Long songId);
}
