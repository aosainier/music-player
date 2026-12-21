package com.example.firstspringboot.service;

import java.nio.file.Path;

/**
 * 音频文件内容完整性校验：文件头魔数校验与容器/帧可解析性验证。
 */
public interface AudioIntegrityVerifier {

    void validateHeader(byte[] head, String expectedExtension);

    void validateParseable(Path localFile, String expectedExtension);
}
