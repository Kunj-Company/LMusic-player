package com.twilighty.lmusic.presentation.components

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class CoverPreviewSampleSizeTest {

    @Test
    fun `a cover at or below the preview size is decoded whole`() {
        assertThat(coverPreviewSampleSize(width = 500, height = 500, maxSide = 1024)).isEqualTo(1)
        assertThat(coverPreviewSampleSize(width = 1024, height = 1024, maxSide = 1024)).isEqualTo(1)
        assertThat(coverPreviewSampleSize(width = 2047, height = 800, maxSide = 1024)).isEqualTo(1)
    }

    @Test
    fun `a large cover is halved until one more halving would go below the preview size`() {
        assertThat(coverPreviewSampleSize(width = 2048, height = 2048, maxSide = 1024)).isEqualTo(2)
        assertThat(coverPreviewSampleSize(width = 3000, height = 3000, maxSide = 1024)).isEqualTo(2)
        assertThat(coverPreviewSampleSize(width = 4096, height = 1000, maxSide = 1024)).isEqualTo(4)
        assertThat(coverPreviewSampleSize(width = 600, height = 9000, maxSide = 1024)).isEqualTo(8)
    }

    @Test
    fun `unknown bounds fall back to a full decode`() {
        assertThat(coverPreviewSampleSize(width = -1, height = -1, maxSide = 1024)).isEqualTo(1)
        assertThat(coverPreviewSampleSize(width = 3000, height = 3000, maxSide = 0)).isEqualTo(1)
    }
}
