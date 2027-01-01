package com.example.firstspringboot;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import com.example.firstspringboot.dto.SongPlayHourDTO;
import com.example.firstspringboot.mapper.UserMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.io.ResolverUtil;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MapperXmlTest {

    @Test
    void everyCustomMapperMethodHasAnXmlStatement() throws Exception {
        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        MybatisSqlSessionFactoryBean factory = new MybatisSqlSessionFactoryBean();
        factory.setConfiguration(configuration);
        factory.setDataSource(new DriverManagerDataSource());
        factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                .getResources("classpath*:/mapper/**/*.xml"));
        factory.getObject();

        // 独立扫描接口，避免漏掉整个 XML 文件时对应接口也从检查范围消失。
        var mappers = new ResolverUtil<>().findAnnotated(Mapper.class, UserMapper.class.getPackageName()).getClasses();
        assertThat(mappers).isNotEmpty();
        for (Class<?> mapper : mappers) {
            for (Method method : mapper.getDeclaredMethods()) {
                if (!Modifier.isAbstract(method.getModifiers())) {
                    continue;
                }
                String id = mapper.getName() + "." + method.getName();
                assertThat(configuration.hasStatement(id)).as(id).isTrue();
                var statement = configuration.getMappedStatement(id);
                assertThat(statement.getResource()).as(id).contains(mapper.getSimpleName() + ".xml");
                for (var parameter : method.getParameters()) {
                    assertThat(parameter.isAnnotationPresent(Param.class)).as(id + " " + parameter.getName()).isTrue();
                }
                // 触发动态 SQL 的集合展开和条件判断，无需连接数据库。
                var arguments = Map.of("songIds", List.of(1L, 2L), "hours", List.of(new SongPlayHourDTO()),
                        "deduplicate", true, "before", 1L, "parentId", 1L);
                assertThat(statement.getBoundSql(arguments).getSql()).as(id).isNotBlank();
            }
        }
    }
}
