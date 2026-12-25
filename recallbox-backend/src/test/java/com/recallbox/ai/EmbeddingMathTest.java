package com.recallbox.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recallbox.repository.ChunkEmbeddingRepository;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

class EmbeddingMathTest {

    @Test
    void normalizedVectorsHaveUnitLength() {
        float[] v = EmbeddingMath.l2Normalize(new float[] {3f, 4f, 0f});
        assertThat(EmbeddingMath.norm(v)).isCloseTo(1.0, Offset.offset(1e-6));
        assertThat(v[0]).isCloseTo(0.6f, Offset.offset(1e-6f));
        assertThat(v[1]).isCloseTo(0.8f, Offset.offset(1e-6f));
    }

    @Test
    void rejectsEmptyZeroAndNonFiniteVectors() {
        assertThatThrownBy(() -> EmbeddingMath.l2Normalize(new float[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EmbeddingMath.l2Normalize(new float[] {0f, 0f})).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EmbeddingMath.l2Normalize(new float[] {1f, Float.NaN})).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void vectorLiteralMatchesPgvectorTextFormat() {
        assertThat(ChunkEmbeddingRepository.toVectorLiteral(new float[] {0.5f, -1f, 2.25f})).isEqualTo("[0.5,-1.0,2.25]");
        assertThatThrownBy(() -> ChunkEmbeddingRepository.toVectorLiteral(new float[] {1f, Float.POSITIVE_INFINITY})).isInstanceOf(IllegalArgumentException.class);
    }
}
