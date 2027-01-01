import com.example.firstspringboot.exception.UnauthorizedException;
import com.example.firstspringboot.mapper.AnnualListeningMapper;
import com.example.firstspringboot.mapper.AnnualReportMapper;
import com.example.firstspringboot.service.impl.UserListeningServiceImpl;
import com.example.firstspringboot.service.UserListeningService;
import com.example.firstspringboot.vo.AnnualReportSnapshotVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.mybatis.spring.SqlSessionTemplate;
import org.mybatis.spring.transaction.SpringManagedTransactionFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Run only through run.py. Measures synchronous service calls including the transaction. */
class AnnualBenchmark {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    static AnnualReportSnapshotVO query(TransactionTemplate tx, UserListeningService service, long user, int year) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, List.of()));
        try {
            return tx.execute(s -> service.annualReport(year, false));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    static double p95(List<Long> samples) {
        return samples.stream().sorted().toList().get((int) Math.ceil(samples.size() * .95) - 1) / 1e6;
    }

    public static void main(String[] args) throws Exception {
        var pool = new HikariConfig();
        pool.setJdbcUrl("jdbc:mysql://127.0.0.1:" + Integer.parseInt(args[0]) + "/music?serverTimezone=Asia/Shanghai");
        pool.setUsername("root");
        pool.setMaximumPoolSize(1);
        try (var source = new HikariDataSource(pool)) {
            var jdbc = new JdbcTemplate(source);
            check(Path.of(jdbc.queryForObject("SELECT @@datadir", String.class)).toRealPath()
                    .equals(Path.of(args[1]).toRealPath()), "Refusing non-fixture database");
            var config = new Configuration(new Environment("test", new SpringManagedTransactionFactory(), source));
            for (String resource : List.of("mapper/AnnualListeningMapper.xml", "mapper/AnnualReportMapper.xml")) {
                try (var input = Resources.getResourceAsStream(resource)) {
                    new XMLMapperBuilder(input, config, resource, config.getSqlFragments()).parse();
                }
            }
            var session = new SqlSessionTemplate(new SqlSessionFactoryBuilder().build(config));
            var daily = session.getMapper(AnnualListeningMapper.class);
            var tx = new TransactionTemplate(new DataSourceTransactionManager(source));
            tx.setIsolationLevel(TransactionTemplate.ISOLATION_READ_COMMITTED);
            var count = new AtomicInteger();
            var json = new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
            var service = new UserListeningServiceImpl(null, (user, start, end) -> {
                count.incrementAndGet();
                return daily.selectDaily(user, start, end);
            }, session.getMapper(AnnualReportMapper.class), json, null);

            try {
                service.annualReport(2024, false);
                throw new AssertionError("Guest received report");
            } catch (UnauthorizedException expected) {
                check(count.get() == 0, "Guest ran aggregation");
            }
            for (int i = 0; i < 20; i++) query(tx, service, 100, 2024);
            var before = query(tx, service, 111, 2024).getStats();
            var after = query(tx, service, 111, 2025).getStats();
            check(before.getTotalDurationSeconds() == 20 && before.getTotalPlayCount() == 0, "Prior year");
            check(after.getTotalDurationSeconds() == 40 && after.getTotalPlayCount() == 1, "Next year");
            check(query(tx, service, 112, 2024).isEmpty(), "New account");
            check(query(tx, service, 100, 2023).isEmpty(), "Year without records");
            check("OFFLINE".equals(jdbc.queryForObject("SELECT publish_status FROM song WHERE id=1000", String.class)),
                    "Song was not taken offline");

            var misses = new ArrayList<Long>();
            var hits = new ArrayList<Long>();
            var all = new ArrayList<Long>();
            var snapshots = new HashMap<Long, AnnualReportSnapshotVO>();
            for (int round = 0; round < 20; round++) {
                for (long user = 101; user <= 110; user++) {
                    int prior = count.get();
                    long start = System.nanoTime();
                    var report = query(tx, service, user, 2024);
                    long elapsed = System.nanoTime() - start;
                    all.add(elapsed);
                    if (count.get() == prior) {
                        hits.add(elapsed);
                        check(report.equals(snapshots.get(user)), "Unexpected cached snapshot");
                    } else {
                        misses.add(elapsed);
                        check(round == 0 && report.getMode() == AnnualReportSnapshotVO.Mode.SNAPSHOT, "Unexpected regeneration");
                        snapshots.put(user, report);
                        var stats = report.getStats();
                        check(stats.getListeningDays() == 366 && stats.getTotalPlayCount() == 4392, "Full year");
                        check(stats.getTotalDurationSeconds() == 4392 * 180 && stats.getRepeatPlayCount() == 4392 - 60,
                                "Duration or repeat count");
                        check(stats.getDaily().get(LocalDate.of(2024, 2, 29)).getSeconds() == 2160, "Leap day");
                        check(stats.getTopSongs().stream().anyMatch(t -> t.getSongId() == 1000 && t.getPlayCount() == 74),
                                "Offline song retained in listening history");
                    }
                }
            }
            check(snapshots.size() == 10 && hits.size() == 190, "Cache population");
            check(jdbc.queryForObject("SELECT COUNT(*) FROM annual_listening_report WHERE user_id BETWEEN 101 AND 110",
                    Integer.class) == 10, "One snapshot per user");
            var result = new LinkedHashMap<String, Object>();
            result.put("java", System.getProperty("java.version"));
            result.put("logicalProcessors", Runtime.getRuntime().availableProcessors());
            result.put("scope", "UserListeningService.annualReport + transaction, MyBatis, HikariCP(1), MySQL. Excludes HTTP, AI and UI.");
            result.put("dataset", "2024, 11 users x 366 days x 12 plays, 60 songs (1 offline), plus 1 cross-year session and 1 new account");
            result.put("validation", "PASS: guest denied, empty and cross-user isolation, cross-year split, leap day, offline history, repeat count, snapshot round trip");
            result.put("workload", "1 thread, 1 warmup user x 20 calls excluded, 10 measured users x 20 rounds, nearest-rank P95");
            result.put("calls", all.size());
            result.put("firstGenerations", misses.size());
            result.put("generationMeanMs", misses.stream().mapToLong(Long::longValue).average().orElseThrow() / 1e6);
            result.put("generationP95Ms", p95(misses));
            result.put("allQueriesP95Ms", p95(all));
            result.put("hitsWithoutDailyAggregation", hits.size());
            result.put("snapshotHitPercent", 100.0 * hits.size() / all.size());
            result.put("snapshotHitP95Ms", p95(hits));
            json.writeValue(Path.of(args[2]).toFile(), result);
        }
    }
}
