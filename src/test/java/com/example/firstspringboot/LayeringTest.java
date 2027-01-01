package com.example.firstspringboot;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.SimpleMetadataReaderFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

class LayeringTest {
    private static final String ROOT = LayeringTest.class.getPackageName();

    @Test
    void controllersUseServiceInterfacesAndServicesExposeTheirContracts() throws Exception {
        var resolver = new PathMatchingResourcePatternResolver();
        var readers = new SimpleMetadataReaderFactory(resolver);
        String path = ROOT.replace('.', '/') + "/";
        for (var resource : resolver.getResources("classpath*:" + path + "**/*.class")) {
            var metadata = readers.getMetadataReader(resource).getAnnotationMetadata();
            if (!metadata.hasAnnotation(RestController.class.getName()) && !metadata.hasAnnotation(Service.class.getName())) {
                continue;
            }
            Class<?> type = Class.forName(metadata.getClassName(), false, getClass().getClassLoader());
            if (type.isAnnotationPresent(RestController.class)) {
                for (var field : type.getDeclaredFields()) {
                    Class<?> dependency = field.getType();
                    if (!Modifier.isStatic(field.getModifiers()) && dependency.getPackageName().startsWith(ROOT + ".")) {
                        assertTrue(isServiceInterface(dependency), field.toString());
                    }
                }
            }
            if (type.isAnnotationPresent(Service.class)) {
                assertTrue(type.getPackageName().equals(ROOT + ".service.impl"), type.getName());
                assertTrue(Arrays.stream(type.getInterfaces()).anyMatch(LayeringTest::isServiceInterface), type.getName());
                for (Method method : type.getDeclaredMethods()) {
                    if (Modifier.isPublic(method.getModifiers()) && !Modifier.isStatic(method.getModifiers())
                            && !method.isSynthetic()) {
                        assertTrue(Arrays.stream(type.getInterfaces()).anyMatch(api -> declares(api, method)),
                                method.toString());
                    }
                }
            }
        }
    }

    private static boolean isServiceInterface(Class<?> type) {
        return type.isInterface() && type.getPackageName().equals(ROOT + ".service");
    }

    private static boolean declares(Class<?> api, Method method) {
        try {
            api.getMethod(method.getName(), method.getParameterTypes());
            return true;
        } catch (NoSuchMethodException ignored) {
            return false;
        }
    }
}
