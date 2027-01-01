package com.example.firstspringboot.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

class PageUtilTest {

    @ParameterizedTest
    @ValueSource(ints = {1, 100})
    void acceptsPageSizeBoundaries(int pageSize) {
        assertThatNoException().isThrownBy(() -> PageUtil.validate(1, pageSize));
    }

    @Test
    void rejectsInvalidPageBeforeCheckingSize() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PageUtil.validate(0, 0))
                .withMessage("页码必须大于等于1");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 101})
    void rejectsOutOfRangePageSize(int pageSize) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> PageUtil.validate(1, pageSize))
                .withMessage("每页数量须在1至100之间");
    }
}
