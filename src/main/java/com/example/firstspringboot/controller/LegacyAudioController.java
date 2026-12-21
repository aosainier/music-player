package com.example.firstspringboot.controller;

import com.example.firstspringboot.service.LegacyAudioService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.Optional;

@RestController
@RequiredArgsConstructor
public class LegacyAudioController {

    private final LegacyAudioService legacyAudioService;

    @GetMapping(LegacyAudioService.PUBLIC_PREFIX + "/{*objectPath}")
    public ResponseEntity<Resource> publicAudio(@PathVariable String objectPath) {
        return audioResponse(legacyAudioService.findPublicAudio(objectPath));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping(LegacyAudioService.ADMIN_ROUTE)
    public ResponseEntity<Resource> previewAudio(@PathVariable Long id) {
        return audioResponse(legacyAudioService.findPreviewAudio(id));
    }

    private ResponseEntity<Resource> audioResponse(Optional<Resource> file) {
        var response = ResponseEntity.ok().cacheControl(CacheControl.noStore());
        return file.map(resource -> {
            MediaTypeFactory.getMediaType(resource).ifPresent(response::contentType);
            return response.body(resource);
        }).orElseGet(() -> ResponseEntity.notFound().cacheControl(CacheControl.noStore()).build());
    }
}
