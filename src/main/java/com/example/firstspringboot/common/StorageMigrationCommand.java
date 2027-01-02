package com.example.firstspringboot.common;

import com.example.firstspringboot.FirstSpringbootApplication;
import com.example.firstspringboot.config.MinioProperties;
import com.example.firstspringboot.dto.MigrationOptionsDTO;
import com.example.firstspringboot.service.StorageMigrationService;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 显式触发的一次性历史本地存储迁移或回滚命令入口。
 *
 * <p>独立启动一个无 Web、无定时任务的应用上下文执行迁移，不影响常驻服务。
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class StorageMigrationCommand {

    /** 迁移时每批处理的记录数量 */
    private static final int MIGRATE_BATCH_SIZE = 100;

    /**
     * 按命令行参数执行迁移或回滚。
     *
     * @param options Spring Boot 解析后的命令行选项，需包含 storage-migration.action 与 manifest，
     *                迁移时还需 uploads-root
     * @param args    原始命令行参数，原样透传给被启动的应用上下文
     */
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
                        new MigrationOptionsDTO(uploadsRoot, MIGRATE_BATCH_SIZE, manifest));
                log.info("迁移结果 {}", result);
                requireNoErrors(result.getErrors());
            } else {
                var result = service.rollback(manifest);
                log.info("回滚结果 {}", result);
                requireNoErrors(result.getErrors());
            }
        } catch (IOException e) {
            throw new IllegalStateException("无法读写迁移文件", e);
        }
    }

    /** 读取必须且唯一、非空白的命令行选项值。 */
    private static String requiredOption(ApplicationArguments options, String name) {
        List<String> values = options.getOptionValues(name);
        if (values == null || values.size() != 1 || values.get(0).isBlank()) {
            throw new IllegalArgumentException("请指定一个 --" + name + "=值");
        }
        return values.get(0);
    }

    /** 迁移结果存在失败记录时抛出异常，使命令以非零状态结束。 */
    private static void requireNoErrors(List<String> errors) {
        if (!errors.isEmpty()) {
            throw new IllegalStateException("部分记录未完成处理，请查看日志");
        }
    }
}
