package com.fundpulse.admin.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.fundpulse.FundPulseApplication;
import com.fundpulse.admin.domain.Scheduler.Timing;
import com.fundpulse.shared.api.ScheduledJob;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.config.Task;
import org.springframework.scheduling.support.ScheduledMethodRunnable;
import org.springframework.stereotype.Component;

class SchedulerTest {

    /** Without the annotation, the job would be missing from the operators' list. */
    @Test
    void everyScheduledMethodNamesAKnownJob() throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(
                    org.springframework.beans.factory.annotation.AnnotatedBeanDefinition definition) {
                return true;
            }

            @Override
            protected boolean isCandidateComponent(
                    org.springframework.core.type.classreading.MetadataReader reader) {
                return reader.getAnnotationMetadata().hasAnnotation(Component.class.getName());
            }
        };
        scanner.addIncludeFilter(new AnnotationTypeFilter(Component.class));
        List<String> jobs = new ArrayList<>();
        for (BeanDefinition bean : scanner.findCandidateComponents(FundPulseApplication.class.getPackageName())) {
            for (Method method : Class.forName(bean.getBeanClassName()).getDeclaredMethods()) {
                if (!AnnotatedElementUtils.findMergedRepeatableAnnotations(method, Scheduled.class).isEmpty()) {
                    assertThat(method.getAnnotation(ScheduledJob.class)).as(method.toString()).isNotNull();
                    jobs.add(method.getAnnotation(ScheduledJob.class).value());
                }
            }
        }
        assertThat(jobs).containsExactlyInAnyOrder("STOCK_PRICES", "DAILY_STOCK_PRICES", "OFFICIAL_NAV",
                "FUND_DATA",
                "INDICATIVE_NAV", "CLOSING_ESTIMATE", "RECONCILIATION");
        assertThat(Arrays.stream(AdminJob.values()).map(Enum::name)).containsAll(jobs);
    }

    @Test
    void findsTheJobBehindSpringsWrapper() throws Exception {
        assertThat(Scheduler.jobOf(new Task(new ScheduledMethodRunnable(new Example(), "work")))).isEqualTo("EXAMPLE");
    }

    @Test
    void aJobWithSeveralTimesHasTheNextAndTheLastOfThem() {
        Instant nine = Instant.parse("2026-12-24T09:00:00Z");
        Timing early = new Timing(nine, nine.minusSeconds(60), true);
        Timing late = new Timing(nine.plusSeconds(60), nine.minusSeconds(30), false);

        assertThat(early.merge(late)).isEqualTo(new Timing(nine, nine.minusSeconds(30), false))
                .isEqualTo(late.merge(early));
        assertThat(new Timing(null, null, false).merge(early)).isEqualTo(early);
    }

    @Test
    void roundsTheNextTimeToTheSecond() {
        assertThat(Scheduler.toSecond(Instant.parse("2026-12-27T01:59:59.999248414Z")))
                .isEqualTo("2026-12-27T02:00:00Z");
        assertThat(Scheduler.toSecond(null)).isNull();
    }

    static class Example {
        @ScheduledJob("EXAMPLE")
        public void work() {
        }
    }
}
