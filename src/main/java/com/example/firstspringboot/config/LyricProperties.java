package com.example.firstspringboot.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * 歌词相关配置，对应 application.yml 里的 lyric 节点
 */
@Data
@Component
@Validated
@ConfigurationProperties(prefix = "lyric")
public class LyricProperties {

    /** 本地音乐目录。相对路径以 JVM 启动时的工作目录为基准，按歌曲 URL 中的文件名查找音频。 */
    private String musicDir = "uploads/music";

    /** Redis 故障后暂停访问缓存的时间（秒）。 */
    @Min(value = 1, message = "歌词缓存重试间隔必须大于零")
    private long cacheRetrySeconds = 5;

    @Valid
    private Generation generation = new Generation();

    @Data
    public static class Generation {

        private boolean enabled = true;

        /** 队列为空时，两次数据库查询之间的最短间隔（毫秒）。 */
        @Min(value = 1, message = "歌词任务空闲轮询间隔必须大于零")
        private int idlePollDelayMs = 10_000;

        private String python = "python";

        private String script = "whisper/lyric_job.py";

        private String alignmentDir = "alignment-service";

        private String model = "small";

        private String retryModel = "medium";

        /** HuggingFace 模型缓存目录；留空继承 JVM 进程自身的环境变量。 */
        private String hfHubCache = "";

        /** 每 IP 每小时允许触发的新增歌词任务入队数（滑动窗口），防匿名遍历歌曲刷转写。 */
        @Min(value = 1, message = "歌词入队限流必须大于零")
        private int enqueueIpHourlyLimit = 20;

        @Min(value = 1, message = "歌词生成最大尝试次数必须大于零")
        private int maxAttempts = 2;

        @Min(value = 1, message = "歌词生成超时时间必须大于零")
        private long timeoutSeconds = 900;

        @Min(value = 1, message = "歌词生成重试间隔必须大于零")
        private long retryDelaySeconds = 15;

        @Min(value = 1, message = "歌词生成失败冷却时间必须大于零")
        private long failedRetryCooldownSeconds = 300;

        @Min(value = 1, message = "歌词缓存时长必须大于零")
        private long cacheSeconds = 60;

        @Valid
        private Rabbit rabbit = new Rabbit();
    }

    @Data
    public static class Rabbit {

        private boolean enabled;

        @NotBlank(message = "歌词队列名称不能为空")
        private String queue = "music.lyric.jobs";

        @Min(value = 1, message = "歌词队列并发数必须大于零")
        private int concurrency = 2;

        @Min(value = 1, message = "歌词任务批次大小必须大于零")
        private int batchSize = 16;
    }
}
