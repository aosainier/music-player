package com.example.firstspringboot;

import com.example.firstspringboot.dto.MigrationOptionsDTO;
import com.example.firstspringboot.service.StorageMigrationService;
import com.example.firstspringboot.config.MinioProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Entry point for an explicit, one-shot legacy storage migration or rollback. */
public final class StorageMigrationCommand {

    private static final Logger LOG = LoggerFactory.getLogger(StorageMigrationCommand.class);

    private StorageMigrationCommand() {
    }

    public static void run(ApplicationArguments options, String[] args) {
        String action = requiredOption(options, "storage-migration.action");
        if (!List.of("migrate", "rollback").contains(action)) {
            throw new IllegalArgumentException("storage-migration.action 只支持 migrate 或 rollback");
        }
        Path manifest = Path.of(requiredOption(options, "storage-migration.manifest"));
        Path uploadsRoot = "migrate".equals(action)
                ? Path.of(requiredOption(options, "storage-migration.uploads-root"))
                : null;
        var commandArgs = new ArrayList<>(List.of(args));
        commandArgs.add("--music.scheduling.enabled=false");
        commandArgs.add("--spring.main.web-application-type=none");

        try (var context = new SpringApplicationBuilder(FirstSpringbootApplication.class)
                .web(WebApplicationType.NONE)
                .run(commandArgs.toArray(String[]::new))) {
            var service = context.getBean(StorageMigrationService.class);
            if ("migrate".equals(action)) {
                if (!context.getBean(MinioProperties.class).isEnabled()) {
                    throw new IllegalStateException("迁移到对象存储需要启用 MinIO");
                }
                var result = service.migrateLegacyAssets(
                        new MigrationOptionsDTO(uploadsRoot, 100, manifest));
                LOG.info("迁移结果 {}", result);
                requireNoErrors(result.getErrors());
            } else {
                var result = service.rollback(manifest);
                LOG.info("回滚结果 {}", result);
                requireNoErrors(result.getErrors());
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法读写迁移文件", e);
        }
    }

    private static String requiredOption(ApplicationArguments options, String name) {
        List<String> values = options.getOptionValues(name);
        if (values == null || values.size() != 1 || values.get(0).isBlank()) {
            throw new IllegalArgumentException("请指定一个 --" + name + "=值");
        }
        return values.get(0);
    }

    private static void requireNoErrors(List<String> errors) {
        if (!errors.isEmpty()) {
            throw new IllegalStateException("部分记录未完成处理，请查看日志");
        }
    }
}
