package com.ems.common.no;

import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NoGeneratorTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 20);
    private static final String PREFIX = "BX-20261220-";

    private final NoGenerator generator = new NoGenerator();

    /** 模拟一张业务表：以内存集合代替唯一索引。 */
    private final Set<String> table = ConcurrentHashMap.newKeySet();

    private final Function<String, String> maxNoLookup = prefix -> table.stream()
            .filter(no -> no.startsWith(prefix))
            .max(String::compareTo)
            .orElse(null);

    private final Consumer<String> persist = no -> {
        if (!table.add(no)) {
            throw new DuplicateKeyException("Duplicate entry '" + no + "'");
        }
    };

    @Test
    void shouldStartFrom0001AndIncrement() {
        String first = generator.generate("BX", DATE, maxNoLookup, persist);
        String second = generator.generate("BX", DATE, maxNoLookup, persist);

        assertThat(first).isEqualTo(PREFIX + "0001");
        assertThat(second).isEqualTo(PREFIX + "0002");
    }

    @Test
    void shouldKeepFourDigitPadding() {
        table.add(PREFIX + "0009");

        String next = generator.generate("BX", DATE, maxNoLookup, persist);

        assertThat(next).isEqualTo(PREFIX + "0010");
    }

    @Test
    void concurrentGenerationShouldNotProduceDuplicateNumbers() throws Exception {
        int threads = 8;
        int perThread = 5;
        List<String> generated = new CopyOnWriteArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads * perThread);

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                for (int j = 0; j < perThread; j++) {
                    try {
                        start.await();
                        generated.add(generator.generate("BX", DATE, maxNoLookup, persist));
                    } catch (BizException ex) {
                        // 重试次数耗尽属于允许的退让，不算重号
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                }
            });
        }

        start.countDown();
        assertThat(done.await(30, TimeUnit.SECONDS)).isTrue();
        pool.shutdownNow();

        assertThat(generated).doesNotHaveDuplicates();
        assertThat(table).containsExactlyInAnyOrderElementsOf(generated);
        assertThat(generated.size()).isGreaterThan(0);
    }

    @Test
    void shouldGiveUpAfterThreeConflicts() {
        List<String> attempted = new ArrayList<>();
        Consumer<String> countingConflict = no -> {
            attempted.add(no);
            throw new DuplicateKeyException("always conflict");
        };

        assertThatThrownByGenerate(countingConflict);
        assertThat(attempted).hasSize(3);
    }

    private void assertThatThrownByGenerate(Consumer<String> persistAction) {
        assertThatThrownBy(() -> generator.generate("BX", DATE, maxNoLookup, persistAction))
                .isInstanceOf(BizException.class)
                .extracting(ex -> ((BizException) ex).getCode())
                .isEqualTo(ErrorCode.CONFLICT.getCode());
    }
}
