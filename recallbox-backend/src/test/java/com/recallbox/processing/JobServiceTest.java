package com.recallbox.processing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.recallbox.config.AppProperties;
import com.recallbox.repository.ProcessingJobRepository;
import com.recallbox.service.JobService;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class JobServiceTest {

    @Test
    void backoffGrowsExponentiallyAndIsCapped() {
        AppProperties props = new AppProperties();
        props.getProcessing().setBackoffBase(Duration.ofSeconds(30));
        props.getProcessing().setBackoffMax(Duration.ofMinutes(15));
        JobService svc = new JobService(mock(ProcessingJobRepository.class), props);
        assertThat(svc.backoff(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(svc.backoff(2)).isEqualTo(Duration.ofSeconds(60));
        assertThat(svc.backoff(3)).isEqualTo(Duration.ofSeconds(120));
        assertThat(svc.backoff(30)).isEqualTo(Duration.ofMinutes(15));
        assertThat(svc.backoff(0)).isEqualTo(Duration.ofSeconds(30));
    }
}
