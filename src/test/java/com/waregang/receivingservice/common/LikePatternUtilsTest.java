package com.waregang.receivingservice.common;

import com.waregang.receivingservice.common.utils.LikePatternUtils;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LikePatternUtilsTest {

    @Test
    void toLowerPrefixPattern_mixedCaseAndWildcards_lowercasesEscapesAndAppendsPercent() {
        String pattern = LikePatternUtils.toLowerPrefixPattern("PALLET_100%\\A");

        assertThat(pattern).isEqualTo("pallet\\_100\\%\\\\a%");
    }
}
