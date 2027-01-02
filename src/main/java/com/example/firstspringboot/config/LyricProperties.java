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

        /** 是否启用 AI 歌词识别；设为 false 时关闭歌词任务生成与执行。 */
        private boolean enabled = true;

        /** 队列为空时，两次数据库查询之间的最短间隔（毫秒）。 */
        @Min(value = 1, message = "歌词任务空闲轮询间隔必须大于零")
        private int idlePollDelayMs = 10_000;

        /** 歌词任务使用的 Python 解释器路径，可用环境变量 LYRIC_GENERATION_PYTHON 覆盖。 */
        private String python = "python";

        /** 歌词任务入口脚本（转写与对齐调度）。 */
        private String script = "whisper/lyric_job.py";

        /** 音频预处理与 faster-whisper 时间轴对齐服务目录。 */
        private String alignmentDir = "alignment-service";

        /** 首次转写使用的 faster-whisper 模型名。 */
        private String model = "small";

        /** 转写失败重试时升级使用的模型名。 */
        private String retryModel = "medium";

        /** HuggingFace 模型缓存目录；留空继承 JVM 进程自身的环境变量。 */
        private String hfHubCache = "";

        /** 每 IP 每小时允许触发的新增歌词任务入队数（滑动窗口），防匿名遍历歌曲刷转写。 */
        @Min(value = 1, message = "歌词入队限流必须大于零")
        private int enqueueIpHourlyLimit = 20;

        /** 单个歌词任务的最大尝试次数。 */
        @Min(value = 1, message = "歌词生成最大尝试次数必须大于零")
        private int maxAttempts = 2;

        /** 单次歌词生成任务的执行超时时间（秒）。 */
        @Min(value = 1, message = "歌词生成超时时间必须大于零")
        private long timeoutSeconds = 900;

        /** 歌词生成重试间隔（秒）。 */
        @Min(value = 1, message = "歌词生成重试间隔必须大于零")
        private long retryDelaySeconds = 15;

        /** 歌词生成失败后的冷却时间（秒）。 */
        @Min(value = 1, message = "歌词生成失败冷却时间必须大于零")
        private long failedRetryCooldownSeconds = 300;

        /** 歌词缓存时长（秒）。 */
        @Min(value = 1, message = "歌词缓存时长必须大于零")
        private long cacheSeconds = 60;

        @Valid
        private Rabbit rabbit = new Rabbit();
    }

    /** RabbitMQ 歌词任务调度配置。 */
    @Data
    public static class Rabbit {

        /** 是否启用 RabbitMQ 调度歌词任务；false 时回退 MySQL 租约轮询模式。 */
        private boolean enabled;

        /** 歌词任务队列名称。 */
        @NotBlank(message = "歌词队列名称不能为空")
        private String queue = "music.lyric.jobs";

        /** 每个应用实例并发执行的歌词任务数。 */
        @Min(value = 1, message = "歌词队列并发数必须大于零")
        private int concurrency = 2;

        /** 每批拉取的歌词任务数。 */
        @Min(value = 1, message = "歌词任务批次大小必须大于零")
        private int batchSize = 16;
    }
}
